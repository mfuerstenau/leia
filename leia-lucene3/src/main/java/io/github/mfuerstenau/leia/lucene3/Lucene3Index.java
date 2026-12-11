package io.github.mfuerstenau.leia.lucene3;

import io.github.mfuerstenau.leia.runtime.Copy;
import io.github.mfuerstenau.leia.runtime.DirectoryKind;
import io.github.mfuerstenau.leia.runtime.DocValuesSearch;
import io.github.mfuerstenau.leia.runtime.Documents;
import io.github.mfuerstenau.leia.runtime.Highlight;
import io.github.mfuerstenau.leia.runtime.IndexReadException;
import io.github.mfuerstenau.leia.runtime.Knn;
import io.github.mfuerstenau.leia.runtime.KnnGraph;
import io.github.mfuerstenau.leia.runtime.MoreLikeThisSearch;
import io.github.mfuerstenau.leia.runtime.Points;
import io.github.mfuerstenau.leia.runtime.Rebuild;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.Scoring;
import io.github.mfuerstenau.leia.runtime.Search;
import io.github.mfuerstenau.leia.runtime.StandardSearch;
import io.github.mfuerstenau.leia.runtime.Terms;
import io.github.mfuerstenau.leia.runtime.support.Failures;
import io.github.mfuerstenau.leia.runtime.support.IndexParts;
import io.github.mfuerstenau.leia.runtime.support.Optionals;
import java.io.Closeable;
import java.io.IOException;
import java.io.Serial;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntUnaryOperator;
import java.util.function.LongConsumer;
import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.FieldSelector;
import org.apache.lucene.document.FieldSelectorResult;
import org.apache.lucene.document.Fieldable;
import org.apache.lucene.document.MapFieldSelector;
import org.apache.lucene.document.NumericField;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.FieldInfos;
import org.apache.lucene.index.IndexCommit;
import org.apache.lucene.index.IndexReader;
import org.apache.lucene.index.MultiReader;
import org.apache.lucene.index.SegmentFiles;
import org.apache.lucene.index.SegmentInfo;
import org.apache.lucene.index.SegmentInfos;
import org.apache.lucene.index.SegmentReader;
import org.apache.lucene.index.Term;
import org.apache.lucene.index.TermDocs;
import org.apache.lucene.index.TermEnum;
import org.apache.lucene.index.TermFreqVector;
import org.apache.lucene.index.TermPositionVector;
import org.apache.lucene.index.TermPositions;
import org.apache.lucene.index.TermVectorOffsetInfo;
import org.apache.lucene.queryParser.ParseException;
import org.apache.lucene.queryParser.QueryParser;
import org.apache.lucene.search.Collector;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.Scorer;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.search.TopScoreDocCollector;
import org.apache.lucene.store.Directory;
import org.apache.lucene.util.ReaderUtil;
import org.jspecify.annotations.Nullable;

/**
 * An index written by Lucene 2.x or 3.x, read with Lucene 3.6 (ADR 0044). Lucene 10 can't read such
 * an index: there were no codecs before 4.0.
 *
 * <p>Lucene is in this runtime's class loader (ADR 0073), and leia reaches it only through {@link
 * Lucene3Runtime} and the interfaces of {@code leia-runtime}. It is read-only like the rest of leia: it
 * opens readers, never an {@code IndexWriter}, through directories without locks. Several directories
 * open as one, in a {@link MultiReader} (ADR 0045). A reader of Lucene 3 can be used from several
 * threads, so jobs can read it.
 */
final class Lucene3Index implements RuntimeIndex, Documents, Terms, Search {

    /** How many terms {@link #topTerms} scans between two reports of its progress. */
    static final int PROGRESS_INTERVAL = 1024;

    /** A directory that opened, and its reader. */
    private record Part(Path dir, Directory directory, IndexReader reader) {}

    private final DirectoryKind directoryKind;
    private final List<Part> parts;
    private final List<Skipped> skipped;
    private final IndexReader reader;
    private final FieldInfos fieldInfos;
    private boolean ownsDirectories = true;
    private boolean closed;

    private Lucene3Index(DirectoryKind directoryKind, List<Part> parts, List<Skipped> skipped) {
        this.directoryKind = directoryKind;
        this.parts = List.copyOf(parts);
        this.skipped = List.copyOf(skipped);
        this.reader = parts.size() == 1
                ? parts.getFirst().reader()
                : new MultiReader(parts.stream().map(Part::reader).toArray(IndexReader[]::new), false);
        try {
            this.fieldInfos = ReaderUtil.getMergedFieldInfos(reader);
        } catch (RuntimeException e) {
            if (parts.size() > 1) {
                IndexParts.closeAll(e, List.of(reader));
            }
            throw e;
        }
    }

    /**
     * Opens the latest commit of each of {@code dirs} with a reader, and combines those that open.
     *
     * @throws IOException if none of them can be read
     */
    static Lucene3Index open(List<Path> dirs, DirectoryKind kind) throws IOException {
        IndexParts.Opened<Part> opened = IndexParts.open(dirs, dir -> openPart(dir, kind));
        try {
            return new Lucene3Index(kind, opened.parts(), opened.skipped());
        } catch (RuntimeException e) {
            for (Part part : opened.parts()) {
                part.reader().close();
                part.directory().close();
            }
            throw e;
        }
    }

    private static Part openPart(Path dir, DirectoryKind kind) throws IOException {
        Directory directory = Directories.open(dir, kind);
        try {
            // Read-only: no write lock, no changes to the index.
            return new Part(dir, directory, IndexReader.open(directory, true));
        } catch (IOException | RuntimeException e) {
            directory.close();
            Optional<IndexReadException> failure = Lucene3Failures.classify(e);
            if (failure.isPresent()) {
                throw Failures.opening(failure.get());
            }
            throw e;
        }
    }

    @Override
    public List<Path> directories() {
        return parts.stream().map(Part::dir).toList();
    }

    @Override
    public List<Skipped> skipped() {
        return skipped;
    }

    @Override
    public DirectoryKind directory() {
        return directoryKind;
    }

    @Override
    public Optional<Documents> documents() {
        return Optional.of(this);
    }

    @Override
    public Optional<Terms> terms() {
        return Optional.of(this);
    }

    @Override
    public Optional<Search> search() {
        return Optional.of(this);
    }

    /** {@inheritDoc} Points came with Lucene 6. */
    @Override
    public Optional<Points> points() {
        return Optional.empty();
    }

    /** {@inheritDoc} KNN vectors came with Lucene 9. */
    @Override
    public Optional<Knn> knn() {
        return Optional.empty();
    }

    @Override
    public Optional<KnnGraph> knnGraph() {
        return Optional.empty();
    }

    /**
     * {@inheritDoc} Over Lucene 3.6's term enums and term vectors, deleted documents through raw
     * postings (ADR 0062).
     */
    @Override
    public Optional<Rebuild> rebuild() {
        return Optional.of(new Lucene3Rebuild(reader));
    }

    /** {@inheritDoc} Lucene 3.6 has no {@code UnifiedHighlighter}. */
    @Override
    public Optional<Highlight> highlight() {
        return Optional.empty();
    }

    /** {@inheritDoc} Not yet (ADR 0064). */
    @Override
    public Optional<Scoring> scoring() {
        return Optional.empty();
    }

    @Override
    public Optional<DocValuesSearch> docValuesSearch() {
        return Optional.empty();
    }

    @Override
    public Optional<StandardSearch> standardSearch() {
        return Optional.empty();
    }

    @Override
    public Optional<MoreLikeThisSearch> moreLikeThisSearch() {
        return Optional.empty();
    }

    @Override
    public Optional<Copy> copy() {
        List<IndexReader> leaves = new ArrayList<>();
        ReaderUtil.gatherSubReaders(leaves, reader);
        return Optional.of(new Lucene3Copy(List.copyOf(leaves)));
    }

    /**
     * {@inheritDoc} The readers are counted, as in leia-core: each index holds a reference to each
     * part's reader, and the {@link MultiReader} of several parts holds one more.
     */
    // openIfChanged returns null when nothing changed (ADR 0088)
    @SuppressWarnings("java:S2583")
    @Override
    public Optional<RuntimeIndex> reopen() throws IOException {
        if (!ownsDirectories) {
            throw new IllegalStateException("Already reopened: " + directories());
        }
        List<Part> newParts = new ArrayList<>();
        List<Part> reopened = new ArrayList<>();
        for (Part part : parts) {
            try {
                // Like open, it takes no lock and changes nothing.
                // Owned by the new part (ADR 0088)
                @SuppressWarnings("java:S2095")
                IndexReader changed = IndexReader.openIfChanged(part.reader());
                if (changed == null) {
                    newParts.add(part);
                } else {
                    Part newPart = new Part(part.dir(), part.directory(), changed);
                    reopened.add(newPart);
                    newParts.add(newPart);
                }
            } catch (IOException | RuntimeException e) {
                IndexParts.closeAll(e, reopened.stream().map(Part::reader).toList());
                Optional<IndexReadException> failure = Lucene3Failures.classify(e);
                if (parts.size() > 1) {
                    throw Failures.named(
                            part.dir(),
                            failure.<Throwable>map(Failures::opening).orElse(e));
                }
                if (failure.isPresent()) {
                    throw Failures.opening(failure.get());
                }
                throw e;
            }
        }
        if (reopened.isEmpty()) {
            return Optional.empty();
        }

        List<Part> shared = newParts.stream().filter(parts::contains).toList();
        shared.forEach(part -> part.reader().incRef());
        try {
            Lucene3Index index = new Lucene3Index(directoryKind, newParts, skipped);
            ownsDirectories = false;
            return Optional.of(index);
        } catch (RuntimeException e) {
            List<Closeable> release = new ArrayList<>();
            shared.forEach(part -> release.add(part.reader()::decRef));
            reopened.forEach(part -> release.add(part.reader()));
            IndexParts.closeAll(e, release);
            throw e;
        }
    }

    @Override
    public Stats stats() throws IOException {
        List<IndexStats> indexes = new ArrayList<>();
        int docBase = 0;
        for (Part part : parts) {
            IndexCommit commit = part.reader().getIndexCommit();
            SegmentInfos infos = new SegmentInfos();
            infos.read(part.directory(), commit.getSegmentsFileName());
            List<String> versions = new ArrayList<>();
            for (SegmentInfo info : infos) {
                versions.add(Lucene3Commits.version(info));
            }
            indexes.add(new IndexStats(
                    part.dir(),
                    docBase,
                    commit.getSegmentsFileName(),
                    commit.getGeneration(),
                    commit.getVersion(),
                    part.reader().numDocs(),
                    part.reader().maxDoc(),
                    List.copyOf(versions),
                    // 3.6 records neither which version wrote a commit nor which created the index.
                    null,
                    null,
                    Map.copyOf(commit.getUserData()),
                    segments(part.reader())));
            docBase += part.reader().maxDoc();
        }
        return new Stats(
                reader.numDocs(),
                reader.maxDoc(),
                List.copyOf(indexes),
                fields(),
                parts.getFirst().directory().getClass().getSimpleName());
    }

    /** The reader's segments, in document order (ADR 0051). */
    private static List<Segment> segments(IndexReader reader) throws IOException {
        IndexReader[] subs = reader.getSequentialSubReaders();
        List<Segment> segments = new ArrayList<>();
        int docBase = 0;
        for (IndexReader sub : subs == null ? new IndexReader[] {reader} : subs) {
            if (sub instanceof SegmentReader segment) {
                // 3.6 records no segment ids (ADR 0113).
                segments.add(new Segment(
                        segment.getSegmentName(),
                        docBase,
                        sub.maxDoc(),
                        sub.numDocs(),
                        null,
                        SegmentFiles.files(segment)));
            } else {
                segments.add(new Segment("?", docBase, sub.maxDoc(), sub.numDocs()));
            }
            docBase += sub.maxDoc();
        }
        return List.copyOf(segments);
    }

    /** {@inheritDoc} Lucene 3 has no doc values, and records no term statistics per field. */
    @Override
    public List<Field> fields() {
        List<Field> fields = new ArrayList<>();
        for (int i = 0; i < fieldInfos.size(); i++) {
            FieldInfo info = fieldInfos.fieldInfo(i);
            fields.add(new Field(
                    info.name,
                    info.number,
                    indexOptions(info),
                    info.isIndexed && !info.omitNorms,
                    info.storePayloads,
                    info.storeTermVector,
                    DocValuesType.NONE,
                    0,
                    0,
                    null));
        }
        fields.sort(Comparator.comparingInt(Field::number));
        return List.copyOf(fields);
    }

    /** What the postings of a field hold. */
    static IndexOptions indexOptions(FieldInfo info) {
        if (!info.isIndexed) {
            return IndexOptions.NONE;
        }
        return switch (info.indexOptions) {
            case DOCS_ONLY -> IndexOptions.DOCS;
            case DOCS_AND_FREQS -> IndexOptions.DOCS_AND_FREQS;
            case DOCS_AND_FREQS_AND_POSITIONS -> IndexOptions.DOCS_AND_FREQS_AND_POSITIONS;
        };
    }

    @Override
    public int maxDoc() {
        return reader.maxDoc();
    }

    @Override
    public IndexDocument document(int docId) throws IOException {
        checkDoc(docId);
        Document document = reader.document(docId);
        Map<String, List<StoredValue>> stored = new HashMap<>();
        for (Fieldable field : document.getFields()) {
            stored.computeIfAbsent(field.name(), _ -> new ArrayList<>()).add(storedValue(field));
        }
        List<DocumentField> fields = new ArrayList<>();
        for (Field field : fields()) {
            OptionalLong norm = OptionalLong.empty();
            if (field.hasNorms() && reader.hasNorms(field.name())) {
                byte[] norms = reader.norms(field.name());
                if (norms != null) {
                    norm = OptionalLong.of(norms[docId]);
                }
            }
            boolean hasTermVector = field.hasTermVectors() && reader.getTermFreqVector(docId, field.name()) != null;
            fields.add(new DocumentField(
                    field.name(),
                    Optionals.orNull(norm),
                    List.copyOf(stored.getOrDefault(field.name(), List.of())),
                    null,
                    hasTermVector));
        }
        return new IndexDocument(docId, reader.isDeleted(docId), List.copyOf(fields));
    }

    @Override
    public List<StoredDocument> storedValues(
            int fromDoc, int toDoc, @Nullable Set<String> fields, boolean includeDeleted) throws IOException {
        checkRange(fromDoc, toDoc);
        FieldSelector selector = Optional.ofNullable(fields)
                .map(names -> new MapFieldSelector(new ArrayList<>(names)))
                .orElse(null);
        List<StoredDocument> documents = new ArrayList<>();
        for (int doc = fromDoc; doc < toDoc; doc++) {
            boolean deleted = reader.isDeleted(doc);
            if (deleted && !includeDeleted) {
                continue;
            }
            Document document = selector == null ? reader.document(doc) : reader.document(doc, selector);
            documents.add(new StoredDocument(doc, deleted, storedValues(document)));
        }
        return List.copyOf(documents);
    }

    /**
     * Reads the documents of a segment one by one, as the paged {@code storedValues} does: Lucene 3.x
     * stores fields uncompressed, so there is no block to decompress once (ADR 0114).
     */
    @Override
    public void storedValues(
            int segment,
            @Nullable Set<String> fields,
            boolean includeDeleted,
            IntUnaryOperator next,
            Consumer<StoredDocument> sink,
            LongConsumer progress)
            throws IOException {
        IndexReader leaf = segmentLeaf(segment);
        FieldSelector selector = Optional.ofNullable(fields)
                .map(names -> new MapFieldSelector(new ArrayList<>(names)))
                .orElse(null);
        int maxDoc = leaf.maxDoc();
        int reported = 0;
        progress.accept(0);
        for (int doc = next.applyAsInt(0); doc < maxDoc; doc = next.applyAsInt(doc + 1)) {
            if (doc - reported >= PROGRESS_INTERVAL) {
                progress.accept(doc);
                reported = doc;
            }
            boolean deleted = leaf.isDeleted(doc);
            if (deleted && !includeDeleted) {
                continue;
            }
            Document document = selector == null ? leaf.document(doc) : leaf.document(doc, selector);
            sink.accept(new StoredDocument(doc, deleted, storedValues(document)));
        }
        progress.accept(maxDoc);
    }

    /** A document's stored values by field, in stored order. */
    private static Map<String, List<StoredValue>> storedValues(Document document) {
        Map<String, List<StoredValue>> values = new LinkedHashMap<>();
        for (Fieldable field : document.getFields()) {
            values.computeIfAbsent(field.name(), _ -> new ArrayList<>()).add(storedValue(field));
        }
        return values;
    }

    static StoredValue storedValue(Fieldable field) {
        if (field instanceof NumericField numeric && numeric.getNumericValue() != null) {
            return new StoredValue.Numeric(numeric.getNumericValue());
        }
        if (field.isBinary()) {
            byte[] bytes = Arrays.copyOfRange(
                    field.getBinaryValue(), field.getBinaryOffset(), field.getBinaryOffset() + field.getBinaryLength());
            return new StoredValue.Binary(bytes);
        }
        return new StoredValue.Text(field.stringValue());
    }

    @Override
    public void storedFields(int segment, StoredFieldSink sink, LongConsumer progress) throws IOException {
        IndexReader leaf = segmentLeaf(segment);
        int maxDoc = leaf.maxDoc();
        StoredFieldNames names = new StoredFieldNames(sink);
        for (int doc = 0; doc < maxDoc; doc++) {
            if (doc % PROGRESS_INTERVAL == 0) {
                progress.accept(doc);
            }
            names.doc = doc;
            leaf.document(doc, names);
        }
        progress.accept(maxDoc);
    }

    @Override
    public int[] deletedDocs(int segment) {
        IndexReader leaf = segmentLeaf(segment);
        int[] deleted = new int[leaf.numDeletedDocs()];
        int count = 0;
        for (int doc = 0; doc < leaf.maxDoc() && count < deleted.length; doc++) {
            if (leaf.isDeleted(doc)) {
                deleted[count++] = doc;
            }
        }
        return deleted;
    }

    /** Segment {@code segment} of the reader, as {@link #storedFields} takes it. */
    private IndexReader segmentLeaf(int segment) {
        List<IndexReader> leaves = new ArrayList<>();
        ReaderUtil.gatherSubReaders(leaves, reader);
        if (segment < 0 || segment >= leaves.size()) {
            throw new IllegalArgumentException("No segment " + segment + ": there are " + leaves.size());
        }
        return leaves.get(segment);
    }

    /**
     * Notes the field of each stored value and loads none (ADR 0113): Lucene 3.6 asks a selector
     * about every stored value of a document, and skips those it doesn't load.
     */
    private static final class StoredFieldNames implements FieldSelector {

        @Serial
        private static final long serialVersionUID = 1L;

        private final transient StoredFieldSink sink;
        int doc;

        StoredFieldNames(StoredFieldSink sink) {
            this.sink = sink;
        }

        @Override
        public FieldSelectorResult accept(String fieldName) {
            sink.accept(doc, fieldName);
            return FieldSelectorResult.NO_LOAD;
        }
    }

    @Override
    public List<VectorTerm> termVector(int docId, String field) throws IOException {
        checkDoc(docId);
        TermFreqVector vector = reader.getTermFreqVector(docId, field);
        if (vector == null) {
            return List.of();
        }
        return vectorTerms(vector);
    }

    /** The terms of a term vector, with their positions and offsets if it has them, and no payloads. */
    static List<VectorTerm> vectorTerms(TermFreqVector vector) {
        String[] terms = vector.getTerms();
        int[] freqs = vector.getTermFrequencies();
        List<VectorTerm> result = new ArrayList<>();
        for (int i = 0; i < terms.length; i++) {
            List<Position> positions =
                    vector instanceof TermPositionVector withPositions ? positions(withPositions, i) : List.of();
            result.add(new VectorTerm(utf8(terms[i]), freqs[i], positions));
        }
        return List.copyOf(result);
    }

    /** The positions and offsets of term {@code i} of {@code vector}. */
    private static List<Position> positions(TermPositionVector vector, int i) {
        int[] at = vector.getTermPositions(i);
        TermVectorOffsetInfo[] offsets = vector.getOffsets(i);
        int count = Math.max(at == null ? 0 : at.length, offsets == null ? 0 : offsets.length);
        List<Position> positions = new ArrayList<>(count);
        for (int j = 0; j < count; j++) {
            boolean hasOffsets = offsets != null && j < offsets.length;
            positions.add(new Position(
                    at != null && j < at.length ? at[j] : null,
                    hasOffsets ? offsets[j].getStartOffset() : null,
                    hasOffsets ? offsets[j].getEndOffset() : null,
                    null));
        }
        return List.copyOf(positions);
    }

    /**
     * {@inheritDoc} Terms of Lucene 3 are text, so {@code from} is read as UTF-8; Lucene 3 doesn't
     * record {@code totalTermFreq}, so it is counted from the postings.
     */
    @Override
    public TermsPage terms(String field, byte @Nullable [] from, int limit) throws IOException {
        List<TermEntry> terms = new ArrayList<>();
        // interned field names are compared with ==, so take Term's own.
        try (TermEnum termEnum = reader.terms(new Term(
                field, Optional.ofNullable(from).map(Lucene3Index::text).orElse("")))) {
            Term term = termEnum.term();
            while (term != null && term.field().equals(field)) {
                if (terms.size() == limit) {
                    return new TermsPage(List.copyOf(terms), utf8(term.text()));
                }
                terms.add(new TermEntry(utf8(term.text()), termEnum.docFreq(), totalTermFreq(term)));
                term = termEnum.next() ? termEnum.term() : null;
            }
        }
        return new TermsPage(List.copyOf(terms), null);
    }

    private long totalTermFreq(Term term) throws IOException {
        long total = 0;
        try (TermDocs docs = reader.termDocs(term)) {
            while (docs.next()) {
                total += docs.freq();
            }
        }
        return total;
    }

    /**
     * {@inheritDoc} One pass over the terms keeps the top ones by {@code docFreq}, as leia-core's
     * scan does; {@code totalTermFreq}, which Lucene 3 doesn't record, is then counted from the
     * postings of the top terms only.
     */
    @Override
    public FieldTerms topTerms(String field, int topN, LongConsumer progress) throws IOException {
        // The weakest first: the lowest docFreq, and of equal ones the later term.
        PriorityQueue<TopTerm> top = new PriorityQueue<>(
                Comparator.comparingInt(TopTerm::docFreq).thenComparing(TopTerm::text, Comparator.reverseOrder()));
        long scanned = 0;
        try (TermEnum termEnum = reader.terms(new Term(field, ""))) {
            for (Term term = termEnum.term();
                    term != null && term.field().equals(field);
                    term = termEnum.next() ? termEnum.term() : null) {
                scanned++;
                int docFreq = termEnum.docFreq();
                // Terms come in order, so a tie with the weakest top term loses: the earlier term stays.
                if (topN > 0 && (top.size() < topN || docFreq > top.peek().docFreq())) {
                    top.add(new TopTerm(term.text(), docFreq));
                    if (top.size() > topN) {
                        top.poll();
                    }
                }
                if (scanned % PROGRESS_INTERVAL == 0) {
                    progress.accept(scanned);
                }
            }
        }
        progress.accept(scanned);
        List<TopTerm> sorted = new ArrayList<>(top);
        sorted.sort(Comparator.comparingInt(TopTerm::docFreq).reversed().thenComparing(TopTerm::text));
        List<TermEntry> terms = new ArrayList<>();
        for (TopTerm term : sorted) {
            terms.add(new TermEntry(utf8(term.text()), term.docFreq(), totalTermFreq(new Term(field, term.text()))));
        }
        return new FieldTerms(scanned, List.copyOf(terms));
    }

    private record TopTerm(String text, int docFreq) {}

    /** {@inheritDoc} Lucene 3 skips deleted documents in the postings, though {@code docFreq} counts them. */
    @Override
    public PostingsPage postings(String field, byte[] text, int fromDoc, int limit, int maxPositions)
            throws IOException {
        Term term = new Term(field, text(text));
        List<Posting> postings = new ArrayList<>();
        OptionalInt next = OptionalInt.empty();
        boolean withPositions = maxPositions > 0 && hasPositions(field);
        try (TermDocs docs = withPositions ? reader.termPositions(term) : reader.termDocs(term)) {
            boolean more = docs.skipTo(fromDoc);
            while (more) {
                if (postings.size() == limit) {
                    next = OptionalInt.of(docs.doc());
                    break;
                }
                int freq = docs.freq();
                List<Position> positions = new ArrayList<>();
                for (int i = 0; withPositions && i < Math.min(freq, maxPositions); i++) {
                    positions.add(position((TermPositions) docs));
                }
                postings.add(new Posting(docs.doc(), freq, false, List.copyOf(positions)));
                more = docs.next();
            }
        }
        return new PostingsPage(
                reader.docFreq(term), totalTermFreq(term), List.copyOf(postings), Optionals.orNull(next));
    }

    /**
     * {@inheritDoc} Lucene 3 has positions and payloads in the postings, but no offsets; it skips
     * deleted documents, which so contain no term.
     */
    @Override
    public Optional<List<Position>> positions(int docId, String field, byte[] text) throws IOException {
        checkDoc(docId);
        Term term = new Term(field, text(text));
        try (TermPositions positions = reader.termPositions(term)) {
            if (!positions.skipTo(docId) || positions.doc() != docId) {
                return Optional.empty();
            }
            if (!hasPositions(field)) {
                return Optional.of(List.of());
            }
            List<Position> result = new ArrayList<>();
            for (int i = 0; i < positions.freq(); i++) {
                result.add(position(positions));
            }
            return Optional.of(List.copyOf(result));
        }
    }

    /** Whether the postings of {@code field} hold positions. */
    private boolean hasPositions(String field) {
        FieldInfo info = fieldInfos.fieldInfo(field);
        return info != null
                && info.isIndexed
                && info.indexOptions == FieldInfo.IndexOptions.DOCS_AND_FREQS_AND_POSITIONS;
    }

    /** The next position of {@code positions}, with its payload; 3.6 has no offsets in the postings. */
    static Position position(TermPositions positions) throws IOException {
        int position = positions.nextPosition();
        Optional<byte[]> payload = Optional.empty();
        if (positions.isPayloadAvailable()) {
            payload = Optional.of(positions.getPayload(new byte[positions.getPayloadLength()], 0));
        }
        return new Position(position, null, null, payload.orElse(null));
    }

    /** A term of Lucene 3 as bytes. */
    static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /** Bytes as a term of Lucene 3, which are text. */
    private static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    /** A query of Lucene 3.6. */
    private static final class Lucene3Query implements ParsedQuery {
        private final Query query;

        private Lucene3Query(Query query) {
            this.query = query;
        }

        @Override
        public String toString() {
            return query.toString();
        }
    }

    @Override
    public ParsedQuery parse(String expression, ParserOptions options, AnalyzerSpec spec)
            throws InvalidQueryException, UnsupportedAnalyzerException, InvalidAnalyzerException {
        Analyzer analyzer = Lucene3Analyzers.analyzer(spec);
        try {
            QueryParser parser = new Lucene3DateRangeQueryParser(options.defaultField(), analyzer, options.dates());
            parser.setDefaultOperator(options.defaultAnd() ? QueryParser.AND_OPERATOR : QueryParser.OR_OPERATOR);
            parser.setAllowLeadingWildcard(options.allowLeadingWildcard());
            parser.setPhraseSlop(options.phraseSlop());
            parser.setFuzzyPrefixLength(options.fuzzyPrefixLength());
            parser.setEnablePositionIncrements(options.enablePositionIncrements());
            // 3.6 has no edit distance (fuzzy terms keep a minimum similarity of 0.5) and always splits
            // on whitespace (ADR 0069).
            parser.setAutoGeneratePhraseQueries(options.autoGeneratePhraseQueries());
            return new Lucene3Query(parser.parse(expression));
        } catch (ParseException | RuntimeException e) {
            throw new InvalidQueryException(Failures.message(e), e);
        } finally {
            analyzer.close();
        }
    }

    /** {@inheritDoc} A term of Lucene 3 is text: {@code term} is decoded as UTF-8. */
    @Override
    public ParsedQuery term(String field, byte[] term) {
        return new Lucene3Query(new TermQuery(new Term(field, text(term))));
    }

    /**
     * {@inheritDoc} Every hit is counted, as 3.6 always counts them. The progress is reported once per
     * segment.
     */
    @Override
    public SearchResults search(
            ParsedQuery parsed,
            int offset,
            int limit,
            boolean exactTotalHits,
            @Nullable List<String> fields,
            LongConsumer progress)
            throws IOException {
        if (!(parsed instanceof Lucene3Query lucene3)) {
            throw new IllegalArgumentException("Not a query of this index: " + parsed);
        }
        Query query = lucene3.query;
        long start = System.nanoTime();
        IndexSearcher searcher = new IndexSearcher(reader);
        try {
            Query rewritten = searcher.rewrite(query);
            TopScoreDocCollector top = TopScoreDocCollector.create(offset + limit, true);
            searcher.search(rewritten, new ProgressCollector(top, progress));
            progress.accept(reader.maxDoc());
            TopDocs docs = top.topDocs(offset, limit);
            List<Hit> hits = new ArrayList<>();
            for (ScoreDoc scoreDoc : docs.scoreDocs) {
                Map<String, List<StoredValue>> values = new LinkedHashMap<>();
                for (Fieldable field : reader.document(scoreDoc.doc).getFields()) {
                    if (fields == null || fields.contains(field.name())) {
                        values.computeIfAbsent(field.name(), _ -> new ArrayList<>())
                                .add(storedValue(field));
                    }
                }
                hits.add(new Hit(scoreDoc.doc, scoreDoc.score, values));
            }
            return new SearchResults(
                    query.toString(),
                    rewritten.toString(),
                    docs.totalHits,
                    List.copyOf(hits),
                    (System.nanoTime() - start) / 1_000_000);
        } finally {
            searcher.close();
        }
    }

    /**
     * {@inheritDoc} Live documents only: the scorers of Lucene 3.6 read the postings through the
     * deletions. The progress is reported once per segment, and every {@link #PROGRESS_INTERVAL}
     * matches in between.
     */
    @Override
    public Matches matches(ParsedQuery parsed, boolean includeDeleted, LongConsumer progress) throws IOException {
        if (!(parsed instanceof Lucene3Query lucene3)) {
            throw new IllegalArgumentException("Not a query of this index: " + parsed);
        }
        if (includeDeleted) {
            throw new IllegalArgumentException("Lucene 3.6 can't match deleted documents");
        }
        Query query = lucene3.query;
        long start = System.nanoTime();
        IndexSearcher searcher = new IndexSearcher(reader);
        try {
            Query rewritten = searcher.rewrite(query);
            BitSet docs = new BitSet(reader.maxDoc());
            searcher.search(rewritten, new MatchCollector(docs, progress));
            progress.accept(reader.maxDoc());
            return new Matches(docs, query.toString(), rewritten.toString(), (System.nanoTime() - start) / 1_000_000);
        } finally {
            searcher.close();
        }
    }

    @Override
    public boolean matchesDeleted() {
        return false;
    }

    /**
     * {@inheritDoc} Lucene 3.6 has no way to ask the progress while it explains: it is reported before
     * and after. It would explain a deleted document as a live one, so a deleted one is answered as
     * Lucene 5.5 and later answer it.
     */
    @Override
    public List<QueryLeaf> queryTerms(ParsedQuery parsed) {
        if (!(parsed instanceof Lucene3Query lucene3)) {
            throw new IllegalArgumentException("Not a query of this index: " + parsed);
        }
        return Lucene3QueryTerms.leaves(lucene3.query);
    }

    @Override
    public Explanation explain(ParsedQuery parsed, int docId, LongConsumer progress) throws IOException {
        if (!(parsed instanceof Lucene3Query lucene3)) {
            throw new IllegalArgumentException("Not a query of this index: " + parsed);
        }
        progress.accept(0);
        if (reader.isDeleted(docId)) {
            progress.accept(reader.maxDoc());
            return new Explanation(false, 0.0f, "Document " + docId + " is deleted", List.of());
        }
        IndexSearcher searcher = new IndexSearcher(reader);
        try {
            Explanation explanation = explanation(searcher.explain(lucene3.query, docId));
            progress.accept(reader.maxDoc());
            return explanation;
        } finally {
            searcher.close();
        }
    }

    private static Explanation explanation(org.apache.lucene.search.Explanation explanation) {
        org.apache.lucene.search.Explanation[] details = explanation.getDetails();
        return new Explanation(
                explanation.isMatch(),
                explanation.getValue(),
                explanation.getDescription(),
                details == null
                        ? List.of()
                        : Arrays.stream(details).map(Lucene3Index::explanation).toList());
    }

    /**
     * Sets the bit of each matching document, by its id in the whole index, without scores. Reports
     * the documents searched at the start of each segment and every {@link #PROGRESS_INTERVAL}
     * matches.
     */
    private static final class MatchCollector extends Collector {
        private final BitSet docs;
        private final LongConsumer progress;
        private int docBase;
        private long collected;

        MatchCollector(BitSet docs, LongConsumer progress) {
            this.docs = docs;
            this.progress = progress;
        }

        @Override
        public void setScorer(Scorer scorer) {
            // No scores: the collector only notes the documents.
        }

        @Override
        public void collect(int doc) {
            docs.set(docBase + doc);
            if (++collected % PROGRESS_INTERVAL == 0) {
                progress.accept((long) docBase + doc);
            }
        }

        @Override
        public void setNextReader(IndexReader segment, int docBase) {
            this.docBase = docBase;
            progress.accept(docBase);
        }

        @Override
        public boolean acceptsDocsOutOfOrder() {
            return true;
        }
    }

    /** Passes the hits on, and reports the documents searched at the start of each segment. */
    private static final class ProgressCollector extends Collector {
        private final Collector delegate;
        private final LongConsumer progress;

        ProgressCollector(Collector delegate, LongConsumer progress) {
            this.delegate = delegate;
            this.progress = progress;
        }

        @Override
        public void setScorer(Scorer scorer) throws IOException {
            delegate.setScorer(scorer);
        }

        @Override
        public void collect(int doc) throws IOException {
            delegate.collect(doc);
        }

        @Override
        public void setNextReader(IndexReader segment, int docBase) throws IOException {
            progress.accept(docBase);
            delegate.setNextReader(segment, docBase);
        }

        @Override
        public boolean acceptsDocsOutOfOrder() {
            return delegate.acceptsDocsOutOfOrder();
        }
    }

    private void checkDoc(int docId) {
        if (docId < 0 || docId >= reader.maxDoc()) {
            throw new IllegalArgumentException("No document " + docId + ": maxDoc is " + reader.maxDoc());
        }
    }

    private void checkRange(int fromDoc, int toDoc) {
        if (fromDoc < 0 || fromDoc > toDoc || toDoc > reader.maxDoc()) {
            throw new IllegalArgumentException(
                    "No documents " + fromDoc + " to " + toDoc + ": maxDoc is " + reader.maxDoc());
        }
    }

    /**
     * Releases this index's references to the readers, which closes those that no reopened index
     * shares, then the directories unless a reopened index owns them.
     */
    @Override
    public void close() throws IOException {
        if (closed) {
            return;
        }
        closed = true;
        List<Closeable> closeables = new ArrayList<>();
        if (parts.size() > 1) {
            closeables.add(reader);
        }
        for (Part part : parts) {
            closeables.add(part.reader()::decRef);
        }
        if (ownsDirectories) {
            for (Part part : parts) {
                closeables.add(part.directory());
            }
        }
        IndexParts.closeAll(closeables);
    }
}
