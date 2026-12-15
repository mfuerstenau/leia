package io.github.mfuerstenau.leia.client.session;

import io.github.mfuerstenau.leia.protocol.NotificationSink;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import org.jspecify.annotations.Nullable;

/**
 * What every screen session (ADR 0140) does with its view: an operation answers the view it made,
 * as a new version if it changed; a change of the session's own work is notified through its {@link
 * ViewVersion}, coalesced; the end of the session is notified once. A session says how its view is
 * made, in {@link #view}.
 *
 * <p>Not thread-safe: everything runs on the client's thread, which {@link #replied} runs the
 * replies of the server's calls on.
 *
 * @param <V> the session's view
 */
public abstract class ViewSession<V> implements ScreenSession {

    private final long id;
    private final Executor clientThread;
    private final ViewVersion version;

    /** What the view showed last, made as version 0. */
    private @Nullable V shown;

    private boolean closed;

    /**
     * @param id the session's id
     * @param sink where the changes are notified
     * @param clientThread runs the replies of the server's calls on the client's thread
     */
    protected ViewSession(long id, NotificationSink sink, Executor clientThread) {
        this.id = id;
        this.clientThread = clientThread;
        this.version = new ViewVersion(id, sink);
    }

    @Override
    public final long id() {
        return id;
    }

    /** The view as version {@code version}. */
    protected abstract V view(long version);

    /**
     * The view that {@link #answer} hands out, {@code content} as version {@code version}: made again,
     * unless a session copies it.
     */
    protected V stamped(V content, long version) {
        return view(version);
    }

    /** After each operation and each change: a session that polls its jobs watches them here. */
    protected void afterEvent() {
        // Nothing to watch.
    }

    /**
     * Before the view of an event is made: what the session asks for itself, such as the next page of
     * a list that a sort loads whole (ADR 0170).
     */
    protected void beforeView() {
        // Nothing to ask for.
    }

    /** Whether the session was closed or ended: its replies and polls change nothing then. */
    protected final boolean isClosed() {
        return closed;
    }

    /** The session is closed: its replies and polls change nothing from now on. */
    protected final void markClosed() {
        closed = true;
    }

    /** The view, as an operation's answer: a new version if it changed, handed out. */
    protected final V answer() {
        beforeView();
        V content = view(0);
        if (!content.equals(shown)) {
            shown = content;
            version.next();
        }
        version.handedOut();
        afterEvent();
        return stamped(content, version.version());
    }

    /** After the session's own work: a new version, notified, if the view changed. */
    protected final void changed() {
        if (closed) {
            return;
        }
        beforeView();
        V content = view(0);
        if (!content.equals(shown)) {
            shown = content;
            version.changed();
        }
        afterEvent();
    }

    /** Runs {@code reply} with the outcome of {@code call} on the client's thread. */
    protected final <R> void replied(CompletableFuture<R> call, BiConsumer<@Nullable R, @Nullable Throwable> reply) {
        // The reply handles the failure itself.
        var _ = call.whenCompleteAsync(reply, clientThread);
    }

    /** The session ended because the index was closed or another opened: says so. */
    @Override
    public void ended() {
        closed = true;
        version.closed();
    }
}
