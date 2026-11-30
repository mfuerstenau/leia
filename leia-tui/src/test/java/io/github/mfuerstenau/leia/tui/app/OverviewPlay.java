package io.github.mfuerstenau.leia.tui.app;

import io.github.mfuerstenau.leia.client.overview.OverviewSession;
import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.document.GetStoredFieldsScanResult;
import io.github.mfuerstenau.leia.protocol.document.StoredFields;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.SkippedIndex;
import io.github.mfuerstenau.leia.protocol.job.CancelJobResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.terms.FieldTerms;
import io.github.mfuerstenau.leia.protocol.terms.GetFieldTermScanResult;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The client's part for the app's tests (ADR 0140): a real {@link OverviewSession} over a scripted
 * server, on the test's thread, which performs the app's overview actions as {@code Session} does and
 * answers the app; the test plays the server's jobs.
 */
final class OverviewPlay {

    final ScriptedBackend server = new ScriptedBackend();
    final ManualScheduler scheduler = new ManualScheduler();

    private final App app;
    private final Deque<SessionChanged> changes = new ArrayDeque<>();
    private @Nullable OverviewSession session;
    private long nextSession = 1;
    private long nextJob = 1;

    OverviewPlay(App app) {
        this.app = app;
        server.answer(Methods.CANCEL_JOB, _ -> new CancelJobResult(true));
    }

    /** The overview's session, once an index is open. */
    OverviewSession session() {
        if (session == null) {
            throw new IllegalStateException("No index is open");
        }
        return session;
    }

    /** Opens an index of these statistics, as {@code Session} does: its overview's session first. */
    Optional<Action> open(GetIndexStatsResult stats) {
        return open(stats, List.of(), Feature.all(), "");
    }

    /** As {@link #open(GetIndexStatsResult)}, with the skipped index directories, the features and the runtime. */
    Optional<Action> open(
            GetIndexStatsResult stats, List<SkippedIndex> skipped, Set<Feature> features, String luceneRuntime) {
        if (session != null) {
            session.ended();
        }
        OverviewSession started = new OverviewSession(
                nextSession++,
                server,
                Runnable::run,
                scheduler,
                new NotificationSink() {
                    @Override
                    public <P> void notify(RpcNotification<P> notification, P params) {
                        changes.add((SessionChanged) params);
                    }
                },
                stats,
                skipped,
                app.overviewTopN());
        session = started;
        return perform(app.opened(started.view(), features, luceneRuntime, null));
    }

    /** Reopens the index with these statistics, as {@code Session} does after a reopen that changed it. */
    Optional<Action> reopen(GetIndexStatsResult stats, Set<Feature> features) {
        session().reopened(stats);
        changes.clear();
        return perform(app.reopened(session().view(), features));
    }

    /** The app's action for {@code key}, performed as far as it is the overview's. */
    Optional<Action> key(dev.tamboui.tui.event.KeyEvent key) {
        return perform(app.handleKey(key));
    }

    /**
     * Performs the overview's actions as {@code Session} does, with the app's answers, and returns
     * the first action that isn't the overview's.
     */
    Optional<Action> perform(Optional<Action> action) {
        Optional<Action> next = action;
        while (next.isPresent()) {
            Optional<Optional<Action>> answered = answer(next.get());
            if (answered.isEmpty()) {
                return next;
            }
            next = answered.get();
        }
        return deliver();
    }

    /** The app's answer of an action of the overview; empty if it isn't one. */
    private Optional<Optional<Action>> answer(Action action) {
        if (!(action instanceof Action.FetchOverview
                || action instanceof Action.SelectOverviewField
                || action instanceof Action.SelectOverviewTerm
                || action instanceof Action.ScanOverviewFields
                || action instanceof Action.ScanOverviewStoredFields
                || action instanceof Action.SetOverviewTopN
                || action instanceof Action.SortOverview
                || action instanceof Action.CancelOverview)) {
            return Optional.empty();
        }
        OverviewSession current = session();
        try {
            OverviewView view = switch (action) {
                case Action.FetchOverview _ -> null;
                case Action.SelectOverviewField select -> current.selectField(select.row());
                case Action.SelectOverviewTerm select -> current.selectTerm(select.row());
                case Action.ScanOverviewFields scan -> current.scanFields(scan.fields());
                case Action.ScanOverviewStoredFields _ -> current.scanStoredFields();
                case Action.SetOverviewTopN top -> current.setTopN(top.topN());
                case Action.SortOverview sort -> current.sort(sort.sort(), sort.descending());
                case Action.CancelOverview _ -> current.cancel();
                default -> throw new IllegalArgumentException("Not the overview's: " + action);
            };
            return Optional.of(view == null ? app.overviewFetched(current.view()) : app.overviewAnswered(view));
        } catch (RpcException e) {
            app.overviewFailed(e.getMessage());
            return Optional.of(Optional.empty());
        }
    }

    /** Hands the notifications so far to the app, and performs what it asks for. */
    Optional<Action> deliver() {
        while (!changes.isEmpty()) {
            Optional<Action> next = app.sessionChanged(changes.removeFirst());
            if (next.isPresent()) {
                return perform(next);
            }
        }
        return Optional.empty();
    }

    /** The job of the term scan that the session started last starts, and its first poll is sent. */
    long scanStarted() {
        long job = nextJob++;
        server.last(Methods.START_FIELD_TERM_SCAN).complete(new JobStarted(job));
        scheduler.advance(10);
        deliver();
        return job;
    }

    /** The running term scan reports {@code termsScanned} so far. */
    Optional<Action> scanRunning(long termsScanned) {
        poll().complete(new GetFieldTermScanResult(termsScanned, Optional.empty()));
        return deliver();
    }

    /** The running term scan is done with {@code terms}. */
    Optional<Action> scanDone(FieldTerms terms) {
        poll().complete(new GetFieldTermScanResult(terms.uniqueTerms(), Optional.of(terms)));
        return deliver();
    }

    /** The term scan's start, or its poll, fails. */
    Optional<Action> scanFailed(RpcException error) {
        List<ScriptedBackend.Call> starts = server.pending(Methods.START_FIELD_TERM_SCAN);
        (starts.isEmpty() ? poll() : starts.getLast()).fail(error);
        return deliver();
    }

    /** Starts a term scan and finishes it with {@code terms}, as the server would. */
    Optional<Action> scan(FieldTerms terms) {
        scanStarted();
        return scanDone(terms);
    }

    /** The job of the stored fields scan starts, and its first poll is sent. */
    long storedFieldsStarted() {
        long job = nextJob++;
        server.last(Methods.START_STORED_FIELDS_SCAN).complete(new JobStarted(job));
        scheduler.advance(10);
        deliver();
        return job;
    }

    /** The stored fields scan is done with {@code fields}. */
    Optional<Action> storedFieldsDone(StoredFields fields) {
        pending(Methods.GET_STORED_FIELDS_SCAN)
                .complete(new GetStoredFieldsScanResult(fields.segments(), Optional.of(fields)));
        return deliver();
    }

    /** The stored fields scan fails. */
    Optional<Action> storedFieldsFailed(RpcException error) {
        pending(Methods.GET_STORED_FIELDS_SCAN).fail(error);
        return deliver();
    }

    /** The jobs the session cancelled on the server. */
    List<Long> cancelled() {
        return server.calls(Methods.CANCEL_JOB).stream()
                .map(call -> ((JobParams) call.params()).jobId())
                .toList();
    }

    private ScriptedBackend.Call poll() {
        return pending(Methods.GET_FIELD_TERM_SCAN);
    }

    private ScriptedBackend.Call pending(io.github.mfuerstenau.leia.protocol.RpcMethod<?, ?> method) {
        List<ScriptedBackend.Call> pending = server.pending(method);
        if (pending.isEmpty()) {
            scheduler.advance(100);
            pending = server.pending(method);
        }
        if (pending.isEmpty()) {
            throw new AssertionError("No " + method.name() + " under way: " + server.names());
        }
        return pending.getLast();
    }
}
