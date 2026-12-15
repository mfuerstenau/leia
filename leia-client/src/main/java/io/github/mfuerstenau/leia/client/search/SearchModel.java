package io.github.mfuerstenau.leia.client.search;

import io.github.mfuerstenau.leia.client.documents.DocumentsModel;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import io.github.mfuerstenau.leia.client.query.DocValuesSyntax;
import io.github.mfuerstenau.leia.client.query.HitFields;
import io.github.mfuerstenau.leia.client.query.KnnSyntax;
import io.github.mfuerstenau.leia.client.query.LikeSettings;
import io.github.mfuerstenau.leia.client.query.LikeSettings.LikeSource;
import io.github.mfuerstenau.leia.client.query.ParserSettings;
import io.github.mfuerstenau.leia.client.query.ScoringSettings;
import io.github.mfuerstenau.leia.client.session.ScrollAnchor;
import io.github.mfuerstenau.leia.client.values.ControlChars;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.analysis.Analyzer;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.search.SearchWhyNot;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.GetReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.StartReconstructParams;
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
import io.github.mfuerstenau.leia.protocol.search.GetQueryTermsParams;
import io.github.mfuerstenau.leia.protocol.search.GetQueryTermsResult;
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
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsResult;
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

    private static final Message CANCELLED = Messages.of("client-search-cancelled");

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
         * Ask for the leaves of the query that explanation {@code explainId} doesn't match (ADR 0162),
         * reported back with {@link #whyNotLeaves} or {@link #whyNotFailed}.
         */
        record WhyNotLeaves(long explainId, GetQueryTermsParams params) implements Request {}

        /**
         * Look up how many documents hold the terms of a field, for explanation {@code explainId},
         * reported back with {@link #whyNotDocFreqs} or {@link #whyNotDocFreqsFailed}.
         */
        record WhyNotDocFreqs(long explainId, GetTermDocFreqsParams params) implements Request {}

        /**
         * Start the rebuild of the explained document's terms in some fields, reported back with
         * {@link #whyNotRebuildStarted} or {@link #whyNotFailed}; its job with {@link
         * #whyNotRebuildProgress}.
         */
        record WhyNotRebuild(long explainId, StartReconstructParams params) implements Request {}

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
        Message error;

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
        public @Nullable Message error() {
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
        Message error;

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
        public @Nullable Message error() {
            return error;
        }

        /** The total hit count: exact, or a lower bound. */
        public Message total() {
            return Messages.of(
                    "client-search-total",
                    Arg.text("relation", relation == TotalHitsRelation.GREATER_THAN_OR_EQUAL_TO ? "at-least" : "exact"),
                    Arg.number("hits", totalHits));
        }
    }

    /** A submitted search and what came of it: null until the first page is in, then the hits or the error. */
    public static final class Submitted {
        /** The id of its list of hits, which a frontend keys its scroll on (ADR 0141 §2). */
        final long list;

        /** The first page's params; later pages differ only in their offset and limit. */
        final StartSearchParams params;

        @Nullable
        HitList hits;

        @Nullable
        Message error;

        Submitted(long list, StartSearchParams params) {
            this.list = list;
            this.params = params;
        }

        /** The id of its list of hits. */
        public long list() {
            return list;
        }

        public StartSearchParams params() {
            return params;
        }

        /** The hits, once the first page is in; or null. */
        public @Nullable HitList hits() {
            return hits;
        }

        /** Why the first page could not be fetched; or null. */
        public @Nullable Message error() {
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

    /** The explanation of one document for one query and similarity: the selected hit's, or one asked for by its id. */
    public static final class Explain {
        final long id;
        final StartExplainParams params;

        /** The selection when the document was asked for by its id (SE-10); null for the selected hit's. */
        final @Nullable Integer askedAt;

        /** Null until the backend has started the job. */
        @Nullable
        Long jobId;

        /** Null while the job runs. */
        @Nullable
        Explanation explanation;

        @Nullable
        Message error;

        /** Why the document doesn't match (ADR 0162), once an explanation that doesn't is in; or null. */
        @Nullable
        WhyNotCheck whyNot;

        Explain(long id, StartExplainParams params, @Nullable Integer askedAt) {
            this.id = id;
            this.params = params;
            this.askedAt = askedAt;
        }

        /** Whether the document was asked for by its id rather than explained as the selected hit. */
        public boolean asked() {
            return askedAt != null;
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
        public @Nullable Message error() {
            return error;
        }

        /** Why the document doesn't match, as the view shows it; or null. */
        public @Nullable SearchWhyNot whyNot() {
            return whyNot == null ? null : whyNot.view();
        }

        /** Stops the look for why it doesn't match: the job to cancel, if it runs. */
        Optional<Long> stopWhyNot() {
            return whyNot == null ? Optional.empty() : whyNot.cancel(CANCELLED);
        }
    }

    /** The fields with postings, in field number order. */
    private final List<String> fields;

    /** The index's fields, for the look for why a document doesn't match (ADR 0162). */
    private final List<IndexField> indexFields;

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
    private Analyzer analyzer = new AnalysisSettings().analyzer();

    /** How the analysis screen names {@link #analyzer}, in parts; none for the standard analyzer. */
    private List<Message> analyzerText = List.of();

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
    private @Nullable Message lineError;

    private @Nullable Submitted submitted;
    private @Nullable Running running;
    private @Nullable Explain explain;

    /** The explanation pinned for comparison (ADR 0161), finished; null without one. */
    private @Nullable Explain pinned;

    /** Whether the documents screen waits for the next page to step to its first hit. */
    private boolean stepPending;

    /** The selected hit; -1 for none. */
    private int selected = -1;

    /** Where the frontend scrolled the hits to (ADR 0153). */
    private final ScrollAnchor hitsAnchor = new ScrollAnchor();

    /** Where the frontend scrolled the regex scan's hits to (ADR 0153). */
    private final ScrollAnchor scanAnchor = new ScrollAnchor();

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
        this.indexFields = List.copyOf(indexFields);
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
        search.analyzerText = analyzerText;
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

    /** What the index can do (ADR 0044). */
    public Set<Feature> features() {
        return features;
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
        setAnalyzer(settings.analyzer(), settings.isStandard() ? List.of() : settings.parts());
    }

    /**
     * From now on, queries are analyzed with {@code analyzer}, which the analysis screen names {@code
     * text} in parts, none for the standard one; the shown hits stay as they are.
     */
    public void setAnalyzer(Analyzer analyzer, List<Message> text) {
        this.analyzer = analyzer;
        this.analyzerText = List.copyOf(text);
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

    /** The job of the look for why a document doesn't match, while it runs: its explanation id and job id. */
    public Optional<long[]> whyNotJob() {
        if (explain == null || explain.whyNot == null) {
            return Optional.empty();
        }
        long id = explain.id;
        return explain.whyNot.job().map(job -> new long[] {id, job});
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
        whyNotJob().ifPresent(job -> jobs.add(job[1]));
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
                || (explain != null && explain.whyNot != null && explain.whyNot.running())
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
        if (explain != null) {
            var _ = explain.stopWhyNot();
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
        private final @Nullable Message lineError;
        private final @Nullable Submitted submitted;
        private final @Nullable Running running;
        private final int selected;
        private final @Nullable Explain explain;
        private final @Nullable Explain pinned;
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
            this.explain = of.explain;
            this.pinned = of.pinned;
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
        explain = mark.explain;
        pinned = mark.pinned;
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
        if (explain != null) {
            var _ = explain.stopWhyNot();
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
        return submit();
    }

    /** Searches for documents like {@code docId}, as the documents screen asks for. */
    public Optional<Request> moreLikeThis(int docId) {
        mode = Mode.LIKE;
        line = Integer.toString(docId);
        binary = false;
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
                analyzer);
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
                                text, defaultField, operator, parser.options(), parser.pointFields(), analyzer),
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
                yield like.query(new LikeSource.Doc(docId), analyzer).map(q -> query(null, null, null, q, null));
            }
            case LIKE_TEXT ->
                like.query(new LikeSource.Text(text), analyzer).map(q -> query(null, null, null, q, null));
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
                lineError = Messages.of(e);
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
        pinned = null;
        highlighting = null;
        recall = null;
        stepPending = false;
        long id = nextId++;
        submitted = new Submitted(id, params);
        running = new Running(id, null, false, SEARCH_PAGE, 0);
        selected = -1;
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
        pinned = null;
        highlighting = null;
        stepPending = false;
        selected = -1;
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
        return nextPageAfter(Math.max(selected, 0));
    }

    /** The next page of hits, once row {@code row} is the last one fetched and more may follow. */
    private Optional<Request> nextPageAfter(int row) {
        if (running != null || submitted == null || submitted.hits == null) {
            return Optional.empty();
        }
        HitList list = submitted.hits;
        if (list.error != null || !list.more || row + 1 < list.hits.size()) {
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
    public void searchFailed(long searchId, Message error) {
        if (runs(searchId)) {
            fail(Objects.requireNonNull(running), error);
        }
    }

    private void fail(Running page, Message error) {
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
        return explain(hit.get().docId(), null);
    }

    /**
     * Explains document {@code docId} for the shown query, whether it is a hit or not (SE-10), unless
     * it is explained already; nothing without a search, and in the regex mode, which has no query. The
     * explanation is shown while the query and similarity stand and the selection stays where it is.
     */
    public Optional<Request> explainDocument(int docId) {
        if (submitted == null || mode == Mode.REGEX) {
            return Optional.empty();
        }
        return explain(docId, selected);
    }

    private Optional<Request> explain(int docId, @Nullable Integer askedAt) {
        Submitted shown = Objects.requireNonNull(submitted);
        StartExplainParams params = new StartExplainParams(shown.params.query(), shown.params.similarity(), docId);
        if (explain != null
                && explain.params.equals(params)
                && explain.error == null
                && Objects.equals(explain.askedAt, askedAt)) {
            return Optional.empty();
        }
        List<Long> cancel = new ArrayList<>();
        explainJob().ifPresent(job -> cancel.add(job[1]));
        if (explain != null) {
            explain.stopWhyNot().ifPresent(cancel::add);
        }
        explain = new Explain(nextId++, params, askedAt);
        return Optional.of(new Request.Explain(explain.id, params, cancel));
    }

    /** Where document {@code docId} is among the hits fetched, from 1; empty if it isn't among them. */
    public OptionalInt rankOf(int docId) {
        List<Hit> hits = hitList().map(list -> list.hits).orElse(List.of());
        for (int i = 0; i < hits.size(); i++) {
            if (hits.get(i).docId() == docId) {
                return OptionalInt.of(i + 1);
            }
        }
        return OptionalInt.empty();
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

    /**
     * The explanation's progress, or its outcome: for one that doesn't match, in a mode with terms,
     * the request for the query's leaves that starts the look for why (ADR 0162).
     */
    public Optional<Request> explainProgress(long explainId, GetExplainResult result) {
        if (!explains(explainId) || result.explanation().isEmpty()) {
            return Optional.empty();
        }
        Explain shown = Objects.requireNonNull(explain);
        Explanation explanation = result.explanation().get();
        shown.explanation = explanation;
        SearchQuery query = shown.params.query();
        boolean terms = query.classic().isPresent()
                || query.standard().isPresent()
                || query.term().isPresent();
        if (explanation.match() || !terms) {
            return Optional.empty();
        }
        shown.whyNot = new WhyNotCheck(shown.id, shown.params.docId(), indexFields, supports(Feature.RECONSTRUCT));
        return Optional.of(new Request.WhyNotLeaves(shown.id, new GetQueryTermsParams(query)));
    }

    /** The look of explanation {@code explainId}, if it is the shown one's. */
    private Optional<WhyNotCheck> whyNot(long explainId) {
        return explain != null && explain.id == explainId ? Optional.ofNullable(explain.whyNot) : Optional.empty();
    }

    /** The query's leaves are in: the lookups or the rebuild to ask for next. */
    public List<Request> whyNotLeaves(long explainId, GetQueryTermsResult result) {
        return whyNot(explainId).map(check -> check.leaves(result)).orElse(List.of());
    }

    /** How many documents hold a field's terms: the rebuild to ask for next, after the last field. */
    public List<Request> whyNotDocFreqs(long explainId, GetTermDocFreqsParams params, GetTermDocFreqsResult result) {
        return whyNot(explainId).map(check -> check.docFreqs(params, result)).orElse(List.of());
    }

    /** A field's lookup failed: the rebuild to ask for next, after the last field. */
    public List<Request> whyNotDocFreqsFailed(long explainId, GetTermDocFreqsParams params, Message error) {
        return whyNot(explainId)
                .map(check -> check.docFreqsFailed(params, error))
                .orElse(List.of());
    }

    /** The rebuild's job has started. Returns the job to cancel if the look was replaced or stopped. */
    public OptionalLong whyNotRebuildStarted(long explainId, long jobId) {
        return whyNot(explainId).map(check -> check.rebuildStarted(jobId)).orElse(OptionalLong.of(jobId));
    }

    /** The rebuild's progress, or its outcome: a cancel of a rebuild too large. */
    public List<Request> whyNotRebuildProgress(long explainId, GetReconstructResult result) {
        return whyNot(explainId).map(check -> check.rebuildProgress(result)).orElse(List.of());
    }

    /** A step of the look failed: the hints of what is known, with the error. */
    public void whyNotFailed(long explainId, Message error) {
        whyNot(explainId).ifPresent(check -> check.failed(error));
    }

    public void explainFailed(long explainId, Message error) {
        if (explains(explainId)) {
            Objects.requireNonNull(explain).error = error;
        }
    }

    /** How the hits are highlighted: absent while highlighting is off, and for queries without terms. */
    private Optional<HighlightOptions> highlightOptions() {
        if (highlights == Highlights.OFF || mode == Mode.DOC_VALUES || mode == Mode.KNN) {
            return Optional.empty();
        }
        return Optional.of(new HighlightOptions(HIGHLIGHT_PASSAGES, highlights == Highlights.QUERY_FIELDS, analyzer));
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
            done.error = Messages.of(
                    "client-search-no-match",
                    Arg.text("field", ControlChars.escape(highlighted)),
                    Arg.text("doc", String.valueOf(done.params.docId())));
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

    public void highlightFailed(long highlightId, Message error) {
        if (highlights(highlightId)) {
            Objects.requireNonNull(highlighting).error = error;
        }
    }

    /**
     * Pins the shown explanation for comparison once it is in (ADR 0161). If it is the pinned one, or
     * there is none to pin, unpins instead.
     */
    public void pinExplanation() {
        Explain shown = shownExplanation()
                .filter(candidate -> candidate.explanation != null)
                .orElse(null);
        pinned = shown == null || (pinned != null && pinned.params.equals(shown.params)) ? null : shown;
    }

    /** Unpins the pinned explanation. */
    public void unpinExplanation() {
        pinned = null;
    }

    /** The explanation pinned for comparison, which belongs to the search shown; or null. */
    public @Nullable Explain pinned() {
        return pinned;
    }

    /**
     * The pinned explanation compared with the one shown, once both are in and of different documents
     * (ADR 0161).
     */
    public Optional<ExplainComparison> comparison() {
        Explain shown = shownExplanation().orElse(null);
        if (pinned == null
                || pinned.explanation == null
                || shown == null
                || shown.explanation == null
                || shown.params.docId() == pinned.params.docId()) {
            return Optional.empty();
        }
        return Optional.of(ExplainComparison.of(pinned.explanation, shown.explanation));
    }

    /**
     * The explanation that belongs to the shown search and to the selected hit, or the one of a
     * document asked for while the selection stays where it was then (SE-10), if any.
     */
    public Optional<Explain> shownExplanation() {
        if (explain == null || submitted == null) {
            return Optional.empty();
        }
        boolean belongs = explain.askedAt != null
                ? explain.askedAt == selected
                : selectedHit().map(Hit::docId).orElse(-1) == explain.params.docId();
        boolean shows = belongs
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
    public void storedScanFailed(long id, Message error) {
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
    public void knnRecallFailed(long id, Message error) {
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
                lineError = Messages.of(e);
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
            return selectedHit().map(hit -> new Request.Document(hit.docId()));
        }
        Optional<Request> request = nextPage();
        if (request.isPresent()) {
            stepPending = true;
        }
        return request;
    }

    /** Whether hits may follow a page: it was full, the window is not used up, and the count says so. */
    public static boolean moreHits(boolean full, int fetched, long total, TotalHitsRelation relation) {
        return full
                && fetched < StartSearchParams.MAX_WINDOW
                && (relation == TotalHitsRelation.GREATER_THAN_OR_EQUAL_TO || fetched < total);
    }

    /**
     * Enter (ADR 0143): a row of the recall check in the KNN mode, or else the document of the
     * selection.
     */
    public Optional<Request> open() {
        if (mode == Mode.KNN && recall != null) {
            return openRecallRow();
        }
        OptionalInt docId = document();
        return docId.isPresent() ? Optional.of(new Request.Document(docId.getAsInt())) : Optional.empty();
    }

    /** The document of the selection, which {@code g d} shows: the regex scan's hit's, or else the hit's. */
    public OptionalInt document() {
        Optional<Integer> docId = mode == Mode.REGEX
                ? Optional.ofNullable(scan).flatMap(StoredScan::selected).map(StoredScanHit::docId)
                : selectedHit().map(Hit::docId);
        return docId.map(OptionalInt::of).orElse(OptionalInt.empty());
    }

    /**
     * {@code v}: the regex scan's hit with its matches at once, or else every match in the value of the
     * selected hit's first passage, found first (ADR 0042).
     */
    public Optional<Request> view() {
        if (mode == Mode.REGEX) {
            return Optional.ofNullable(scan)
                    .flatMap(StoredScan::selected)
                    .map(hit -> new Request.View(
                            hit.docId(), hit.field(), hit.valueIndex(), hit.spans(), hit.matchCount()));
        }
        return submitted == null ? Optional.empty() : viewSelected();
    }

    /**
     * Searches for {@code text}, as typed: a line other than the one shown is text, no binary term.
     * {@code filter} is the KNN mode's filter, and {@code newK} its k, clamped from 1 to the most a KNN
     * query takes; null keeps the k.
     */
    public Optional<Request> submit(String text, String filter, @Nullable Integer newK) {
        typeLine(text);
        knnFilterLine = filter;
        if (newK != null) {
            k = Math.clamp(newK, 1, KnnQuery.MAX_K);
        }
        return submit();
    }

    /** Switches to {@code next}, as {@link #switchMode} does; nothing if it is the mode already. */
    public Optional<Request> setMode(Mode next) {
        return next == mode ? Optional.empty() : switchMode(next);
    }

    /**
     * Chooses {@code name} as the field of the mode: a doc values field, a vector field, or one with
     * postings, and searches again. Empty if the mode has no such field, or none at all.
     */
    public Optional<Optional<Request>> setField(String name) {
        return switch (mode) {
            case LIKE, LIKE_TEXT, REGEX -> Optional.empty();
            case DOC_VALUES -> chooseDocValuesField(indexOf(docValuesFields, name));
            case KNN -> chooseVectorField(indexOf(vectorFields, name));
            default -> chooseField(fields.indexOf(name));
        };
    }

    private Optional<Optional<Request>> chooseField(int row) {
        if (row < 0) {
            return Optional.empty();
        }
        if (row == field) {
            return Optional.of(Optional.empty());
        }
        field = row;
        return Optional.of(resubmit());
    }

    private Optional<Optional<Request>> chooseDocValuesField(int row) {
        if (row < 0) {
            return Optional.empty();
        }
        if (row == docValuesField) {
            return Optional.of(Optional.empty());
        }
        docValuesField = row;
        return Optional.of(resubmit());
    }

    private Optional<Optional<Request>> chooseVectorField(int row) {
        if (row < 0) {
            return Optional.empty();
        }
        if (row == vectorField) {
            return Optional.of(Optional.empty());
        }
        vectorField = row;
        Optional<Request> next = resubmit();
        if (next.isEmpty() && recall != null) {
            // A recall check belongs to its field: the next field doesn't show it.
            List<Long> cancel = jobs();
            recall = null;
            return Optional.of(cancel.isEmpty() ? Optional.empty() : Optional.of(new Request.Cancel(cancel)));
        }
        return Optional.of(next);
    }

    private static int indexOf(List<IndexField> fields, String name) {
        for (int i = 0; i < fields.size(); i++) {
            if (fields.get(i).name().equals(name)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Sets the toggles to these values, and searches again if one changed. Without {@link
     * Feature#HIGHLIGHT}, the hits stay without highlights.
     */
    // The toggles of one screen, as one operation sets them (ADR 0143)
    @SuppressWarnings("java:S107")
    public Optional<Request> setOptions(
            QueryOperator newOperator,
            boolean newExact,
            Highlights newHighlights,
            boolean newCaseInsensitive,
            boolean newIncludeDeleted,
            boolean newKnnExact,
            DocValuesNumber newNumber,
            boolean newHex) {
        Highlights shown = supports(Feature.HIGHLIGHT) ? newHighlights : Highlights.OFF;
        boolean changed = newOperator != operator
                || newExact != exact
                || shown != highlights
                || newCaseInsensitive != caseInsensitive
                || newIncludeDeleted != includeDeleted
                || newKnnExact != knnExact
                || newNumber != number
                || newHex != hex;
        operator = newOperator;
        exact = newExact;
        highlights = shown;
        caseInsensitive = newCaseInsensitive;
        includeDeleted = newIncludeDeleted;
        knnExact = newKnnExact;
        number = newNumber;
        hex = newHex;
        return changed ? resubmit() : Optional.empty();
    }

    /** Selects the regex scan's hit {@code row}, or the nearest there is. */
    public void selectScanRow(int row) {
        if (scan != null && !scan.hits().isEmpty()) {
            scan.select(Math.clamp(row, 0, scan.hits().size() - 1));
        }
    }

    /**
     * The next page of hits, for a sort that loads them whole (ADR 0170); empty once they are all
     * fetched, as far as a search goes, a page failed, or one is on its way.
     */
    public Optional<Request> nextHitsPage() {
        return hitList().map(list -> nextPageAfter(list.hits.size() - 1)).orElse(Optional.empty());
    }

    /**
     * The frontend shows the hits up to row {@code row}, or the nearest there is (ADR 0153): their
     * window is around that row until the selection moves, and the next page comes once the last hit
     * fetched is shown. The selection stays.
     */
    public Optional<Request> scrollHits(int row) {
        Optional<HitList> list = hitList();
        if (submitted == null || list.isEmpty() || list.get().hits.isEmpty()) {
            return Optional.empty();
        }
        int shown = Math.clamp(row, 0, list.get().hits.size() - 1);
        hitsAnchor.scrolled(submitted.list, selected, shown);
        return nextPageAfter(shown);
    }

    /** The frontend shows the regex scan's hits up to row {@code row}, or the nearest there is (ADR 0153). */
    public void scrollScan(int row) {
        if (scan != null && !scan.hits().isEmpty()) {
            scanAnchor.scrolled(
                    scanId, scan.selectedRow(), Math.clamp(row, 0, scan.hits().size() - 1));
        }
    }

    /** The row the window of the hits is around: the one scrolled to, else the selection. */
    public int hitsCentre() {
        return submitted == null ? selected : hitsAnchor.centre(submitted.list, selected);
    }

    /** The row the window of the regex scan's hits is around: the one scrolled to, else the selection. */
    public int scanCentre() {
        return scan == null ? -1 : scanAnchor.centre(scanId, scan.selectedRow());
    }

    /** Selects the recall check's row {@code row}, or the nearest there is. */
    public void selectRecallRow(int row) {
        if (recall != null && recall.rowCount() > 0) {
            recall.select(Math.clamp(row, 0, recall.rowCount() - 1));
        }
    }

    /** The id of the regex scan's list of hits, which a frontend keys its scroll on (ADR 0141 §2). */
    public long scanId() {
        return scanId;
    }

    /** The fields with doc values, in field number order. */
    public List<IndexField> docValuesFields() {
        return docValuesFields;
    }

    /** The fields with KNN vectors, in field number order. */
    public List<IndexField> vectorFields() {
        return vectorFields;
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

    /** Selects hit {@code row}; then the next page, once the selection is on the last row and more may follow. */
    public Optional<Request> selectHit(int row) {
        selected = row;
        return nextPage();
    }

    /** Reverses the first sort level, and searches again. */
    public Optional<Request> reverseFirstSort() {
        scoring = scoring.withFirstLevelReversed();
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

    /** The analyzer queries are analyzed with. */
    public Analyzer analyzer() {
        return analyzer;
    }

    /** How the analysis screen names the analyzer, in parts; none for the standard one. */
    public List<Message> analyzerText() {
        return analyzerText;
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
    public @Nullable Message lineError() {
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
}
