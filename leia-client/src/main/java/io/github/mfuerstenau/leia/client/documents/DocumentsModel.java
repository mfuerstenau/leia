package io.github.mfuerstenau.leia.client.documents;

import io.github.mfuerstenau.leia.client.documents.DocFilter.FilterStep;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.terms.TermHit;
import io.github.mfuerstenau.leia.client.values.ControlChars;
import io.github.mfuerstenau.leia.client.values.FieldFlags;
import io.github.mfuerstenau.leia.client.values.Optionals;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.DocValues;
import io.github.mfuerstenau.leia.protocol.document.DocumentField;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentResult;
import io.github.mfuerstenau.leia.protocol.document.GetReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.ReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.StoredType;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.document.TermPosition;
import io.github.mfuerstenau.leia.protocol.document.TermVectorTerm;
import io.github.mfuerstenau.leia.protocol.filter.FilterMatch;
import io.github.mfuerstenau.leia.protocol.filter.GetFilterResult;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.filter.StepFilterParams;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.search.DocumentHighlight;
import io.github.mfuerstenau.leia.protocol.search.FieldMatches;
import io.github.mfuerstenau.leia.protocol.search.GetHighlightResult;
import io.github.mfuerstenau.leia.protocol.search.HighlightOptions;
import io.github.mfuerstenau.leia.protocol.search.MatchSpan;
import io.github.mfuerstenau.leia.protocol.search.SearchQuery;
import io.github.mfuerstenau.leia.protocol.search.StartHighlightParams;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The model of the documents screen (ADR 0007, ADR 0136): the document shown, its fields as rows in
 * the order chosen, and what belongs to it, its term vectors, rebuilt fields (ADR 0029), the
 * positions of a term hit and the matches of a search hit (ADR 0043); the filter that ←/→ step
 * through (ADR 0031), and the segments, one of which they may stay in (ADR 0051). It takes the
 * replies to its {@link Request}s and returns what to fetch next; a frontend sends them, draws the
 * state, and turns its input into the operations here.
 *
 * <p>A rebuild belongs to its document and field, and stops as soon as another document is asked
 * for; a job that starts for a rebuild no longer wanted is cancelled, and progress of any job but the
 * running one is dropped. Likewise, the filter's calls carry its serial.
 *
 * <p>A document can come after another one was asked for. So the model remembers the document it
 * asked for last ({@link #want}), and drops the others: they would use up the field to select and
 * the value to view that belong to it. Term vectors, positions and whole stored values are checked
 * against the shown document.
 *
 * <p>Not thread-safe: a frontend keeps it on its UI thread.
 */
public final class DocumentsModel {

    /** The first major Lucene version whose similarities encode the field length itself. */
    public static final int LENGTH_NORMS_SINCE = 7;

    /** Which documents {@code [}/{@code ]} step through. */
    public enum Walk {
        /** The documents of the term of the {@link TermHit}, from the terms screen. */
        TERM_DOCS,
        /** The hits of the search screen. */
        SEARCH_HITS
    }

    /** What the frontend has to fetch or show for the documents screen. */
    public sealed interface Request {

        /** The document with this id, reported back with {@link #loaded} or {@link #failed}. */
        record Document(int docId) implements Request {}

        /**
         * The term vector of a field of the shown document, reported back with {@link
         * #termVectorLoaded} or {@link #termVectorFailed}.
         */
        record TermVector(int docId, String field) implements Request {}

        /**
         * Where the term of the {@link TermHit} occurs in its document, reported back with {@link
         * #positionsLoaded} or {@link #positionsFailed}.
         */
        record Positions(int docId, String field, BytesValue term) implements Request {}

        /** Search for documents like this one on the search screen (ADR 0013). */
        record MoreLikeThis(int docId) implements Request {}

        /** Explain the document for the search shown on the search screen, a hit or not (SE-10). */
        record ExplainForSearch(int docId) implements Request {}

        /** Analyze a value of the document on the analysis screen (ADR 0014). */
        record Analyze(int docId, String field, String text) implements Request {}

        /**
         * Search the documents with any of these doc values of the field on the search screen (ADR
         * 0033): numbers as text in {@code number}, bytes as text, or as hex if {@code hex}.
         */
        record SearchDocValues(String field, DocValuesNumber number, boolean hex, List<String> values)
                implements Request {}

        /** Search the documents nearest to this one's vector in the field on the search screen (ADR 0040). */
        record SearchKnn(String field, int docId) implements Request {}

        /**
         * Cancel the jobs in {@code cancel}, then rebuild the terms a field of the document was
         * indexed with (ADR 0029), reported back with {@link #reconstructStarted} or {@link
         * #reconstructStartFailed}; the job with {@link #reconstructProgress} or {@link
         * #reconstructFailed}.
         */
        record Reconstruct(int docId, String field, List<Long> cancel) implements Request {}

        /**
         * Cancel the job {@code cancel} and release the filter {@code release} of the filter this one
         * replaces, then build filter {@code serial} (ADR 0031), reported back with {@link
         * #filterStarted} or {@link #filterFailed}; the job with {@link #filterProgress} or {@link
         * #filterFailed}.
         */
        record StartFilter(
                long serial,
                StartFilterParams params,
                @Nullable Long cancel,
                @Nullable Long release) implements Request {}

        /**
         * Find a match of filter {@code serial}, reported back with {@link #filterStepped} or {@link
         * #filterFailed}.
         */
        record StepFilter(long serial, StepFilterParams params, FilterStep step) implements Request {}

        /** Forget the filter: cancel the job that builds it, or release the filter the backend keeps. */
        record ClearFilter(@Nullable Long cancel, @Nullable Long release) implements Request {}

        /**
         * Show the segment {@code segment} of the index directory at {@code index} in its opened
         * commit on the commits screen (ADR 0052).
         */
        record ShowCommit(int index, String segment) implements Request {}

        /**
         * Show {@code field} on the terms screen (ADR 0052): with {@code points} its BKD tree, with a
         * term its terms from there on, and otherwise its terms from the first one.
         */
        record BrowseTerms(String field, @Nullable BytesValue term, boolean points) implements Request {}

        /** Show the HNSW graph node of this document's vector in {@code field} on the terms screen (ADR 0085). */
        record BrowseGraph(String field, int docId) implements Request {}
    }

    /** The filter to locate a document in once it is loaded: its serial and the backend's id. */
    public record Locate(long serial, long filterId) {}

    /** A search's query and how it highlights, to mark its matches in a hit opened from it (ADR 0043). */
    public record MatchQuery(SearchQuery query, HighlightOptions options) {}

    /**
     * Find the matches {@code matchesId} with a document's load, reported back with {@link
     * #matchesStarted} or {@link #matchesFailed}; the job with {@link #matchesProgress}.
     */
    public record MatchesStart(long matchesId, StartHighlightParams params) {}

    /** The matches of a search in the hit it opened (ADR 0043). */
    public static final class Matches {
        final long id;
        final int docId;
        final MatchQuery query;

        /** Whether the load of the document asked for them. */
        boolean sent;

        /** Null until the backend has started the job. */
        @Nullable
        Long jobId;

        /** Per field with a text value, once they are in; null before. */
        @Nullable
        Map<String, FieldMatches> fields;

        /** Why they could not be found; or null. */
        @Nullable
        Message error;

        Matches(long id, int docId, MatchQuery query) {
            this.id = id;
            this.docId = docId;
            this.query = query;
        }

        boolean running() {
            return sent && fields == null && error == null;
        }

        /** Per field with a text value, once they are in; null before. */
        public @Nullable Map<String, FieldMatches> fields() {
            return fields == null ? null : Collections.unmodifiableMap(fields);
        }

        /** Why they could not be found; or null. */
        public @Nullable Message error() {
            return error;
        }
    }

    /** The term vector of a field of the shown document. */
    public sealed interface TermVector {
        record Loaded(List<TermVectorTerm> terms) implements TermVector {}

        record Failed(Message error) implements TermVector {}
    }

    /** Where the hit's term occurs in its document. */
    public sealed interface Positions {
        record Loaded(List<TermPosition> positions) implements Positions {}

        record Failed(Message error) implements Positions {}
    }

    /** A stored value to view with its matches once its document is in (ADR 0027). */
    public record PendingView(int docId, String field, int index, List<MatchSpan> spans, int matchCount) {}

    /**
     * An index directory: the document id it starts at, its name as shown, and the major Lucene
     * version that created it, which says how its norms are encoded.
     */
    public record IndexStart(int docBase, String name, int createdVersionMajor) {}

    /**
     * A segment of the open reader (ADR 0051): the position of its index directory among those
     * opened, its name, the document id it starts at in the opened path, and its documents, deleted
     * ones included, and live ones.
     */
    public record SegmentStart(int index, String name, int docBase, int maxDoc, int numDocs) {

        /** The document id after its last document. */
        public int end() {
            return docBase + maxDoc;
        }

        public boolean contains(int docId) {
            return docId >= docBase && docId < end();
        }

        DocFilter.Range range() {
            return new DocFilter.Range(name, docBase, end());
        }
    }

    /** What the field table is sorted by. */
    public enum SortKey {
        NUMBER,
        NAME,
        /** The field's flags, as the table shows them (ADR 0169). */
        FLAGS,
        /** The document's norm in the field; a field without one comes last (ADR 0169). */
        NORM,
        /**
         * The field's first value: a stored one, else its doc values; numbers before text, a field
         * without a value last (ADR 0169).
         */
        VALUE;

        /** The column whose header shows the sort: the table's #, field, flags, norm and value. */
        public int column() {
            return switch (this) {
                case NUMBER -> 0;
                case NAME -> 1;
                case FLAGS -> 2;
                case NORM -> 3;
                case VALUE -> 4;
            };
        }
    }

    /** How each field of the index is indexed, by name, from {@code getIndexStats}. */
    private final Map<String, IndexField> schema;

    private final int maxDoc;

    /** The document shown, or the one that failed to load. */
    private int docId;

    /** Or null. */
    private @Nullable GetDocumentResult document;

    /** Why {@link #docId} could not be read; or null. */
    private @Nullable Message error;

    /** The document asked for last; a reply for another one is dropped. Null before. */
    private @Nullable Integer wanted;

    /**
     * The serial of the filter that a ←/→ step goes through, until the document it finds is shown;
     * null if no step is under way. The steps asked for meanwhile wait in {@link #queuedSteps}, so
     * that each one steps on from the match before it.
     */
    private @Nullable Long steppingFilter;

    /** The ←/→ steps through the filter asked for while one is under way: true for forward. */
    private final Deque<Boolean> queuedSteps = new ArrayDeque<>();

    /** The rows of the field table, as indexes into {@code document.fields()}. */
    private final List<Integer> rows = new ArrayList<>();

    /** The selected row; -1 without rows. */
    private int row = -1;

    /** Whether fields in which the document has nothing are left out. */
    private boolean hideEmpty;

    private SortKey sort = SortKey.NUMBER;

    private boolean descending;

    private NumberFormat numbers = NumberFormat.LONG;

    /** Term vectors of the shown document, by field name. */
    private final Map<String, TermVector> termVectors = new HashMap<>();

    /** The rebuilt fields of the shown document, by field name; at most one is active. */
    private final Map<String, Reconstruction> reconstructions = new HashMap<>();

    /** The filter that ←/→ step through (ADR 0031); or null. */
    private @Nullable DocFilter filter;

    /** The serial of the next filter. */
    private long nextFilterSerial = 1;

    /** The term and document that the terms screen opened; or null. */
    private @Nullable TermHit hit;

    /** Whether the search screen opened the document, so {@code [}/{@code ]} step through its hits. */
    private boolean searchHits;

    /** Where the hit's term occurs in its document, once fetched; or null. */
    private @Nullable Positions positions;

    /** The field to select once the next document is in; or null. */
    private @Nullable String selectField;

    /** The value the viewer opens on once its document is in; or null. */
    private @Nullable PendingView pendingView;

    /** The matches of the search hit shown, or last shown; or null. */
    private @Nullable Matches matches;

    private long nextMatchesId = 1;

    /** The jobs of matches dropped while they ran, to cancel with the next load. */
    private final List<Long> matchesToCancel = new ArrayList<>();

    /**
     * The index directories, where each starts, its name as shown and its version, in order (ADR
     * 0021).
     */
    private List<IndexStart> indexes = List.of();

    /** The open reader's segments of every index directory, in document order (ADR 0051). */
    private List<SegmentStart> segments = List.of();

    /** The segment that ←/→ stay in (ADR 0051); or null. */
    private @Nullable SegmentStart pinned;

    /**
     * Said about the last operation until the next one, such as that ← is at the pin's first
     * document, or that a field has no terms; or null.
     */
    private @Nullable Message note;

    /**
     * The segment that {@code <}/{@code >} step to the first match of while that step is under way:
     * the step stays in it, and its first document is shown if it has no match; or null.
     */
    private @Nullable SegmentStart segmentJump;

    /** What the index can do (ADR 0044). */
    private Set<Feature> features = Feature.all();

    public DocumentsModel(List<IndexField> fields, int maxDoc) {
        this.schema = fields.stream()
                .collect(Collectors.toMap(IndexField::name, Function.identity(), (a, b) -> a, HashMap::new));
        this.maxDoc = maxDoc;
    }

    /**
     * Knows which index directory a document is in: each with the document id it starts at, its
     * name and its version, in order.
     */
    public DocumentsModel withIndexes(List<IndexStart> indexes) {
        this.indexes = List.copyOf(indexes);
        return this;
    }

    /** Knows which segment of the open reader a document is in (ADR 0051): {@code segments} in document order. */
    public DocumentsModel withSegments(List<SegmentStart> segments) {
        this.segments = List.copyOf(segments);
        return this;
    }

    /** Fetches only what {@code features} allow (ADR 0044). */
    public DocumentsModel withFeatures(Set<Feature> features) {
        this.features = Set.copyOf(features);
        return this;
    }

    /** What the index can do (ADR 0044). */
    public Set<Feature> features() {
        return features;
    }

    public boolean supports(Feature... needed) {
        return features.containsAll(List.of(needed));
    }

    /** Whether {@link #searchKnn} can search the nearest vectors, with the classic search (ADR 0049). */
    public boolean nearest() {
        return supports(Feature.KNN_VECTORS) && supports(Feature.CLASSIC_SEARCH);
    }

    /** Whether {@link #searchDocValues} can search a doc value (ADR 0066). */
    public boolean searchesValues() {
        return supports(Feature.DOC_VALUES) && supports(Feature.DOC_VALUES_SEARCH);
    }

    /** Whether {@link #moreLikeThis} can find similar documents (ADR 0066). */
    public boolean findsSimilar() {
        return supports(Feature.MORE_LIKE_THIS);
    }

    /** What the index says about the field {@code name}; empty if it doesn't know it. */
    public Optional<IndexField> field(String name) {
        return Optional.ofNullable(schema.get(name));
    }

    /** The documents of the index, deleted ones included. */
    public int maxDoc() {
        return maxDoc;
    }

    /** The document shown, or the one that failed to load. */
    public int docId() {
        return docId;
    }

    /** The document shown; null before one is in, or if it failed. */
    public @Nullable GetDocumentResult document() {
        return document;
    }

    /** Why {@link #docId} could not be read; or null. */
    public @Nullable Message error() {
        return error;
    }

    /** The document that the next step goes on from: the one asked for last, or the one shown. */
    public int current() {
        return wanted != null ? wanted : docId;
    }

    /** The name of the index directory that {@code docId} is in, with several of them. */
    public Optional<String> indexOf(int docId) {
        return indexes.size() > 1 ? indexStart(docId).map(IndexStart::name) : Optional.empty();
    }

    /**
     * The major Lucene version that created the index {@code docId} is in; with no indexes listed,
     * one with today's norms.
     */
    public int createdVersionMajorOf(int docId) {
        return indexStart(docId).map(IndexStart::createdVersionMajor).orElse(LENGTH_NORMS_SINCE);
    }

    private Optional<IndexStart> indexStart(int docId) {
        IndexStart in = null;
        for (IndexStart index : indexes) {
            if (index.docBase() > docId) {
                break;
            }
            in = index;
        }
        return Optional.ofNullable(in);
    }

    /** The open reader's segments, in document order. */
    public List<SegmentStart> segments() {
        return segments;
    }

    /** The segment of the open reader that {@code docId} is in, if the segments are known. */
    public Optional<SegmentStart> segmentOf(int docId) {
        int low = 0;
        int high = segments.size() - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            SegmentStart segment = segments.get(mid);
            if (docId < segment.docBase()) {
                high = mid - 1;
            } else if (docId >= segment.end()) {
                low = mid + 1;
            } else {
                return Optional.of(segment);
            }
        }
        return Optional.empty();
    }

    /** The segment {@code name} of the index directory at {@code index}, if the open reader has it. */
    public Optional<SegmentStart> segment(int index, String name) {
        return segments.stream()
                .filter(segment -> segment.index() == index && segment.name().equals(name))
                .findFirst();
    }

    /** The segment that ←/→ stay in; or null. */
    public @Nullable SegmentStart pinned() {
        return pinned;
    }

    /** What the last operation said; or null. */
    public @Nullable Message note() {
        return note;
    }

    /** The filter that ←/→ step through; or null. */
    public @Nullable DocFilter filter() {
        return filter;
    }

    /** The term hit that the terms screen opened; or null. */
    public @Nullable TermHit hit() {
        return hit;
    }

    /** Where the hit's term occurs in its document, once fetched; or null. */
    public @Nullable Positions positions() {
        return positions;
    }

    /** The term vector of {@code field} of the shown document, once fetched; or null. */
    public @Nullable TermVector termVector(String field) {
        return termVectors.get(field);
    }

    /** The rebuild of {@code field} of the shown document, if one was asked for; or null. */
    public @Nullable Reconstruction reconstruction(String field) {
        return reconstructions.get(field);
    }

    /** How numbers of doc values are read and shown. */
    public NumberFormat numbers() {
        return numbers;
    }

    /**
     * Pins {@code segment}, as the commits screen asks for (ADR 0051), and forgets the term hit or
     * search hits. Returns its first document to fetch.
     */
    public Request showSegment(SegmentStart segment) {
        hit = null;
        searchHits = false;
        positions = null;
        dropMatches();
        pinned = segment;
        clearNotes();
        return new Request.Document(segment.docBase());
    }

    /** Forgets what was said about the last move: another screen shows a document, or a filter starts. */
    public void clearNotes() {
        note = null;
        if (filter != null) {
            filter.clearNote();
        }
    }

    /** Unpins the segment if {@code docId} is outside it, and says so. */
    private void leaveSegment(int docId) {
        if (pinned != null && !pinned.contains(docId)) {
            note = Messages.of("client-documents-left-segment", Arg.text("segment", pinned.name()));
            pinned = null;
        }
    }

    /**
     * The model for the reopened index (ADR 0019): the same document id, clamped to the new {@code
     * maxDoc}, with the same field selected, and values shown as before. The document is fetched
     * again; walks through term docs or hits end. The backend forgets the filter, which is built
     * again under a new serial (ADR 0032). A pinned segment that the new reader still has stays
     * pinned, with the same document of it shown; one merged away is dropped (ADR 0051).
     */
    public DocumentsModel reopened(List<IndexField> fields, int maxDoc, List<SegmentStart> segments) {
        DocumentsModel model = new DocumentsModel(fields, maxDoc);
        model.indexes = indexes;
        model.segments = List.copyOf(segments);
        model.features = features;
        model.docId = Math.clamp(docId, 0, Math.max(maxDoc - 1, 0));
        if (pinned != null) {
            Optional<SegmentStart> same = model.segment(pinned.index(), pinned.name());
            if (same.isPresent()) {
                model.pinned = same.get();
                model.docId = same.get().docBase()
                        + Math.clamp(
                                (long) docId - pinned.docBase(), 0, same.get().maxDoc() - 1);
            } else {
                model.note = Messages.of("client-documents-segment-gone", Arg.text("segment", pinned.name()));
            }
        }
        model.selectField = selectedField().map(DocumentField::name).orElse(null);
        model.hideEmpty = hideEmpty;
        model.sort = sort;
        model.descending = descending;
        model.numbers = numbers;
        model.nextFilterSerial = nextFilterSerial;
        if (filter != null) {
            model.filter = filter.rebuild(model.nextFilterSerial++);
        }
        return model;
    }

    /** The first document to fetch when the screen is shown, if nothing was fetched yet. */
    public Optional<Request> initialRequest() {
        return document == null && error == null && maxDoc > 0 && wanted == null
                ? Optional.of(new Request.Document(docId))
                : Optional.empty();
    }

    /** {@code docId} is fetched: a reply for any other document is dropped from now on. */
    public void want(int docId) {
        wanted = docId;
    }

    /** Whether a reply for {@code docId} is the one wanted. */
    private boolean isWanted(int docId) {
        return wanted == null || wanted == docId;
    }

    /**
     * Shows the document of {@code hit} once it is loaded, with the hit's field selected and where its
     * term occurs in it.
     */
    public void showHit(TermHit hit) {
        selectField = hit.field();
        this.hit = hit;
        searchHits = false;
        positions = null;
        dropMatches();
        clearNotes();
    }

    /**
     * Forgets the term hit: the terms screen opened a document with a point of {@code field} (ADR
     * 0041), or a vector (ADR 0085), which is selected once the document is in.
     */
    public void showPoint(String field) {
        selectField = field;
        hit = null;
        searchHits = false;
        positions = null;
        dropMatches();
        clearNotes();
    }

    /**
     * Forgets the term hit: the search screen opened hit {@code docId}, so {@code [}/{@code ]} step
     * through its hits. With {@code query}, the next load of the document finds the query's matches in
     * it (ADR 0043), unless they are in already.
     */
    public void showSearchHit(int docId, @Nullable MatchQuery query) {
        hit = null;
        searchHits = true;
        positions = null;
        clearNotes();
        boolean same = matches != null
                && matches.docId == docId
                && query != null
                && matches.query.equals(query)
                && matches.error == null;
        if (!same) {
            dropMatches();
            if (query != null) {
                matches = new Matches(nextMatchesId++, docId, query);
            }
        }
    }

    /** Forgets the matches, and stops their job with the next load if it runs. */
    private void dropMatches() {
        if (matches != null && matches.running() && matches.jobId != null) {
            matchesToCancel.add(matches.jobId);
        }
        matches = null;
    }

    /** Forgets the matches that {@link #showSearchHit} asked for if no load fetched them: the document was shown already. */
    public void forgetUnsentMatches() {
        if (matches != null && !matches.sent) {
            matches = null;
        }
    }

    /**
     * The matches to find with the load of {@code docId}, if {@link #showSearchHit} asked for them;
     * adds the jobs of dropped matches to {@code cancel}.
     */
    public Optional<MatchesStart> matchesFor(int docId, List<Long> cancel) {
        cancel.addAll(matchesToCancel);
        matchesToCancel.clear();
        if (matches == null || matches.sent || matches.docId != docId) {
            return Optional.empty();
        }
        matches.sent = true;
        return Optional.of(new MatchesStart(
                matches.id,
                new StartHighlightParams(matches.query.query(), docId, Optional.empty(), matches.query.options())));
    }

    private boolean findsMatches(long matchesId) {
        return matches != null && matches.id == matchesId && matches.running();
    }

    /** The job of matches {@code matchesId} has started. Returns the job to cancel if they were dropped. */
    public OptionalLong matchesStarted(long matchesId, long jobId) {
        if (!findsMatches(matchesId)) {
            return OptionalLong.of(jobId);
        }
        Objects.requireNonNull(matches).jobId = jobId;
        return OptionalLong.empty();
    }

    /** The matches job to poll, while it runs: the matches' id and the job id. */
    public Optional<long[]> matchesJob() {
        return matches != null && matches.running() && matches.jobId != null
                ? Optional.of(new long[] {matches.id, matches.jobId})
                : Optional.empty();
    }

    /** Takes the matches {@code matchesId} once they are in. */
    public void matchesProgress(long matchesId, GetHighlightResult result) {
        Optional<DocumentHighlight> highlight = result.highlight();
        if (!findsMatches(matchesId) || highlight.isEmpty()) {
            return;
        }
        Map<String, FieldMatches> fields = new HashMap<>();
        for (FieldMatches field : highlight.get().fields()) {
            fields.put(field.field(), field);
        }
        Objects.requireNonNull(matches).fields = fields;
    }

    public void matchesFailed(long matchesId, Message error) {
        if (findsMatches(matchesId)) {
            Objects.requireNonNull(matches).error = error;
        }
    }

    /** The matches of the shown document, if it is the hit they were found in. */
    public Optional<Matches> shownMatches() {
        return matches != null && matches.sent && document != null && shows(matches.docId)
                ? Optional.of(matches)
                : Optional.empty();
    }

    /** The matches in {@code field} of the shown document, if it has any. */
    public Optional<FieldMatches> matchesIn(String field) {
        return shownMatches()
                .filter(shown -> shown.fields != null)
                .map(shown -> Objects.requireNonNull(shown.fields).get(field))
                .filter(found -> !found.values().isEmpty());
    }

    /**
     * Asks to view a stored value of {@code docId} with its matches highlighted, as the regex scan of
     * the search screen asks for: at once if the document is shown, otherwise once it is loaded.
     *
     * @return the document to fetch, if it isn't shown; else empty, and {@link #takePendingView} has
     *     the value to view now
     */
    public Optional<Request> viewMatches(int docId, String field, int index, List<MatchSpan> spans, int matchCount) {
        selectField = field;
        pendingView = new PendingView(docId, field, index, spans, matchCount);
        if (!shows(docId)) {
            return Optional.of(new Request.Document(docId));
        }
        String select = selectField;
        selectField = null;
        updateRows(select);
        return Optional.empty();
    }

    /**
     * The value that {@link #viewMatches} asked to view, if the shown document is its document and
     * its field is selected; it is asked for once.
     */
    public Optional<PendingView> takePendingView() {
        PendingView pending = pendingView;
        pendingView = null;
        if (pending == null || !shows(pending.docId())) {
            return Optional.empty();
        }
        Optional<DocumentField> selected = selectedField();
        if (selected.isEmpty() || !selected.get().name().equals(pending.field())) {
            return Optional.empty();
        }
        return Optional.of(pending);
    }

    /**
     * What a jump leaves the screen at, for {@link #restore} to show again (ADR 0053): the document,
     * the term hit or search hits that {@code [}/{@code ]} step through, the pinned segment, the
     * selected field, and the matches if they were found.
     */
    public static final class Mark {
        private final int docId;
        private final @Nullable TermHit hit;
        private final boolean searchHits;
        private final @Nullable SegmentStart pinned;
        private final @Nullable String field;
        private final @Nullable Matches matches;

        private Mark(DocumentsModel of) {
            this.docId = of.current();
            this.hit = of.hit;
            this.searchHits = of.searchHits;
            this.pinned = of.pinned;
            this.field = of.selectedField().map(DocumentField::name).orElse(null);
            // Running matches are stopped by the next jump's dropMatches: they are found again, or not at all.
            this.matches = of.matches != null && of.matches.fields != null ? of.matches : null;
        }
    }

    /** Where the screen is, for {@link #restore} to come back to (ADR 0053). */
    public Mark mark() {
        return new Mark(this);
    }

    /**
     * Shows the screen as {@code mark} left it (ADR 0053). If it still shows that document, hit and
     * pin, nothing changes; otherwise returns the document to fetch, which shows the hit again.
     */
    public Optional<Request> restore(Mark mark) {
        boolean unchanged = document != null
                && docId == mark.docId
                && current() == mark.docId
                && Objects.equals(hit, mark.hit)
                && searchHits == mark.searchHits
                && Objects.equals(pinned, mark.pinned);
        if (unchanged) {
            return Optional.empty();
        }
        hit = mark.hit;
        searchHits = mark.searchHits;
        pinned = mark.pinned;
        positions = null;
        dropMatches();
        matches = mark.matches;
        clearNotes();
        queuedSteps.clear();
        selectField = mark.field;
        return Optional.of(new Request.Document(mark.docId));
    }

    /** What {@code [}/{@code ]} step through, if anything. */
    public Optional<Walk> walk() {
        if (hit != null) {
            return Optional.of(Walk.TERM_DOCS);
        }
        return searchHits ? Optional.of(Walk.SEARCH_HITS) : Optional.empty();
    }

    /**
     * Starts a filter (ADR 0031) on {@code label}, built from {@code params}, which starts on {@code
     * startDoc} once it is built. Returns its start, with the job to cancel and the filter to release
     * of the filter it replaces.
     */
    public Request.StartFilter startFilter(String label, StartFilterParams params, int startDoc) {
        clearNotes();
        DocFilter old = filter;
        filter = new DocFilter(nextFilterSerial++, label, params, startDoc);
        return new Request.StartFilter(
                filter.serial(),
                params,
                old != null ? Optionals.orNull(old.jobId()) : null,
                old != null ? Optionals.orNull(old.filterId()) : null);
    }

    /** The filter the backend keeps, once it is built. */
    public OptionalLong filterId() {
        return filter != null ? filter.filterId() : OptionalLong.empty();
    }

    /** The job that builds the filter, while it runs. */
    public OptionalLong filterJob() {
        return filter != null ? filter.jobId() : OptionalLong.empty();
    }

    /** The serial of the filter, if there is one. */
    public OptionalLong filterSerial() {
        return filter != null ? OptionalLong.of(filter.serial()) : OptionalLong.empty();
    }

    /** Whether the filter is being built. */
    public boolean filterBuilding() {
        return filter != null && filter.building();
    }

    /**
     * The filter to locate {@code docId} in once it is loaded, if it is built and doesn't know yet
     * whether the document matches.
     */
    public Optional<Locate> filterToLocate(int docId) {
        if (filter == null || !filter.needsLocating(docId)) {
            return Optional.empty();
        }
        return Optional.of(new Locate(filter.serial(), filter.filterId().getAsLong()));
    }

    /**
     * The job of filter {@code serial} has started. Returns whether it is still wanted: if the filter
     * was replaced or cleared meanwhile, the job is to be cancelled.
     */
    public boolean filterStarted(long serial, long jobId) {
        if (!isFilter(serial)
                || !Objects.requireNonNull(filter).building()
                || filter.jobId().isPresent()) {
            return false;
        }
        filter.started(jobId);
        return true;
    }

    /**
     * Takes the progress of the job that builds filter {@code serial}. Once it is built, returns the
     * step to the document it starts on, or for a filter built again after a reopen, the step that
     * locates the shown document in it.
     */
    public Optional<Request> filterProgress(long serial, GetFilterResult result) {
        if (!isFilter(serial)) {
            return Optional.empty();
        }
        return Objects.requireNonNull(filter)
                .progress(result)
                .map(built -> new Request.StepFilter(
                        serial,
                        new StepFilterParams(
                                built.filterId(), built.step() == FilterStep.LOCATE ? docId : built.startDoc(), true),
                        built.step()));
    }

    /** What to build the filter from again after a reopen (ADR 0032), until it is started. */
    public Optional<Request.StartFilter> filterToRebuild() {
        DocFilter current = filter;
        if (current == null) {
            return Optional.empty();
        }
        return current.toRebuild().map(params -> new Request.StartFilter(current.serial(), params, null, null));
    }

    /**
     * Building or stepping through filter {@code serial} failed: the title says why until the filter
     * is cleared, and ←/→ step through every document again.
     */
    public void filterFailed(long serial, Message error) {
        if (isFilter(serial)) {
            Objects.requireNonNull(filter).failed(error);
            steppingFilter = null;
            queuedSteps.clear();
        }
    }

    /**
     * Takes what {@code stepFilter} found, unless the filter was replaced since. Returns the document
     * to show, or the step back that {@code NEAREST} takes when nothing matches forward.
     */
    public Optional<Request> filterStepped(
            long serial, StepFilterParams params, FilterStep step, @Nullable FilterMatch found) {
        if (!isFilter(serial)
                || !Objects.requireNonNull(filter).filterId().equals(OptionalLong.of(params.filterId()))) {
            return Optional.empty();
        }
        // The step of < or > stays in the segment it goes to, any other one in the pinned segment.
        SegmentStart jump = step == FilterStep.MOVE ? segmentJump : null;
        if (step == FilterStep.MOVE) {
            segmentJump = null;
        }
        SegmentStart start = jump != null ? jump : pinned;
        DocFilter.Range within = start != null && step != FilterStep.LOCATE ? start.range() : null;
        return switch (filter.stepped(params.fromDoc(), params.forward(), step, found, within)) {
            case DocFilter.Stepped.Show show -> Optional.of(new Request.Document(show.docId()));
            case DocFilter.Stepped.LookBack back ->
                Optional.of(new Request.StepFilter(
                        serial, new StepFilterParams(params.filterId(), back.docId(), false), FilterStep.MOVE));
            case DocFilter.Stepped.Nothing _ -> {
                steppingFilter = null;
                if (jump != null) {
                    // The segment has no match: its first document is shown all the same.
                    yield Optional.of(new Request.Document(jump.docBase()));
                }
                yield queuedStep();
            }
        };
    }

    /** A ←/→ step through the filter, or queued behind the one under way. */
    private Optional<Request> moveThroughFilter(boolean forward) {
        if (filter != null && steppingFilter != null && steppingFilter == filter.serial()) {
            queuedSteps.add(forward);
            return Optional.empty();
        }
        // Steps left from a filter that is gone.
        queuedSteps.clear();
        return stepThroughFilter(forward);
    }

    private Optional<Request> stepThroughFilter(boolean forward) {
        Optional<Request> step = filterStep(forward ? docId + 1 : docId - 1, forward, FilterStep.MOVE);
        steppingFilter =
                step.isPresent() ? Long.valueOf(Objects.requireNonNull(filter).serial()) : null;
        return step;
    }

    /** The next queued ←/→ step through the filter, once the one before is done. */
    public Optional<Request> queuedStep() {
        if (filter != null && steppingFilter != null && steppingFilter == filter.serial()) {
            return Optional.empty();
        }
        Boolean forward = queuedSteps.poll();
        if (forward == null || !stepsThroughFilter()) {
            queuedSteps.clear();
            return Optional.empty();
        }
        return stepThroughFilter(forward);
    }

    /** Forgets the filter. Returns what clears it in the backend, if there is a filter. */
    public Optional<Request> clearFilter() {
        if (filter == null) {
            return Optional.empty();
        }
        DocFilter old = filter;
        filter = null;
        return Optional.of(new Request.ClearFilter(Optionals.orNull(old.jobId()), Optionals.orNull(old.filterId())));
    }

    private boolean isFilter(long serial) {
        return filter != null && filter.serial() == serial;
    }

    /**
     * Whether ←/→ and the go-to go through the filter: it is built or being built. Without one, or
     * with a failed one, they go through every document.
     */
    private boolean stepsThroughFilter() {
        return filter != null && (filter.building() || filter.filterId().isPresent());
    }

    /**
     * What ←/→ and the go-to do with a filter that {@link #stepsThroughFilter}: step to a match of a
     * built one from {@code fromDoc}; nothing while it is built.
     */
    private Optional<Request> filterStep(int fromDoc, boolean forward, FilterStep step) {
        OptionalLong filterId = Objects.requireNonNull(filter).filterId();
        if (filterId.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Request.StepFilter(
                filter.serial(), new StepFilterParams(filterId.getAsLong(), fromDoc, forward), step));
    }

    /** The document before the current one: the previous match while a filter steps, in the pinned segment. */
    public Optional<Request> previous() {
        int from = current();
        if (stepsThroughFilter()) {
            return moveThroughFilter(false);
        }
        if (pinned != null && from - 1 < pinned.docBase()) {
            note = Messages.of("client-documents-first-of-segment", Arg.text("segment", pinned.name()));
            return Optional.empty();
        }
        return from > 0 ? Optional.of(new Request.Document(from - 1)) : Optional.empty();
    }

    /** The document after the current one: the next match while a filter steps, in the pinned segment. */
    public Optional<Request> next() {
        int from = current();
        if (stepsThroughFilter()) {
            return moveThroughFilter(true);
        }
        if (pinned != null && from + 1 >= pinned.end()) {
            note = Messages.of("client-documents-last-of-segment", Arg.text("segment", pinned.name()));
            return Optional.empty();
        }
        return from < maxDoc - 1 ? Optional.of(new Request.Document(from + 1)) : Optional.empty();
    }

    /**
     * Goes to document {@code docId}, anywhere: one outside the pinned segment unpins it. With a
     * filter, to its nearest match.
     */
    public Optional<Request> goTo(int docId) {
        leaveSegment(docId);
        return stepsThroughFilter()
                ? filterStep(docId, true, FilterStep.NEAREST)
                : Optional.of(new Request.Document(docId));
    }

    /** Pins the current document's segment, if it is in one, or unpins the pinned one. */
    public void setPinned(boolean pin) {
        if (pin != (pinned != null)) {
            pinned = pin ? segmentOf(current()).orElse(null) : null;
        }
    }

    /**
     * The first document of the previous or next segment from the current document's, or with a
     * filter, its first match. The pin moves along.
     */
    public Optional<Request> jumpSegment(boolean forward) {
        Optional<SegmentStart> at = pinned != null ? Optional.of(pinned) : segmentOf(current());
        if (at.isEmpty()) {
            return Optional.empty();
        }
        int index = segments.indexOf(at.get()) + (forward ? 1 : -1);
        if (index < 0 || index >= segments.size()) {
            note = Messages.of(forward ? "client-documents-no-next-segment" : "client-documents-no-previous-segment");
            return Optional.empty();
        }
        SegmentStart target = segments.get(index);
        if (pinned != null) {
            pinned = target;
        }
        if (stepsThroughFilter() && Objects.requireNonNull(filter).filterId().isPresent()) {
            queuedSteps.clear();
            segmentJump = target;
            steppingFilter = filter.serial();
            return filterStep(target.docBase(), true, FilterStep.MOVE);
        }
        return Optional.of(new Request.Document(target.docBase()));
    }

    /** The positions to fetch, if the shown document is the hit's and they are not in yet. */
    public Optional<Request> positionsRequest() {
        if (hit == null || !shows(hit.docId()) || positions != null || !supports(Feature.POSITIONS)) {
            return Optional.empty();
        }
        return Optional.of(new Request.Positions(hit.docId(), hit.field(), hit.term()));
    }

    public void positionsLoaded(int docId, String field, BytesValue term, List<TermPosition> positions) {
        if (isHit(docId, field, term)) {
            this.positions = new Positions.Loaded(positions);
        }
    }

    public void positionsFailed(int docId, String field, BytesValue term, Message error) {
        if (isHit(docId, field, term)) {
            positions = new Positions.Failed(error);
        }
    }

    private boolean isHit(int docId, String field, BytesValue term) {
        return hit != null
                && hit.docId() == docId
                && hit.field().equals(field)
                && hit.term().equals(term);
    }

    /** The hit, if the shown document is its document. */
    public Optional<TermHit> shownHit() {
        return hit != null && shows(hit.docId()) ? Optional.of(hit) : Optional.empty();
    }

    /**
     * Shows {@code document}, unless another one is wanted. The selection stays on its field if the
     * new document shows it. Returns whether it is shown.
     */
    public boolean loaded(GetDocumentResult document) {
        if (!isWanted(document.docId())) {
            return false;
        }
        String selected = selectField != null
                ? selectField
                : selectedField().map(DocumentField::name).orElse(null);
        selectField = null;
        docId = document.docId();
        leaveSegment(docId);
        steppingFilter = null;
        this.document = document;
        error = null;
        termVectors.clear();
        reconstructions.clear();
        updateRows(selected);
        return true;
    }

    /** Shows why {@code docId} could not be read, unless another document is wanted. Returns whether it is shown. */
    public boolean failed(int docId, Message error) {
        if (!isWanted(docId)) {
            return false;
        }
        this.docId = docId;
        leaveSegment(docId);
        document = null;
        this.error = error;
        steppingFilter = null;
        queuedSteps.clear();
        termVectors.clear();
        reconstructions.clear();
        rows.clear();
        row = -1;
        return true;
    }

    /** The term vector of the selected field, unless it has none or it is loaded. */
    public Optional<Request> termVectorRequest() {
        Optional<DocumentField> field = selectedField();
        if (field.isEmpty()
                || !field.get().hasTermVector()
                || termVectors.containsKey(field.get().name())) {
            return Optional.empty();
        }
        return Optional.of(new Request.TermVector(docId, field.get().name()));
    }

    public void termVectorLoaded(int docId, String field, List<TermVectorTerm> terms) {
        if (shows(docId)) {
            termVectors.put(field, new TermVector.Loaded(terms));
        }
    }

    public void termVectorFailed(int docId, String field, Message error) {
        if (shows(docId)) {
            termVectors.put(field, new TermVector.Failed(error));
        }
    }

    /** The rebuild that is asked for or running, with its field; or null. */
    private Map.@Nullable Entry<String, Reconstruction> activeReconstruction() {
        return reconstructions.entrySet().stream()
                .filter(entry -> entry.getValue().active())
                .findFirst()
                .orElse(null);
    }

    /** The rebuild job, while one runs. */
    public OptionalLong reconstructJob() {
        Map.Entry<String, Reconstruction> active = activeReconstruction();
        return active != null ? active.getValue().job() : OptionalLong.empty();
    }

    /** Whether a rebuild is asked for or runs. */
    public boolean rebuilding() {
        return activeReconstruction() != null;
    }

    /**
     * Forgets the rebuild that is asked for or runs, so that it can start again. Returns its job to
     * cancel, if it has started; otherwise {@link #reconstructStarted} says to cancel it once it has.
     */
    public OptionalLong stopRebuild() {
        OptionalLong job = reconstructJob();
        reconstructions.values().removeIf(Reconstruction::active);
        return job;
    }

    /**
     * Rebuilds the selected field, if it has postings or points and is not rebuilt yet; a rebuild of
     * another field stops.
     */
    public Optional<Request> reconstruct() {
        Optional<DocumentField> selected = selectedField();
        if (selected.isEmpty()) {
            return Optional.empty();
        }
        String field = selected.get().name();
        IndexField index = schema.get(field);
        boolean indexed = index != null && rebuildable(index);
        Reconstruction rebuilt = reconstructions.get(field);
        if (!indexed || (rebuilt != null && !(rebuilt instanceof Reconstruction.Failed))) {
            return Optional.empty();
        }
        List<Long> cancel = new ArrayList<>();
        stopRebuild().ifPresent(cancel::add);
        reconstructions.put(field, new Reconstruction.Starting());
        return Optional.of(new Request.Reconstruct(docId, field, List.copyOf(cancel)));
    }

    /**
     * The job of the rebuild of {@code field} of {@code docId} has started. Returns whether it is
     * still wanted: if it was stopped meanwhile, the job is to be cancelled.
     */
    public boolean reconstructStarted(int docId, String field, long jobId) {
        if (!shows(docId) || !(reconstructions.get(field) instanceof Reconstruction.Starting)) {
            return false;
        }
        reconstructions.put(field, new Reconstruction.Running(jobId, 0, null));
        return true;
    }

    /** Shows why the rebuild of {@code field} of {@code docId} couldn't start, if it is still wanted. */
    public void reconstructStartFailed(int docId, String field, Message error) {
        if (shows(docId) && reconstructions.get(field) instanceof Reconstruction.Starting) {
            reconstructions.put(field, new Reconstruction.Failed(error));
        }
    }

    /** Whether a field has postings or points to rebuild. */
    public static boolean rebuildable(IndexField field) {
        return field.indexOptions() != IndexOptions.NONE || field.pointDimensionCount() > 0;
    }

    /** Shows the progress of rebuild job {@code jobId}, or the rebuilt field, if it is the running one. */
    public void reconstructProgress(long jobId, GetReconstructResult result) {
        Map.Entry<String, Reconstruction> active = activeReconstruction();
        if (active == null || active.getValue().job().orElse(-1) != jobId) {
            return;
        }
        Reconstruction next;
        Optional<ReconstructResult> rebuilt = result.result();
        if (rebuilt.isPresent()) {
            next = rebuilt.get().fields().stream()
                    .findFirst()
                    .<Reconstruction>map(Reconstruction.Done::new)
                    .orElse(new Reconstruction.Failed(Messages.of("client-rebuild-nothing")));
        } else {
            next = new Reconstruction.Running(jobId, result.scanned(), Optionals.orNull(result.total()));
        }
        active.setValue(next);
    }

    /** Shows why rebuild job {@code jobId} failed, if it is the running one. */
    public void reconstructFailed(long jobId, Message error) {
        Map.Entry<String, Reconstruction> active = activeReconstruction();
        if (active != null && active.getValue().job().orElse(-1) == jobId) {
            active.setValue(new Reconstruction.Failed(error));
        }
    }

    /** Whether {@code docId} is the document shown. */
    public boolean shows(int docId) {
        return document != null && document.docId() == docId;
    }

    /** The rows of the field table, as indexes into the document's fields. */
    public List<Integer> rows() {
        return Collections.unmodifiableList(rows);
    }

    /** The selected row; -1 without rows. */
    public int row() {
        return row;
    }

    /** Selects row {@code row}. Returns whether the selection moved. */
    public boolean selectRow(int row) {
        if (row < 0 || row >= rows.size() || row == this.row) {
            return false;
        }
        this.row = row;
        return true;
    }

    /** Whether fields in which the document has nothing are left out. */
    public boolean hideEmpty() {
        return hideEmpty;
    }

    public SortKey sort() {
        return sort;
    }

    public boolean descending() {
        return descending;
    }

    /**
     * Sorts the rows by {@code sort}, the other way if {@code descending}, leaves out the empty
     * fields if {@code hideEmpty}, and reads the numbers of doc values in {@code numbers}; the
     * selection stays on its field if it is still shown.
     */
    public void arrange(SortKey sort, boolean descending, boolean hideEmpty, NumberFormat numbers) {
        this.numbers = numbers;
        if (sort == this.sort && descending == this.descending && hideEmpty == this.hideEmpty) {
            return;
        }
        this.sort = sort;
        this.descending = descending;
        this.hideEmpty = hideEmpty;
        updateRows(selectedField().map(DocumentField::name).orElse(null));
    }

    /** Fills the rows from the document, and selects the field {@code selected} if it is among them. */
    private void updateRows(@Nullable String selected) {
        rows.clear();
        row = -1;
        if (document == null) {
            return;
        }
        // The hit's field has the term, even if nothing else is in it.
        String hitField = shownHit().map(TermHit::field).orElse(null);
        List<DocumentField> fields = document.fields();
        for (int i = 0; i < fields.size(); i++) {
            DocumentField field = fields.get(i);
            if (!hideEmpty || !FieldFlags.isEmpty(field) || field.name().equals(hitField)) {
                rows.add(i);
            }
        }
        if (rows.isEmpty()) {
            return;
        }
        rows.sort(rowOrder(fields));
        row = 0;
        for (int i = 0; i < rows.size(); i++) {
            if (fields.get(rows.get(i)).name().equals(selected)) {
                row = i;
                break;
            }
        }
    }

    /** The order of the rows by the sort chosen, the document's own order breaking ties. */
    private Comparator<Integer> rowOrder(List<DocumentField> fields) {
        Comparator<Integer> byKey = switch (sort) {
            case NUMBER ->
                (a, b) -> {
                    OptionalInt numberA = fieldNumber(fields.get(a));
                    OptionalInt numberB = fieldNumber(fields.get(b));
                    if (numberA.isPresent() && numberB.isPresent()) {
                        int ordering = Integer.compare(numberA.getAsInt(), numberB.getAsInt());
                        return descending ? -ordering : ordering;
                    }
                    // A field the schema doesn't know comes last in either direction.
                    return Boolean.compare(numberA.isEmpty(), numberB.isEmpty());
                };
            case NAME -> {
                Comparator<Integer> byName =
                        Comparator.comparing(i -> fields.get(i).name());
                yield descending ? Collections.reverseOrder(byName) : byName;
            }
            case FLAGS -> {
                Comparator<Integer> byFlags = Comparator.comparing(
                        i -> FieldFlags.of(field(fields.get(i).name()).orElse(null), fields.get(i)));
                yield descending ? Collections.reverseOrder(byFlags) : byFlags;
            }
            case NORM ->
                lastWithout(i -> fields.get(i).norm().isPresent()
                        ? Optional.of(
                                new FieldValue((double) fields.get(i).norm().getAsLong(), null))
                        : Optional.empty());
            case VALUE -> lastWithout(i -> FieldValue.of(fields.get(i)));
        };
        return byKey.thenComparingInt(Integer::intValue);
    }

    /** A field's value to sort by: a number, or else text. */
    private record FieldValue(
            @Nullable Double number, @Nullable String text) {

        private static final Comparator<FieldValue> ORDER = Comparator.<FieldValue, Boolean>comparing(
                        v -> v.number == null)
                .thenComparingDouble(v -> v.number == null ? 0.0 : v.number)
                .thenComparing(v -> v.text == null ? "" : v.text, String.CASE_INSENSITIVE_ORDER);

        /** The first stored value, else the first doc value; none for a field without either. */
        static Optional<FieldValue> of(DocumentField field) {
            if (!field.stored().isEmpty()) {
                StoredValue first = field.stored().getFirst();
                return Optional.of(
                        switch (first.type()) {
                            case INT, LONG, FLOAT, DOUBLE -> number(first.value());
                            case STRING, BINARY -> new FieldValue(null, first.value());
                        });
            }
            return field.docValues().flatMap(values -> {
                if (!values.numbers().isEmpty()) {
                    return Optional.of(
                            new FieldValue(values.numbers().getFirst().doubleValue(), null));
                }
                if (!values.values().isEmpty()) {
                    return Optional.of(
                            new FieldValue(null, values.values().getFirst().value()));
                }
                return Optional.empty();
            });
        }

        private static FieldValue number(String text) {
            try {
                return new FieldValue(Double.parseDouble(text), null);
            } catch (NumberFormatException e) {
                return new FieldValue(null, text);
            }
        }
    }

    /** By {@code value}, in the direction chosen, the rows without one last in either direction. */
    private Comparator<Integer> lastWithout(java.util.function.IntFunction<Optional<FieldValue>> value) {
        return (a, b) -> {
            Optional<FieldValue> valueA = value.apply(a);
            Optional<FieldValue> valueB = value.apply(b);
            if (valueA.isPresent() && valueB.isPresent()) {
                int ordering = FieldValue.ORDER.compare(valueA.get(), valueB.get());
                return descending ? -ordering : ordering;
            }
            return Boolean.compare(valueA.isEmpty(), valueB.isEmpty());
        };
    }

    /** The field's number in the index, if the schema knows the field. */
    public OptionalInt fieldNumber(DocumentField field) {
        IndexField indexed = schema.get(field.name());
        return indexed == null ? OptionalInt.empty() : OptionalInt.of(indexed.number());
    }

    /** The field under the selection. */
    public Optional<DocumentField> selectedField() {
        if (document == null || row < 0) {
            return Optional.empty();
        }
        return Optional.of(document.fields().get(rows.get(row)));
    }

    /**
     * The row that a field seek for {@code text} finds: the first shown field whose name starts with
     * it, ignoring case, or else the first that contains it. An empty text finds nothing.
     */
    public OptionalInt seekRow(String text) {
        if (text.isEmpty() || document == null) {
            return OptionalInt.empty();
        }
        String lower = text.toLowerCase(Locale.ROOT);
        GetDocumentResult shown = document;
        List<String> names = rows.stream()
                .map(i -> shown.fields().get(i).name().toLowerCase(Locale.ROOT))
                .toList();
        for (int i = 0; i < names.size(); i++) {
            if (names.get(i).startsWith(lower)) {
                return OptionalInt.of(i);
            }
        }
        for (int i = 0; i < names.size(); i++) {
            if (names.get(i).contains(lower)) {
                return OptionalInt.of(i);
            }
        }
        return OptionalInt.empty();
    }

    /**
     * The selected field's doc values, for a search for the documents that share any of them (ADR
     * 0033): numbers in the shown format, bytes as text unless one of them is not UTF-8.
     */
    public Optional<Request> searchDocValues() {
        Optional<DocumentField> field = selectedField();
        if (field.isEmpty()) {
            return Optional.empty();
        }
        String name = field.get().name();
        Optional<DocValues> fieldDocValues = field.get().docValues();
        if (fieldDocValues.isEmpty()) {
            return Optional.empty();
        }
        DocValues docValues = fieldDocValues.get();
        boolean hex = docValues.values().stream().anyMatch(BytesValue::binary);
        List<String> values = new ArrayList<>();
        for (long number : docValues.numbers()) {
            // Rust's names for the infinities, as Java's parser reads them.
            values.add(
                    switch (numbers.format(number)) {
                        case "inf" -> "Infinity";
                        case "-inf" -> "-Infinity";
                        case String text -> text;
                    });
        }
        for (BytesValue value : docValues.values()) {
            values.add(
                    hex && !value.binary()
                            ? HexFormat.of().formatHex(value.value().getBytes(StandardCharsets.UTF_8))
                            : value.value());
        }
        // Rust's dedup: repeats that follow each other.
        List<String> deduped = new ArrayList<>();
        for (String value : values) {
            if (deduped.isEmpty() || !deduped.getLast().equals(value)) {
                deduped.add(value);
            }
        }
        if (deduped.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Request.SearchDocValues(name, numbers.docValuesNumber(), hex, deduped));
    }

    /** The selected field's first stored text, for the analysis screen. */
    public Optional<Request> analyze() {
        return selectedField()
                .flatMap(field -> field.stored().stream()
                        .filter(value -> value.type() == StoredType.STRING
                                || (value.type() == StoredType.BINARY && !value.binary()))
                        .findFirst()
                        .map(value -> new Request.Analyze(docId, field.name(), value.value())));
    }

    /** Where the selected field goes on the terms screen, or why it goes nowhere. */
    public sealed interface Browse {
        /** It goes there. */
        record Target(Request request) implements Browse {}

        /** It goes nowhere, for this reason. */
        record Note(Message note) implements Browse {}
    }

    /**
     * Where the selected field goes on the terms screen (ADR 0052): a {@link Request.BrowseTerms} at
     * the hit's term if the terms screen opened the document from that field, else from its first
     * term, or of its points if it has no terms; a {@link Request.BrowseGraph} of its graph node if
     * it has a vector; or a note why it goes nowhere. Empty without a selected field.
     */
    public Optional<Browse> browse() {
        Optional<DocumentField> selected = selectedField();
        if (selected.isEmpty()) {
            return Optional.empty();
        }
        String name = selected.get().name();
        Optional<IndexField> field = Optional.ofNullable(schema.get(name));
        if (field.filter(f -> f.indexOptions() != IndexOptions.NONE).isPresent()) {
            BytesValue term = hit != null && hit.field().equals(name) ? hit.term() : null;
            return Optional.of(new Browse.Target(new Request.BrowseTerms(name, term, false)));
        }
        if (field.filter(f -> f.pointDimensionCount() > 0).isPresent()) {
            return Optional.of(new Browse.Target(new Request.BrowseTerms(name, null, true)));
        }
        if (field.filter(f -> f.vectorDimension() > 0).isPresent()) {
            if (!supports(Feature.KNN_GRAPH)) {
                return Optional.of(new Browse.Note(Messages.of("client-documents-no-hnsw")));
            }
            if (selected.get().vector().isEmpty()) {
                return Optional.of(new Browse.Note(
                        Messages.of("client-documents-no-vector", Arg.text("field", ControlChars.escape(name)))));
            }
            return Optional.of(new Browse.Target(new Request.BrowseGraph(name, docId)));
        }
        return Optional.of(new Browse.Note(
                Messages.of("client-documents-no-terms", Arg.text("field", ControlChars.escape(name)))));
    }

    /** The current document's segment in its commit on the commits screen (ADR 0052). */
    public Optional<Request> showCommit() {
        return segmentOf(current()).map(segment -> new Request.ShowCommit(segment.index(), segment.name()));
    }

    /** The documents like the shown one, on the search screen (ADR 0013). */
    public Optional<Request> moreLikeThis() {
        return maxDoc > 0 ? Optional.of(new Request.MoreLikeThis(docId)) : Optional.empty();
    }

    /** Whether the index's runtime can explain a document's score. */
    public boolean explains() {
        return supports(Feature.EXPLAIN);
    }

    /** The document explained for the search shown on the search screen (SE-10). */
    public Optional<Request> explainForSearch() {
        return maxDoc > 0 ? Optional.of(new Request.ExplainForSearch(docId)) : Optional.empty();
    }

    /** The documents nearest to the selected field's vector, on the search screen (ADR 0040). */
    public Optional<Request> searchKnn() {
        return selectedField()
                .filter(field -> field.vector().isPresent())
                .map(field -> new Request.SearchKnn(field.name(), docId));
    }
}
