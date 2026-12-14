package io.github.mfuerstenau.leia.client.terms;

import io.github.mfuerstenau.leia.client.jobs.JobPoller;
import io.github.mfuerstenau.leia.client.jobs.PollCadence;
import io.github.mfuerstenau.leia.client.session.Failures;
import io.github.mfuerstenau.leia.client.session.Scheduler;
import io.github.mfuerstenau.leia.client.session.ScreenSession;
import io.github.mfuerstenau.leia.client.session.ViewVersion;
import io.github.mfuerstenau.leia.client.terms.TermsModel.Request;
import io.github.mfuerstenau.leia.client.values.Optionals;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.terms.StartTermsParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsColumn;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesParams;
import io.github.mfuerstenau.leia.protocol.docvalues.StartDocValuesComparisonParams;
import io.github.mfuerstenau.leia.protocol.docvalues.StartDocValuesStatsParams;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphNodeParams;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphNodesParams;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphParams;
import io.github.mfuerstenau.leia.protocol.points.GetPointCellParams;
import io.github.mfuerstenau.leia.protocol.points.GetPointTreeParams;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.terms.GetPostingsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetTermsParams;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/**
 * The terms screen's session (ADR 0140, ADR 0141): holds a {@link TermsModel}, performs its fetches
 * on the server, and hands out the model's state as a {@link TermsView}, each long list as a window
 * around its selection. An operation answers the view it made; a reply that changed the view is
 * notified through its {@link ViewVersion}. It keeps the marks of ADR 0053 under the frontend's ids.
 *
 * <p>Not thread-safe: everything runs on the client's thread, which {@code clientThread} runs the
 * replies on. Its calls go to the server directly, which answers them in order, as the model needs.
 */
public final class TermsSession implements ScreenSession {

    private static final Logger LOG = Logger.getLogger(TermsSession.class.getName());

    /** How many marks a session keeps; an older one is forgotten. */
    public static final int MAX_MARKS = 64;

    private final long id;
    private final Backend server;
    private final Executor clientThread;
    private final Scheduler scheduler;
    private final ViewVersion version;
    private final int window;

    private TermsModel model;

    /** The marks by the frontend's ids, the oldest first. */
    private final Map<Long, TermsModel.Mark> marks = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, TermsModel.Mark> eldest) {
            return size() > MAX_MARKS;
        }
    };

    /** What the view showed last, without its version. */
    private @Nullable TermsView shown;

    private boolean closed;

    /** The polls of the doc values rows' jobs (ADR 0167). */
    private final JobPoller<DocValuesRows.Poll> poller = new JobPoller<>();

    private boolean ticking;

    /**
     * The terms screen of an index with these fields, which can do {@code features}.
     *
     * @param id the session's id
     * @param server the server's backend, which the fetches go to
     * @param clientThread runs the replies of the server's calls on the client's thread
     * @param scheduler runs the polls of the doc values rows' jobs on the client's thread
     * @param sink where the changes are notified
     * @param window how many rows of a list the frontend shows (ADR 0141)
     * @param filter the filter of the documents screen to read the postings through; null for none
     */
    public TermsSession(
            long id,
            Backend server,
            Executor clientThread,
            Scheduler scheduler,
            NotificationSink sink,
            List<IndexField> fields,
            Set<Feature> features,
            int window,
            @Nullable Long filter) {
        this.id = id;
        this.server = server;
        this.clientThread = clientThread;
        this.scheduler = scheduler;
        this.version = new ViewVersion(id, sink);
        this.window = window;
        this.model = new TermsModel(fields).withFeatures(features);
        model.setFilter(filter);
    }

    /** @throws RpcException {@code INVALID_PARAMS} unless {@code window} is from 1 to {@link StartTermsParams#MAX_WINDOW} */
    public static void checkWindow(int window) throws RpcException {
        if (window < 1 || window > StartTermsParams.MAX_WINDOW) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "window must be from 1 to " + StartTermsParams.MAX_WINDOW + ", not " + window);
        }
    }

    @Override
    public long id() {
        return id;
    }

    /** Whether the selected row shows HNSW graphs. */
    public boolean showsGraph() {
        return model.showsGraph();
    }

    /** Fetches what the first view lacks, and answers it. */
    public TermsView start() {
        model.initialRequest().ifPresent(this::perform);
        return answer();
    }

    /** The view now, which the frontend takes: the next change is notified again. */
    public TermsView view() {
        return answer();
    }

    /** Selects a row of {@code column}, or the nearest there is; fetches what that needs. */
    public TermsView selectRow(TermsColumn column, int row) {
        model.setNote(null);
        model.selectRow(column, row).ifPresent(this::perform);
        return answer();
    }

    /**
     * The frontend shows the rows of {@code column} up to row {@code row} (ADR 0153): the window is
     * around it, and the next page is fetched once the last one fetched is shown; the selection stays.
     */
    public TermsView scroll(TermsColumn column, int row) {
        model.scroll(column, row).ifPresent(this::perform);
        return answer();
    }

    /** Moves the focus to {@code column}. */
    public TermsView focus(TermsColumn column) {
        model.setNote(null);
        model.setFocus(column);
        return answer();
    }

    /**
     * Opens the selected row of the focused column: moves the focus right, opens a cell, a segment,
     * level or node of the graphs, or walks on to the selected neighbour.
     */
    public TermsView open() {
        model.setNote(null);
        TermsColumn focus = model.focus();
        Optional<Request> request = Optional.empty();
        if (focus == TermsColumn.FIELDS) {
            model.focusRight(false);
        } else if (model.showsGraph()) {
            if (model.graphShown()) {
                request = focus == TermsColumn.TERMS ? model.openGraphRow() : model.walkOn();
            }
        } else if (model.showsPoints()) {
            if (model.pointTree() == null) {
                model.focusRight(false);
            } else if (focus == TermsColumn.TERMS) {
                request = model.openCell();
            }
        } else if (model.showsDocValues()) {
            // A value's documents are a search's, which the view hands over (ADR 0167).
        } else if (focus == TermsColumn.TERMS) {
            model.focusRight(false);
        }
        request.ifPresent(this::perform);
        return answer();
    }

    /** Walks back to the node the walk on the graphs came from. */
    public TermsView walkBack() {
        model.setNote(null);
        if (model.graphShown()) {
            model.walkBack();
        }
        return answer();
    }

    /** Shows the selected field's terms from {@code text} on, or from the first one if it is empty. */
    public TermsView seek(String text) {
        model.setNote(null);
        model.seek(text).ifPresent(this::perform);
        return answer();
    }

    /** Reads the postings through {@code filter}, or without one if null, showing only those in it if {@code onlyFiltered}. */
    public TermsView filter(@Nullable Long filter, boolean onlyFiltered) {
        model.setNote(null);
        model.setFilter(filter);
        model.setOnlyFiltered(onlyFiltered).or(model::initialRequest).ifPresent(this::perform);
        return answer();
    }

    /**
     * Shows {@code field}'s row of {@code kind}: its terms, from {@code term} on with the focus on its
     * postings if there is one, its tree or its graphs.
     *
     * @throws RpcException {@code FIELD_NOT_FOUND} if the screen has no such row; nothing changes then
     */
    public TermsView show(String field, TermsRowKind kind, @Nullable BytesValue term) throws RpcException {
        Optional<Optional<Request>> shownRow = model.show(field, kind, term);
        if (shownRow.isEmpty()) {
            throw new RpcException(
                    ErrorCode.FIELD_NOT_FOUND,
                    "No " + kind.name().toLowerCase(java.util.Locale.ROOT) + " row of " + field);
        }
        shownRow.get().ifPresent(this::perform);
        return answer();
    }

    /**
     * Shows the graphs of {@code field} with the neighbours of document {@code docId}'s node.
     *
     * @throws RpcException {@code FIELD_NOT_FOUND} if the screen has no graphs of the field
     */
    public TermsView showNode(String field, int docId) throws RpcException {
        Optional<Optional<Request>> shownRow = model.showNode(field, docId);
        if (shownRow.isEmpty()) {
            throw new RpcException(ErrorCode.FIELD_NOT_FOUND, "No graph row of " + field);
        }
        shownRow.get().ifPresent(this::perform);
        return answer();
    }

    /** Steps to the previous or next posting; fetches its page first if it isn't in yet. */
    public TermsView step(boolean forward) {
        model.setNote(null);
        model.step(forward).ifPresent(this::perform);
        return answer();
    }

    /** Counts the selected doc values row's doc values, as a job it polls (ADR 0167). */
    public TermsView countDocValues() {
        model.setNote(null);
        model.countDocValues().ifPresent(this::perform);
        return answer();
    }

    /** Compares the selected sorted field's doc values with its terms, as a job it polls (ADR 0167). */
    public TermsView compareDocValues() {
        model.setNote(null);
        model.compareDocValues().ifPresent(this::perform);
        return answer();
    }

    /** Cancels the selected doc values row's count and comparison that run. */
    public TermsView cancelDocValues() {
        model.cancelDocValues().forEach(this::perform);
        return answer();
    }

    /** Shows a numeric field's doc values in {@code number}'s format. */
    public TermsView number(DocValuesNumber number) {
        model.setNumber(number);
        return answer();
    }

    /** Keeps where the screen is under {@code mark} (ADR 0053, ADR 0141). */
    public TermsView mark(long mark) {
        model.setNote(null);
        marks.remove(mark);
        marks.put(mark, model.mark());
        return answer();
    }

    /** Shows the screen as {@code mark} left it, and fetches what is still missing; nothing for an unknown one. */
    public TermsView restore(long mark) {
        TermsModel.Mark kept = marks.get(mark);
        if (kept != null) {
            model.restore(kept);
            model.initialRequest().ifPresent(this::perform);
        }
        return answer();
    }

    /**
     * The index was reopened (ADR 0019): the same field, if it still has that row, and the same
     * column, its terms or tree fetched again; the marks are dropped.
     */
    @Override
    public void reopened(GetIndexStatsResult stats) {
        reopened(stats.fields());
    }

    /** The index was reopened with these fields. */
    public void reopened(List<IndexField> fields) {
        model.cancelAllDocValues().forEach(this::perform);
        model = model.reopened(fields);
        marks.clear();
        model.initialRequest().ifPresent(this::perform);
        changed();
    }

    /** Closes the session at the frontend's asking: cancels the doc values rows' jobs, and notifies nothing. */
    @Override
    public void close() {
        model.cancelAllDocValues().forEach(this::perform);
        closed = true;
    }

    @Override
    public void ended() {
        closed = true;
        version.closed();
    }

    /** The view, as an operation's answer: a new version if it changed, handed out. */
    private TermsView answer() {
        TermsView content = TermsViews.of(model, id, 0, window);
        if (!content.equals(shown)) {
            shown = content;
            version.next();
        }
        version.handedOut();
        watch();
        return withVersion(content);
    }

    /** After a reply: a new version, notified, if the view changed. */
    private void changed() {
        if (closed) {
            return;
        }
        TermsView content = TermsViews.of(model, id, 0, window);
        if (!content.equals(shown)) {
            shown = content;
            version.changed();
        }
        watch();
    }

    private TermsView withVersion(TermsView content) {
        return new TermsView(
                content.session(),
                version.version(),
                content.rows(),
                content.selectedRow(),
                content.focus(),
                content.filter(),
                content.onlyFiltered(),
                content.note(),
                content.loading(),
                content.waiting(),
                content.stepping(),
                content.canSeek(),
                content.terms(),
                content.postings(),
                content.pointTree(),
                content.graph(),
                content.open(),
                content.hit(),
                content.document(),
                content.search(),
                content.exportField(),
                content.docValues());
    }

    /** A reply of the model that may ask for the next fetch. */
    @FunctionalInterface
    private interface Step<T> {
        Optional<Request> apply(T value);
    }

    private void perform(Request request) {
        switch (request) {
            case Request.LoadTerms load ->
                fetch(
                        server.call(
                                Methods.GET_TERMS,
                                new GetTermsParams(
                                        load.field(),
                                        Optional.ofNullable(load.from()),
                                        TermsModel.TERMS_PAGE,
                                        // A sought list starts with the terms before (ADR 0164); a next page doesn't.
                                        load.more() || load.from() == null
                                                ? OptionalInt.empty()
                                                : OptionalInt.of(TermsModel.TERMS_BEFORE))),
                        result -> model.termsLoaded(load, result),
                        error -> model.termsFailed(load, error));
            case Request.LoadPostings load ->
                fetch(
                        server.call(
                                Methods.GET_POSTINGS,
                                new GetPostingsParams(
                                        load.field(),
                                        load.term(),
                                        load.fromDoc(),
                                        TermsModel.POSTINGS_PAGE,
                                        load.filter())),
                        result -> model.postingsLoaded(load, result),
                        none(error -> model.postingsFailed(load, error)));
            case Request.LoadPointTree load ->
                fetch(
                        server.call(Methods.GET_POINT_TREE, new GetPointTreeParams(load.field())),
                        none(result -> model.pointTreeLoaded(load, result)),
                        none(error -> model.pointTreeFailed(load, error)));
            case Request.LoadPointCell load ->
                fetch(
                        server.call(
                                Methods.GET_POINT_CELL,
                                new GetPointCellParams(load.field(), load.segment(), load.path())),
                        none(result -> model.pointCellLoaded(load, result)),
                        none(error -> model.pointCellFailed(load, error)));
            case Request.LoadKnnGraph load ->
                fetch(
                        server.call(Methods.GET_KNN_GRAPH, new GetKnnGraphParams(load.field())),
                        result -> model.knnGraphLoaded(load, result).flatMap(next -> next),
                        none(error -> model.knnGraphFailed(load, error)));
            case Request.LoadKnnNodes load ->
                fetch(
                        server.call(
                                Methods.GET_KNN_GRAPH_NODES,
                                new GetKnnGraphNodesParams(
                                        load.field(),
                                        load.segment(),
                                        load.level(),
                                        load.offset(),
                                        GetKnnGraphNodesParams.MAX_NODES)),
                        none(result -> model.knnNodesLoaded(load, result)),
                        none(error -> model.knnNodesFailed(load, error)));
            case Request.LoadKnnNode load ->
                fetch(
                        server.call(
                                Methods.GET_KNN_GRAPH_NODE,
                                new GetKnnGraphNodeParams(
                                        load.field(),
                                        Optionals.optionalInt(load.segment()),
                                        Optionals.optionalInt(load.ord()),
                                        Optionals.optionalInt(load.docId()))),
                        none(result -> model.knnNodeLoaded(load, result)),
                        none(error -> model.knnNodeFailed(load, error)));
            case Request.LoadDocValues load ->
                fetch(
                        server.call(
                                Methods.GET_DOC_VALUES,
                                new GetDocValuesParams(
                                        load.field(),
                                        Optional.ofNullable(load.from()),
                                        TermsModel.DOC_VALUES_PAGE,
                                        // As the terms (ADR 0164): a sought list starts with the values before.
                                        load.more() || load.from() == null
                                                ? OptionalInt.empty()
                                                : OptionalInt.of(TermsModel.TERMS_BEFORE))),
                        result -> model.docValuesLoaded(load, result),
                        none(error -> model.docValuesFailed(load, error)));
            case Request.StartDocValuesStats start ->
                fetch(
                        server.call(
                                Methods.START_DOC_VALUES_STATS,
                                new StartDocValuesStatsParams(start.field(), TermsModel.DOC_VALUES_TOP)),
                        job -> model.statsStarted(start, job.jobId()),
                        none(error -> model.statsFailed(start, error)));
            case Request.StartDocValuesComparison start ->
                fetch(
                        server.call(
                                Methods.START_DOC_VALUES_COMPARISON,
                                new StartDocValuesComparisonParams(start.field(), TermsModel.DOC_VALUES_SAMPLE)),
                        job -> model.comparisonStarted(start, job.jobId()),
                        none(error -> model.comparisonFailed(start, error)));
            case Request.CancelJob cancel ->
                replied(server.call(Methods.CANCEL_JOB, new JobParams(cancel.jobId())), (_, error) -> {
                    if (error != null) {
                        LOG.log(Level.FINE, error, () -> "Cannot cancel job " + cancel.jobId());
                    }
                });
        }
    }

    /** After each event: a new round of first polls if the jobs changed, and the tick after them. */
    private void watch() {
        if (poller.watch(polls())) {
            scheduleFirstPoll();
        }
    }

    private List<DocValuesRows.Poll> polls() {
        return closed ? List.of() : model.docValues().polls();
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
        for (DocValuesRows.Poll poll : polls()) {
            if (!poller.send(poll)) {
                continue;
            }
            CompletableFuture<?> call = poll.stats()
                    ? server.call(Methods.GET_DOC_VALUES_STATS, new JobParams(poll.jobId()))
                    : server.call(Methods.GET_DOC_VALUES_COMPARISON, new JobParams(poll.jobId()));
            replied(call, (result, error) -> {
                poller.returned(poll);
                if (closed) {
                    return;
                }
                if (result != null) {
                    model.polled(poll, result);
                } else {
                    model.pollFailed(poll, Failures.of(error, "A job of the terms screen"));
                }
                changed();
            });
        }
    }

    /**
     * Hands the outcome of {@code call} to the model on the client's thread, performs the next fetch it
     * asks for, and notifies the change; a reply after the close is dropped.
     */
    private <R> void fetch(CompletableFuture<R> call, Step<R> loaded, Step<Message> failed) {
        replied(call, (result, error) -> {
            if (closed) {
                return;
            }
            Optional<Request> next = result != null
                    ? loaded.apply(result)
                    : failed.apply(Failures.of(error, "A fetch of the terms screen"));
            next.ifPresent(this::perform);
            changed();
        });
    }

    /** Runs {@code reply} with the outcome of {@code call} on the client's thread. */
    private <R> void replied(CompletableFuture<R> call, BiConsumer<@Nullable R, @Nullable Throwable> reply) {
        // The reply handles the failure itself.
        var _ = call.whenCompleteAsync(reply, clientThread);
    }

    /** A reply of the model that asks for no fetch. */
    private static <T> Step<T> none(java.util.function.Consumer<T> consumer) {
        return value -> {
            consumer.accept(value);
            return Optional.empty();
        };
    }
}
