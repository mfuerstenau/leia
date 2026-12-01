package io.github.mfuerstenau.leia.client.documents;

import io.github.mfuerstenau.leia.client.documents.DocFilter.FilterStep;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.IndexStart;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.Request;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.SegmentStart;
import io.github.mfuerstenau.leia.client.jobs.JobPoller;
import io.github.mfuerstenau.leia.client.jobs.PollCadence;
import io.github.mfuerstenau.leia.client.session.Failures;
import io.github.mfuerstenau.leia.client.session.Scheduler;
import io.github.mfuerstenau.leia.client.session.ScreenSession;
import io.github.mfuerstenau.leia.client.session.ViewVersion;
import io.github.mfuerstenau.leia.client.values.IndexFormat;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsMatchQuery;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsSeek;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsSort;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsValueOpen;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsView;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsHit;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentParams;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentResult;
import io.github.mfuerstenau.leia.protocol.document.GetTermVectorParams;
import io.github.mfuerstenau.leia.protocol.document.StartReconstructParams;
import io.github.mfuerstenau.leia.protocol.filter.ReleaseFilterParams;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.filter.StepFilterParams;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexCommitStats;
import io.github.mfuerstenau.leia.protocol.index.ReaderSegment;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.search.MatchSpan;
import io.github.mfuerstenau.leia.protocol.terms.GetPositionsParams;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/**
 * The documents screen's session (ADR 0140, ADR 0142): holds a {@link DocumentsModel}, performs its
 * fetches on the server, runs and polls its jobs (a field's rebuild, the filter, the matches of a
 * search hit) at {@link PollCadence}'s pace, and hands out the model's state as a {@link
 * DocumentsView}. An operation answers the view it made; a reply or poll that changed the view is
 * notified through its {@link ViewVersion}. It keeps the marks of ADR 0053 under the frontend's ids.
 * Where a jump from the selection leads is in the view; the frontend makes it, since the other screen
 * is its own.
 *
 * <p>Not thread-safe: everything runs on the client's thread, which {@code clientThread} and {@code
 * scheduler} run the replies and the polls on. Its calls go to the server directly, which answers
 * them in order, as the model needs.
 */
public final class DocumentsSession implements ScreenSession {

    private static final Logger LOG = Logger.getLogger(DocumentsSession.class.getName());

    /** How many marks a session keeps; an older one is forgotten. */
    public static final int MAX_MARKS = 64;

    /** A job to poll, with the id of what the model knows it as. */
    private sealed interface Poll {
        record Rebuild(long jobId) implements Poll {}

        record Filter(long serial, long jobId) implements Poll {}

        record Matches(long matchesId, long jobId) implements Poll {}
    }

    private final long id;
    private final Backend server;
    private final Executor clientThread;
    private final Scheduler scheduler;
    private final ViewVersion version;
    private final JobPoller<Poll> poller = new JobPoller<>();

    private DocumentsModel model;

    /** The marks by the frontend's ids, the oldest first. */
    private final Map<Long, DocumentsModel.Mark> marks = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, DocumentsModel.Mark> eldest) {
            return size() > MAX_MARKS;
        }
    };

    /** The fetches of the document, its term vectors and positions, and the filter's steps, under way. */
    private int fetches;

    /** How many documents were shown so far. */
    private long shownCount;

    /** What the last field seek found, until another operation; or null. */
    private @Nullable DocumentsSeek seek;

    /** The value to view that was asked for last, until another document is shown; or null. */
    private @Nullable DocumentsValueOpen valueToOpen;

    private long nextValueSerial = 1;

    /** What the view showed last, without its version. */
    private @Nullable DocumentsView shown;

    private boolean ticking;
    private boolean closed;

    /**
     * The documents screen of an index with these statistics, which can do {@code features}.
     *
     * @param id the session's id
     * @param server the server's backend, which the fetches and jobs go to
     * @param clientThread runs the replies of the server's calls on the client's thread
     * @param scheduler runs the polls on the client's thread
     * @param sink where the changes are notified
     */
    public DocumentsSession(
            long id,
            Backend server,
            Executor clientThread,
            Scheduler scheduler,
            NotificationSink sink,
            GetIndexStatsResult stats,
            Set<Feature> features) {
        this.id = id;
        this.server = server;
        this.clientThread = clientThread;
        this.scheduler = scheduler;
        this.version = new ViewVersion(id, sink);
        this.model = new DocumentsModel(stats.fields(), stats.maxDoc())
                .withIndexes(indexStarts(stats))
                .withSegments(segmentStarts(stats))
                .withFeatures(features);
    }

    /**
     * The index directories of {@code stats}, each with the document it starts at, its name below the
     * opened path, and the Lucene that created it.
     */
    static List<IndexStart> indexStarts(GetIndexStatsResult stats) {
        return stats.indexes().stream()
                .map(index -> new IndexStart(
                        index.docBase(), IndexFormat.relative(stats.path(), index.path()), index.createdVersionMajor()))
                .toList();
    }

    /** The open reader's segments of every index directory of {@code stats}, in document order (ADR 0051). */
    static List<SegmentStart> segmentStarts(GetIndexStatsResult stats) {
        List<SegmentStart> segments = new ArrayList<>();
        for (int i = 0; i < stats.indexes().size(); i++) {
            IndexCommitStats index = stats.indexes().get(i);
            for (ReaderSegment segment : index.segments()) {
                segments.add(
                        new SegmentStart(i, segment.name(), segment.docBase(), segment.maxDoc(), segment.numDocs()));
            }
        }
        return segments;
    }

    /** @throws RpcException {@code INVALID_PARAMS} unless {@code docId} is from 0 to {@code maxDoc - 1} */
    public static void checkDocument(int docId, int maxDoc) throws RpcException {
        if (docId < 0 || docId >= maxDoc) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    maxDoc == 0
                            ? "The index has no documents"
                            : "docId must be from 0 to " + (maxDoc - 1) + ", not " + docId);
        }
    }

    @Override
    public long id() {
        return id;
    }

    /** Fetches the first document, {@code docId} or else the index's first, and answers the view. */
    public DocumentsView start(@Nullable Integer docId) {
        if (docId != null) {
            model.goTo(docId).ifPresent(this::perform);
        } else {
            model.initialRequest().ifPresent(this::perform);
        }
        return answer();
    }

    /** The view now, which the frontend takes: the next change is notified again. */
    public DocumentsView view() {
        return answer();
    }

    /**
     * Shows {@code docId}: one outside the pinned segment unpins it; with a filter, its nearest match.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a document out of range
     */
    public DocumentsView show(int docId) throws RpcException {
        checkDocument(docId, model.maxDoc());
        operation();
        model.goTo(docId).ifPresent(this::perform);
        return answer();
    }

    /** Shows the previous or next document, through the filter or within the pinned segment. */
    public DocumentsView step(boolean forward) {
        operation();
        (forward ? model.next() : model.previous()).ifPresent(this::perform);
        return answer();
    }

    /** Shows the first document, or match, of the previous or next segment. */
    public DocumentsView stepSegment(boolean forward) {
        operation();
        model.jumpSegment(forward).ifPresent(this::perform);
        return answer();
    }

    /** Pins the document's segment, or unpins the pinned one. */
    public DocumentsView pin(boolean pinned) {
        operation();
        model.setPinned(pinned);
        return answer();
    }

    /**
     * Shows the first document of {@code segment} of the index directory at {@code index}, pinned.
     *
     * @throws RpcException {@code INVALID_PARAMS} if the open reader has no such segment
     */
    public DocumentsView showSegment(int index, String segment) throws RpcException {
        SegmentStart start = model.segment(index, segment)
                .orElseThrow(() -> new RpcException(
                        ErrorCode.INVALID_PARAMS, "The open reader has no segment " + segment + " in index " + index));
        operation();
        perform(model.showSegment(start));
        return answer();
    }

    /** Selects row {@code row}, or the nearest there is. */
    public DocumentsView selectRow(int row) {
        operation();
        int rows = model.rows().size();
        if (rows > 0) {
            model.selectRow(Math.clamp(row, 0, rows - 1));
        }
        return answer();
    }

    /** Selects the row of the first field whose name starts with {@code text}, or else contains it. */
    public DocumentsView seek(String text) {
        operation();
        OptionalInt row = model.seekRow(text);
        row.ifPresent(model::selectRow);
        seek = new DocumentsSeek(text, row);
        return answer();
    }

    /** Sorts the rows, leaves out the empty ones or shows them, and reads doc values' numbers as asked. */
    public DocumentsView arrange(DocumentsSort sort, boolean descending, boolean hideEmpty, DocValuesNumber numbers) {
        operation();
        model.arrange(
                switch (sort) {
                    case NUMBER -> DocumentsModel.SortKey.NUMBER;
                    case NAME -> DocumentsModel.SortKey.NAME;
                },
                descending,
                hideEmpty,
                NumberFormat.of(numbers));
        return answer();
    }

    /** Fetches the selected field's term vector, unless it has none or it is in. */
    public DocumentsView openRow() {
        operation();
        model.termVectorRequest().ifPresent(this::perform);
        return answer();
    }

    /** Rebuilds the selected field, if it has postings or points and is not rebuilt yet. */
    public DocumentsView rebuild() {
        operation();
        model.reconstruct().ifPresent(this::perform);
        return answer();
    }

    /** Stops the rebuild that runs, or else the build of the filter. */
    public DocumentsView cancel() {
        operation();
        if (model.rebuilding()) {
            model.stopRebuild().ifPresent(this::cancelJob);
        } else if (model.filterBuilding()) {
            model.clearFilter().ifPresent(this::perform);
        }
        return answer();
    }

    /**
     * Builds a filter on {@code label} from {@code params}, which shows its match at {@code startDoc}
     * once it is built; it replaces the one before.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a start document out of range
     */
    public DocumentsView filter(String label, StartFilterParams params, int startDoc) throws RpcException {
        if (startDoc < 0 || (model.maxDoc() > 0 && startDoc >= model.maxDoc())) {
            checkDocument(startDoc, model.maxDoc());
        }
        operation();
        perform(model.startFilter(label, params, startDoc));
        return answer();
    }

    /** Forgets the filter, and releases it on the server. */
    public DocumentsView clearFilter() {
        operation();
        model.clearFilter().ifPresent(this::perform);
        return answer();
    }

    /**
     * Shows the document of {@code hit}, with its field selected and where its term occurs in it.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a document out of range
     */
    public DocumentsView showHit(TermsHit hit) throws RpcException {
        checkDocument(hit.docId(), model.maxDoc());
        operation();
        model.showHit(DocumentsViews.termHit(hit));
        load(hit.docId());
        return answer();
    }

    /**
     * Shows {@code docId} with {@code field} selected, as a point or vector of the terms screen asks.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a document out of range
     */
    public DocumentsView showPoint(String field, int docId) throws RpcException {
        checkDocument(docId, model.maxDoc());
        operation();
        model.showPoint(field);
        load(docId);
        return answer();
    }

    /**
     * Shows hit {@code docId} of the search screen, and finds the matches of {@code matches} in it,
     * unless they are found already.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a document out of range
     */
    public DocumentsView showSearchHit(int docId, @Nullable DocumentsMatchQuery matches) throws RpcException {
        checkDocument(docId, model.maxDoc());
        operation();
        model.showSearchHit(docId, matchQuery(matches));
        load(docId);
        return answer();
    }

    /**
     * Shows hit {@code docId} of the search screen, as {@link #showSearchHit} does, and asks to view
     * value {@code index} of {@code field} with its matches marked, once the document is shown.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a document out of range
     */
    // The value and its matches, as the search screen found them (ADR 0088)
    @SuppressWarnings("java:S107")
    public DocumentsView viewMatches(
            int docId,
            @Nullable DocumentsMatchQuery matches,
            String field,
            int index,
            List<MatchSpan> spans,
            int matchCount)
            throws RpcException {
        checkDocument(docId, model.maxDoc());
        operation();
        model.showSearchHit(docId, matchQuery(matches));
        Optional<Request> load = model.viewMatches(docId, field, index, spans, matchCount);
        if (load.isPresent()) {
            perform(load.get());
        } else {
            takeValueToOpen();
        }
        // Matches that no load fetched: the document was shown already.
        model.forgetUnsentMatches();
        return answer();
    }

    private static DocumentsModel.@Nullable MatchQuery matchQuery(@Nullable DocumentsMatchQuery matches) {
        return matches == null ? null : new DocumentsModel.MatchQuery(matches.query(), matches.options());
    }

    /** Keeps where the screen is under {@code mark} (ADR 0053, ADR 0141). */
    public DocumentsView mark(long mark) {
        marks.remove(mark);
        marks.put(mark, model.mark());
        return answer();
    }

    /** Shows the screen as {@code mark} left it, fetching its document if another is shown; nothing for an unknown one. */
    public DocumentsView restore(long mark) {
        DocumentsModel.Mark kept = marks.get(mark);
        if (kept != null) {
            operation();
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
     * The index was reopened (ADR 0019): the same document, clamped, with the same field selected; the
     * filter is built again under a new serial, since the server forgot it (ADR 0032); the walks and
     * the marks end.
     */
    @Override
    public void reopened(GetIndexStatsResult stats, Set<Feature> features) {
        model = model.reopened(stats.fields(), stats.maxDoc(), segmentStarts(stats))
                .withIndexes(indexStarts(stats))
                .withFeatures(features);
        marks.clear();
        seek = null;
        model.filterToRebuild().ifPresent(this::perform);
        model.initialRequest().ifPresent(this::perform);
        changed();
    }

    /** Closes the session at the frontend's asking: stops its jobs, releases its filter, and notifies nothing. */
    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        model.reconstructJob().ifPresent(this::cancelJob);
        model.matchesJob().ifPresent(job -> cancelJob(job[1]));
        model.clearFilter().ifPresent(this::perform);
    }

    /** The session ended because the index was closed or another opened, whose server stopped its jobs: says so. */
    @Override
    public void ended() {
        closed = true;
        version.closed();
    }

    /** What every operation but a mark does first: the notes and the field seek of the one before end. */
    private void operation() {
        model.clearNotes();
        seek = null;
    }

    /** The view, as an operation's answer: a new version if it changed, handed out. */
    private DocumentsView answer() {
        DocumentsView content = content();
        if (!content.equals(shown)) {
            shown = content;
            version.next();
        }
        version.handedOut();
        watch();
        return withVersion(content);
    }

    /** After the session's own work: a new version, notified, if the view changed. */
    private void changed() {
        if (closed) {
            return;
        }
        DocumentsView content = content();
        if (!content.equals(shown)) {
            shown = content;
            version.changed();
        }
        watch();
    }

    private DocumentsView content() {
        return DocumentsViews.of(model, id, 0, new DocumentsViews.Extras(shownCount, fetches > 0, seek, valueToOpen));
    }

    private DocumentsView withVersion(DocumentsView content) {
        return new DocumentsView(
                content.session(),
                version.version(),
                content.maxDoc(),
                content.docId(),
                content.shown(),
                content.loaded(),
                content.deleted(),
                content.error(),
                content.fields(),
                content.loading(),
                content.index(),
                content.createdVersionMajor(),
                content.segments(),
                content.segment(),
                content.pinned(),
                content.note(),
                content.filter(),
                content.walk(),
                content.rows(),
                content.selectedRow(),
                content.sort(),
                content.descending(),
                content.hideEmpty(),
                content.numbers(),
                content.seek(),
                content.hit(),
                content.hitShown(),
                content.positions(),
                content.matches(),
                content.termVector(),
                content.rebuild(),
                content.rebuilding(),
                content.valueToOpen(),
                content.jumps());
    }

    /** Performs what the model asks of the server; a request that leaves the screen is the frontend's. */
    private void perform(Request request) {
        switch (request) {
            case Request.Document document -> load(document.docId());
            case Request.TermVector load ->
                fetch(
                        server.call(Methods.GET_TERM_VECTOR, new GetTermVectorParams(load.docId(), load.field())),
                        result -> model.termVectorLoaded(load.docId(), load.field(), result.terms()),
                        error -> model.termVectorFailed(load.docId(), load.field(), error));
            case Request.Positions load ->
                fetch(
                        server.call(
                                Methods.GET_POSITIONS, new GetPositionsParams(load.docId(), load.field(), load.term())),
                        result -> model.positionsLoaded(load.docId(), load.field(), load.term(), result.positions()),
                        error -> model.positionsFailed(load.docId(), load.field(), load.term(), error));
            case Request.Reconstruct rebuild -> {
                rebuild.cancel().forEach(this::cancelJob);
                started(
                        server.call(
                                Methods.START_RECONSTRUCT,
                                new StartReconstructParams(rebuild.docId(), Optional.of(List.of(rebuild.field())))),
                        jobId -> {
                            if (!model.reconstructStarted(rebuild.docId(), rebuild.field(), jobId)) {
                                cancelJob(jobId);
                            }
                        },
                        error -> model.reconstructStartFailed(rebuild.docId(), rebuild.field(), error));
            }
            case Request.StartFilter start -> {
                clearFilter(start.cancel(), start.release());
                started(
                        server.call(Methods.START_FILTER, start.params()),
                        jobId -> {
                            if (!model.filterStarted(start.serial(), jobId)) {
                                cancelJob(jobId);
                            }
                        },
                        error -> model.filterFailed(start.serial(), error));
            }
            case Request.StepFilter step -> {
                fetches++;
                replied(server.call(Methods.STEP_FILTER, step.params()), (result, error) -> {
                    fetches--;
                    if (closed) {
                        return;
                    }
                    if (result != null) {
                        model.filterStepped(
                                        step.serial(),
                                        step.params(),
                                        step.step(),
                                        result.match().orElse(null))
                                .ifPresent(this::perform);
                    } else {
                        model.filterFailed(step.serial(), message(error));
                    }
                    changed();
                });
            }
            case Request.ClearFilter clear -> clearFilter(clear.cancel(), clear.release());
            case Request.Step _,
                    Request.StoredValue _,
                    Request.Copy _,
                    Request.MoreLikeThis _,
                    Request.Analyze _,
                    Request.SearchDocValues _,
                    Request.SearchKnn _,
                    Request.Export _,
                    Request.Unsupported _,
                    Request.ShowCommit _,
                    Request.BrowseTerms _,
                    Request.BrowseGraph _,
                    Request.GoTo _,
                    Request.Help _ -> LOG.fine(() -> "Not the session's: " + request);
        }
    }

    /**
     * Fetches {@code docId}, which stops a rebuild of the document shown; finds the matches of the
     * search hit it is, if asked to (ADR 0043); and finds out whether it matches the filter, if that
     * isn't known yet (ADR 0031), before it shows.
     */
    private void load(int docId) {
        List<Long> cancel = new ArrayList<>();
        model.stopRebuild().ifPresent(cancel::add);
        Optional<DocumentsModel.MatchesStart> matches = model.matchesFor(docId, cancel);
        Optional<DocumentsModel.Locate> locate = model.filterToLocate(docId);
        model.want(docId);
        cancel.forEach(this::cancelJob);
        matches.ifPresent(start -> started(
                server.call(Methods.START_HIGHLIGHT, start.params()),
                jobId -> model.matchesStarted(start.matchesId(), jobId).ifPresent(this::cancelJob),
                error -> model.matchesFailed(start.matchesId(), error)));
        fetches++;
        replied(server.call(Methods.GET_DOCUMENT, new GetDocumentParams(docId)), (document, error) -> {
            if (closed) {
                fetches--;
                return;
            }
            if (document == null) {
                fetches--;
                if (model.failed(docId, message(error))) {
                    shownCount++;
                    valueToOpen = null;
                }
                changed();
            } else if (locate.isPresent()) {
                locate(locate.get(), document);
            } else {
                fetches--;
                documentLoaded(document);
                changed();
            }
        });
    }

    /**
     * Finds out whether the loaded {@code document} matches the filter of {@code locate}, then shows
     * it: both at once, so the title knows which match it is when the document shows.
     */
    private void locate(DocumentsModel.Locate locate, GetDocumentResult document) {
        StepFilterParams params = new StepFilterParams(locate.filterId(), document.docId(), true);
        replied(server.call(Methods.STEP_FILTER, params), (result, error) -> {
            fetches--;
            if (closed) {
                return;
            }
            if (result != null) {
                // A located document shows itself; a step queued meanwhile goes on once it is shown.
                var _ = model.filterStepped(
                        locate.serial(),
                        params,
                        FilterStep.LOCATE,
                        result.match().orElse(null));
            } else {
                model.filterFailed(locate.serial(), message(error));
            }
            documentLoaded(document);
            changed();
        });
    }

    /**
     * Shows {@code document} if it is the one wanted, then takes the step through the filter that was
     * asked for meanwhile, or fetches the hit's positions, or else hands out the value to view.
     */
    private void documentLoaded(GetDocumentResult document) {
        if (!model.loaded(document)) {
            return;
        }
        shownCount++;
        valueToOpen = null;
        Optional<Request> next = model.queuedStep().or(model::positionsRequest);
        if (next.isPresent()) {
            perform(next.get());
        } else {
            takeValueToOpen();
        }
    }

    /** Hands out the value that {@code viewDocumentsMatches} asked for, if its document is shown with its field selected. */
    private void takeValueToOpen() {
        model.takePendingView()
                .ifPresent(pending -> valueToOpen = new DocumentsValueOpen(
                        nextValueSerial++,
                        pending.docId(),
                        pending.field(),
                        pending.index(),
                        pending.spans(),
                        pending.matchCount()));
    }

    /** Fetches what the model asked for, as a fetch of the document's that the view says is under way. */
    private <R> void fetch(CompletableFuture<R> call, Consumer<R> loaded, Consumer<String> failed) {
        fetches++;
        replied(call, (result, error) -> {
            fetches--;
            if (closed) {
                return;
            }
            if (result != null) {
                loaded.accept(result);
            } else {
                failed.accept(message(error));
            }
            changed();
        });
    }

    /** Reports the start of a job to the model; a job that starts after the close is cancelled. */
    private void started(CompletableFuture<JobStarted> call, LongConsumer started, Consumer<String> failed) {
        replied(call, (job, error) -> {
            if (closed) {
                if (job != null) {
                    cancelJob(job.jobId());
                }
                return;
            }
            if (job != null) {
                started.accept(job.jobId());
            } else {
                failed.accept(message(error));
            }
            changed();
        });
    }

    /** Cancels the job that builds a filter, and releases a built one. */
    private void clearFilter(@Nullable Long cancel, @Nullable Long release) {
        if (cancel != null) {
            cancelJob(cancel);
        }
        if (release != null) {
            replied(server.call(Methods.RELEASE_FILTER, new ReleaseFilterParams(release)), (_, error) -> {
                if (error != null) {
                    LOG.log(Level.FINE, error, () -> "Cannot release filter " + release);
                }
            });
        }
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
    private static String message(@Nullable Throwable error) {
        return Failures.message(error, "A fetch of the documents screen");
    }

    /** The jobs to poll now. */
    private List<Poll> polls() {
        if (closed) {
            return List.of();
        }
        List<Poll> polls = new ArrayList<>();
        model.reconstructJob().ifPresent(jobId -> polls.add(new Poll.Rebuild(jobId)));
        model.filterJob()
                .ifPresent(
                        jobId -> polls.add(new Poll.Filter(model.filterSerial().orElseThrow(), jobId)));
        model.matchesJob().ifPresent(job -> polls.add(new Poll.Matches(job[0], job[1])));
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
                case Poll.Rebuild rebuild ->
                    polled(
                            poll,
                            server.call(Methods.GET_RECONSTRUCT, new JobParams(rebuild.jobId())),
                            result -> model.reconstructProgress(rebuild.jobId(), result),
                            error -> model.reconstructFailed(rebuild.jobId(), error));
                case Poll.Filter filter ->
                    polled(
                            poll,
                            server.call(Methods.GET_FILTER, new JobParams(filter.jobId())),
                            result -> model.filterProgress(filter.serial(), result)
                                    .ifPresent(this::perform),
                            error -> model.filterFailed(filter.serial(), error));
                case Poll.Matches matches ->
                    polled(
                            poll,
                            server.call(Methods.GET_HIGHLIGHT, new JobParams(matches.jobId())),
                            result -> model.matchesProgress(matches.matchesId(), result),
                            error -> model.matchesFailed(matches.matchesId(), error));
            }
        }
    }

    private <R> void polled(Poll poll, CompletableFuture<R> call, Consumer<R> progress, Consumer<String> failed) {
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
