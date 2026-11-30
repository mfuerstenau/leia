package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.client.overview.OverviewSession;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.overview.StartOverviewParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The screen sessions of one {@link AppBackend} (ADR 0140), by id. Each knows the {@link
 * OpenedIndex.Stamp} of the index it shows: before any method of a session, and after each open,
 * reopen and close, a session of an index that is no longer open ends, and one of an index reopened
 * since takes its new statistics.
 *
 * <p>Not thread-safe: only on the client's thread.
 */
final class Sessions {

    private static final Logger LOG = Logger.getLogger(Sessions.class.getName());

    /** A session, and the stamp of the index it shows. */
    private static final class Entry {
        final OverviewSession session;
        OpenedIndex.Stamp stamp;

        Entry(OverviewSession session, OpenedIndex.Stamp stamp) {
            this.session = session;
            this.stamp = stamp;
        }
    }

    private final Backend server;
    private final ClientThread thread;
    private final OpenedIndex opened;
    private final Map<Long, Entry> sessions = new LinkedHashMap<>();
    private long nextId = 1;

    /** Where the sessions' notifications go, once a frontend listens. */
    private volatile NotificationSink sink = NotificationSink.NONE;

    /** Hands each notification to {@link #sink} as it is then. */
    private final NotificationSink forward = new NotificationSink() {
        @Override
        public <P> void notify(RpcNotification<P> notification, P params) {
            sink.notify(notification, params);
        }
    };

    Sessions(Backend server, ClientThread thread, OpenedIndex opened) {
        this.server = server;
        this.thread = thread;
        this.opened = opened;
    }

    /** Sends the sessions' notifications to {@code sink} from now on. */
    void listen(NotificationSink sink) {
        this.sink = sink;
    }

    /**
     * Starts the overview of the open index, and answers its first view.
     *
     * @throws RpcException {@code NO_INDEX_OPEN}, {@code NO_READER}, {@code INVALID_PARAMS} for a top
     *     N out of range, or as {@code getIndexStats} fails
     */
    OverviewView startOverview(StartOverviewParams params) throws RpcException {
        int topN = params.topN().orElse(StartOverviewParams.DEFAULT_TOP_N);
        OverviewSession.checkTopN(topN);
        OpenedIndex.State state =
                opened.current().orElseThrow(() -> new RpcException(ErrorCode.NO_INDEX_OPEN, "No index is open"));
        if (state.mode() == OpenMode.DIRECTORY_ONLY) {
            throw new RpcException(ErrorCode.NO_READER, "Opened without a reader: only the commits can be read");
        }
        // Before the statistics: a reopen in between makes the session take them again.
        OpenedIndex.Stamp stamp = opened.stamp();
        GetIndexStatsResult stats = IndexStats.of(server);
        long id = nextId++;
        OverviewSession session =
                new OverviewSession(id, server, thread, thread, forward, stats, state.skipped(), topN);
        sessions.put(id, new Entry(session, stamp));
        return session.view();
    }

    /**
     * The overview's session {@code id}, as the index is now.
     *
     * @throws RpcException {@code SESSION_NOT_FOUND} if there is none, or it ended
     */
    OverviewSession overview(long id) throws RpcException {
        Entry entry = sessions.get(id);
        if (entry == null || !sync(entry)) {
            throw new RpcException(ErrorCode.SESSION_NOT_FOUND, "No overview session " + id);
        }
        return entry.session;
    }

    /** Closes session {@code id}, which stops its jobs; false if there is none. */
    boolean close(long id) {
        Entry entry = sessions.remove(id);
        if (entry == null) {
            return false;
        }
        entry.session.close();
        return true;
    }

    /** Brings every session up to the index as it is now. */
    void syncAll() {
        for (Entry entry : new ArrayList<>(sessions.values())) {
            sync(entry);
        }
    }

    /** Closes every session, which stops their jobs, without a notification: the frontend goes. */
    void closeAll() {
        List<Entry> all = new ArrayList<>(sessions.values());
        sessions.clear();
        all.forEach(entry -> entry.session.close());
    }

    /**
     * Brings {@code entry} up to the index: it ends if another index is open, or none, and takes the
     * new statistics after a reopen that changed the index.
     *
     * @return whether it goes on
     */
    private boolean sync(Entry entry) {
        OpenedIndex.Stamp now = opened.stamp();
        if (now.equals(entry.stamp)) {
            return true;
        }
        if (now.epoch() == entry.stamp.epoch()) {
            try {
                entry.session.reopened(IndexStats.of(server));
                entry.stamp = now;
                return true;
            } catch (RpcException | RuntimeException e) {
                LOG.log(Level.WARNING, e, () -> "Session " + entry.session.id() + " ends: the reopened index fails");
            }
        }
        sessions.remove(entry.session.id());
        entry.session.ended();
        return false;
    }
}
