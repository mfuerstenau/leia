package io.github.mfuerstenau.leia.client.search;

import io.github.mfuerstenau.leia.client.documents.DocumentsSession;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.jobs.JobPoller;
import io.github.mfuerstenau.leia.client.jobs.PollCadence;
import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import io.github.mfuerstenau.leia.client.query.HitFields;
import io.github.mfuerstenau.leia.client.query.LikeSettings;
import io.github.mfuerstenau.leia.client.query.ParserSettings;
import io.github.mfuerstenau.leia.client.query.ScoringSettings;
import io.github.mfuerstenau.leia.client.search.SearchModel.Highlights;
import io.github.mfuerstenau.leia.client.search.SearchModel.Mode;
import io.github.mfuerstenau.leia.client.search.SearchModel.Request;
import io.github.mfuerstenau.leia.client.session.Failures;
import io.github.mfuerstenau.leia.client.session.Scheduler;
import io.github.mfuerstenau.leia.client.session.ScreenSession;
import io.github.mfuerstenau.leia.client.session.ViewVersion;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHandOff;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHandOffKind;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHighlights;
import io.github.mfuerstenau.leia.protocol.app.search.SearchLike;
import io.github.mfuerstenau.leia.protocol.app.search.SearchList;
import io.github.mfuerstenau.leia.protocol.app.search.SearchMode;
import io.github.mfuerstenau.leia.protocol.app.search.SearchParser;
import io.github.mfuerstenau.leia.protocol.app.search.SearchPoint;
import io.github.mfuerstenau.leia.protocol.app.search.SearchScoring;
import io.github.mfuerstenau.leia.protocol.app.search.SearchView;
import io.github.mfuerstenau.leia.protocol.app.search.StartSearchScreenParams;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.search.GetStoredScanParams;
import io.github.mfuerstenau.leia.protocol.search.QueryOperator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.LongFunction;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The search screen's session (ADR 0140, ADR 0143): holds a {@link SearchModel}, performs its
 * searches, explanations, highlights, regex scans and recall checks on the server, polls them at
 * {@link PollCadence}'s pace, and hands out the model's state as a {@link SearchView}. An operation
 * answers the view it made; a reply or poll that changed the view is notified through its {@link
 * ViewVersion}. What the screen hands to the documents screen, a document, a value or a filter, is in
 * the view with a serial; the frontend shows it, since that screen is its own. It keeps the marks of
 * ADR 0054 under the frontend's ids.
 *
 * <p>Not thread-safe: everything runs on the client's thread, which {@code clientThread} and {@code
 * scheduler} run the replies and the polls on.
 */
public final class SearchSession implements ScreenSession {

    private static final Logger LOG = Logger.getLogger(SearchSession.class.getName());

    /** How many marks a session keeps; an older one is forgotten. */
    public static final int MAX_MARKS = 64;

    /** A job to poll, with the id of what the model knows it as. */
    private sealed interface Poll {
        record Search(long searchId, long jobId) implements Poll {}

        record Explain(long explainId, long jobId) implements Poll {}

        record WhyNot(long explainId, long jobId) implements Poll {}

        record Highlight(long highlightId, long jobId) implements Poll {}

        record Scan(long scanId, long jobId) implements Poll {}

        record Recall(long recallId, long jobId) implements Poll {}
    }

    private final long id;
    private final Backend server;
    private final Executor clientThread;
    private final Scheduler scheduler;
    private final ViewVersion version;
    private final JobPoller<Poll> poller = new JobPoller<>();
    private final int window;

    private SearchModel model;

    /** The fields of the index, without their term statistics: a reopen with others starts the settings over. */
    private List<IndexField> schema;

    /** The marks by the frontend's ids, the oldest first. */
    private final Map<Long, SearchModel.Mark> marks = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, SearchModel.Mark> eldest) {
            return size() > MAX_MARKS;
        }
    };

    /** What the screen handed to the documents screen last; or null. */
    private @Nullable SearchHandOff handOff;

    private long nextSerial = 1;

    /** What the view showed last, without its version. */
    private @Nullable SearchView shown;

    private boolean ticking;
    private boolean closed;

    /**
     * The search screen of an index with these statistics, which can do {@code features}.
     *
     * @param id the session's id
     * @param server the server's backend, which the jobs go to
     * @param clientThread runs the replies of the server's calls on the client's thread
     * @param scheduler runs the polls on the client's thread
     * @param sink where the changes are notified
     * @param window how many hits before and after the selected one the view carries (ADR 0141)
     */
    public SearchSession(
            long id,
            Backend server,
            Executor clientThread,
            Scheduler scheduler,
            NotificationSink sink,
            GetIndexStatsResult stats,
            Set<Feature> features,
            int window) {
        this.id = id;
        this.server = server;
        this.clientThread = clientThread;
        this.scheduler = scheduler;
        this.version = new ViewVersion(id, sink);
        this.window = window;
        this.model = new SearchModel(stats.fields(), stats.maxDoc()).withFeatures(features);
        this.schema = schema(stats.fields());
    }

    /** @throws RpcException {@code INVALID_PARAMS} unless {@code window} is from 1 to {@code MAX_WINDOW} */
    public static void checkWindow(int window) throws RpcException {
        if (window < 1 || window > StartSearchScreenParams.MAX_WINDOW) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "window must be from 1 to " + StartSearchScreenParams.MAX_WINDOW + ", not " + window);
        }
    }

    /** The fields without their term statistics, which a commit changes without changing the schema. */
    private static List<IndexField> schema(List<IndexField> fields) {
        return fields.stream()
                .map(field -> new IndexField(
                        field.name(),
                        field.number(),
                        field.indexOptions(),
                        field.hasNorms(),
                        field.hasPayloads(),
                        field.hasTermVectors(),
                        field.docValuesType(),
                        field.pointDimensionCount(),
                        field.pointNumBytes(),
                        field.vectorDimension(),
                        field.vectorEncoding(),
                        field.vectorSimilarity(),
                        Optional.empty()))
                .toList();
    }

    @Override
    public long id() {
        return id;
    }

    /** The mode the query line is read in. */
    public SearchMode mode() {
        return SearchViews.mode(model.mode());
    }

    /** The first view. */
    public SearchView start() {
        return answer();
    }

    /** The view now, which the frontend takes: the next change is notified again. */
    public SearchView view() {
        return answer();
    }

    /** Searches for the lines as typed; {@code k} null keeps the k (ADR 0143). */
    public SearchView submit(String line, String knnFilter, @Nullable Integer k) {
        model.submit(line, knnFilter, k).ifPresent(this::perform);
        return answer();
    }

    /**
     * Switches the mode, and searches again if the line is a query in it.
     *
     * @throws RpcException {@code NOT_SUPPORTED} for a mode the index lacks the features for
     */
    public SearchView setMode(SearchMode mode) throws RpcException {
        Mode next = SearchViews.mode(mode);
        if (!model.modes().contains(next)) {
            throw new RpcException(ErrorCode.NOT_SUPPORTED, "The index's runtime cannot search in mode " + mode);
        }
        model.setMode(next).ifPresent(this::perform);
        return answer();
    }

    /**
     * Chooses the field of the mode shown, and searches again.
     *
     * @throws RpcException {@code FIELD_NOT_FOUND} for a field the mode can't search
     */
    public SearchView setField(String field) throws RpcException {
        model.setField(field)
                .orElseThrow(() -> new RpcException(
                        ErrorCode.FIELD_NOT_FOUND, "Mode " + model.mode() + " cannot search field " + field))
                .ifPresent(this::perform);
        return answer();
    }

    /** Sets the toggles, and searches again if one changed. */
    // The toggles of one screen, as one operation sets them (ADR 0143)
    @SuppressWarnings("java:S107")
    public SearchView setOptions(
            QueryOperator operator,
            boolean exactCount,
            SearchHighlights highlights,
            boolean caseInsensitive,
            boolean includeDeleted,
            boolean knnExact,
            DocValuesNumber number,
            boolean hex) {
        model.setOptions(
                        operator,
                        exactCount,
                        Highlights.valueOf(highlights.name()),
                        caseInsensitive,
                        includeDeleted,
                        knnExact,
                        number,
                        hex)
                .ifPresent(this::perform);
        return answer();
    }

    /**
     * Sets the query parser's options, and searches again if they changed.
     *
     * @throws RpcException {@code INVALID_PARAMS} for point fields other than the index's
     */
    public SearchView setParser(SearchParser parser) throws RpcException {
        ParserSettings current = model.parser();
        if (!pointFields(parser.points()).equals(pointFields(current.toRecord().points()))) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "The point fields must be the index's: "
                            + current.pointsText().stream()
                                    .map(Messages::english)
                                    .collect(Collectors.joining(" · ")));
        }
        model.apply(ParserSettings.of(parser, current.dateFields())).ifPresent(this::perform);
        return answer();
    }

    /** The fields and bytes of {@code points}, without their types. */
    private static List<String> pointFields(List<SearchPoint> points) {
        return points.stream().map(point -> point.field() + "/" + point.bytes()).toList();
    }

    /**
     * Sets the similarity and the sort, and searches again if they changed.
     *
     * @throws RpcException {@code INVALID_PARAMS} for more than two sort levels, {@code
     *     FIELD_NOT_FOUND} for a field that can't sort
     */
    public SearchView setScoring(SearchScoring scoring) throws RpcException {
        if (scoring.levels().size() > ScoringSettings.MAX_LEVELS) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "At most " + ScoringSettings.MAX_LEVELS + " sort levels, not "
                            + scoring.levels().size());
        }
        ScoringSettings settings;
        try {
            settings = ScoringSettings.of(scoring, model.scoring().fields());
        } catch (IllegalArgumentException e) {
            throw new RpcException(ErrorCode.FIELD_NOT_FOUND, String.valueOf(e.getMessage()));
        }
        model.apply(settings).ifPresent(this::perform);
        return answer();
    }

    /** Reverses the first sort level, or sorts by the worst score first, and searches again. */
    public SearchView reverseSort() {
        model.reverseFirstSort().ifPresent(this::perform);
        return answer();
    }

    /**
     * Sets the More-Like-This settings, and searches again if they changed.
     *
     * @throws RpcException {@code FIELD_NOT_FOUND} for a field it can't take terms from
     */
    public SearchView setLike(SearchLike like) throws RpcException {
        LikeSettings settings;
        try {
            settings = LikeSettings.of(like, model.like().names());
        } catch (IllegalArgumentException e) {
            throw new RpcException(ErrorCode.FIELD_NOT_FOUND, String.valueOf(e.getMessage()));
        }
        model.apply(settings).ifPresent(this::perform);
        return answer();
    }

    /**
     * Chooses the stored fields the hits show, and searches again if they changed.
     *
     * @throws RpcException {@code FIELD_NOT_FOUND} for a field the hits can't show
     */
    public SearchView setHitFields(List<String> shown) throws RpcException {
        HitFields fields;
        try {
            fields = model.hitFields().withShown(shown);
        } catch (IllegalArgumentException e) {
            throw new RpcException(ErrorCode.FIELD_NOT_FOUND, String.valueOf(e.getMessage()));
        }
        model.apply(fields).ifPresent(this::perform);
        return answer();
    }

    /** Analyzes the queries with the client's analysis {@code settings} (ADR 0144 §3), before the first view. */
    public SearchSession analyzing(AnalysisSettings settings) {
        model.setAnalyzer(settings);
        return this;
    }

    /**
     * The client's analysis changed (ADR 0144 §3): queries are analyzed with {@code settings} from now
     * on, and the hits shown stay as they are; a new version, notified.
     */
    public void analysisChanged(AnalysisSettings settings) {
        model.setAnalyzer(settings);
        changed();
    }

    /** Offers only {@code stored} as the fields per hit (ADR 0113). */
    public SearchView setStoredFields(List<String> stored) {
        model.storedFieldsKnown(stored);
        return answer();
    }

    /** Selects a row of {@code list}, or the nearest there is; on the last hit, fetches the next page. */
    public SearchView selectRow(SearchList list, int row) {
        switch (list) {
            case HITS -> {
                int size = model.hitList().map(hits -> hits.hits().size()).orElse(0);
                if (size > 0) {
                    model.selectHit(Math.clamp(row, 0, size - 1)).ifPresent(this::perform);
                }
            }
            case SCAN -> model.selectScanRow(row);
            case RECALL -> model.selectRecallRow(row);
        }
        return answer();
    }

    /**
     * The frontend shows the rows of {@code list} up to row {@code row} (ADR 0153): the window is around
     * it, and the next page of hits is fetched once the last one fetched is shown; the selection stays.
     * The recall check's rows come whole.
     */
    public SearchView scroll(SearchList list, int row) {
        switch (list) {
            case HITS -> model.scrollHits(row).ifPresent(this::perform);
            case SCAN -> model.scrollScan(row);
            case RECALL -> {
                // Whole: nothing to move.
            }
        }
        return answer();
    }

    /** Enter: hands the selection's document over, or searches for a recall check target's nearest. */
    public SearchView open() {
        model.open().ifPresent(this::perform);
        return answer();
    }

    /** Selects the previous or next hit, and hands its document over (ADR 0143 §6). */
    public SearchView step(boolean forward) {
        model.step(forward).ifPresent(this::perform);
        return answer();
    }

    /** Explains the selected hit, unless it is explained already. */
    public SearchView explain() {
        model.explainSelected().ifPresent(this::perform);
        return answer();
    }

    /** Pins the shown explanation for comparison, or unpins it (ADR 0161). */
    public SearchView pinExplain() {
        model.pinExplanation();
        return answer();
    }

    /** Unpins the pinned explanation (ADR 0161). */
    public SearchView unpinExplain() {
        model.unpinExplanation();
        return answer();
    }

    /**
     * Explains document {@code docId} for the search shown, a hit or not (SE-10), unless it is explained
     * already.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a document out of range
     */
    public SearchView explainDocument(int docId) throws RpcException {
        DocumentsSession.checkDocument(docId, model.maxDoc());
        model.explainDocument(docId).ifPresent(this::perform);
        return answer();
    }

    /** {@code v}: finds every match in the selected hit's value, then hands it over. */
    public SearchView viewHit() {
        model.view().ifPresent(this::perform);
        return answer();
    }

    /**
     * Checks the recall of the KNN mode's approximate search (ADR 0086).
     *
     * @throws RpcException {@code NOT_SUPPORTED} outside the KNN mode
     */
    public SearchView checkRecall() throws RpcException {
        if (model.mode() != Mode.KNN) {
            throw new RpcException(ErrorCode.NOT_SUPPORTED, "The recall check is the KNN mode's");
        }
        model.startRecall().ifPresent(this::perform);
        return answer();
    }

    /** Hands the documents that match over as a filter (ADR 0031, ADR 0032). */
    public SearchView filter(boolean withDeleted) {
        model.filter(withDeleted).ifPresent(this::perform);
        return answer();
    }

    /** Stops what runs. */
    public SearchView cancel() {
        model.cancel().forEach(this::cancelJob);
        return answer();
    }

    /**
     * Searches for exactly {@code term} of {@code field}.
     *
     * @throws RpcException {@code FIELD_NOT_FOUND} for a field without postings
     */
    public SearchView searchTerm(String field, BytesValue term) throws RpcException {
        if (!model.fields().contains(field)) {
            throw new RpcException(ErrorCode.FIELD_NOT_FOUND, "Field " + field + " has no postings");
        }
        model.termQuery(field, term).ifPresent(this::perform);
        return answer();
    }

    /**
     * Searches for documents like {@code docId}.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a document out of range
     */
    public SearchView searchLike(int docId) throws RpcException {
        DocumentsSession.checkDocument(docId, model.maxDoc());
        model.moreLikeThis(docId).ifPresent(this::perform);
        return answer();
    }

    /**
     * Searches the doc values of {@code field} for {@code values}.
     *
     * @throws RpcException {@code FIELD_NOT_FOUND} for a field without doc values
     */
    public SearchView searchDocValues(String field, DocValuesNumber number, boolean hex, List<String> values)
            throws RpcException {
        if (model.docValuesFields().stream().noneMatch(f -> f.name().equals(field))) {
            throw new RpcException(ErrorCode.FIELD_NOT_FOUND, "Field " + field + " has no doc values");
        }
        model.docValuesQuery(field, number, hex, values).ifPresent(this::perform);
        return answer();
    }

    /**
     * Searches for the documents whose vectors of {@code field} are nearest to {@code docId}'s.
     *
     * @throws RpcException {@code FIELD_NOT_FOUND} for a field without vectors, {@code INVALID_PARAMS}
     *     for a document out of range
     */
    public SearchView searchNearest(String field, int docId) throws RpcException {
        if (model.vectorFields().stream().noneMatch(f -> f.name().equals(field))) {
            throw new RpcException(ErrorCode.FIELD_NOT_FOUND, "Field " + field + " has no KNN vectors");
        }
        DocumentsSession.checkDocument(docId, model.maxDoc());
        model.knnQuery(field, docId).ifPresent(this::perform);
        return answer();
    }

    /** Keeps where the screen is under {@code mark} (ADR 0054, ADR 0141). */
    public SearchView mark(long mark) {
        marks.remove(mark);
        marks.put(mark, model.mark());
        return answer();
    }

    /** Shows the screen as {@code mark} left it, and stops the newer search's jobs; nothing for an unknown one. */
    public SearchView restore(long mark) {
        SearchModel.Mark kept = marks.get(mark);
        if (kept != null) {
            model.restore(kept).ifPresent(this::perform);
        }
        return answer();
    }

    /** The index was reopened with these statistics, and can do what it could. */
    @Override
    public void reopened(GetIndexStatsResult stats) {
        reopened(stats, model.features());
    }

    /**
     * The index was reopened (ADR 0019): the same query line and settings, the latter only if the
     * fields are the same, without hits; the server stopped the jobs, and the marks end.
     */
    @Override
    public void reopened(GetIndexStatsResult stats, Set<Feature> features) {
        List<IndexField> next = schema(stats.fields());
        model = model.reopened(stats.fields(), stats.maxDoc(), next.equals(schema))
                .withFeatures(features);
        schema = next;
        marks.clear();
        changed();
    }

    /** Closes the session at the frontend's asking: stops its jobs, and notifies nothing. */
    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        model.cancel().forEach(this::cancelJob);
    }

    /** The session ended because the index was closed or another opened, whose server stopped its jobs: says so. */
    @Override
    public void ended() {
        closed = true;
        version.closed();
    }

    /** The view, as an operation's answer: a new version if it changed, handed out. */
    private SearchView answer() {
        SearchView content = content();
        if (!content.equals(shown)) {
            shown = content;
            version.next();
        }
        version.handedOut();
        watch();
        return SearchViews.of(model, id, version.version(), window, handOff);
    }

    /** After the session's own work: a new version, notified, if the view changed. */
    private void changed() {
        if (closed) {
            return;
        }
        SearchView content = content();
        if (!content.equals(shown)) {
            shown = content;
            version.changed();
        }
        watch();
    }

    private SearchView content() {
        return SearchViews.of(model, id, 0, window, handOff);
    }

    /** Performs what the model asks of the server, or hands it to the documents screen through the view. */
    private void perform(Request request) {
        switch (request) {
            case Request.Start start -> {
                start.cancel().forEach(this::cancelJob);
                started(
                        server.call(Methods.START_SEARCH, start.params()),
                        jobId -> model.searchStarted(start.searchId(), jobId),
                        error -> model.searchFailed(start.searchId(), error));
            }
            case Request.Explain explain -> {
                explain.cancel().forEach(this::cancelJob);
                started(
                        server.call(Methods.START_EXPLAIN, explain.params()),
                        jobId -> model.explainStarted(explain.explainId(), jobId),
                        error -> model.explainFailed(explain.explainId(), error));
            }
            case Request.WhyNotLeaves leaves ->
                replied(server.call(Methods.GET_QUERY_TERMS, leaves.params()), (result, error) -> {
                    if (closed) {
                        return;
                    }
                    if (result != null) {
                        model.whyNotLeaves(leaves.explainId(), result).forEach(this::perform);
                    } else {
                        model.whyNotFailed(leaves.explainId(), message(error));
                    }
                    changed();
                });
            case Request.WhyNotDocFreqs lookup ->
                replied(server.call(Methods.GET_TERM_DOC_FREQS, lookup.params()), (result, error) -> {
                    if (closed) {
                        return;
                    }
                    (result != null
                                    ? model.whyNotDocFreqs(lookup.explainId(), lookup.params(), result)
                                    : model.whyNotDocFreqsFailed(lookup.explainId(), lookup.params(), message(error)))
                            .forEach(this::perform);
                    changed();
                });
            case Request.WhyNotRebuild rebuild ->
                started(
                        server.call(Methods.START_RECONSTRUCT, rebuild.params()),
                        jobId -> model.whyNotRebuildStarted(rebuild.explainId(), jobId),
                        error -> model.whyNotFailed(rebuild.explainId(), error));
            case Request.Highlight highlight -> {
                highlight.cancel().forEach(this::cancelJob);
                started(
                        server.call(Methods.START_HIGHLIGHT, highlight.params()),
                        jobId -> model.highlightStarted(highlight.highlightId(), jobId),
                        error -> model.highlightFailed(highlight.highlightId(), error));
            }
            case Request.StoredScan scan -> {
                scan.cancel().forEach(this::cancelJob);
                started(
                        server.call(Methods.START_STORED_SCAN, scan.params()),
                        jobId -> model.storedScanStarted(scan.scanId(), jobId),
                        error -> model.storedScanFailed(scan.scanId(), error));
            }
            case Request.Recall recall -> {
                recall.cancel().forEach(this::cancelJob);
                started(
                        server.call(Methods.START_KNN_RECALL, recall.params()),
                        jobId -> model.knnRecallStarted(recall.recallId(), jobId),
                        error -> model.knnRecallFailed(recall.recallId(), error));
            }
            case Request.Cancel cancel -> cancel.jobs().forEach(this::cancelJob);
            case Request.Document document ->
                handOff = new SearchHandOff(
                        nextSerial++,
                        SearchHandOffKind.DOCUMENT,
                        document.docId(),
                        SearchViews.matches(model),
                        Optional.empty(),
                        OptionalInt.empty(),
                        List.of(),
                        OptionalInt.empty(),
                        Optional.empty(),
                        Optional.empty());
            case Request.View view ->
                handOff = new SearchHandOff(
                        nextSerial++,
                        SearchHandOffKind.VIEW,
                        view.docId(),
                        SearchViews.matches(model),
                        Optional.of(view.field()),
                        OptionalInt.of(view.index()),
                        view.spans(),
                        OptionalInt.of(view.matchCount()),
                        Optional.empty(),
                        Optional.empty());
            case Request.Filter filter ->
                handOff = new SearchHandOff(
                        nextSerial++,
                        SearchHandOffKind.FILTER,
                        filter.startDoc(),
                        Optional.empty(),
                        Optional.empty(),
                        OptionalInt.empty(),
                        List.of(),
                        OptionalInt.empty(),
                        Optional.of(filter.params()),
                        Optional.of(filter.label()));
            case Request.Unsupported unsupported -> LOG.fine(() -> "Not the session's: " + unsupported);
        }
    }

    /**
     * Reports the start of a job to the model, which answers the job to cancel if what it started was
     * replaced or stopped meanwhile; a job that starts after the close is cancelled.
     */
    private void started(
            CompletableFuture<JobStarted> call, LongFunction<OptionalLong> started, Consumer<Message> failed) {
        replied(call, (job, error) -> {
            if (closed) {
                if (job != null) {
                    cancelJob(job.jobId());
                }
                return;
            }
            if (job != null) {
                started.apply(job.jobId()).ifPresent(this::cancelJob);
            } else {
                failed.accept(message(error));
            }
            changed();
        });
    }

    private void cancelJob(long jobId) {
        replied(server.call(Methods.CANCEL_JOB, new JobParams(jobId)), (_, error) -> {
            if (error != null) {
                LOG.log(Level.FINE, error, () -> "Cannot cancel job " + jobId);
            }
        });
    }

    /** Runs {@code reply} with the outcome of {@code call} on the client's thread. */
    private <R> void replied(CompletableFuture<R> call, BiConsumer<@Nullable R, @Nullable Throwable> reply) {
        // The reply handles the failure itself.
        var _ = call.whenCompleteAsync(reply, clientThread);
    }

    /** How a failure shows in the view. */
    private static Message message(@Nullable Throwable error) {
        return Failures.of(error, "A search");
    }

    /** The jobs to poll now. */
    private List<Poll> polls() {
        if (closed) {
            return List.of();
        }
        List<Poll> polls = new ArrayList<>();
        model.searchJob().ifPresent(job -> polls.add(new Poll.Search(job[0], job[1])));
        model.explainJob().ifPresent(job -> polls.add(new Poll.Explain(job[0], job[1])));
        model.whyNotJob().ifPresent(job -> polls.add(new Poll.WhyNot(job[0], job[1])));
        model.highlightJob().ifPresent(job -> polls.add(new Poll.Highlight(job[0], job[1])));
        model.storedScanJob().ifPresent(job -> polls.add(new Poll.Scan(job[0], job[1])));
        model.knnRecallJob().ifPresent(job -> polls.add(new Poll.Recall(job[0], job[1])));
        return polls;
    }

    /** After each event: a new round of first polls if the jobs changed, and the tick after them. */
    private void watch() {
        if (poller.watch(polls())) {
            scheduleFirstPoll();
        }
    }

    private void scheduleFirstPoll() {
        if (!poller.firstPollsLeft()) {
            scheduleTick();
            return;
        }
        long round = poller.round();
        scheduler.after(PollCadence.FIRST_INTERVAL, () -> {
            if (!closed && poller.firstPollDue(round)) {
                poll();
                scheduleFirstPoll();
            }
        });
    }

    /** Polls every {@link PollCadence#INTERVAL} while there are jobs, outside a round of first polls. */
    private void scheduleTick() {
        if (ticking || polls().isEmpty()) {
            return;
        }
        ticking = true;
        scheduler.after(PollCadence.INTERVAL, () -> {
            ticking = false;
            if (closed) {
                return;
            }
            if (!poller.firstPollsLeft()) {
                poll();
            }
            scheduleTick();
        });
    }

    private void poll() {
        for (Poll poll : polls()) {
            if (!poller.send(poll)) {
                continue;
            }
            switch (poll) {
                case Poll.Search search ->
                    polled(
                            poll,
                            server.call(Methods.GET_SEARCH, new JobParams(search.jobId())),
                            result -> model.searchProgress(search.searchId(), result)
                                    .ifPresent(this::perform),
                            error -> model.searchFailed(search.searchId(), error));
                case Poll.Explain explain ->
                    polled(
                            poll,
                            server.call(Methods.GET_EXPLAIN, new JobParams(explain.jobId())),
                            result -> model.explainProgress(explain.explainId(), result)
                                    .ifPresent(this::perform),
                            error -> model.explainFailed(explain.explainId(), error));
                case Poll.WhyNot whyNot ->
                    polled(
                            poll,
                            server.call(Methods.GET_RECONSTRUCT, new JobParams(whyNot.jobId())),
                            result -> model.whyNotRebuildProgress(whyNot.explainId(), result)
                                    .forEach(this::perform),
                            error -> model.whyNotFailed(whyNot.explainId(), error));
                case Poll.Highlight highlight ->
                    polled(
                            poll,
                            server.call(Methods.GET_HIGHLIGHT, new JobParams(highlight.jobId())),
                            result -> model.highlightProgress(highlight.highlightId(), result)
                                    .ifPresent(this::perform),
                            error -> model.highlightFailed(highlight.highlightId(), error));
                case Poll.Scan scan ->
                    polled(
                            poll,
                            server.call(
                                    Methods.GET_STORED_SCAN,
                                    new GetStoredScanParams(scan.jobId(), model.storedScanFromHit())),
                            result -> model.storedScanProgress(scan.scanId(), result),
                            error -> model.storedScanFailed(scan.scanId(), error));
                case Poll.Recall recall ->
                    polled(
                            poll,
                            server.call(Methods.GET_KNN_RECALL, new JobParams(recall.jobId())),
                            result -> model.knnRecallProgress(recall.recallId(), result),
                            error -> model.knnRecallFailed(recall.recallId(), error));
            }
        }
    }

    private <R> void polled(Poll poll, CompletableFuture<R> call, Consumer<R> progress, Consumer<Message> failed) {
        replied(call, (result, error) -> {
            poller.returned(poll);
            if (closed) {
                return;
            }
            if (result != null) {
                progress.accept(result);
            } else {
                failed.accept(message(error));
            }
            changed();
        });
    }
}
