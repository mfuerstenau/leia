package io.github.mfuerstenau.leia.client.search;

import io.github.mfuerstenau.leia.client.documents.DocumentsModel;
import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import io.github.mfuerstenau.leia.client.query.DocValuesSyntax;
import io.github.mfuerstenau.leia.client.query.HitFields;
import io.github.mfuerstenau.leia.client.query.KnnSyntax;
import io.github.mfuerstenau.leia.client.query.LikeSettings;
import io.github.mfuerstenau.leia.client.query.LikeSettings.LikeSource;
import io.github.mfuerstenau.leia.client.query.ParserSettings;
import io.github.mfuerstenau.leia.client.query.ScoringSettings;
import io.github.mfuerstenau.leia.client.values.ControlChars;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.filter.FilterPattern;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.VectorEncoding;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnRecallResult;
import io.github.mfuerstenau.leia.protocol.knn.KnnRecallTarget;
import io.github.mfuerstenau.leia.protocol.knn.StartKnnRecallParams;
import io.github.mfuerstenau.leia.protocol.search.ClassicQuery;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.search.DocValuesQuery;
import io.github.mfuerstenau.leia.protocol.search.DocumentHighlight;
import io.github.mfuerstenau.leia.protocol.search.Explanation;
import io.github.mfuerstenau.leia.protocol.search.FieldMatches;
import io.github.mfuerstenau.leia.protocol.search.GetExplainResult;
import io.github.mfuerstenau.leia.protocol.search.GetHighlightResult;
import io.github.mfuerstenau.leia.protocol.search.GetSearchResult;
import io.github.mfuerstenau.leia.protocol.search.GetStoredScanResult;
import io.github.mfuerstenau.leia.protocol.search.HighlightOptions;
import io.github.mfuerstenau.leia.protocol.search.Hit;
import io.github.mfuerstenau.leia.protocol.search.HitHighlight;
import io.github.mfuerstenau.leia.protocol.search.KnnQuery;
import io.github.mfuerstenau.leia.protocol.search.LikeTerm;
import io.github.mfuerstenau.leia.protocol.search.MatchSpan;
import io.github.mfuerstenau.leia.protocol.search.MoreLikeThisQuery;
import io.github.mfuerstenau.leia.protocol.search.QueryOperator;
import io.github.mfuerstenau.leia.protocol.search.SearchQuery;
import io.github.mfuerstenau.leia.protocol.search.SearchResults;
import io.github.mfuerstenau.leia.protocol.search.StandardQuery;
import io.github.mfuerstenau.leia.protocol.search.StartExplainParams;
import io.github.mfuerstenau.leia.protocol.search.StartHighlightParams;
import io.github.mfuerstenau.leia.protocol.search.StartSearchParams;
import io.github.mfuerstenau.leia.protocol.search.StartStoredScanParams;
import io.github.mfuerstenau.leia.protocol.search.StoredScanHit;
import io.github.mfuerstenau.leia.protocol.search.TermQuery;
import io.github.mfuerstenau.leia.protocol.search.TotalHitsRelation;
import io.github.mfuerstenau.leia.protocol.search.ValueHighlight;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The model of the search screen (ADR 0010 to ADR 0014, ADR 0136): the query line and the mode it is
 * read in, the settings, the hits of the last query as far as they are fetched, the explanation of
 * a hit, the highlight that {@code v} views, the regex scan (ADR 0027) and the KNN recall check (ADR
 * 0086). Searches and explanations run as backend jobs; the next page of hits is fetched once the
 * selection reaches the last row. It takes the replies to its {@link Request}s and returns what to
 * fetch next; a frontend sends them, draws the state and turns its input into the operations here.
 *
 * <p>A reply can come after the user moved on. So each search, explanation and scan has an id, which
 * its start, its polls and its replies carry: a reply for one that was replaced or stopped is
 * dropped, and a job that starts for one is cancelled.
 *
 * <p>Not thread-safe: a frontend keeps it on its UI thread.
 */
public final class SearchModel {

    private static final String CANCELLED = "Cancelled.";

    /** How many hits one {@code startSearch} call fetches. */
    public static final int SEARCH_PAGE = 100;

    /** The most passages per field that a hit shows (ADR 0042). */
    public static final int HIGHLIGHT_PASSAGES = 3;

    /** The k of a KNN query until another is typed. */
    public static final int DEFAULT_K = 10;

    /** What the caller has to start, stop or show for the search screen. */
    public sealed interface Request {

        /**
         * Cancel the jobs in {@code cancel}, then start search {@code searchId}, reported back with
         * {@link #searchStarted} or {@link #searchFailed}; its job with {@link #searchProgress}.
         */
        record Start(long searchId, StartSearchParams params, List<Long> cancel) implements Request {}

        /**
         * Cancel the jobs in {@code cancel}, then start explanation {@code explainId}, reported back
         * with {@link #explainStarted} or {@link #explainFailed}; its job with {@link
         * #explainProgress}.
         */
        record Explain(long explainId, StartExplainParams params, List<Long> cancel) implements Request {}

        /**
         * Cancel the jobs in {@code cancel}, then start scan {@code scanId} of the stored values,
         * reported back with {@link #storedScanStarted} or {@link #storedScanFailed}; its job with
         * {@link #storedScanProgress}.
         */
        record StoredScan(long scanId, StartStoredScanParams params, List<Long> cancel) implements Request {}

        /**
         * Cancel the jobs in {@code cancel}, then start recall check {@code recallId} of the KNN mode
         * (ADR 0086), reported back with {@link #knnRecallStarted} or {@link #knnRecallFailed}; its job
         * with {@link #knnRecallProgress}.
         */
        record Recall(long recallId, StartKnnRecallParams params, List<Long> cancel) implements Request {}

        /** Cancel these jobs; the screen has forgotten them already, so nothing is reported back. */
        record Cancel(List<Long> jobs) implements Request {}

        /** Show this document on the documents screen. */
        record Document(int docId) implements Request {}

        /** Browse the documents screen through the documents that match (ADR 0031), from {@code startDoc} on. */
        record Filter(StartFilterParams params, String label, int startDoc) implements Request {}

        /**
         * Cancel the jobs in {@code cancel}, then start highlight {@code highlightId} (ADR 0042),
         * reported back with {@link #highlightStarted} or {@link #highlightFailed}; its job with
         * {@link #highlightProgress}, which asks to view the value once its matches are in.
         */
        record Highlight(long highlightId, StartHighlightParams params, List<Long> cancel) implements Request {}

        /** Show this stored value in the viewer of the documents screen, with its matches highlighted. */
        record View(int docId, String field, int index, List<MatchSpan> spans, int matchCount) implements Request {}

        /** A key that the index lacks a feature for (ADR 0044); {@code what} names it. Nothing changed. */
        record Unsupported(String what) implements Request {}
    }

    /** How the query line is read. */
    public enum Mode {
        /** Lucene's classic query syntax. */
        CLASSIC,
        /** Lucene's standard query syntax, which knows point fields. */
        STANDARD,
        /** One term of the selected field, exactly as typed. */
        TERM,
        /** Documents like the document whose id the line holds (More-Like-This). */
        LIKE,
        /** Documents like the text the line holds (More-Like-This, ADR 0028). */
        LIKE_TEXT,
        /** A regular expression over the stored values of every document (ADR 0027). */
        REGEX,
        /** Values of the selected field's doc values: one, several or a range (ADR 0033). */
        DOC_VALUES,
        /** The documents whose vectors are nearest to a document's or a typed vector (ADR 0040). */
        KNN
    }

    public enum Focus {
        HITS,
        DETAILS
    }

    /** Which fields of the hits the query's matches are highlighted in (ADR 0042). */
    public enum Highlights {
        /** The stored fields per hit, each with the query's terms in that field. */
        QUERY_FIELDS("terms of the field"),
        /** The stored fields per hit, each with the query's terms in any field. */
        ANY_FIELD("terms of any field"),
        /** None: the hits show their stored fields. */
        OFF("off");

        private final String text;

        Highlights(String text) {
            this.text = text;
        }

        /** How the setting is named, such as {@code terms of the field}. */
        public String text() {
            return text;
        }
    }

    /** The search for every match in the value that {@code v} views (ADR 0042). */
    public static final class Highlighting {
        final long id;
        final StartHighlightParams params;

        /** The value to view: that of the hit's first passage. */
        final int valueIndex;

        /** Null until the backend has started the job. */
        @Nullable
        Long jobId;

        /** Why the matches could not be found; null while the job runs. */
        @Nullable
        String error;

        Highlighting(long id, StartHighlightParams params, int valueIndex) {
            this.id = id;
            this.params = params;
            this.valueIndex = valueIndex;
        }

        public StartHighlightParams params() {
            return params;
        }

        /** The value to view: that of the hit's first passage. */
        public int valueIndex() {
            return valueIndex;
        }

        /** Why the matches could not be found; null while the job runs. */
        public @Nullable String error() {
            return error;
        }
    }

    /** The hits of a query, as far as they are fetched. */
    public static final class HitList {
        final String query;
        final String rewrittenQuery;
        long totalHits;
        TotalHitsRelation relation;
        final long tookMillis;
        final List<Hit> hits;

        /** The terms a More-Like-This query chose, best first. */
        final @Nullable List<LikeTerm> moreLikeThisTerms;

        /** Whether more hits may follow: the last page was full. */
        boolean more;

        /** Why the last page could not be fetched; no more pages are fetched then. Null otherwise. */
        @Nullable
        String error;

        HitList(SearchResults results, boolean more) {
            this.query = results.query();
            this.rewrittenQuery = results.rewrittenQuery();
            this.totalHits = results.totalHits();
            this.relation = results.totalHitsRelation();
            this.tookMillis = results.tookMillis();
            this.hits = new ArrayList<>(results.hits());
            this.moreLikeThisTerms = results.moreLikeThisTerms().orElse(null);
            this.more = more;
        }

        public String query() {
            return query;
        }

        public String rewrittenQuery() {
            return rewrittenQuery;
        }

        public long tookMillis() {
            return tookMillis;
        }

        public List<Hit> hits() {
            return Collections.unmodifiableList(hits);
        }

        /** The terms a More-Like-This query chose, best first; null for other queries. */
        public @Nullable List<LikeTerm> moreLikeThisTerms() {
            return moreLikeThisTerms;
        }

        /** Whether more hits may follow. */
        public boolean more() {
            return more;
        }

        /** Why the last page could not be fetched; or null. */
        public @Nullable String error() {
            return error;
        }

        /** The total hit count: exact, or a lower bound. */
        public String total() {
            if (relation == TotalHitsRelation.GREATER_THAN_OR_EQUAL_TO) {
                return "at least " + totalHits + " hits";
            }
            return totalHits == 1 ? "1 hit" : totalHits + " hits";
        }
    }

    /** A submitted search and what came of it: null until the first page is in, then the hits or the error. */
    public static final class Submitted {
        /** The first page's params; later pages differ only in their offset and limit. */
        final StartSearchParams params;

        @Nullable
        HitList hits;

        @Nullable
        String error;

        Submitted(StartSearchParams params) {
            this.params = params;
        }

        public StartSearchParams params() {
            return params;
        }

        /** The hits, once the first page is in; or null. */
        public @Nullable HitList hits() {
            return hits;
        }

        /** Why the first page could not be fetched; or null. */
        public @Nullable String error() {
            return error;
        }
    }

    /**
     * The search job that runs in the backend.
     *
     * @param jobId null until the backend has started the job
     * @param more whether the page continues the shown hits
     */
    public record Running(long id, @Nullable Long jobId, boolean more, int limit, long docsSearched) {}

    /** The explanation of one hit for one query and similarity. */
    public static final class Explain {
        final long id;
        final StartExplainParams params;

        /** Null until the backend has started the job. */
        @Nullable
        Long jobId;

        /** Null while the job runs. */
        @Nullable
        Explanation explanation;

        @Nullable
        String error;

        Explain(long id, StartExplainParams params) {
            this.id = id;
            this.params = params;
        }

        boolean running() {
            return explanation == null && error == null;
        }

        public StartExplainParams params() {
            return params;
        }

        /** The explanation, once it is in; or null. */
        public @Nullable Explanation explanation() {
            return explanation;
        }

        /** Why it could not be explained; or null. */
        public @Nullable String error() {
            return error;
        }
    }

    /** The fields with postings, in field number order. */
    private final List<String> fields;

    private final int maxDoc;
    private Mode mode = Mode.CLASSIC;

    /** The default field of a classic query, or the field of a term query. */
    private int field;

    private QueryOperator operator = QueryOperator.OR;
    private ParserSettings parser;
    private LikeSettings like;
    private ScoringSettings scoring;
    private HitFields hitFields;

    /** Analyzes classic and standard queries and More-Like-This text. */
    private AnalysisSettings analyzer = new AnalysisSettings();

    private boolean exact;

    private Highlights highlights = Highlights.QUERY_FIELDS;

    /** The highlight that runs for {@code v}, or the one that failed; null otherwise. */
    private @Nullable Highlighting highlighting;

    /** Whether the regex scan ignores case. */
    private boolean caseInsensitive;

    /** Whether the regex scan reads deleted documents too. */
    private boolean includeDeleted;

    /** How many documents {@code r} on a blank KNN line samples (ADR 0086). */
    public static final int RECALL_SAMPLE = 100;

    /** The last recall check of the KNN mode, until the next search; null otherwise (ADR 0086). */
    private @Nullable KnnRecall recall;

    private long recallId;

    /** The last regex scan, while the mode is {@link Mode#REGEX}; null otherwise. */
    private @Nullable StoredScan scan;

    private long scanId;
    /** The query line. */
    private String line = "";

    /**
     * Whether the input holds a binary term in hex, as the overview's top terms bring it. An edit
     * makes it text again.
     */
    private boolean binary;

    /** The fields with doc values and their types, in field number order (ADR 0033). */
    private final List<IndexField> docValuesFields;

    /** The field of a doc values query. */
    private int docValuesField;

    /** How the selected number field encodes its numbers. */
    private DocValuesNumber number = DocValuesNumber.LONG;

    /** Whether the values of a doc values query on bytes are hex; edits keep it. */
    private boolean hex;

    /** The fields with KNN vectors, in field number order (ADR 0040). */
    private final List<IndexField> vectorFields;

    /** The field of a KNN query. */
    private int vectorField;

    /** How many nearest documents an approximate KNN query finds. */
    private int k = DEFAULT_K;

    /** Whether a KNN query scores every document with a vector instead of searching the graph. */
    private boolean knnExact;

    /** The filter of a KNN query, in classic syntax with the classic mode's default field; blank for none. */
    private String knnFilterLine = "";

    /** Why the doc values or KNN line could not be read, until the next search; or null. */
    private @Nullable String lineError;

    private Focus focus = Focus.HITS;
    private @Nullable Submitted submitted;
    private @Nullable Running running;
    private @Nullable Explain explain;

    /** Whether the documents screen waits for the next page to step to its first hit. */
    private boolean stepPending;

    /** The selected hit; -1 for none. */
    private int selected = -1;

    /** The first line of the details panel that is shown. */
    private int detailsScroll;

    /** The id of the next search, explanation or scan. */
    private long nextId = 1;

    /**
     * What the index can do (ADR 0044): the modes and keys it lacks a feature for are refused and
     * left out of the legend.
     */
    private Set<Feature> features = Feature.all();

    /** The default field is the first one with positions, which is most likely text. */
    public SearchModel(List<IndexField> indexFields, int maxDoc) {
        List<IndexField> searchable = indexFields.stream()
                .filter(f -> f.indexOptions() != IndexOptions.NONE)
                .toList();
        this.fields = searchable.stream().map(IndexField::name).toList();
        for (int i = 0; i < searchable.size(); i++) {
            IndexOptions options = searchable.get(i).indexOptions();
            if (options == IndexOptions.DOCS_AND_FREQS_AND_POSITIONS
                    || options == IndexOptions.DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS) {
                field = i;
                break;
            }
        }
        this.maxDoc = maxDoc;
        this.parser = ParserSettings.of(indexFields);
        this.like = LikeSettings.of(indexFields);
        this.scoring = ScoringSettings.of(indexFields);
        this.hitFields = HitFields.of(indexFields);
        this.docValuesFields = indexFields.stream()
                .filter(f -> f.docValuesType() != DocValuesType.NONE)
                .toList();
        this.vectorFields =
                indexFields.stream().filter(f -> f.vectorDimension() > 0).toList();
    }

    /**
     * The screen for the reopened index (ADR 0019): the same query line, mode, field, operator, exact
     * count and analyzer, without hits; a search is not run again by itself. The parser,
     * More-Like-This, scoring and hit field settings are kept if {@code sameFields}, otherwise they
     * start over for the new fields.
     */
    public SearchModel reopened(List<IndexField> indexFields, int maxDoc, boolean sameFields) {
        SearchModel search = new SearchModel(indexFields, maxDoc);
        if (field < fields.size()) {
            int row = search.fields.indexOf(fields.get(field));
            if (row >= 0) {
                search.field = row;
            }
        }
        docValuesField().ifPresent(old -> {
            for (int i = 0; i < search.docValuesFields.size(); i++) {
                if (search.docValuesFields.get(i).name().equals(old.name())) {
                    search.docValuesField = i;
                }
            }
        });
        vectorField().ifPresent(old -> {
            for (int i = 0; i < search.vectorFields.size(); i++) {
                if (search.vectorFields.get(i).name().equals(old.name())) {
                    search.vectorField = i;
                }
            }
        });
        search.k = k;
        search.knnExact = knnExact;
        search.knnFilterLine = knnFilterLine;
        search.number = number;
        search.hex = hex;
        search.mode = mode;
        search.operator = operator;
        search.exact = exact;
        search.highlights = highlights;
        search.caseInsensitive = caseInsensitive;
        search.includeDeleted = includeDeleted;
        search.line = line;
        search.binary = binary;
        search.analyzer = analyzer;
        search.nextId = nextId;
        search.features = features;
        if (sameFields) {
            search.parser = parser;
            search.like = like;
            search.scoring = scoring;
            search.hitFields = hitFields;
        }
        return search;
    }

    /**
     * Offers only {@code stored} as the fields per hit, those that a scan found documents store values
     * in (ADR 0113), each shown as it was.
     */
    public void storedFieldsKnown(List<String> stored) {
        hitFields = hitFields.storedOnly(stored);
    }

    /**
     * Offers only the modes and keys that {@code features} allow (ADR 0044): without {@link
     * Feature#HIGHLIGHT}, the hits aren't highlighted, and the mode is the first one left if its own
     * is gone.
     */
    public SearchModel withFeatures(Set<Feature> features) {
        this.features = Set.copyOf(features);
        if (!features.contains(Feature.HIGHLIGHT)) {
            highlights = Highlights.OFF;
        }
        List<Mode> modes = modes();
        if (!modes.isEmpty() && !modes.contains(mode)) {
            mode = modes.getFirst();
        }
        return this;
    }

    public boolean supports(Feature... needed) {
        return features.containsAll(List.of(needed));
    }

    /** Whether the similarity and sort apply (ADR 0064). */
    public boolean scores() {
        return supports(Feature.SCORING);
    }

    /** The modes the index has the features for, in the order {@code m} cycles through them. */
    public List<Mode> modes() {
        List<Mode> modes = new ArrayList<>();
        for (Mode each : MODE_CYCLE) {
            boolean available = switch (each) {
                case CLASSIC -> supports(Feature.CLASSIC_SEARCH);
                case TERM -> supports(Feature.TERM_SEARCH);
                case STANDARD -> supports(Feature.STANDARD_SEARCH);
                case LIKE, LIKE_TEXT -> supports(Feature.MORE_LIKE_THIS);
                case DOC_VALUES -> supports(Feature.DOC_VALUES_SEARCH) && supports(Feature.DOC_VALUES);
                // A runtime searches KNN vectors with its classic search (ADR 0049).
                case KNN -> supports(Feature.KNN_VECTORS) && supports(Feature.CLASSIC_SEARCH);
                case REGEX -> supports(Feature.STORED_SCAN);
            };
            if (available) {
                modes.add(each);
            }
        }
        return modes;
    }

    /** The order in which {@code m} cycles through the modes. */
    private static final List<Mode> MODE_CYCLE = List.of(
            Mode.CLASSIC, Mode.STANDARD, Mode.TERM, Mode.DOC_VALUES, Mode.KNN, Mode.LIKE, Mode.LIKE_TEXT, Mode.REGEX);

    /** From now on, queries are analyzed with {@code settings}; the shown hits stay as they are. */
    public void setAnalyzer(AnalysisSettings settings) {
        this.analyzer = settings;
    }

    /** The search job to poll, while one runs: its search id and job id. */
    public Optional<long[]> searchJob() {
        return running != null && running.jobId() != null
                ? Optional.of(new long[] {running.id(), running.jobId()})
                : Optional.empty();
    }

    /** The explanation job to poll, while one runs: its explanation id and job id. */
    public Optional<long[]> explainJob() {
        return explain != null && explain.running() && explain.jobId != null
                ? Optional.of(new long[] {explain.id, explain.jobId})
                : Optional.empty();
    }

    /** The regex scan job to poll, while one runs: its scan id and job id. */
    public Optional<long[]> storedScanJob() {
        if (scan == null || scan.job().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new long[] {scanId, scan.job().getAsLong()});
    }

    /** The first hit the next poll of the regex scan asks for. */
    public int storedScanFromHit() {
        return scan == null ? 0 : scan.fromHit();
    }

    /** The recall check job to poll, while one runs: its check id and job id (ADR 0086). */
    public Optional<long[]> knnRecallJob() {
        if (recall == null || recall.job().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new long[] {recallId, recall.job().getAsLong()});
    }

    /** The jobs that have started and still run. */
    public List<Long> jobs() {
        List<Long> jobs = new ArrayList<>();
        searchJob().ifPresent(job -> jobs.add(job[1]));
        knnRecallJob().ifPresent(job -> jobs.add(job[1]));
        explainJob().ifPresent(job -> jobs.add(job[1]));
        storedScanJob().ifPresent(job -> jobs.add(job[1]));
        highlightJob().ifPresent(job -> jobs.add(job[1]));
        return jobs;
    }

    /** The highlight job to poll, while one runs: its highlight id and job id. */
    public Optional<long[]> highlightJob() {
        return highlighting != null && highlighting.error == null && highlighting.jobId != null
                ? Optional.of(new long[] {highlighting.id, highlighting.jobId})
                : Optional.empty();
    }

    /** Whether a search, explanation, scan or highlight runs, started or not: what Esc stops. */
    public boolean running() {
        return running != null
                || (explain != null && explain.running())
                || (scan != null && scan.running())
                || (recall != null && recall.running())
                || (highlighting != null && highlighting.error == null);
    }

    /**
     * Stops what runs: a first page that was not in yet becomes an error, a regex scan keeps the hits
     * it has. Returns the jobs to cancel; one that hasn't started yet is cancelled when it starts.
     */
    public List<Long> cancel() {
        List<Long> jobs = jobs();
        if (scan != null) {
            scan.cancelled();
        }
        if (recall != null) {
            recall.cancelled();
        }
        if (running != null) {
            fail(running, CANCELLED);
        }
        if (explain != null && explain.running()) {
            explain.error = CANCELLED;
        }
        if (highlighting != null && highlighting.error == null) {
            highlighting.error = CANCELLED;
        }
        return jobs;
    }

    /**
     * What a jump leaves the screen at, for Backspace to show again (ADR 0054): the query line, the
     * submitted search with its hits, the selection, the explanation, the highlight and the regex
     * scan, which a jump into the screen or the next search replaces. The settings are not marked.
     */
    public static final class Mark {
        private final Mode mode;
        private final int field;
        private final String input;
        private final boolean binary;
        private final int docValuesField;
        private final DocValuesNumber number;
        private final boolean hex;
        private final int vectorField;
        private final @Nullable String lineError;
        private final @Nullable Submitted submitted;
        private final @Nullable Running running;
        private final int selected;
        private final int detailsScroll;
        private final Focus focus;
        private final @Nullable Explain explain;
        private final @Nullable Highlighting highlighting;
        private final @Nullable StoredScan scan;
        private final long scanId;
        private final @Nullable KnnRecall recall;
        private final long recallId;

        private Mark(SearchModel of) {
            this.mode = of.mode;
            this.field = of.field;
            this.input = of.line;
            this.binary = of.binary;
            this.docValuesField = of.docValuesField;
            this.number = of.number;
            this.hex = of.hex;
            this.vectorField = of.vectorField;
            this.lineError = of.lineError;
            this.submitted = of.submitted;
            this.running = of.running;
            this.selected = of.selected;
            this.detailsScroll = of.detailsScroll;
            this.focus = of.focus;
            this.explain = of.explain;
            this.highlighting = of.highlighting;
            this.scan = of.scan;
            this.scanId = of.scanId;
            this.recall = of.recall;
            this.recallId = of.recallId;
        }
    }

    /** Where the screen is, for {@link #restore} to come back to (ADR 0054). */
    public Mark mark() {
        return new Mark(this);
    }

    /**
     * Shows the screen as {@code mark} left it (ADR 0054). If it still shows that search, nothing
     * changes; otherwise returns the jobs of the newer one to cancel, if any run. What the mark left
     * running was stopped by the newer search, and shows so, as Esc would have.
     */
    public Optional<Request.Cancel> restore(Mark mark) {
        if (submitted == mark.submitted && scan == mark.scan && recall == mark.recall && mode == mark.mode) {
            return Optional.empty();
        }
        List<Long> cancel = jobs();
        mode = mark.mode;
        field = mark.field;
        line = mark.input;
        binary = mark.binary;
        docValuesField = mark.docValuesField;
        number = mark.number;
        hex = mark.hex;
        vectorField = mark.vectorField;
        lineError = mark.lineError;
        submitted = mark.submitted;
        selected = mark.selected;
        detailsScroll = mark.detailsScroll;
        focus = mark.focus;
        explain = mark.explain;
        highlighting = mark.highlighting;
        scan = mark.scan;
        scanId = mark.scanId;
        recall = mark.recall;
        recallId = mark.recallId;
        running = null;
        stepPending = false;
        // A next page that never came is fetched again on scroll; a first page shows as cancelled.
        if (mark.running != null && !mark.running.more()) {
            fail(mark.running, CANCELLED);
        }
        if (explain != null && explain.running()) {
            explain.error = CANCELLED;
        }
        if (highlighting != null && highlighting.error == null) {
            highlighting.error = CANCELLED;
        }
        if (scan != null) {
            scan.cancelled();
        }
        if (recall != null) {
            recall.cancelled();
        }
        return cancel.isEmpty() ? Optional.empty() : Optional.of(new Request.Cancel(cancel));
    }

    /** Searches for exactly {@code term} in {@code fieldName}, as the overview's top terms ask for. */
    public Optional<Request> termQuery(String fieldName, BytesValue term) {
        int row = fields.indexOf(fieldName);
        if (row < 0) {
            return Optional.empty();
        }
        field = row;
        mode = Mode.TERM;
        line = term.value();
        binary = term.binary();
        focus = Focus.HITS;
        return submit();
    }

    /** Searches for documents like {@code docId}, as the documents screen asks for. */
    public Optional<Request> moreLikeThis(int docId) {
        mode = Mode.LIKE;
        line = Integer.toString(docId);
        binary = false;
        focus = Focus.HITS;
        return submit();
    }

    /**
     * Searches {@code fieldName}'s doc values for {@code values} (ADR 0033), as the documents screen
     * asks for: numbers in {@code docValuesNumber}, bytes in hex if {@code inHex}.
     */
    public Optional<Request> docValuesQuery(
            String fieldName, DocValuesNumber docValuesNumber, boolean inHex, List<String> values) {
        int row = -1;
        for (int i = 0; i < docValuesFields.size(); i++) {
            if (docValuesFields.get(i).name().equals(fieldName)) {
                row = i;
                break;
            }
        }
        if (row < 0) {
            return Optional.empty();
        }
        docValuesField = row;
        mode = Mode.DOC_VALUES;
        if (numberField()) {
            number = docValuesNumber;
        } else {
            hex = inHex;
        }
        line = values.stream().map(DocValuesSyntax::quote).collect(Collectors.joining(" "));
        binary = false;
        focus = Focus.HITS;
        return submit();
    }

    /**
     * Searches for the documents whose vectors in {@code fieldName} are nearest to document {@code
     * docId}'s (ADR 0040), as the documents screen asks for, with the k, exactness and filter set
     * before.
     */
    public Optional<Request> knnQuery(String fieldName, int docId) {
        int row = -1;
        for (int i = 0; i < vectorFields.size(); i++) {
            if (vectorFields.get(i).name().equals(fieldName)) {
                row = i;
                break;
            }
        }
        if (row < 0) {
            return Optional.empty();
        }
        vectorField = row;
        mode = Mode.KNN;
        line = Integer.toString(docId);
        binary = false;
        focus = Focus.HITS;
        return submit();
    }

    /** The vector field of the KNN mode. */
    public Optional<IndexField> vectorField() {
        return vectorField < vectorFields.size() ? Optional.of(vectorFields.get(vectorField)) : Optional.empty();
    }

    /** The doc values field of the doc values mode. */
    public Optional<IndexField> docValuesField() {
        return docValuesField < docValuesFields.size()
                ? Optional.of(docValuesFields.get(docValuesField))
                : Optional.empty();
    }

    /** Whether the doc values field holds numbers, which need {@link #number}. */
    public boolean numberField() {
        return docValuesField()
                .map(f ->
                        f.docValuesType() == DocValuesType.NUMERIC || f.docValuesType() == DocValuesType.SORTED_NUMERIC)
                .orElse(false);
    }

    /** Whether the mode has a field to search. */
    public boolean hasFields() {
        return switch (mode) {
            case DOC_VALUES -> !docValuesFields.isEmpty();
            case KNN -> !vectorFields.isEmpty();
            case REGEX -> true;
            default -> !fields.isEmpty();
        };
    }

    private static SearchQuery query(
            @Nullable ClassicQuery classic,
            @Nullable StandardQuery standard,
            @Nullable TermQuery term,
            @Nullable MoreLikeThisQuery moreLikeThis,
            @Nullable DocValuesQuery docValues) {
        return new SearchQuery(
                Optional.ofNullable(classic),
                Optional.ofNullable(standard),
                Optional.ofNullable(term),
                Optional.ofNullable(moreLikeThis),
                Optional.ofNullable(docValues),
                Optional.empty());
    }

    /** A classic query of {@code text}, with the classic mode's operator, options and analyzer. */
    private ClassicQuery classic(String text, String defaultField) {
        return new ClassicQuery(
                text,
                defaultField,
                operator,
                parser.options(),
                parser.fuzzyMaxEdits(),
                parser.splitOnWhitespace(),
                parser.autoGeneratePhraseQueries(),
                analyzer.analyzer());
    }

    /**
     * The KNN query of the line and the filter line (ADR 0040); empty while the line is blank.
     *
     * @throws IllegalArgumentException if the line doesn't read, with the message to show
     */
    private Optional<SearchQuery> knnLine() {
        Optional<IndexField> vectors = vectorField();
        if (vectors.isEmpty() || line.isBlank()) {
            return Optional.empty();
        }
        KnnSyntax.Target target =
                KnnSyntax.target(line, vectors.get().vectorEncoding().orElse(VectorEncoding.FLOAT32));
        Optional<ClassicQuery> filter = knnFilterLine.isBlank() || field >= fields.size()
                ? Optional.empty()
                : Optional.of(classic(knnFilterLine, fields.get(field)));
        KnnQuery knn = new KnnQuery(
                vectors.get().name(),
                target instanceof KnnSyntax.Target.Doc doc ? OptionalInt.of(doc.docId()) : OptionalInt.empty(),
                target instanceof KnnSyntax.Target.Vector vector ? Optional.of(vector.vector()) : Optional.empty(),
                knnExact ? OptionalInt.empty() : OptionalInt.of(k),
                knnExact,
                filter);
        return Optional.of(new SearchQuery(
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.of(knn)));
    }

    /**
     * The doc values query of the line; empty while the line is blank.
     *
     * @throws IllegalArgumentException if the line doesn't read, with the message to show
     */
    private Optional<SearchQuery> docValuesLine() {
        Optional<IndexField> dvField = docValuesField();
        if (dvField.isEmpty() || line.isBlank()) {
            return Optional.empty();
        }
        DocValuesNumber encoding = numberField() ? number : null;
        return Optional.of(query(
                null, null, null, null, DocValuesSyntax.query(dvField.get().name(), encoding, hex, line)));
    }

    /**
     * The query that the query line and the settings describe; empty while the line is blank, in
     * More-Like-This mode while it is no document id, or in doc values or KNN mode while it doesn't
     * read.
     */
    private Optional<SearchQuery> query() {
        if (mode == Mode.DOC_VALUES || mode == Mode.KNN) {
            try {
                return mode == Mode.KNN ? knnLine() : docValuesLine();
            } catch (IllegalArgumentException _) {
                return Optional.empty();
            }
        }
        if (field >= fields.size()) {
            return Optional.empty();
        }
        String defaultField = fields.get(field);
        String text = line;
        if (text.isBlank()) {
            return Optional.empty();
        }
        return switch (mode) {
            case CLASSIC -> Optional.of(query(classic(text, defaultField), null, null, null, null));
            case STANDARD ->
                Optional.of(query(
                        null,
                        new StandardQuery(
                                text,
                                defaultField,
                                operator,
                                parser.options(),
                                parser.pointFields(),
                                analyzer.analyzer()),
                        null,
                        null,
                        null));
            case TERM ->
                Optional.of(query(null, null, new TermQuery(defaultField, new BytesValue(text, binary)), null, null));
            case LIKE -> {
                int docId;
                try {
                    docId = Integer.parseInt(text.strip());
                } catch (NumberFormatException _) {
                    yield Optional.empty();
                }
                yield like.query(new LikeSource.Doc(docId), analyzer.analyzer())
                        .map(q -> query(null, null, null, q, null));
            }
            case LIKE_TEXT ->
                like.query(new LikeSource.Text(text), analyzer.analyzer()).map(q -> query(null, null, null, q, null));
            case REGEX, DOC_VALUES, KNN -> Optional.empty();
        };
    }

    /**
     * Narrows the documents screen to the documents that match the query (ADR 0031), or have a stored
     * value in which the pattern is found (ADR 0032), starting on the selected hit if there is one.
     */
    public Optional<Request> filter(boolean withDeleted) {
        if (mode == Mode.REGEX) {
            return patternFilter(withDeleted);
        }
        Optional<SearchQuery> query = query();
        if (query.isEmpty()) {
            return Optional.empty();
        }
        String text = line.strip();
        String label = switch (mode) {
            case TERM -> fields.get(field) + ":" + text;
            case DOC_VALUES -> docValuesField().map(IndexField::name).orElse("") + ":" + text;
            case KNN ->
                "nearest " + vectorField().map(IndexField::name).orElse("") + " " + text
                        + (knnFilterLine.isBlank() ? "" : " where " + knnFilterLine.strip());
            case LIKE -> "like #" + text;
            case LIKE_TEXT -> "like \"" + text + "\"";
            default -> text;
        };
        return Optional.of(new Request.Filter(
                new StartFilterParams(query, Optional.empty(), Optional.empty(), withDeleted),
                label,
                selectedHit().map(Hit::docId).orElse(0)));
    }

    /**
     * The regex over stored values as a filter, with its fields and case setting; empty while the line
     * is empty. The scan's own setting for deleted documents doesn't carry over.
     */
    private Optional<Request> patternFilter(boolean withDeleted) {
        String pattern = line;
        if (pattern.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Request.Filter(
                new StartFilterParams(
                        Optional.empty(),
                        Optional.of(new FilterPattern(pattern, caseInsensitive, hitFields.param())),
                        Optional.empty(),
                        withDeleted),
                "/" + pattern + "/" + (caseInsensitive ? "i" : ""),
                scan == null ? 0 : scan.selected().map(StoredScanHit::docId).orElse(0)));
    }

    /** Starts a search for the query line, stopping the jobs of the previous one. */
    public Optional<Request> submit() {
        if (mode == Mode.REGEX) {
            return submitScan();
        }
        lineError = null;
        if (mode == Mode.DOC_VALUES || mode == Mode.KNN) {
            try {
                if (mode == Mode.KNN) {
                    knnLine();
                } else {
                    docValuesLine();
                }
            } catch (IllegalArgumentException e) {
                List<Long> cancel = jobs();
                forgetHits();
                recall = null;
                lineError = e.getMessage();
                return cancel.isEmpty() ? Optional.empty() : Optional.of(new Request.Cancel(cancel));
            }
        }
        Optional<SearchQuery> query = query();
        if (query.isEmpty()) {
            return Optional.empty();
        }
        StartSearchParams params = new StartSearchParams(
                query.get(),
                scoring.similarity(),
                scoring.sortKeys(),
                0,
                SEARCH_PAGE,
                exact,
                hitFields.param(),
                highlightOptions());
        List<Long> cancel = jobs();
        explain = null;
        highlighting = null;
        recall = null;
        stepPending = false;
        submitted = new Submitted(params);
        long id = nextId++;
        running = new Running(id, null, false, SEARCH_PAGE, 0);
        selected = -1;
        detailsScroll = 0;
        return Optional.of(new Request.Start(id, params, cancel));
    }

    /** Starts a regex scan for the query line, stopping the jobs of the previous one; empty while the line is empty. */
    private Optional<Request> submitScan() {
        String pattern = line;
        if (pattern.isEmpty()) {
            return Optional.empty();
        }
        StartStoredScanParams params =
                new StartStoredScanParams(pattern, caseInsensitive, hitFields.param(), includeDeleted);
        List<Long> cancel = jobs();
        scan = new StoredScan(params);
        scanId = nextId++;
        detailsScroll = 0;
        return Optional.of(new Request.StoredScan(scanId, params, cancel));
    }

    /** Searches or scans again once a setting changed, if a query was submitted. */
    public Optional<Request> resubmit() {
        if (mode == Mode.REGEX) {
            if (scan == null) {
                return Optional.empty();
            }
        } else if (submitted == null && lineError == null) {
            return Optional.empty();
        }
        return submit();
    }

    /**
     * Searches again in another mode; forgets the hits, and stops their jobs, if the line is no query
     * in that mode, so that they don't pass for its hits. Into or out of the regex mode, nothing runs
     * by itself: a scan reads every document.
     */
    public Optional<Request> switchMode(Mode next) {
        boolean regex = mode == Mode.REGEX || next == Mode.REGEX;
        mode = next;
        if (recall != null) {
            // A recall check belongs to the KNN mode: the next mode doesn't show it.
            List<Long> cancel = jobs();
            recall = null;
            if (submitted == null || query().isEmpty()) {
                forgetHits();
                return cancel.isEmpty() ? Optional.empty() : Optional.of(new Request.Cancel(cancel));
            }
            return submit();
        }
        if (regex) {
            List<Long> cancel = jobs();
            scan = null;
            forgetHits();
            return cancel.isEmpty() ? Optional.empty() : Optional.of(new Request.Cancel(cancel));
        }
        if (submitted == null) {
            return Optional.empty();
        }
        if (query().isPresent()) {
            return submit();
        }
        List<Long> cancel = jobs();
        forgetHits();
        return cancel.isEmpty() ? Optional.empty() : Optional.of(new Request.Cancel(cancel));
    }

    /** Forgets the submitted search, its hits and its explanation. */
    private void forgetHits() {
        lineError = null;
        submitted = null;
        running = null;
        explain = null;
        highlighting = null;
        stepPending = false;
        selected = -1;
        detailsScroll = 0;
    }

    public Optional<HitList> hitList() {
        return submitted == null ? Optional.empty() : Optional.ofNullable(submitted.hits);
    }

    public Optional<Hit> selectedHit() {
        return hitList()
                .filter(list -> !list.hits.isEmpty() && selected >= 0)
                .map(list -> list.hits.get(Math.min(selected, list.hits.size() - 1)));
    }

    /** The next page of hits, once the selection is on the last row and more may follow. */
    private Optional<Request> nextPage() {
        if (running != null || submitted == null || submitted.hits == null) {
            return Optional.empty();
        }
        HitList list = submitted.hits;
        if (list.error != null || !list.more || Math.max(selected, 0) + 1 < list.hits.size()) {
            return Optional.empty();
        }
        int offset = list.hits.size();
        int limit = Math.min(SEARCH_PAGE, StartSearchParams.MAX_WINDOW - offset);
        if (limit < 1) {
            return Optional.empty();
        }
        StartSearchParams first = submitted.params;
        StartSearchParams params = new StartSearchParams(
                first.query(),
                first.similarity(),
                first.sort(),
                offset,
                limit,
                first.exactTotalHits(),
                first.fields(),
                first.highlight());
        long id = nextId++;
        running = new Running(id, null, true, limit, 0);
        return Optional.of(new Request.Start(id, params, List.of()));
    }

    /** Whether {@code searchId} is the search that runs. */
    private boolean runs(long searchId) {
        return running != null && running.id() == searchId;
    }

    /**
     * The job of search {@code searchId} has started. Returns the job to cancel if that search was
     * replaced or stopped meanwhile.
     */
    public OptionalLong searchStarted(long searchId, long jobId) {
        if (!runs(searchId)) {
            return OptionalLong.of(jobId);
        }
        running = new Running(
                Objects.requireNonNull(running).id(), jobId, running.more(), running.limit(), running.docsSearched());
        return OptionalLong.empty();
    }

    /**
     * Shows the progress of search {@code searchId}, or its page of hits. Returns the next page if
     * the selection already waits for it, or the next document if a step waited for the page.
     */
    public Optional<Request> searchProgress(long searchId, GetSearchResult result) {
        if (!runs(searchId) || submitted == null) {
            return Optional.empty();
        }
        Optional<SearchResults> found = result.results();
        if (found.isEmpty()) {
            running = new Running(
                    Objects.requireNonNull(running).id(),
                    running.jobId(),
                    running.more(),
                    running.limit(),
                    result.docsSearched());
            return Optional.empty();
        }
        SearchResults results = found.get();
        Running page = running;
        running = null;
        boolean full = results.hits().size() == Objects.requireNonNull(page).limit();
        if (page.more()) {
            if (submitted.hits == null) {
                return Optional.empty();
            }
            HitList list = submitted.hits;
            list.hits.addAll(results.hits());
            list.totalHits = results.totalHits();
            list.relation = results.totalHitsRelation();
            list.more = moreHits(full, list.hits.size(), list.totalHits, list.relation);
            if (stepPending) {
                stepPending = false;
                return step(true);
            }
        } else {
            submitted.hits = new HitList(
                    results, moreHits(full, results.hits().size(), results.totalHits(), results.totalHitsRelation()));
            submitted.error = null;
            selected = 0;
        }
        return nextPage();
    }

    /** Shows why search {@code searchId} could not start or failed. */
    public void searchFailed(long searchId, String error) {
        if (runs(searchId)) {
            fail(Objects.requireNonNull(running), error);
        }
    }

    private void fail(Running page, String error) {
        stepPending = false;
        running = null;
        if (submitted == null) {
            return;
        }
        if (page.more()) {
            if (submitted.hits != null) {
                submitted.hits.error = error;
            }
        } else {
            submitted.error = error;
        }
    }

    /** Explains the selected hit for the shown query, unless it is explained already. */
    public Optional<Request> explainSelected() {
        Optional<Hit> hit = selectedHit();
        if (submitted == null || hit.isEmpty()) {
            return Optional.empty();
        }
        StartExplainParams params = new StartExplainParams(
                submitted.params.query(),
                submitted.params.similarity(),
                hit.get().docId());
        if (explain != null && explain.params.equals(params) && explain.error == null) {
            return Optional.empty();
        }
        List<Long> cancel = new ArrayList<>();
        explainJob().ifPresent(job -> cancel.add(job[1]));
        explain = new Explain(nextId++, params);
        detailsScroll = 0;
        return Optional.of(new Request.Explain(explain.id, params, cancel));
    }

    private boolean explains(long explainId) {
        return explain != null && explain.id == explainId && explain.running();
    }

    /** The job of explanation {@code explainId} has started. Returns the job to cancel if it was replaced or stopped. */
    public OptionalLong explainStarted(long explainId, long jobId) {
        if (!explains(explainId)) {
            return OptionalLong.of(jobId);
        }
        Objects.requireNonNull(explain).jobId = jobId;
        return OptionalLong.empty();
    }

    public void explainProgress(long explainId, GetExplainResult result) {
        if (explains(explainId)) {
            result.explanation().ifPresent(explanation -> Objects.requireNonNull(explain).explanation = explanation);
        }
    }

    public void explainFailed(long explainId, String error) {
        if (explains(explainId)) {
            Objects.requireNonNull(explain).error = error;
        }
    }

    /** How the hits are highlighted: absent while highlighting is off, and for queries without terms. */
    private Optional<HighlightOptions> highlightOptions() {
        if (highlights == Highlights.OFF || mode == Mode.DOC_VALUES || mode == Mode.KNN) {
            return Optional.empty();
        }
        return Optional.of(
                new HighlightOptions(HIGHLIGHT_PASSAGES, highlights == Highlights.QUERY_FIELDS, analyzer.analyzer()));
    }

    /**
     * The submitted query and how its hits are highlighted, for the documents screen to mark the
     * matches in a hit it opens (ADR 0043); absent while highlighting is off, for queries without
     * terms, and for the regex scan.
     */
    public Optional<DocumentsModel.MatchQuery> matchesQuery() {
        Submitted current = submitted;
        if (current == null || mode == Mode.REGEX) {
            return Optional.empty();
        }
        return current.params
                .highlight()
                .map(options -> new DocumentsModel.MatchQuery(current.params.query(), options));
    }

    /**
     * Finds every match in the value of the selected hit's first passage, to view it with them
     * marked (ADR 0042); nothing for a hit without passages.
     */
    public Optional<Request> viewSelected() {
        Optional<Hit> hit = selectedHit();
        Optional<HighlightOptions> options =
                Objects.requireNonNull(submitted).params.highlight();
        if (hit.isEmpty() || hit.get().highlights().isEmpty() || options.isEmpty()) {
            return Optional.empty();
        }
        HitHighlight first = hit.get().highlights().getFirst();
        StartHighlightParams params = new StartHighlightParams(
                submitted.params.query(), hit.get().docId(), Optional.of(first.field()), options.get());
        List<Long> cancel = new ArrayList<>();
        highlightJob().ifPresent(job -> cancel.add(job[1]));
        highlighting =
                new Highlighting(nextId++, params, first.passages().getFirst().valueIndex());
        return Optional.of(new Request.Highlight(highlighting.id, params, cancel));
    }

    private boolean highlights(long highlightId) {
        return highlighting != null && highlighting.id == highlightId && highlighting.error == null;
    }

    /** The job of highlight {@code highlightId} has started. Returns the job to cancel if it was replaced or stopped. */
    public OptionalLong highlightStarted(long highlightId, long jobId) {
        if (!highlights(highlightId)) {
            return OptionalLong.of(jobId);
        }
        Objects.requireNonNull(highlighting).jobId = jobId;
        return OptionalLong.empty();
    }

    /**
     * Takes the matches of highlight {@code highlightId} once they are in, and asks to view the value
     * with them marked: the value of the hit's first passage, or else the first with a match.
     */
    public Optional<Request> highlightProgress(long highlightId, GetHighlightResult result) {
        Optional<DocumentHighlight> highlight = result.highlight();
        if (!highlights(highlightId) || highlight.isEmpty()) {
            return Optional.empty();
        }
        Highlighting done = highlighting;
        String highlighted = Objects.requireNonNull(done).params.field().orElseThrow();
        List<ValueHighlight> values = highlight.get().fields().stream()
                .filter(matches -> matches.field().equals(highlighted))
                .findFirst()
                .map(FieldMatches::values)
                .orElse(List.of());
        Optional<ValueHighlight> value = values.stream()
                .filter(v -> v.valueIndex() == done.valueIndex)
                .findFirst()
                .or(() -> values.stream().findFirst());
        if (value.isEmpty()) {
            done.error =
                    "No match in " + ControlChars.escape(highlighted) + " of document " + done.params.docId() + ".";
            return Optional.empty();
        }
        highlighting = null;
        return Optional.of(new Request.View(
                done.params.docId(),
                highlighted,
                value.get().valueIndex(),
                value.get().spans(),
                value.get().matchCount()));
    }

    public void highlightFailed(long highlightId, String error) {
        if (highlights(highlightId)) {
            Objects.requireNonNull(highlighting).error = error;
        }
    }

    /** The explanation that belongs to the selected hit and the shown search, if any. */
    public Optional<Explain> shownExplanation() {
        if (explain == null || submitted == null) {
            return Optional.empty();
        }
        boolean shows = selectedHit().map(Hit::docId).orElse(-1) == explain.params.docId()
                && explain.params.query().equals(submitted.params.query())
                && explain.params.similarity().equals(submitted.params.similarity());
        return shows ? Optional.of(explain) : Optional.empty();
    }

    private boolean scans(long id) {
        return scan != null && scanId == id && scan.running();
    }

    /** The job of scan {@code id} has started. Returns the job to cancel if it was replaced or stopped. */
    public OptionalLong storedScanStarted(long id, long jobId) {
        if (!scans(id)) {
            return OptionalLong.of(jobId);
        }
        Objects.requireNonNull(scan).started(jobId);
        return OptionalLong.empty();
    }

    public void storedScanProgress(long id, GetStoredScanResult result) {
        if (scans(id)) {
            Objects.requireNonNull(scan).progress(result);
        }
    }

    /** Shows why the regex scan could not start or failed. */
    public void storedScanFailed(long id, String error) {
        if (scans(id)) {
            Objects.requireNonNull(scan).failed(error);
        }
    }

    private boolean checksRecall(long id) {
        return recall != null && recallId == id && recall.running();
    }

    /** The job of recall check {@code id} has started. Returns the job to cancel if it was replaced or stopped. */
    public OptionalLong knnRecallStarted(long id, long jobId) {
        if (!checksRecall(id)) {
            return OptionalLong.of(jobId);
        }
        Objects.requireNonNull(recall).started(jobId);
        return OptionalLong.empty();
    }

    public void knnRecallProgress(long id, GetKnnRecallResult result) {
        if (checksRecall(id)) {
            Objects.requireNonNull(recall).progress(result);
        }
    }

    /** Shows why the recall check could not start or failed. */
    public void knnRecallFailed(long id, String error) {
        if (checksRecall(id)) {
            Objects.requireNonNull(recall).failed(error);
        }
    }

    /**
     * {@code r} in the KNN mode (ADR 0086): checks the recall of the line's target, or with a blank
     * line of {@value #RECALL_SAMPLE} sampled documents, with the k and filter of the mode, and stops
     * what runs. The check is of the approximate search, even while {@code e} is on.
     */
    public Optional<Request> startRecall() {
        Optional<IndexField> vectors = vectorField();
        if (vectors.isEmpty()) {
            return Optional.empty();
        }
        Optional<ClassicQuery> filter = knnFilterLine.isBlank() || field >= fields.size()
                ? Optional.empty()
                : Optional.of(classic(knnFilterLine, fields.get(field)));
        KnnQuery query;
        OptionalInt sample = OptionalInt.empty();
        if (line.isBlank()) {
            query = new KnnQuery(
                    vectors.get().name(), OptionalInt.empty(), Optional.empty(), OptionalInt.of(k), false, filter);
            sample = OptionalInt.of(RECALL_SAMPLE);
        } else {
            KnnSyntax.Target target;
            try {
                target = KnnSyntax.target(line, vectors.get().vectorEncoding().orElse(VectorEncoding.FLOAT32));
            } catch (IllegalArgumentException e) {
                List<Long> cancel = jobs();
                forgetHits();
                recall = null;
                lineError = e.getMessage();
                return cancel.isEmpty() ? Optional.empty() : Optional.of(new Request.Cancel(cancel));
            }
            query = new KnnQuery(
                    vectors.get().name(),
                    target instanceof KnnSyntax.Target.Doc doc ? OptionalInt.of(doc.docId()) : OptionalInt.empty(),
                    target instanceof KnnSyntax.Target.Vector vector ? Optional.of(vector.vector()) : Optional.empty(),
                    OptionalInt.of(k),
                    false,
                    filter);
        }
        lineError = null;
        StartKnnRecallParams params = new StartKnnRecallParams(query, sample);
        List<Long> cancel = jobs();
        if (running != null) {
            fail(running, CANCELLED);
        }
        recall = new KnnRecall(params);
        recallId = nextId++;
        focus = Focus.HITS;
        detailsScroll = 0;
        return Optional.of(new Request.Recall(recallId, params, cancel));
    }

    /**
     * Enter on the recall check's rows: a missed document opens on the documents screen, a sampled
     * target is searched for its nearest.
     */
    public Optional<Request> openRecallRow() {
        Optional<KnnRecallTarget> target = Objects.requireNonNull(recall).selectedTarget();
        if (target.isPresent() && target.get().docId().isPresent()) {
            line = Integer.toString(target.get().docId().getAsInt());
            binary = false;
            return submit();
        }
        return recall.selectedMiss().map(miss -> new Request.Document(miss.docId()));
    }

    /**
     * Selects the previous or next hit and shows its document, for {@code [}/{@code ]} on the
     * documents screen. Past the last hit, the next page is fetched first, if there is one.
     */
    public Optional<Request> step(boolean forward) {
        if (mode == Mode.REGEX) {
            if (scan == null) {
                return Optional.empty();
            }
            OptionalInt docId = scan.step(forward);
            return docId.isPresent() ? Optional.of(new Request.Document(docId.getAsInt())) : Optional.empty();
        }
        Optional<HitList> list = hitList();
        if (list.isEmpty()) {
            return Optional.empty();
        }
        int current = Math.max(selected, 0);
        int row = forward ? current + 1 : current - 1;
        if (row < 0) {
            return Optional.empty();
        }
        if (row < list.get().hits.size()) {
            selected = row;
            detailsScroll = 0;
            return selectedHit().map(hit -> new Request.Document(hit.docId()));
        }
        Optional<Request> request = nextPage();
        if (request.isPresent()) {
            stepPending = true;
        }
        return request;
    }

    /** {@code text} as a k: from 1 to {@link KnnQuery#MAX_K}, the nearest of those if out of range, {@link #k} if blank. */
    private int parseK(String text) {
        if (text.isBlank()) {
            return k;
        }
        try {
            return Math.clamp(Long.parseLong(text.strip()), 1, KnnQuery.MAX_K);
        } catch (NumberFormatException _) {
            // More digits than a long has.
            return KnnQuery.MAX_K;
        }
    }

    public Optional<Optional<Request>> toggleKnnExact() {
        if (mode == Mode.KNN) {
            knnExact = !knnExact;
            return Optional.of(resubmit());
        }
        return Optional.empty();
    }

    /** Whether the mode parses a query, with the parser's options and operator. */
    public boolean parses() {
        return mode == Mode.CLASSIC || mode == Mode.STANDARD || mode == Mode.KNN;
    }

    /** Steps to the next field, or the one before: of the doc values, the vectors or the query. */
    public Optional<Request> cycleField(boolean forward) {
        boolean knn = mode == Mode.KNN;
        if (mode == Mode.DOC_VALUES && !docValuesFields.isEmpty()) {
            docValuesField = step(docValuesField, docValuesFields.size(), forward);
            return resubmit();
        }
        if (knn && !vectorFields.isEmpty()) {
            vectorField = step(vectorField, vectorFields.size(), forward);
            Optional<Request> next = resubmit();
            if (next.isEmpty() && recall != null) {
                // A recall check belongs to its field: the next field doesn't show it.
                List<Long> cancel = jobs();
                recall = null;
                return cancel.isEmpty() ? Optional.empty() : Optional.of(new Request.Cancel(cancel));
            }
            return next;
        }
        boolean likes = mode == Mode.LIKE || mode == Mode.LIKE_TEXT;
        if (!fields.isEmpty() && !likes && mode != Mode.DOC_VALUES && !knn) {
            field = step(field, fields.size(), forward);
            return resubmit();
        }
        return Optional.empty();
    }

    /** The index after {@code index}, or before it, of {@code size}, round. */
    private static int step(int index, int size, boolean forward) {
        return forward ? (index + 1) % size : (index + size - 1) % size;
    }

    public Optional<Optional<Request>> nextNumberFormat() {
        if (mode == Mode.DOC_VALUES && numberField()) {
            number = nextNumber(number);
            return Optional.of(resubmit());
        }
        return Optional.empty();
    }

    public Optional<Optional<Request>> toggleHex() {
        if (mode == Mode.DOC_VALUES && !numberField()) {
            hex = !hex;
            return Optional.of(resubmit());
        }
        return Optional.empty();
    }

    public Optional<Optional<Request>> toggleOperator() {
        if (parses()) {
            operator = operator == QueryOperator.OR ? QueryOperator.AND : QueryOperator.OR;
            return Optional.of(resubmit());
        }
        return Optional.of(Optional.empty());
    }

    public Optional<Optional<Request>> cycleHighlights() {
        if (mode == Mode.DOC_VALUES || mode == Mode.KNN) {
            return Optional.empty();
        }
        highlights = switch (highlights) {
            case QUERY_FIELDS -> Highlights.ANY_FIELD;
            case ANY_FIELD -> Highlights.OFF;
            case OFF -> Highlights.QUERY_FIELDS;
        };
        return Optional.of(resubmit());
    }

    /** The next encoding {@code n} steps to, in the order of the documents screen's {@code x}. */
    public static DocValuesNumber nextNumber(DocValuesNumber number) {
        return switch (number) {
            case LONG -> DocValuesNumber.DOUBLE;
            case DOUBLE -> DocValuesNumber.SORTABLE_DOUBLE;
            case SORTABLE_DOUBLE -> DocValuesNumber.FLOAT;
            case FLOAT -> DocValuesNumber.SORTABLE_FLOAT;
            case SORTABLE_FLOAT -> DocValuesNumber.LONG;
        };
    }

    /** Whether hits may follow a page: it was full, the window is not used up, and the count says so. */
    public static boolean moreHits(boolean full, int fetched, long total, TotalHitsRelation relation) {
        return full
                && fetched < StartSearchParams.MAX_WINDOW
                && (relation == TotalHitsRelation.GREATER_THAN_OR_EQUAL_TO || fetched < total);
    }

    // What the frontend turns its input into.

    /** The query line. */
    public String line() {
        return line;
    }

    /** The query line as typed: a binary term in hex becomes text again. */
    public void typeLine(String text) {
        if (!text.equals(line)) {
            line = text;
            binary = false;
        }
    }

    /** The filter line of the KNN mode. */
    public String knnFilterLine() {
        return knnFilterLine;
    }

    public void setKnnFilterLine(String text) {
        knnFilterLine = text;
    }

    /** Takes the k as typed: from 1 to the most a KNN query takes; a blank one keeps the k. */
    public void applyK(String typed) {
        k = parseK(typed);
    }

    /** Selects hit {@code row}; then the next page, once the selection is on the last row and more may follow. */
    public Optional<Request> selectHit(int row) {
        if (row != selected) {
            selected = row;
            detailsScroll = 0;
        }
        return nextPage();
    }

    /** Switches to the next mode that the index has the features for. */
    public Optional<Request> cycleMode() {
        List<Mode> modes = modes();
        return switchMode(modes.get((modes.indexOf(mode) + 1) % modes.size()));
    }

    /** Switches between an exact and an approximate count, and searches again. */
    public Optional<Request> toggleExact() {
        exact = !exact;
        return resubmit();
    }

    /** Reverses the first sort level, and searches again. */
    public Optional<Request> reverseFirstSort() {
        scoring = scoring.withFirstLevelReversed();
        return resubmit();
    }

    /** Switches whether the regex scan ignores case, and scans again. */
    public Optional<Request> toggleCaseInsensitive() {
        caseInsensitive = !caseInsensitive;
        return resubmit();
    }

    /** Switches whether the regex scan reads deleted documents too, and scans again. */
    public Optional<Request> toggleIncludeDeleted() {
        includeDeleted = !includeDeleted;
        return resubmit();
    }

    /**
     * Takes the settings a popup applied: the parser's, More-Like-This's, the scoring's or the
     * fields per hit. A changed setting searches again.
     */
    public Optional<Request> apply(Object draft) {
        boolean changed = false;
        switch (draft) {
            case ParserSettings settings
            when !settings.equals(parser) -> {
                parser = settings;
                changed = true;
            }
            case LikeSettings settings
            when !settings.equals(like) -> {
                like = settings;
                changed = true;
            }
            case ScoringSettings settings
            when !settings.equals(scoring) -> {
                scoring = settings;
                changed = true;
            }
            case HitFields settings
            when !settings.equals(hitFields) -> {
                hitFields = settings;
                changed = true;
            }
            default -> {}
        }
        return changed ? resubmit() : Optional.empty();
    }

    /** Switches the focus between the hits and the details. */
    public void toggleFocus() {
        focus = focus == Focus.HITS ? Focus.DETAILS : Focus.HITS;
    }

    // What the frontend draws.

    public int maxDoc() {
        return maxDoc;
    }

    public Mode mode() {
        return mode;
    }

    /** The fields with postings, in field number order. */
    public List<String> fields() {
        return fields;
    }

    /** The default field of a classic query, or the field of a term query. */
    public int field() {
        return field;
    }

    public QueryOperator operator() {
        return operator;
    }

    public ParserSettings parser() {
        return parser;
    }

    public LikeSettings like() {
        return like;
    }

    public ScoringSettings scoring() {
        return scoring;
    }

    public HitFields hitFields() {
        return hitFields;
    }

    public AnalysisSettings analyzer() {
        return analyzer;
    }

    public boolean exact() {
        return exact;
    }

    public Highlights highlights() {
        return highlights;
    }

    /** The highlight that runs for {@code v}, or the one that failed; null otherwise. */
    public @Nullable Highlighting highlighting() {
        return highlighting;
    }

    public boolean caseInsensitive() {
        return caseInsensitive;
    }

    public boolean includeDeleted() {
        return includeDeleted;
    }

    /** The last recall check of the KNN mode, until the next search; null otherwise. */
    public @Nullable KnnRecall recall() {
        return recall;
    }

    /** The last regex scan, while the mode is the regex one; null otherwise. */
    public @Nullable StoredScan scan() {
        return scan;
    }

    /** Whether the line holds a binary term in hex. */
    public boolean binary() {
        return binary;
    }

    /** How the selected number field encodes its numbers. */
    public DocValuesNumber number() {
        return number;
    }

    public void setNumber(DocValuesNumber number) {
        this.number = number;
    }

    /** Whether the values of a doc values query on bytes are hex. */
    public boolean hex() {
        return hex;
    }

    /** How many nearest documents an approximate KNN query finds. */
    public int k() {
        return k;
    }

    public boolean knnExact() {
        return knnExact;
    }

    /** Why the doc values or KNN line could not be read, until the next search; or null. */
    public @Nullable String lineError() {
        return lineError;
    }

    /** The submitted search and what came of it; or null. */
    public @Nullable Submitted submitted() {
        return submitted;
    }

    /** The search job that runs in the backend; or null. */
    public @Nullable Running runningSearch() {
        return running;
    }

    /** The selected hit; -1 for none. */
    public int selected() {
        return selected;
    }

    public Focus focus() {
        return focus;
    }

    /** The first line of the details panel that is shown. */
    public int detailsScroll() {
        return detailsScroll;
    }

    public void setDetailsScroll(int detailsScroll) {
        this.detailsScroll = detailsScroll;
    }
}
