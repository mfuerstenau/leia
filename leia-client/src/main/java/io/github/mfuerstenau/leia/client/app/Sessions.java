package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.client.documents.DocumentsSession;
import io.github.mfuerstenau.leia.client.overview.OverviewSession;
import io.github.mfuerstenau.leia.client.search.SearchSession;
import io.github.mfuerstenau.leia.client.session.ScreenSession;
import io.github.mfuerstenau.leia.client.terms.TermsSession;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsView;
import io.github.mfuerstenau.leia.protocol.app.documents.StartDocumentsParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.overview.StartOverviewParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchView;
import io.github.mfuerstenau.leia.protocol.app.search.StartSearchScreenParams;
import io.github.mfuerstenau.leia.protocol.app.terms.StartTermsParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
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
        final ScreenSession session;
        OpenedIndex.Stamp stamp;

        Entry(ScreenSession session, OpenedIndex.Stamp stamp) {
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
        OpenedIndex.State state = readerState();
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
     * Starts the terms screen of the open index, and answers its first view.
     *
     * @throws RpcException {@code NO_INDEX_OPEN}, {@code NO_READER}, {@code INVALID_PARAMS} for a
     *     window out of range, or as {@code getIndexStats} fails
     */
    TermsView startTerms(StartTermsParams params) throws RpcException {
        int window = params.window().orElse(StartTermsParams.DEFAULT_WINDOW);
        TermsSession.checkWindow(window);
        OpenedIndex.State state = readerState();
        OpenedIndex.Stamp stamp = opened.stamp();
        GetIndexStatsResult stats = IndexStats.of(server);
        long id = nextId++;
        Long filter = params.filter().isPresent() ? params.filter().getAsLong() : null;
        TermsSession session =
                new TermsSession(id, server, thread, forward, stats.fields(), state.features(), window, filter);
        sessions.put(id, new Entry(session, stamp));
        return session.start();
    }

    /**
     * Starts the documents screen of the open index, and answers its first view, which fetches its
     * first document.
     *
     * @throws RpcException {@code NO_INDEX_OPEN}, {@code NO_READER}, {@code INVALID_PARAMS} for a
     *     document out of range, or as {@code getIndexStats} fails
     */
    DocumentsView startDocuments(StartDocumentsParams params) throws RpcException {
        OpenedIndex.State state = readerState();
        OpenedIndex.Stamp stamp = opened.stamp();
        GetIndexStatsResult stats = IndexStats.of(server);
        Integer docId = params.docId().isPresent() ? params.docId().getAsInt() : null;
        if (docId != null) {
            DocumentsSession.checkDocument(docId, stats.maxDoc());
        }
        long id = nextId++;
        DocumentsSession session = new DocumentsSession(id, server, thread, thread, forward, stats, state.features());
        sessions.put(id, new Entry(session, stamp));
        return session.start(docId);
    }

    /**
     * Starts the search screen of the open index, and answers its first view.
     *
     * @throws RpcException {@code NO_INDEX_OPEN}, {@code NO_READER}, {@code INVALID_PARAMS} for a
     *     window out of range, or as {@code getIndexStats} fails
     */
    SearchView startSearch(StartSearchScreenParams params) throws RpcException {
        int window = params.window().orElse(StartSearchScreenParams.DEFAULT_WINDOW);
        SearchSession.checkWindow(window);
        OpenedIndex.State state = readerState();
        OpenedIndex.Stamp stamp = opened.stamp();
        GetIndexStatsResult stats = IndexStats.of(server);
        long id = nextId++;
        SearchSession session = new SearchSession(id, server, thread, thread, forward, stats, state.features(), window);
        sessions.put(id, new Entry(session, stamp));
        return session.start();
    }

    /** @throws RpcException {@code NO_INDEX_OPEN} or {@code NO_READER} unless an index with a reader is open */
    private OpenedIndex.State readerState() throws RpcException {
        OpenedIndex.State state =
                opened.current().orElseThrow(() -> new RpcException(ErrorCode.NO_INDEX_OPEN, "No index is open"));
        if (state.mode() == OpenMode.DIRECTORY_ONLY) {
            throw new RpcException(ErrorCode.NO_READER, "Opened without a reader: only the commits can be read");
        }
        return state;
    }

    /**
     * The overview's session {@code id}, as the index is now.
     *
     * @throws RpcException {@code SESSION_NOT_FOUND} if there is none, it ended, or it is another screen's
     */
    OverviewSession overview(long id) throws RpcException {
        return session(id, OverviewSession.class, "overview");
    }

    /**
     * The terms screen's session {@code id}, as the index is now.
     *
     * @throws RpcException {@code SESSION_NOT_FOUND} if there is none, it ended, or it is another screen's
     */
    TermsSession terms(long id) throws RpcException {
        return session(id, TermsSession.class, "terms");
    }

    /**
     * The documents screen's session {@code id}, as the index is now.
     *
     * @throws RpcException {@code SESSION_NOT_FOUND} if there is none, it ended, or it is another screen's
     */
    DocumentsSession documents(long id) throws RpcException {
        return session(id, DocumentsSession.class, "documents");
    }

    /**
     * The search screen's session {@code id}, as the index is now.
     *
     * @throws RpcException {@code SESSION_NOT_FOUND} if there is none, it ended, or it is another screen's
     */
    SearchSession search(long id) throws RpcException {
        return session(id, SearchSession.class, "search");
    }

    private <S extends ScreenSession> S session(long id, Class<S> type, String screen) throws RpcException {
        Entry entry = sessions.get(id);
        if (entry == null || !type.isInstance(entry.session) || !sync(entry)) {
            throw new RpcException(ErrorCode.SESSION_NOT_FOUND, "No " + screen + " session " + id);
        }
        return type.cast(entry.session);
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
                GetIndexStatsResult stats = IndexStats.of(server);
                var features = opened.current().map(OpenedIndex.State::features);
                if (features.isPresent()) {
                    entry.session.reopened(stats, features.get());
                } else {
                    entry.session.reopened(stats);
                }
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
