package io.github.mfuerstenau.leia.server.runtime;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.analysis.StartAutoStopWordsParams;
import io.github.mfuerstenau.leia.protocol.check.IndexCheck;
import io.github.mfuerstenau.leia.protocol.check.SegmentCheck;
import io.github.mfuerstenau.leia.protocol.commits.CodecFormats;
import io.github.mfuerstenau.leia.protocol.commits.Commit;
import io.github.mfuerstenau.leia.protocol.commits.CommitFile;
import io.github.mfuerstenau.leia.protocol.commits.FieldFormats;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsResult;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import io.github.mfuerstenau.leia.protocol.commits.UnreadableCommit;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.DocValues;
import io.github.mfuerstenau.leia.protocol.document.DocumentField;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentParams;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentResult;
import io.github.mfuerstenau.leia.protocol.document.GetStoredValueParams;
import io.github.mfuerstenau.leia.protocol.document.GetTermVectorParams;
import io.github.mfuerstenau.leia.protocol.document.GetTermVectorResult;
import io.github.mfuerstenau.leia.protocol.document.KnnVector;
import io.github.mfuerstenau.leia.protocol.document.ReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.ReconstructSource;
import io.github.mfuerstenau.leia.protocol.document.ReconstructedField;
import io.github.mfuerstenau.leia.protocol.document.StartReconstructParams;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.document.TermPosition;
import io.github.mfuerstenau.leia.protocol.document.TermVectorTerm;
import io.github.mfuerstenau.leia.protocol.filter.FilterPattern;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexCommitStats;
import io.github.mfuerstenau.leia.protocol.index.IndexEntry;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.protocol.index.ReaderInfo;
import io.github.mfuerstenau.leia.protocol.index.ReaderSegment;
import io.github.mfuerstenau.leia.protocol.index.ReopenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.SkippedIndex;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.index.VectorEncoding;
import io.github.mfuerstenau.leia.protocol.index.VectorSimilarity;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.points.GetPointCellParams;
import io.github.mfuerstenau.leia.protocol.points.GetPointCellResult;
import io.github.mfuerstenau.leia.protocol.points.GetPointTreeParams;
import io.github.mfuerstenau.leia.protocol.points.GetPointTreeResult;
import io.github.mfuerstenau.leia.protocol.points.LeafPoint;
import io.github.mfuerstenau.leia.protocol.points.PointCell;
import io.github.mfuerstenau.leia.protocol.points.PointSegment;
import io.github.mfuerstenau.leia.protocol.search.ClassicQuery;
import io.github.mfuerstenau.leia.protocol.search.DocValuesQuery;
import io.github.mfuerstenau.leia.protocol.search.Explanation;
import io.github.mfuerstenau.leia.protocol.search.GetQueryTermsParams;
import io.github.mfuerstenau.leia.protocol.search.GetQueryTermsResult;
import io.github.mfuerstenau.leia.protocol.search.HighlightOptions;
import io.github.mfuerstenau.leia.protocol.search.Hit;
import io.github.mfuerstenau.leia.protocol.search.HitField;
import io.github.mfuerstenau.leia.protocol.search.KnnQuery;
import io.github.mfuerstenau.leia.protocol.search.LikeTerm;
import io.github.mfuerstenau.leia.protocol.search.MoreLikeThisQuery;
import io.github.mfuerstenau.leia.protocol.search.QueryLeaf;
import io.github.mfuerstenau.leia.protocol.search.QueryLeafKind;
import io.github.mfuerstenau.leia.protocol.search.QueryOperator;
import io.github.mfuerstenau.leia.protocol.search.SearchQuery;
import io.github.mfuerstenau.leia.protocol.search.SearchResults;
import io.github.mfuerstenau.leia.protocol.search.SortKey;
import io.github.mfuerstenau.leia.protocol.search.StandardQuery;
import io.github.mfuerstenau.leia.protocol.search.StartExplainParams;
import io.github.mfuerstenau.leia.protocol.search.StartSearchParams;
import io.github.mfuerstenau.leia.protocol.search.TermQuery;
import io.github.mfuerstenau.leia.protocol.search.TotalHitsRelation;
import io.github.mfuerstenau.leia.protocol.terms.FieldTerms;
import io.github.mfuerstenau.leia.protocol.terms.GetPositionsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetPositionsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetPostingsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetPostingsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetTermsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.Posting;
import io.github.mfuerstenau.leia.protocol.terms.TermDocFreq;
import io.github.mfuerstenau.leia.protocol.terms.TermEntry;
import io.github.mfuerstenau.leia.protocol.terms.TopTerm;
import io.github.mfuerstenau.leia.runtime.Check;
import io.github.mfuerstenau.leia.runtime.Commits;
import io.github.mfuerstenau.leia.runtime.DirectoryKind;
import io.github.mfuerstenau.leia.runtime.DocValuesSearch;
import io.github.mfuerstenau.leia.runtime.Documents;
import io.github.mfuerstenau.leia.runtime.IndexReadException;
import io.github.mfuerstenau.leia.runtime.Knn;
import io.github.mfuerstenau.leia.runtime.LuceneRuntime;
import io.github.mfuerstenau.leia.runtime.MoreLikeThisSearch;
import io.github.mfuerstenau.leia.runtime.Points;
import io.github.mfuerstenau.leia.runtime.Rebuild;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.Scoring;
import io.github.mfuerstenau.leia.runtime.Search;
import io.github.mfuerstenau.leia.runtime.StandardSearch;
import io.github.mfuerstenau.leia.runtime.Terms;
import io.github.mfuerstenau.leia.runtime.support.Optionals;
import io.github.mfuerstenau.leia.server.ByteStrings;
import io.github.mfuerstenau.leia.server.analysis.AutoStopWords;
import io.github.mfuerstenau.leia.server.analysis.StartAutoStopWordsHandler;
import io.github.mfuerstenau.leia.server.document.GetDocumentHandler;
import io.github.mfuerstenau.leia.server.document.StartReconstructHandler;
import io.github.mfuerstenau.leia.server.filter.DocFilter;
import io.github.mfuerstenau.leia.server.filter.PostingsFilter;
import io.github.mfuerstenau.leia.server.index.CurrentIndex;
import io.github.mfuerstenau.leia.server.index.IndexDirectories;
import io.github.mfuerstenau.leia.server.job.Jobs;
import io.github.mfuerstenau.leia.server.job.ScanProgress;
import io.github.mfuerstenau.leia.server.points.PointMapper;
import io.github.mfuerstenau.leia.server.search.FieldHighlight;
import io.github.mfuerstenau.leia.server.search.Highlighting;
import io.github.mfuerstenau.leia.server.search.KnnChecks;
import io.github.mfuerstenau.leia.server.search.ParserChecks;
import io.github.mfuerstenau.leia.server.search.StartStoredScanHandler;
import io.github.mfuerstenau.leia.server.search.StoredScan;
import io.github.mfuerstenau.leia.server.stored.StoredFieldsCache;
import io.github.mfuerstenau.leia.server.stored.StoredFieldsScan;
import io.github.mfuerstenau.leia.server.terms.TermExport;
import io.github.mfuerstenau.leia.server.terms.TermParams;
import io.github.mfuerstenau.leia.server.terms.TermsBefore;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntUnaryOperator;
import java.util.function.LongConsumer;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The methods that work on an index with a reader, which a runtime of {@code leia-runtime} reads
 * (ADR 0044, ADR 0071): each maps the runtime's records to the protocol's. The handlers call them with
 * {@link CurrentIndex#runtime()}; each refuses with {@code NOT_SUPPORTED} when the runtime lacks its
 * group.
 */
public final class RuntimeResults {

    private static final Logger LOG = Logger.getLogger(RuntimeResults.class.getName());

    private RuntimeResults() {}

    /**
     * What works on {@code open}: the statistics, the features of the groups its index has, and the
     * commits and the check if its runtime has them (ADR 0045, ADR 0046, ADR 0048): doc values with
     * the documents and points and KNN vectors if a field has them (ADR 0049), and the check's levels
     * if the runtime's check takes them. Reopen works on every runtime (ADR 0060), auto stop words
     * wherever there are terms (ADR 0061), highlighting where the runtime highlights and searches
     * (ADR 0063), the similarity and sort where it scores and searches (ADR 0064), and the doc
     * values, standard and More-Like-This queries where it has them and searches (ADR 0066), and the
     * HNSW graphs where it reads them and a field has vectors (ADR 0085).
     */
    private static void addDocumentFeatures(RuntimeIndex index, Set<Feature> features) {
        if (index.documents().isPresent()) {
            features.addAll(List.of(
                    Feature.DOCUMENTS,
                    Feature.STORED_VALUES,
                    Feature.TERM_VECTORS,
                    Feature.STORED_SCAN,
                    Feature.STORED_FIELDS));
            if (index.fields().stream().anyMatch(field -> field.docValuesType() != RuntimeIndex.DocValuesType.NONE)) {
                features.add(Feature.DOC_VALUES);
            }
        }
    }

    /** The search features: those beyond the classic search need it too. */
    private static void addSearchFeatures(RuntimeIndex index, Set<Feature> features) {
        if (index.search().isEmpty()) {
            return;
        }
        features.addAll(List.of(Feature.CLASSIC_SEARCH, Feature.TERM_SEARCH, Feature.FILTER, Feature.EXPLAIN));
        if (index.highlight().isPresent()) {
            features.add(Feature.HIGHLIGHT);
        }
        if (index.scoring().isPresent()) {
            features.add(Feature.SCORING);
        }
        if (index.docValuesSearch().isPresent()) {
            features.add(Feature.DOC_VALUES_SEARCH);
        }
        if (index.standardSearch().isPresent()) {
            features.add(Feature.STANDARD_SEARCH);
        }
        if (index.moreLikeThisSearch().isPresent()) {
            features.add(Feature.MORE_LIKE_THIS);
        }
    }

    public static Set<Feature> features(OpenRuntime open) {
        RuntimeIndex index = open.index();
        // Every runtime reopens (ADR 0060).
        Set<Feature> features = EnumSet.of(Feature.INDEX_STATS, Feature.REOPEN);
        addDocumentFeatures(index, features);
        if (index.terms().isPresent()) {
            features.addAll(List.of(
                    Feature.TERMS,
                    Feature.POSTINGS,
                    Feature.TOP_TERMS,
                    Feature.POSITIONS,
                    Feature.EXPORT_TERMS,
                    Feature.AUTO_STOP_WORDS));
        }
        addSearchFeatures(index, features);
        if (index.points().isPresent() && index.fields().stream().anyMatch(field -> field.pointDimensionCount() > 0)) {
            features.add(Feature.POINTS);
        }
        if (index.rebuild().isPresent()) {
            features.add(Feature.RECONSTRUCT);
        }
        if (index.copy().isPresent()) {
            features.add(Feature.SCHEMA_DIFFERENCES);
        }
        if (index.knn().isPresent() && index.fields().stream().anyMatch(field -> field.vectors() != null)) {
            features.add(Feature.KNN_VECTORS);
        }
        if (index.knnGraph().isPresent() && index.fields().stream().anyMatch(field -> field.vectors() != null)) {
            features.add(Feature.KNN_GRAPH);
        }
        if (open.runtime().commits().isPresent()) {
            features.add(Feature.COMMITS);
        }
        Optional<Check> check = open.runtime().check();
        if (check.isPresent()) {
            features.add(Feature.CHECK_INDEX);
            if (check.get().hasLevels()) {
                features.add(Feature.CHECK_LEVELS);
            }
            if (check.get().hasThreads()) {
                features.add(Feature.CHECK_THREADS);
            }
        }
        return features;
    }

    /** {@code openIndex}: the result for {@code open}, just opened. */
    public static OpenIndexResult opened(OpenRuntime open) throws RpcException {
        RuntimeIndex.Stats stats = stats(open.index());
        return new OpenIndexResult(
                open.path().toString(),
                OpenMode.READER,
                OptionalInt.of(stats.numDocs()),
                OptionalInt.of(stats.maxDoc()),
                entries(stats),
                skipped(open),
                features(open),
                open.runtime().luceneVersion(),
                server(open.runtime()));
    }

    /** The server whose Lucene {@code runtime} is, for {@code openIndex} (ADR 0090); empty for leia's own. */
    public static Optional<String> server(LuceneRuntime runtime) {
        return runtime instanceof ServerRuntime server ? Optional.of(server.name()) : Optional.empty();
    }

    /**
     * {@code reopenIndex}: the result for {@code open}, reopened if {@code changed}, else as it was
     * (ADR 0060).
     */
    public static ReopenIndexResult reopened(boolean changed, OpenRuntime open) throws RpcException {
        RuntimeIndex.Stats stats = stats(open.index());
        return new ReopenIndexResult(
                changed,
                open.path().toString(),
                OpenMode.READER,
                OptionalInt.of(stats.numDocs()),
                OptionalInt.of(stats.maxDoc()),
                entries(stats),
                skipped(open),
                features(open));
    }

    private static List<IndexEntry> entries(RuntimeIndex.Stats stats) {
        return stats.indexes().stream()
                .map(index -> new IndexEntry(
                        index.path().toString(),
                        Optional.of(new ReaderInfo(
                                index.docBase(),
                                index.segmentsFile(),
                                index.numDocs(),
                                index.maxDoc(),
                                index.createdMajor(),
                                index.oldestSegmentVersion()))))
                .toList();
    }

    private static List<SkippedIndex> skipped(OpenRuntime open) {
        return open.skipped().stream()
                .map(skipped -> new SkippedIndex(skipped.path().toString(), skipped.message()))
                .toList();
    }

    /** What the log says about {@code open}. */
    public static String describe(OpenRuntime open) {
        String version = open.runtime().luceneVersion();
        try {
            RuntimeIndex.Stats stats = open.index().stats();
            if (stats.indexes().size() == 1 && open.skipped().isEmpty()) {
                RuntimeIndex.IndexStats only = stats.indexes().getFirst();
                return only.segmentsFile() + ", " + only.maxDoc() + " docs, segments by Lucene "
                        + String.join(", ", only.segmentVersions()) + ", read with Lucene " + version;
            }
            return stats.indexes().size() + " indexes, " + stats.maxDoc() + " docs, "
                    + open.skipped().size() + " skipped, read with Lucene " + version;
        } catch (IOException _) {
            return "read with Lucene " + version;
        }
    }

    static RuntimeIndex.Stats stats(RuntimeIndex index) throws RpcException {
        try {
            return index.stats();
        } catch (IOException e) {
            throw new RpcException(
                    ErrorCode.INDEX_NOT_READABLE, "Cannot read the index statistics: " + e.getMessage(), e);
        }
    }

    /** {@code getIndexStats}. A runtime that records no term statistics per field leaves them absent. */
    public static GetIndexStatsResult indexStats(OpenRuntime open) throws RpcException {
        RuntimeIndex index = open.index();
        RuntimeIndex.Stats stats = stats(index);
        List<IndexCommitStats> commits = stats.indexes().stream()
                .map(commit -> new IndexCommitStats(
                        commit.path().toString(),
                        commit.docBase(),
                        commit.segmentsFile(),
                        commit.generation(),
                        commit.version(),
                        commit.segmentVersions().size(),
                        commit.numDocs(),
                        commit.maxDoc(),
                        // How the norms are encoded (ADR 0048).
                        commit.createdMajor(),
                        // Before 5.3, the newest segment stands in for the version that wrote the commit.
                        commit.commitVersion(open.runtime().luceneVersion()),
                        commit.oldestSegmentVersion(),
                        Map.copyOf(commit.userData()),
                        commit.segments().stream()
                                .map(segment -> new ReaderSegment(
                                        segment.name(),
                                        commit.docBase() + segment.docBase(),
                                        segment.maxDoc(),
                                        segment.numDocs()))
                                .toList()))
                .toList();
        return new GetIndexStatsResult(
                open.path().toString(),
                stats.directoryClass(),
                commits.stream().mapToInt(IndexCommitStats::segmentCount).sum(),
                stats.numDocs(),
                stats.maxDoc(),
                commits,
                stats.fields().stream().map(RuntimeResults::field).toList());
    }

    /**
     * {@code getCommits} of a directory that {@code runtime} reads, read anew (ADR 0045). The commit
     * opened in {@code dir}, if any, is the current one.
     */
    public static GetCommitsResult commits(LuceneRuntime runtime, IndexDirectories.IndexDirectory dir)
            throws RpcException {
        Commits commits = runtime.commits().orElseThrow(() -> OpenRuntime.notSupported(runtime));
        Commits.CommitList list;
        try {
            list = commits.commits(dir.path(), dir.kind());
        } catch (IOException e) {
            throw new RpcException(ErrorCode.INDEX_NOT_READABLE, "Cannot list the commits: " + e.getMessage(), e);
        }
        list.unreadable()
                .forEach(unreadable -> LOG.warning(() ->
                        "Skipped the unreadable commit " + unreadable.segmentsFile() + ": " + unreadable.message()));
        return new GetCommitsResult(
                list.commits().stream().map(commit -> commit(commit, dir)).toList(),
                list.unreadable().stream()
                        .map(unreadable -> new UnreadableCommit(unreadable.segmentsFile(), unreadable.message()))
                        .toList());
    }

    /** A runtime's failure to open or reopen an index, whose message says why (ADR 0070). */
    public static RpcException readFailure(IndexReadException e) {
        return new RpcException(errorCode(e.reason()), e.getMessage(), e);
    }

    /** The code of what a runtime can't read, as leia-core's (ADR 0070). */
    static ErrorCode errorCode(IndexReadException.Reason reason) {
        return switch (reason) {
            case CORRUPT -> ErrorCode.CORRUPT_INDEX;
            case UNSUPPORTED_FORMAT -> ErrorCode.UNSUPPORTED_INDEX_FORMAT;
            case MISSING_CODEC -> ErrorCode.MISSING_CODEC;
            case NOT_READABLE -> ErrorCode.INDEX_NOT_READABLE;
        };
    }

    /** {@code getCommit} of a directory that {@code runtime} reads, read anew (ADR 0045). */
    public static GetCommitResult commit(LuceneRuntime runtime, IndexDirectories.IndexDirectory dir, long generation)
            throws RpcException {
        Commits commits = runtime.commits().orElseThrow(() -> OpenRuntime.notSupported(runtime));
        Commits.CommitDetails details;
        try {
            details = commits.commit(dir.path(), dir.kind(), generation)
                    .orElseThrow(() -> new RpcException(
                            ErrorCode.COMMIT_NOT_FOUND, "No commit of generation " + generation + " in the index"));
        } catch (IndexReadException e) {
            // In leia-core's words.
            throw new RpcException(
                    errorCode(e.reason()),
                    switch (e.reason()) {
                                case UNSUPPORTED_FORMAT -> "Unsupported format of the commit of generation ";
                                case CORRUPT -> "Corrupt commit of generation ";
                                case MISSING_CODEC, NOT_READABLE -> "Cannot read the commit of generation ";
                            }
                            + generation + ": " + e.getMessage(),
                    e);
        } catch (IOException | RuntimeException e) {
            throw new RpcException(
                    ErrorCode.INDEX_NOT_READABLE,
                    "Cannot read the commit of generation " + generation + ": " + e.getMessage(),
                    e);
        }
        return new GetCommitResult(
                commit(details.commit(), dir),
                details.segments().stream().map(RuntimeResults::segment).toList(),
                details.files().stream()
                        .map(file -> new CommitFile(
                                file.name(), Optional.ofNullable(file.segment()), Optionals.optionalLong(file.size())))
                        .toList());
    }

    private static Commit commit(Commits.Commit commit, IndexDirectories.IndexDirectory dir) {
        return new Commit(
                commit.generation(),
                commit.segmentsFile(),
                dir.generation() != null && dir.generation() == commit.generation(),
                commit.version(),
                commit.segmentCount(),
                commit.maxDoc(),
                commit.delCount(),
                commit.luceneVersion(),
                Map.copyOf(commit.userData()));
    }

    /**
     * A segment of a runtime: before Lucene 4 without id, codec or formats (ADR 0045), before 6.2
     * without an index sort, before 7.0 without a minimum version, before 7.4 without soft deletes
     * (ADR 0048), and before 9.9 without document blocks (ADR 0069), and before 10.6 without doc values overlays (ADR 0132).
     */
    private static Segment segment(Commits.Segment segment) {
        return new Segment(
                segment.name(),
                Optional.ofNullable(segment.id()),
                segment.maxDoc(),
                segment.docBase(),
                segment.delCount(),
                segment.softDelCount(),
                Optionals.optionalLong(segment.delGen()),
                Optionals.optionalLong(segment.fieldInfosGen()),
                Optionals.optionalLong(segment.docValuesGen()),
                segment.overlayFields(),
                segment.overlayLayers(),
                segment.luceneVersion(),
                Optional.ofNullable(segment.minLuceneVersion()),
                Optional.ofNullable(segment.codec()),
                Optional.ofNullable(segment.formats())
                        .map(formats -> new CodecFormats(
                                formats.postings(),
                                formats.docValues(),
                                formats.storedFields(),
                                formats.termVectors(),
                                formats.norms(),
                                Optional.ofNullable(formats.points()),
                                Optional.ofNullable(formats.knnVectors()),
                                formats.fieldInfos(),
                                formats.segmentInfo(),
                                formats.liveDocs(),
                                formats.compound())),
                segment.fieldFormats().stream()
                        .map(field -> new FieldFormats(
                                field.field(),
                                Optional.ofNullable(field.postings()),
                                Optional.ofNullable(field.docValues()),
                                Optional.ofNullable(field.knnVectors())))
                        .toList(),
                Optional.ofNullable(segment.fieldInfosError()),
                segment.compound(),
                segment.hasBlocks(),
                Optional.ofNullable(segment.indexSort()),
                Optionals.optionalLong(segment.sizeInBytes()),
                Map.copyOf(segment.diagnostics()),
                Map.copyOf(segment.attributes()));
    }

    private static IndexField field(RuntimeIndex.Field field) {
        return new IndexField(
                field.name(),
                field.number(),
                indexOptions(field.indexOptions()),
                field.hasNorms(),
                field.hasPayloads(),
                field.hasTermVectors(),
                docValuesType(field.docValuesType()),
                field.pointDimensionCount(),
                field.pointNumBytes(),
                Optional.ofNullable(field.vectors())
                        .map(RuntimeIndex.VectorFormat::dimension)
                        .orElse(0),
                Optional.ofNullable(field.vectors()).map(vectors -> vectorEncoding(vectors.encoding())),
                Optional.ofNullable(field.vectors()).map(vectors -> vectorSimilarity(vectors.similarity())),
                Optional.ofNullable(field.terms())
                        .map(terms -> new TermStats(terms.docCount(), terms.sumDocFreq(), terms.sumTotalTermFreq())));
    }

    private static IndexOptions indexOptions(RuntimeIndex.IndexOptions options) {
        return switch (options) {
            case NONE -> IndexOptions.NONE;
            case DOCS -> IndexOptions.DOCS;
            case DOCS_AND_FREQS -> IndexOptions.DOCS_AND_FREQS;
            case DOCS_AND_FREQS_AND_POSITIONS -> IndexOptions.DOCS_AND_FREQS_AND_POSITIONS;
            case DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS -> IndexOptions.DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS;
        };
    }

    static VectorEncoding vectorEncoding(RuntimeIndex.VectorEncoding encoding) {
        return switch (encoding) {
            case BYTE -> VectorEncoding.BYTE;
            case FLOAT32 -> VectorEncoding.FLOAT32;
        };
    }

    static VectorSimilarity vectorSimilarity(RuntimeIndex.VectorSimilarity similarity) {
        return switch (similarity) {
            case EUCLIDEAN -> VectorSimilarity.EUCLIDEAN;
            case DOT_PRODUCT -> VectorSimilarity.DOT_PRODUCT;
            case COSINE -> VectorSimilarity.COSINE;
            case MAXIMUM_INNER_PRODUCT -> VectorSimilarity.MAXIMUM_INNER_PRODUCT;
        };
    }

    /** {@code vector} as the protocol carries it. */
    private static KnnVector knnVector(RuntimeIndex.Vector vector) {
        return switch (vector) {
            case RuntimeIndex.Vector.Floats(float[] values) -> {
                List<Float> floats = new ArrayList<>(values.length);
                for (float value : values) {
                    floats.add(value);
                }
                yield new KnnVector(VectorEncoding.FLOAT32, List.copyOf(floats), List.of());
            }
            case RuntimeIndex.Vector.Bytes(byte[] values) -> {
                List<Byte> bytes = new ArrayList<>(values.length);
                for (byte value : values) {
                    bytes.add(value);
                }
                yield new KnnVector(VectorEncoding.BYTE, List.of(), List.copyOf(bytes));
            }
        };
    }

    /** {@code vector} as the runtimes take it. */
    private static RuntimeIndex.Vector runtimeVector(KnnVector vector) {
        return switch (vector.encoding()) {
            case FLOAT32 -> {
                float[] values = new float[vector.floats().size()];
                for (int i = 0; i < values.length; i++) {
                    values[i] = vector.floats().get(i);
                }
                yield new RuntimeIndex.Vector.Floats(values);
            }
            case BYTE -> {
                byte[] values = new byte[vector.bytes().size()];
                for (int i = 0; i < values.length; i++) {
                    values[i] = vector.bytes().get(i);
                }
                yield new RuntimeIndex.Vector.Bytes(values);
            }
        };
    }

    private static DocValuesType docValuesType(RuntimeIndex.DocValuesType type) {
        return switch (type) {
            case NONE -> DocValuesType.NONE;
            case NUMERIC -> DocValuesType.NUMERIC;
            case BINARY -> DocValuesType.BINARY;
            case SORTED -> DocValuesType.SORTED;
            case SORTED_NUMERIC -> DocValuesType.SORTED_NUMERIC;
            case SORTED_SET -> DocValuesType.SORTED_SET;
        };
    }

    /** {@code getDocument}. */
    public static GetDocumentResult document(OpenRuntime open, GetDocumentParams params) throws RpcException {
        Documents documents = open.index().documents().orElseThrow(open::notSupported);
        int docId = params.docId();
        checkDocId(open.index(), docId);
        Documents.IndexDocument doc;
        try {
            doc = documents.document(docId);
        } catch (IOException e) {
            throw new RpcException(
                    ErrorCode.INDEX_NOT_READABLE, "Cannot read document " + docId + ": " + e.getMessage(), e);
        }
        return new GetDocumentResult(
                doc.docId(),
                doc.deleted(),
                doc.fields().stream()
                        .map(field -> new DocumentField(
                                field.name(),
                                Optionals.optionalLong(field.norm()),
                                field.stored().stream()
                                        .map(value -> storedValue(value, GetDocumentResult.MAX_VALUE_LENGTH))
                                        .toList(),
                                Optional.ofNullable(field.docValues())
                                        .map(values -> new DocValues(
                                                docValuesType(values.type()),
                                                values.numbers(),
                                                values.values().stream()
                                                        .map(RuntimeResults::bytesValue)
                                                        .toList())),
                                field.hasTermVector(),
                                Optional.ofNullable(field.vector()).map(RuntimeResults::knnVector)))
                        .toList());
    }

    /** The whole stored value that {@code getStoredValue} asks for, read with no other field (ADR 0117). */
    public static StoredValue storedValue(OpenRuntime open, GetStoredValueParams params) throws RpcException {
        Documents documents = open.index().documents().orElseThrow(open::notSupported);
        checkDocId(open.index(), params.docId());
        checkField(open.index(), params.field());
        List<Documents.StoredDocument> read;
        try {
            read = documents.storedValues(params.docId(), params.docId() + 1, Set.of(params.field()), true);
        } catch (IOException e) {
            throw new RpcException(
                    ErrorCode.INDEX_NOT_READABLE, "Cannot read document " + params.docId() + ": " + e.getMessage(), e);
        }
        List<RuntimeIndex.StoredValue> values = read.stream()
                .findFirst()
                .map(doc -> doc.values().getOrDefault(params.field(), List.of()))
                .orElse(List.of());
        int i = params.index();
        if (i < 0 || i >= values.size()) {
            throw new RpcException(
                    ErrorCode.VALUE_NOT_FOUND,
                    "No stored value " + i + " in field '" + params.field() + "' of document " + params.docId()
                            + ": it has " + values.size());
        }
        return storedValue(values.get(i), Integer.MAX_VALUE);
    }

    /** {@code getTermVector}. */
    public static GetTermVectorResult termVector(OpenRuntime open, GetTermVectorParams params) throws RpcException {
        Documents documents = open.index().documents().orElseThrow(open::notSupported);
        checkDocId(open.index(), params.docId());
        checkField(open.index(), params.field());
        try {
            return new GetTermVectorResult(documents.termVector(params.docId(), params.field()).stream()
                    .map(RuntimeResults::termVectorTerm)
                    .toList());
        } catch (IOException e) {
            throw new RpcException(ErrorCode.INDEX_NOT_READABLE, "Cannot read the term vector: " + e.getMessage(), e);
        }
    }

    private static TermVectorTerm termVectorTerm(Documents.VectorTerm term) {
        ByteStrings.Encoded encoded = ByteStrings.encode(term.term());
        return new TermVectorTerm(
                encoded.value(),
                encoded.binary(),
                term.freq(),
                term.positions().stream().map(RuntimeResults::position).toList());
    }

    /**
     * How many documents hold each term of {@code params}, 0 for one the field doesn't have (ADR 0159):
     * a seek of one term each, at most {@code MAX_TERMS} of them.
     */
    public static GetTermDocFreqsResult termDocFreqs(OpenRuntime open, GetTermDocFreqsParams params)
            throws RpcException {
        Terms terms = open.index().terms().orElseThrow(open::notSupported);
        if (params.terms().size() > GetTermDocFreqsParams.MAX_TERMS) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "Invalid params: at most " + GetTermDocFreqsParams.MAX_TERMS + " terms, not "
                            + params.terms().size());
        }
        checkField(open.index(), params.field());
        List<TermDocFreq> found = new ArrayList<>(params.terms().size());
        try {
            for (String term : params.terms()) {
                byte[] bytes = term.getBytes(StandardCharsets.UTF_8);
                List<Terms.TermEntry> page =
                        terms.terms(params.field(), bytes, 1).terms();
                int docFreq = !page.isEmpty() && Arrays.equals(page.getFirst().term(), bytes)
                        ? page.getFirst().docFreq()
                        : 0;
                found.add(new TermDocFreq(term, docFreq));
            }
        } catch (IOException e) {
            throw new RpcException(
                    ErrorCode.INDEX_NOT_READABLE,
                    "Cannot read the terms of field '" + params.field() + "': " + e.getMessage(),
                    e);
        }
        return new GetTermDocFreqsResult(List.copyOf(found));
    }

    /**
     * {@code getTerms}, with the terms just before {@code from} if asked for (ADR 0164). Terms are text
     * if they are UTF-8, as Lucene 10's are (ADR 0006).
     */
    public static GetTermsResult terms(OpenRuntime open, GetTermsParams params) throws RpcException {
        Terms terms = open.index().terms().orElseThrow(open::notSupported);
        TermParams.checkLimit(params.limit(), GetTermsParams.MAX_LIMIT);
        int before = params.before().orElse(0);
        if (before < 0 || before > GetTermsParams.MAX_BEFORE) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "Invalid params: before must be between 0 and " + GetTermsParams.MAX_BEFORE + ", not " + before);
        }
        Optional<BytesValue> fromParam = params.from();
        Optional<byte[]> from = fromParam.isPresent() ? Optional.of(bytes(fromParam.get())) : Optional.empty();
        checkField(open.index(), params.field());
        try {
            List<Terms.TermEntry> earlier =
                    from.isPresent() ? TermsBefore.find(terms, params.field(), from.get(), before) : List.of();
            Terms.TermsPage page = terms.terms(params.field(), from.orElse(null), params.limit());
            return new GetTermsResult(
                    Stream.concat(earlier.stream(), page.terms().stream())
                            .map(term -> {
                                ByteStrings.Encoded encoded = ByteStrings.encode(term.term());
                                return new TermEntry(
                                        encoded.value(), encoded.binary(), term.docFreq(), term.totalTermFreq());
                            })
                            .toList(),
                    Optional.ofNullable(page.next()).map(RuntimeResults::bytesValue),
                    earlier.size());
        } catch (IOException e) {
            throw new RpcException(
                    ErrorCode.INDEX_NOT_READABLE,
                    "Cannot read the terms of field '" + params.field() + "': " + e.getMessage(),
                    e);
        }
    }

    /**
     * {@code getPostings}, through {@code filter} if there is one (ADR 0056). A runtime marks deleted
     * documents if its Lucene reads their postings, and otherwise gives live documents only, though
     * {@code docFreq} counts them.
     */
    public static GetPostingsResult postings(
            OpenRuntime open, GetPostingsParams params, @Nullable PostingsFilter filter) throws RpcException {
        Terms terms = open.index().terms().orElseThrow(open::notSupported);
        TermParams.checkLimit(params.limit(), GetPostingsParams.MAX_LIMIT);
        if (params.fromDoc() < 0) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS, "Invalid params: fromDoc must not be negative, not " + params.fromDoc());
        }
        int maxPositions = params.maxPositions().orElse(0);
        if (params.maxPositions().isPresent() && (maxPositions < 1 || maxPositions > GetPostingsParams.MAX_POSITIONS)) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "Invalid params: maxPositions must be from 1 to " + GetPostingsParams.MAX_POSITIONS + ", not "
                            + maxPositions);
        }
        checkField(open.index(), params.field());
        String term = TermParams.text(params.term());
        // A field of documents only has no frequencies, as leia-core shows them; Lucene says 1.
        boolean freqs = open.index().fields().stream()
                .filter(field -> field.name().equals(params.field()))
                .noneMatch(field -> field.indexOptions() == RuntimeIndex.IndexOptions.DOCS);
        try {
            Terms.PostingsPage page = filter != null && filter.onlyMatches()
                    ? matchingPostings(
                            terms,
                            params.field(),
                            bytes(params.term()),
                            params.fromDoc(),
                            params.limit(),
                            maxPositions,
                            filter.filter())
                    : terms.postings(
                            params.field(), bytes(params.term()), params.fromDoc(), params.limit(), maxPositions);
            if (page.docFreq() == 0) {
                throw new RpcException(
                        ErrorCode.TERM_NOT_FOUND, "No term '" + term + "' in field '" + params.field() + "'");
            }
            return new GetPostingsResult(
                    page.docFreq(),
                    page.totalTermFreq(),
                    page.postings().stream()
                            .map(posting -> new Posting(
                                    posting.docId(),
                                    posting.deleted(),
                                    freqs ? OptionalInt.of(posting.freq()) : OptionalInt.empty(),
                                    filter == null
                                            ? Optional.empty()
                                            : Optional.of(filter.filter().contains(posting.docId())),
                                    params.maxPositions().isPresent()
                                            ? Optional.of(posting.positions().stream()
                                                    .map(RuntimeResults::position)
                                                    .toList())
                                            : Optional.empty()))
                            .toList(),
                    Optionals.optionalInt(page.nextDoc()));
        } catch (IOException e) {
            throw new RpcException(
                    ErrorCode.INDEX_NOT_READABLE,
                    "Cannot read the postings of '" + term + "' in field '" + params.field() + "': " + e.getMessage(),
                    e);
        }
    }

    /**
     * Up to {@code limit} postings of {@code term} from {@code fromDoc} on that are in {@code filter},
     * as core's {@code TermReader} shows them: the filter and the runtime's pages of postings leapfrog
     * to the next document they share. {@code nextDoc} is the next such document.
     */
    // Clearer than a loop with one exit (ADR 0088)
    @SuppressWarnings("java:S135")
    static Terms.PostingsPage matchingPostings(
            Terms terms, String field, byte[] term, int fromDoc, int limit, int maxPositions, DocFilter filter)
            throws IOException {
        List<Terms.Posting> shown = new ArrayList<>();
        int first = filter.next(fromDoc);
        boolean any = first != DocFilter.NO_MORE_DOCS;
        // Read even if the filter has no match left, for the term's statistics.
        Terms.PostingsPage page = terms.postings(field, term, any ? first : fromDoc, any ? limit + 1 : 0, maxPositions);
        int docFreq = page.docFreq();
        long totalTermFreq = page.totalTermFreq();
        while (true) {
            for (Terms.Posting posting : page.postings()) {
                if (filter.contains(posting.docId()) && shown.size() <= limit) {
                    shown.add(posting);
                }
            }
            if (shown.size() > limit || page.nextDoc() == null) {
                break;
            }
            int from = filter.next(page.nextDoc());
            if (from == DocFilter.NO_MORE_DOCS) {
                break;
            }
            page = terms.postings(field, term, from, limit + 1 - shown.size(), maxPositions);
        }
        OptionalInt nextDoc =
                shown.size() > limit ? OptionalInt.of(shown.get(limit).docId()) : OptionalInt.empty();
        return new Terms.PostingsPage(
                docFreq,
                totalTermFreq,
                List.copyOf(shown.subList(0, Math.min(limit, shown.size()))),
                Optionals.orNull(nextDoc));
    }

    /** {@code getPositions}. */
    public static GetPositionsResult positions(OpenRuntime open, GetPositionsParams params) throws RpcException {
        Terms terms = open.index().terms().orElseThrow(open::notSupported);
        byte[] term = bytes(params.term());
        int docId = params.docId();
        String field = params.field();
        checkDocId(open.index(), docId);
        checkField(open.index(), field);
        String termText = TermParams.text(params.term());
        try {
            return new GetPositionsResult(terms
                    .positions(docId, field, term)
                    .orElseThrow(() -> new RpcException(
                            ErrorCode.TERM_NOT_FOUND,
                            "Document " + docId + " does not contain '" + termText + "' in field '" + field + "'"))
                    .stream()
                    .map(RuntimeResults::position)
                    .toList());
        } catch (IOException e) {
            throw new RpcException(
                    ErrorCode.INDEX_NOT_READABLE,
                    "Cannot read the positions of '" + termText + "' in document " + docId + ", field '" + field + "': "
                            + e.getMessage(),
                    e);
        }
    }

    private static TermPosition position(Documents.Position position) {
        return new TermPosition(
                Optionals.optionalInt(position.position()),
                Optionals.optionalInt(position.startOffset()),
                Optionals.optionalInt(position.endOffset()),
                Optional.ofNullable(position.payload()).map(ByteStrings::hex));
    }

    /** {@code getPointTree}: a point field's BKD tree, segment by segment (ADR 0041, ADR 0048). */
    public static GetPointTreeResult pointTree(OpenRuntime open, GetPointTreeParams params) throws RpcException {
        Points points = open.index().points().orElseThrow(open::notSupported);
        String field = params.field();
        int bytes = checkPointField(open.index(), field);
        Points.Tree tree;
        List<Integer> docBases;
        try {
            tree = points.tree(field);
            docBases = stats(open.index()).indexes().stream()
                    .map(RuntimeIndex.IndexStats::docBase)
                    .toList();
        } catch (IOException e) {
            throw PointMapper.notReadable(field, e);
        }
        return new GetPointTreeResult(
                tree.field(),
                tree.dimensions(),
                tree.indexDimensions(),
                tree.bytesPerDimension(),
                tree.size(),
                tree.docCount(),
                Optional.ofNullable(tree.min()).map(min -> PointMapper.pointValue(min, bytes)),
                Optional.ofNullable(tree.max()).map(max -> PointMapper.pointValue(max, bytes)),
                tree.segments().stream()
                        .map(segment -> new PointSegment(
                                segment.segment(),
                                PointMapper.indexOf(docBases, segment.docBase()),
                                Optional.ofNullable(segment.name()),
                                segment.docBase(),
                                segment.maxDoc(),
                                segment.size(),
                                segment.docCount(),
                                PointMapper.pointValue(segment.min(), bytes),
                                PointMapper.pointValue(segment.max(), bytes)))
                        .toList());
    }

    /** {@code getPointCell}: a cell of a point field's BKD tree in one segment (ADR 0041, ADR 0048). */
    public static GetPointCellResult pointCell(OpenRuntime open, GetPointCellParams params) throws RpcException {
        Points points = open.index().points().orElseThrow(open::notSupported);
        String field = params.field();
        int bytes = checkPointField(open.index(), field);
        Points.CellContents contents;
        try {
            contents = points.cell(field, params.segment(), List.copyOf(params.path()));
        } catch (IllegalArgumentException e) {
            throw new RpcException(ErrorCode.INVALID_PARAMS, "Invalid params: " + e.getMessage(), e);
        } catch (IOException e) {
            throw PointMapper.notReadable(field, e);
        }
        return new GetPointCellResult(
                pointCell(contents.cell(), bytes),
                contents.children().stream().map(cell -> pointCell(cell, bytes)).toList(),
                contents.points().stream()
                        .map(point -> new LeafPoint(
                                point.docId(), point.deleted(), PointMapper.pointValue(point.value(), bytes)))
                        .toList(),
                contents.pointsCut());
    }

    private static PointCell pointCell(Points.Cell cell, int bytes) {
        return new PointCell(
                PointMapper.pointValue(cell.min(), bytes),
                PointMapper.pointValue(cell.max(), bytes),
                cell.size(),
                cell.leaf());
    }

    /**
     * Checks that {@code field} is a field with points, as {@code PointMapper.checkPointField} does.
     * Returns the bytes of each of its dimensions.
     */
    private static int checkPointField(RuntimeIndex index, String field) throws RpcException {
        RuntimeIndex.Field info = index.fields().stream()
                .filter(f -> f.name().equals(field))
                .findFirst()
                .orElseThrow(
                        () -> new RpcException(ErrorCode.FIELD_NOT_FOUND, "No field '" + field + "' in the index"));
        if (info.pointDimensionCount() == 0) {
            throw new RpcException(ErrorCode.INVALID_PARAMS, "Invalid params: the field '" + field + "' has no points");
        }
        return info.pointNumBytes();
    }

    private static void checkWindow(int offset, int limit) throws RpcException {
        if (limit < 1 || limit > StartSearchParams.MAX_LIMIT) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "Invalid params: limit must be between 1 and " + StartSearchParams.MAX_LIMIT + ", not " + limit);
        }
        if (offset < 0 || offset > StartSearchParams.MAX_WINDOW - limit) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "Invalid params: offset must be between 0 and " + (StartSearchParams.MAX_WINDOW - limit)
                            + " for a limit of " + limit + ", not " + offset);
        }
    }

    /** How a job's description names the sort and the similarity of a search that scores. */
    private static String scoredText(List<Scoring.SortKey> sort, StartSearchParams params) throws RpcException {
        String sorted = sort.isEmpty() ? "" : " sorted by " + RuntimeScoring.describe(sort);
        return sorted + ", scored by " + RuntimeScoring.describe(params.similarity()) + ",";
    }

    /**
     * {@code startSearch}: a classic query, parsed with the analyzer of the params as the runtime has
     * it ({@link RuntimeAnalyzers}), a term query (ADR 0058), a KNN query if the runtime reads vectors
     * (ADR 0049), or a standard, More-Like-This or doc values query if it has them (ADR 0066); a
     * More-Like-This search returns the terms it chose. If the runtime scores ({@link RuntimeScoring}, ADR 0064), the similarity
     * and sort of the params apply; otherwise its default similarity scores, the similarity of the
     * params is ignored, and a sort other than the best score first is not supported. The hits are
     * highlighted in the same job if the runtime highlights ({@link RuntimeHighlights}, ADR 0063);
     * otherwise the highlight options are ignored. Another query or analyzer is not supported.
     */
    public static JobStarted startSearch(OpenRuntime open, StartSearchParams params, Jobs jobs) throws RpcException {
        Search search = open.index().search().orElseThrow(open::notSupported);
        int offset = params.offset();
        int limit = params.limit();
        checkWindow(offset, limit);
        Optional<Scoring> scoring = open.index().scoring();
        if (scoring.isEmpty() && !bestScoreFirst(params.sort())) {
            throw open.notSupported();
        }
        Optional<Scoring.Similarity> similarity =
                scoring.isPresent() ? Optional.of(RuntimeScoring.similarity(params.similarity())) : Optional.empty();
        List<Scoring.SortKey> sort = scoring.isPresent() ? RuntimeScoring.sort(open.index(), params.sort()) : List.of();
        String scored = scoring.isPresent() ? scoredText(sort, params) : "";
        for (String field : params.fields().orElse(List.of())) {
            checkField(open.index(), field);
        }
        // Doc values and KNN queries have no terms to highlight.
        Optional<HighlightOptions> options = params.highlight()
                .filter(_ -> Highlighting.hasTerms(params.query()))
                .filter(_ -> open.index().highlight().isPresent());
        if (options.isPresent()) {
            Highlighting.checkPassages(options.get());
        }
        Search.ParsedQuery query = parsedQuery(open, search, params.query());
        Optional<Search.AnalyzerSpec> analyzer = options.isPresent()
                ? Optional.of(RuntimeAnalyzers.spec(options.get().analyzer()))
                : Optional.empty();
        Optional<List<String>> fields = params.fields().map(List::copyOf);
        int maxDoc = open.index().maxDoc();
        long jobId = jobs.start(
                "search " + query + scored + withLucene(open) + ", hits " + offset
                        + " to "
                        + (offset + limit) + (options.isPresent() ? ", highlighted" : ""),
                SearchResults.class,
                progress -> {
                    try {
                        Search.SearchResults results = scoring.isPresent()
                                ? scoring.get()
                                        .search(
                                                query,
                                                similarity.orElseThrow(),
                                                sort,
                                                offset,
                                                limit,
                                                params.exactTotalHits(),
                                                fields.orElse(null),
                                                progress::scanned)
                                : search.search(
                                        query,
                                        offset,
                                        limit,
                                        params.exactTotalHits(),
                                        fields.orElse(null),
                                        progress::scanned);
                        List<List<FieldHighlight>> highlights = List.of();
                        if (options.isPresent()) {
                            // The search is done: the count stays at maxDoc.
                            highlights = RuntimeHighlights.passages(
                                    open,
                                    open.index().highlight().orElseThrow(),
                                    query,
                                    options.get(),
                                    analyzer.orElseThrow(),
                                    results,
                                    _ -> progress.scanned(maxDoc));
                        }
                        return results(results, highlights);
                    } catch (IOException e) {
                        throw new RpcException(
                                ErrorCode.INDEX_NOT_READABLE, "Cannot search the index: " + e.getMessage(), e);
                    }
                });
        return new JobStarted(jobId);
    }

    /**
     * {@code query} as the runtime runs it: a classic query parsed by it, a term query (ADR 0058), a
     * KNN query if it reads vectors, or a standard, More-Like-This or doc values query if it has their
     * groups ({@link RuntimeQueries}, ADR 0066). Another query is not supported.
     */
    static Search.ParsedQuery parsedQuery(OpenRuntime open, Search search, SearchQuery query) throws RpcException {
        long present = Stream.of(
                        query.classic(),
                        query.standard(),
                        query.term(),
                        query.moreLikeThis(),
                        query.docValues(),
                        query.knn())
                .filter(Optional::isPresent)
                .count();
        if (present != 1) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "Invalid params: the query needs exactly one of classic, standard, term, moreLikeThis,"
                            + " docValues and knn");
        }
        Optional<ClassicQuery> classic = query.classic();
        if (classic.isPresent()) {
            return parse(open, search, classic.get());
        }
        Optional<TermQuery> termQuery = query.term();
        if (termQuery.isPresent()) {
            TermQuery term = termQuery.get();
            checkField(open.index(), term.field());
            return search.term(term.field(), bytes(term.term()));
        }
        Optional<KnnQuery> knn = query.knn();
        if (knn.isPresent()) {
            return knn(open, search, knn.get());
        }
        Optional<StandardQuery> standardQuery = query.standard();
        if (standardQuery.isPresent()) {
            StandardSearch standard = open.index().standardSearch().orElseThrow(open::notSupported);
            return RuntimeQueries.standard(open, standard, standardQuery.get());
        }
        Optional<MoreLikeThisQuery> likeQuery = query.moreLikeThis();
        if (likeQuery.isPresent()) {
            MoreLikeThisSearch like = open.index().moreLikeThisSearch().orElseThrow(open::notSupported);
            return RuntimeQueries.moreLikeThis(open, like, likeQuery.get());
        }
        Optional<DocValuesQuery> docValuesQuery = query.docValues();
        if (docValuesQuery.isPresent()) {
            DocValuesSearch docValues = open.index().docValuesSearch().orElseThrow(open::notSupported);
            return RuntimeQueries.docValues(open, docValues, docValuesQuery.get());
        }
        throw open.notSupported();
    }

    /**
     * {@code startFilter} (ADR 0056): the documents that match a query, as {@link #parsedQuery} runs
     * it, found by the runtime's {@link Search#matches}, those with a stored value in which a pattern
     * is found, scanned through {@link #storedSource}, or those with a stored value in a field, from
     * the stored fields cache or else read (ADR 0114). A query with deleted documents is not supported
     * by a runtime that can't match them.
     */
    public static JobStarted startFilter(OpenRuntime open, StoredFieldsCache cache, StartFilterParams params, Jobs jobs)
            throws RpcException {
        boolean includeDeleted = params.includeDeleted();
        String lucene = withLucene(open);
        String deleted = includeDeleted ? ", deleted documents too" : "";
        int maxDoc = open.index().maxDoc();
        Optional<String> storedField = params.storedField();
        if (storedField.isPresent()) {
            String field = storedField.get();
            Documents documents = open.index().documents().orElseThrow(open::notSupported);
            checkField(open.index(), field);
            String label = "stored:" + field;
            return new JobStarted(jobs.start(
                    "filter by stored field " + field + deleted + lucene, DocFilter.class, progress -> {
                        long start = System.nanoTime();
                        try {
                            BitSet docs = StoredFieldsScan.docsWith(
                                    open.index(), documents, cache, field, includeDeleted, progress);
                            return DocFilter.of(
                                    docs, maxDoc, label, label, Duration.ofNanos(System.nanoTime() - start));
                        } catch (IOException e) {
                            throw new RpcException(
                                    ErrorCode.INDEX_NOT_READABLE,
                                    "Cannot read the stored fields: " + e.getMessage(),
                                    e);
                        }
                    }));
        }
        Optional<FilterPattern> patternParam = params.pattern();
        if (patternParam.isPresent()) {
            FilterPattern filterPattern = patternParam.get();
            Optional<Set<String>> fields = filterPattern.fields().map(Set::copyOf);
            StoredScan.StoredSource source = storedSource(open, cache, fields.orElse(null), includeDeleted);
            Pattern pattern = StartStoredScanHandler.pattern(filterPattern.pattern(), filterPattern.caseInsensitive());
            return new JobStarted(jobs.start(
                    "filter by /" + pattern + "/" + (filterPattern.caseInsensitive() ? "i" : "")
                            + fields.map(names -> " in " + names).orElse("") + deleted + lucene,
                    DocFilter.class,
                    progress -> {
                        try {
                            return StoredScan.matches(
                                    source, pattern, StartStoredScanHandler.VALUE_TIME_LIMIT, progress);
                        } catch (IOException e) {
                            throw new RpcException(
                                    ErrorCode.INDEX_NOT_READABLE,
                                    "Cannot read the stored values: " + e.getMessage(),
                                    e);
                        }
                    }));
        }
        Search search = open.index().search().orElseThrow(open::notSupported);
        if (includeDeleted && !search.matchesDeleted()) {
            throw new RpcException(
                    ErrorCode.NOT_SUPPORTED,
                    "Not supported with Lucene " + open.runtime().luceneVersion()
                            + ": it doesn't read the postings of deleted documents");
        }
        Search.ParsedQuery query = parsedQuery(open, search, params.query().orElseThrow());
        return new JobStarted(jobs.start("filter by " + query + deleted + lucene, DocFilter.class, progress -> {
            try {
                Search.Matches matches = search.matches(query, includeDeleted, progress::scanned);
                return DocFilter.of(
                        matches.docs(),
                        maxDoc,
                        matches.query(),
                        matches.rewrittenQuery(),
                        Duration.ofMillis(matches.tookMillis()));
            } catch (IOException e) {
                throw new RpcException(ErrorCode.INDEX_NOT_READABLE, "Cannot search the index: " + e.getMessage(), e);
            }
        }));
    }

    /**
     * {@code startExplain} (ADR 0057): how a query, as {@link #parsedQuery} runs it, scores a
     * document, explained by the runtime with the similarity of the params if it scores (ADR 0064).
     * Otherwise the similarity is ignored: the runtime scores with its default one, as {@link
     * #startSearch} does, so the explanation matches the hit's score either way.
     */
    public static JobStarted startExplain(OpenRuntime open, StartExplainParams params, Jobs jobs) throws RpcException {
        Search search = open.index().search().orElseThrow(open::notSupported);
        int docId = params.docId();
        checkDocId(open.index(), docId);
        Optional<Scoring> scoring = open.index().scoring();
        Optional<Scoring.Similarity> similarity =
                scoring.isPresent() ? Optional.of(RuntimeScoring.similarity(params.similarity())) : Optional.empty();
        String scored = scoring.isPresent() ? ", scored by " + RuntimeScoring.describe(params.similarity()) + "," : "";
        Search.ParsedQuery query = parsedQuery(open, search, params.query());
        return new JobStarted(jobs.start(
                "explain " + query + " for document " + docId + scored + withLucene(open),
                Explanation.class,
                progress -> {
                    try {
                        return explanation(
                                scoring.isPresent()
                                        ? scoring.get()
                                                .explain(query, similarity.orElseThrow(), docId, progress::scanned)
                                        : search.explain(query, docId, progress::scanned));
                    } catch (IOException e) {
                        throw new RpcException(
                                ErrorCode.INDEX_NOT_READABLE,
                                "Cannot explain document " + docId + ": " + e.getMessage(),
                                e);
                    }
                }));
    }

    /**
     * {@code getQueryTerms} (ADR 0162): the leaves of a query, as {@link #parsedQuery} parses it. A
     * leaf with a term that isn't UTF-8 is left out, since the terms are text.
     */
    public static GetQueryTermsResult queryTerms(OpenRuntime open, GetQueryTermsParams params) throws RpcException {
        Search search = open.index().search().orElseThrow(open::notSupported);
        Search.ParsedQuery query = parsedQuery(open, search, params.query());
        List<QueryLeaf> leaves = new ArrayList<>();
        for (Search.QueryLeaf leaf : search.queryTerms(query)) {
            List<String> terms = new ArrayList<>(leaf.terms().size());
            for (byte[] term : leaf.terms()) {
                ByteStrings.Encoded text = ByteStrings.encode(term);
                if (text.binary()) {
                    break;
                }
                terms.add(text.value());
            }
            if (terms.size() == leaf.terms().size()) {
                leaves.add(new QueryLeaf(
                        leaf.field(),
                        QueryLeafKind.valueOf(leaf.kind().name()),
                        List.copyOf(terms),
                        leaf.text(),
                        leaf.required()));
            }
        }
        return new GetQueryTermsResult(List.copyOf(leaves));
    }

    /**
     * The fields to rebuild: those {@code given}, which must have terms or points, or else every one
     * that has, in the order of their numbers.
     */
    private static List<RuntimeIndex.Field> rebuiltFields(RuntimeIndex index, @Nullable List<String> given)
            throws RpcException {
        if (given == null) {
            return index.fields().stream()
                    .filter(RuntimeResults::rebuildable)
                    .sorted(Comparator.comparingInt(RuntimeIndex.Field::number))
                    .toList();
        }
        Map<String, RuntimeIndex.Field> byName = new LinkedHashMap<>();
        for (RuntimeIndex.Field field : index.fields()) {
            byName.put(field.name(), field);
        }
        List<RuntimeIndex.Field> fields = new ArrayList<>();
        for (String name : given) {
            RuntimeIndex.Field field = byName.get(name);
            if (field == null) {
                throw new RpcException(ErrorCode.FIELD_NOT_FOUND, "No field '" + name + "' in the index");
            }
            if (!rebuildable(field)) {
                throw new RpcException(
                        ErrorCode.INVALID_PARAMS,
                        "Invalid params: the field '" + name + "' has no terms or points to rebuild");
            }
            fields.add(field);
        }
        return List.copyOf(fields);
    }

    /**
     * {@code startReconstruct} (ADR 0059): checks the document and fields at once, as {@link
     * StartReconstructHandler} does for Lucene 10, counts the terms and points to go through, then
     * rebuilds the document with the runtime in a job. Without fields, every field with postings or
     * points is rebuilt, in field number order.
     */
    public static JobStarted startReconstruct(OpenRuntime open, StartReconstructParams params, Jobs jobs)
            throws RpcException {
        Rebuild rebuild = open.index().rebuild().orElseThrow(open::notSupported);
        int docId = params.docId();
        checkDocId(open.index(), docId);
        List<RuntimeIndex.Field> fields =
                rebuiltFields(open.index(), params.fields().orElse(null));
        List<String> names = fields.stream().map(RuntimeIndex.Field::name).toList();
        OptionalLong total;
        try {
            total = rebuild.count(docId, names);
        } catch (IOException e) {
            throw notRebuilt(docId, e);
        }
        return new JobStarted(jobs.start(
                "reconstruct document " + docId
                        + params.fields().map(given -> ", fields " + given).orElse("")
                        + withLucene(open),
                ReconstructResult.class,
                new StartReconstructHandler.Count(Optionals.orNull(total)),
                progress -> {
                    long start = System.nanoTime();
                    try {
                        List<Rebuild.RebuiltField> rebuilt = rebuild.rebuild(docId, names, progress::scanned);
                        List<ReconstructedField> result = new ArrayList<>(rebuilt.size());
                        for (int i = 0; i < rebuilt.size(); i++) {
                            result.add(reconstructedField(rebuilt.get(i), fields.get(i)));
                        }
                        return new ReconstructResult(
                                List.copyOf(result),
                                Duration.ofNanos(System.nanoTime() - start).toMillis());
                    } catch (IOException e) {
                        throw notRebuilt(docId, e);
                    }
                }));
    }

    /** Whether a field has postings or points to rebuild. */
    private static boolean rebuildable(RuntimeIndex.Field field) {
        return field.indexOptions() != RuntimeIndex.IndexOptions.NONE || field.pointDimensionCount() > 0;
    }

    private static ReconstructedField reconstructedField(Rebuild.RebuiltField rebuilt, RuntimeIndex.Field field) {
        return new ReconstructedField(
                rebuilt.field(),
                indexOptions(rebuilt.indexOptions()),
                switch (rebuilt.source()) {
                    case TERM_VECTOR -> ReconstructSource.TERM_VECTOR;
                    case POSTINGS -> ReconstructSource.POSTINGS;
                },
                rebuilt.terms().stream().map(RuntimeResults::termVectorTerm).toList(),
                rebuilt.points().stream()
                        .map(point -> PointMapper.pointValue(point, field.pointNumBytes()))
                        .toList());
    }

    private static RpcException notRebuilt(int docId, IOException e) {
        return new RpcException(
                ErrorCode.INDEX_NOT_READABLE,
                "Cannot rebuild the terms and points of document " + docId + ": " + e.getMessage(),
                e);
    }

    private static Explanation explanation(Search.Explanation explanation) {
        return new Explanation(
                explanation.match(),
                explanation.value().toString(),
                explanation.description(),
                explanation.details().stream().map(RuntimeResults::explanation).toList());
    }

    /** {@code classic}, parsed by the runtime. */
    private static Search.ParsedQuery parse(OpenRuntime open, Search search, ClassicQuery classic) throws RpcException {
        checkField(open.index(), classic.defaultField());
        ParserChecks.numbers(classic.options());
        Search.Dates dates = RuntimeQueries.dates(open.index(), classic.options());
        ParserChecks.classic(classic.fuzzyMaxEdits(), classic.splitOnWhitespace(), classic.autoGeneratePhraseQueries());
        Search.AnalyzerSpec analyzer = RuntimeAnalyzers.spec(classic.analyzer());
        try {
            return search.parse(
                    classic.expression(),
                    new Search.ParserOptions(
                            classic.defaultField(),
                            classic.defaultOperator() == QueryOperator.AND,
                            classic.options().allowLeadingWildcard(),
                            classic.options().phraseSlop(),
                            classic.options().fuzzyPrefixLength(),
                            classic.options().enablePositionIncrements(),
                            classic.autoGeneratePhraseQueries(),
                            classic.fuzzyMaxEdits(),
                            classic.splitOnWhitespace(),
                            dates),
                    analyzer);
        } catch (Search.InvalidQueryException e) {
            throw new RpcException(ErrorCode.INVALID_QUERY, "Invalid query: " + e.getMessage(), e);
        } catch (Search.UnsupportedAnalyzerException | Search.InvalidAnalyzerException e) {
            throw RuntimeAnalyzers.failed(open.runtime(), e);
        }
    }

    /**
     * {@code knn}, checked as Lucene 10 checks it ({@link KnnChecks}), and
     * built by the runtime's {@link Knn}; its filter is parsed by the runtime.
     */
    private static Search.ParsedQuery knn(OpenRuntime open, Search search, KnnQuery knn) throws RpcException {
        Knn group = open.index().knn().orElseThrow(open::notSupported);
        RuntimeIndex.VectorFormat format = vectorFormat(open, knn.field());
        KnnChecks.check(knn, format.dimension());
        RuntimeIndex.Vector target = knnTarget(open, group, knn, format);
        Optional<Search.ParsedQuery> filter = knnFilter(open, search, knn);
        return knn.exact()
                ? group.exact(knn.field(), target, filter.orElse(null))
                : group.approximate(knn.field(), target, knn.k().getAsInt(), filter.orElse(null));
    }

    /**
     * The vectors of {@code field}; a dimension of 0 without them, which {@link KnnChecks#check}
     * refuses.
     */
    static RuntimeIndex.VectorFormat vectorFormat(OpenRuntime open, String field) throws RpcException {
        RuntimeIndex.Field info = open.index().fields().stream()
                .filter(f -> f.name().equals(field))
                .findFirst()
                .orElseThrow(
                        () -> new RpcException(ErrorCode.FIELD_NOT_FOUND, "No field '" + field + "' in the index"));
        return Optional.ofNullable(info.vectors())
                .orElse(new RuntimeIndex.VectorFormat(
                        0, RuntimeIndex.VectorEncoding.FLOAT32, RuntimeIndex.VectorSimilarity.EUCLIDEAN));
    }

    /** The target of {@code knn}, a vector or a document's, checked against the field's vectors. */
    static RuntimeIndex.Vector knnTarget(OpenRuntime open, Knn group, KnnQuery knn, RuntimeIndex.VectorFormat format)
            throws RpcException {
        Optional<KnnVector> vector = knn.vector();
        KnnVector target = vector.isPresent() ? vector.get() : documentVector(open, group, knn);
        try {
            KnnChecks.checkTarget(
                    knn.field(),
                    format.dimension(),
                    vectorEncoding(format.encoding()),
                    vectorSimilarity(format.similarity()),
                    target);
        } catch (IllegalArgumentException e) {
            throw new RpcException(ErrorCode.INVALID_PARAMS, "Invalid params: " + e.getMessage(), e);
        }
        return runtimeVector(target);
    }

    /** The filter of {@code knn}, parsed by the runtime. */
    static Optional<Search.ParsedQuery> knnFilter(OpenRuntime open, Search search, KnnQuery knn) throws RpcException {
        Optional<ClassicQuery> filter = knn.filter();
        return filter.isPresent() ? Optional.of(parse(open, search, filter.get())) : Optional.empty();
    }

    /** The vector of the query's document, which may be deleted. */
    private static KnnVector documentVector(OpenRuntime open, Knn group, KnnQuery knn) throws RpcException {
        int docId = knn.docId().getAsInt();
        checkDocId(open.index(), docId);
        try {
            return group.vector(docId, knn.field())
                    .map(RuntimeResults::knnVector)
                    .orElseThrow(() -> new RpcException(
                            ErrorCode.INVALID_PARAMS,
                            "Invalid params: document " + docId + " has no vector in the field '" + knn.field() + "'"));
        } catch (IOException e) {
            throw new RpcException(
                    ErrorCode.INDEX_NOT_READABLE, "Cannot read document " + docId + ": " + e.getMessage(), e);
        }
    }

    /**
     * {@code startFieldTermScan}: the terms of a field counted and its top terms found in a job, as
     * {@code getFieldTermScan} reads it.
     */
    public static JobStarted startFieldTermScan(OpenRuntime open, String field, int topN, Jobs jobs)
            throws RpcException {
        Terms terms = open.index().terms().orElseThrow(open::notSupported);
        checkField(open.index(), field);
        long jobId = jobs.start(
                "term scan of field " + field + ", top " + topN + withLucene(open), FieldTerms.class, progress -> {
                    try {
                        Terms.FieldTerms scanned = terms.topTerms(field, topN, progress::scanned);
                        return new FieldTerms(
                                field,
                                scanned.uniqueTerms(),
                                scanned.topTerms().stream()
                                        .map(term -> {
                                            ByteStrings.Encoded encoded = ByteStrings.encode(term.term());
                                            return new TopTerm(
                                                    encoded.value(),
                                                    encoded.binary(),
                                                    term.docFreq(),
                                                    term.totalTermFreq());
                                        })
                                        .toList());
                    } catch (IOException e) {
                        throw new RpcException(
                                ErrorCode.INDEX_NOT_READABLE,
                                "Cannot read the terms of field '" + field + "': " + e.getMessage(),
                                e);
                    }
                });
        return new JobStarted(jobId);
    }

    /**
     * {@code startExportTerms}: the terms of a field for {@link TermExport#export}, read page by
     * page.
     */
    public static TermExport.TermSource exportTerms(OpenRuntime open, String field) throws RpcException {
        Terms terms = open.index().terms().orElseThrow(open::notSupported);
        checkField(open.index(), field);
        return pages(terms, field, TermExport.PROGRESS_INTERVAL);
    }

    /**
     * {@code startAutoStopWords}: the stop words of {@code fields}, or of every indexed field if
     * empty, found in a job over the terms read page by page (ADR 0061).
     *
     * @throws RpcException {@code FIELD_NOT_FOUND} for a field that is missing or not indexed
     */
    public static JobStarted startAutoStopWords(
            OpenRuntime open, List<String> fields, AutoStopWords.Threshold threshold, Jobs jobs) throws RpcException {
        Terms terms = open.index().terms().orElseThrow(open::notSupported);
        List<String> indexed = open.index().fields().stream()
                .filter(field -> field.indexOptions() != RuntimeIndex.IndexOptions.NONE)
                .map(RuntimeIndex.Field::name)
                .toList();
        for (String field : fields) {
            if (!indexed.contains(field)) {
                throw new RpcException(ErrorCode.FIELD_NOT_FOUND, "No indexed field '" + field + "' in the index");
            }
        }
        List<String> scanned = (fields.isEmpty() ? indexed : fields)
                .stream().distinct().sorted().toList();
        RuntimeIndex index = open.index();
        long jobId = jobs.start(
                "auto stop words of " + (fields.isEmpty() ? "every indexed field" : "fields " + List.copyOf(fields))
                        + withLucene(open),
                io.github.mfuerstenau.leia.protocol.analysis.AutoStopWords.class,
                progress -> StartAutoStopWordsHandler.found(() -> {
                    // Inside the job, so the statistics aren't read on the backend thread.
                    int maxDocFreq = threshold.maxDocFreq(index.stats().numDocs());
                    Map<String, TermExport.TermSource> sources = new LinkedHashMap<>();
                    for (String field : scanned) {
                        sources.put(field, pages(terms, field, TermExport.PROGRESS_INTERVAL));
                    }
                    return AutoStopWords.find(sources, maxDocFreq, StartAutoStopWordsParams.MAX_WORDS, progress);
                }));
        return new JobStarted(jobId);
    }

    /** Every term of {@code field}, read {@code pageSize} at a time through {@link Terms#terms}. */
    static TermExport.TermSource pages(Terms terms, String field, int pageSize) {
        return sink -> {
            Optional<byte[]> from = Optional.empty();
            do {
                Terms.TermsPage page = terms.terms(field, from.orElse(null), pageSize);
                for (Terms.TermEntry entry : page.terms()) {
                    sink.term(entry.term(), 0, entry.term().length, entry.docFreq(), entry.totalTermFreq());
                }
                from = Optional.ofNullable(page.next());
            } while (from.isPresent());
        };
    }

    /**
     * {@code startStoredScan}: the stored values of the documents in {@code fields} (all if {@code null})
     * for {@link StoredScan#scan}, read a segment at a time through {@link Documents#storedValues(int,
     * Set, boolean, IntUnaryOperator, Consumer, LongConsumer)} (ADR 0055, ADR 0114). Of a segment
     * the cache knows, only the documents that store one of the fields are read, and none if no
     * document does; the cache is looked up as the documents are read, never filled.
     */
    public static StoredScan.StoredSource storedSource(
            OpenRuntime open, StoredFieldsCache cache, @Nullable Set<String> fields, boolean includeDeleted)
            throws RpcException {
        RuntimeIndex index = open.index();
        Documents documents = index.documents().orElseThrow(open::notSupported);
        if (fields != null) {
            for (String field : fields) {
                checkField(index, field);
            }
        }
        int maxDoc = index.maxDoc();
        return new StoredScan.StoredSource() {
            @Override
            public int maxDoc() {
                return maxDoc;
            }

            @Override
            public void read(Consumer<StoredScan.Document> sink, IntConsumer goneThrough) throws IOException {
                int segment = 0;
                for (RuntimeIndex.IndexStats directory : index.stats().indexes()) {
                    for (RuntimeIndex.Segment info : directory.segments()) {
                        int docBase = directory.docBase() + info.docBase();
                        goneThrough.accept(docBase);
                        IntUnaryOperator next =
                                cache.storing(directory.path(), info, fields).orElse(IntUnaryOperator.identity());
                        if (next.applyAsInt(0) < info.maxDoc()) {
                            documents.storedValues(
                                    segment,
                                    fields,
                                    includeDeleted,
                                    next,
                                    document -> sink.accept(new StoredScan.Document(
                                            docBase + document.docId(), document.deleted(), document.values())),
                                    docs -> goneThrough.accept(docBase + (int) docs));
                        }
                        segment++;
                    }
                }
                goneThrough.accept(maxDoc);
            }
        };
    }

    /** A runtime's stored document as {@link StoredScan} reads it. */
    static StoredScan.Document storedDocument(Documents.StoredDocument document) {
        return new StoredScan.Document(document.docId(), document.deleted(), document.values());
    }

    /**
     * Checks {@code dir} with {@code runtime}'s {@code CheckIndex}, read-only, at {@code level} if it
     * takes levels, otherwise at its one level (ADR 0045, ADR 0046). The report goes to {@code line};
     * {@code progress} stops the check by throwing.
     */
    public static IndexCheck check(
            LuceneRuntime runtime,
            Path dir,
            DirectoryKind kind,
            Check.Options options,
            boolean skipped,
            Consumer<String> line,
            ScanProgress progress) {
        Optional<Check> check = runtime.check();
        if (check.isEmpty()) {
            return failedCheck(dir, skipped, "Lucene " + runtime.luceneVersion() + " can't check an index here");
        }
        Check.CheckResult result = check.get().check(dir, kind, options, line, progress::scanned);
        List<String> notFound = Optional.ofNullable(options.segments())
                .map(only -> only.stream()
                        .filter(name -> result.segments().stream()
                                .noneMatch(segment -> segment.name().equals(name)))
                        .toList())
                .orElse(List.of());
        // Nothing is known of a directory that couldn't be checked at all.
        if (result.error() != null) {
            notFound = List.of();
        }
        return new IndexCheck(
                dir.toString(),
                skipped,
                result.clean() && notFound.isEmpty(),
                Optional.ofNullable(result.error()),
                Optional.ofNullable(result.segmentsFile()),
                result.missingSegments(),
                result.toolOutOfDate(),
                result.segmentCount(),
                result.badSegments(),
                result.lostDocs(),
                result.validCounter(),
                result.segments().stream()
                        .map(segment -> new SegmentCheck(
                                segment.name(),
                                segment.maxDoc(),
                                Optional.ofNullable(segment.codec()),
                                segment.compound(),
                                segment.files(),
                                segment.sizeBytes(),
                                segment.hasDeletions(),
                                segment.openReaderPassed(),
                                Optional.ofNullable(segment.error())))
                        .toList(),
                Optional.ofNullable(options.segments()),
                notFound);
    }

    /** The outcome for a directory that could not be checked at all. */
    public static IndexCheck failedCheck(Path dir, boolean skipped, String error) {
        return new IndexCheck(
                dir.toString(),
                skipped,
                false,
                Optional.of(error),
                Optional.empty(),
                false,
                false,
                0,
                0,
                0,
                false,
                List.of(),
                Optional.empty(),
                List.of());
    }

    /** Whether {@code sort} is the best score first: no key, or the score not reversed alone. */
    private static boolean bestScoreFirst(List<SortKey> sort) {
        return sort.isEmpty()
                || (sort.size() == 1
                        && sort.getFirst()
                                .score()
                                .filter(score -> !score.reverse())
                                .isPresent());
    }

    /**
     * @param highlights per hit, its highlighted fields; empty without highlighting
     */
    private static SearchResults results(Search.SearchResults results, List<List<FieldHighlight>> highlights) {
        List<Hit> hits = new ArrayList<>(results.hits().size());
        for (int h = 0; h < results.hits().size(); h++) {
            hits.add(hit(results.hits().get(h), highlights.isEmpty() ? List.of() : highlights.get(h)));
        }
        return new SearchResults(
                results.query(),
                results.rewrittenQuery(),
                results.totalHits(),
                results.totalHitsExact() ? TotalHitsRelation.EQUAL_TO : TotalHitsRelation.GREATER_THAN_OR_EQUAL_TO,
                List.copyOf(hits),
                results.tookMillis(),
                Optional.ofNullable(results.likeTerms())
                        .map(terms -> terms.stream()
                                .map(term -> new LikeTerm(
                                        term.field(), term.term(), term.tf(), term.docFreq(), term.idf(), term.score()))
                                .toList()));
    }

    private static Hit hit(Search.Hit hit, List<FieldHighlight> highlights) {
        return new Hit(
                hit.docId(),
                hit.score(),
                hit.sortValues().stream().map(RuntimeScoring::sortValue).toList(),
                hit.fields().entrySet().stream()
                        .map(field -> new HitField(
                                field.getKey(),
                                field.getValue().stream()
                                        .map(value -> storedValue(value, SearchResults.MAX_VALUE_LENGTH))
                                        .toList()))
                        .toList(),
                highlights.stream().map(Highlighting::toHighlight).toList());
    }

    /** {@code value} as the protocol carries it, cut as {@link GetDocumentHandler#storedValue} cuts. */
    private static StoredValue storedValue(RuntimeIndex.StoredValue value, int maxLength) {
        return GetDocumentHandler.storedValue(value, maxLength);
    }

    /** A term of the params as the runtimes take it. */
    private static byte[] bytes(BytesValue term) throws RpcException {
        return TermParams.term(term);
    }

    private static BytesValue bytesValue(byte[] bytes) {
        return ByteStrings.bytesValue(bytes);
    }

    static void checkDocId(RuntimeIndex index, int docId) throws RpcException {
        if (docId < 0 || docId >= index.maxDoc()) {
            throw new RpcException(
                    ErrorCode.DOC_NOT_FOUND, "No document " + docId + " in the index: maxDoc is " + index.maxDoc());
        }
    }

    static void checkField(RuntimeIndex index, String field) throws RpcException {
        if (index.fields().stream().noneMatch(f -> f.name().equals(field))) {
            throw new RpcException(ErrorCode.FIELD_NOT_FOUND, "No field '" + field + "' in the index");
        }
    }

    /** How a job's description names the Lucene that runs it. */
    private static String withLucene(OpenRuntime open) {
        return " with Lucene " + open.runtime().luceneVersion();
    }
}
