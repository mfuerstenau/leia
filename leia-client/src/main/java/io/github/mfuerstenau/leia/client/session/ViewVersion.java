package io.github.mfuerstenau.leia.client.session;

import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.app.AppNotifications;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;

/**
 * The version of a screen session's view (ADR 0140), and the notifications of its changes: a change
 * that the session's own work made is notified, one that an operation made isn't, since the
 * operation's answer carries it. Coalesced: once notified, a change isn't again until the frontend
 * takes a view. The end of the session is always notified, once.
 *
 * <p>Not thread-safe: a session keeps it on the client's thread.
 */
public final class ViewVersion {

    private final long session;
    private final NotificationSink sink;
    private long version;

    /** Whether a notification went out that no view handed out since has answered. */
    private boolean unread;

    private boolean closed;

    /** The version of session {@code session}'s view, which notifies {@code sink}. */
    public ViewVersion(long session, NotificationSink sink) {
        this.session = session;
        this.sink = sink;
    }

    /** The version now; 0 before the first view. */
    public long version() {
        return version;
    }

    /** An operation changed the view: the next version, which its answer carries. */
    public long next() {
        return ++version;
    }

    /** The session's own work changed the view: the next version, notified unless a notification is unread. */
    public long changed() {
        version++;
        if (!unread && !closed) {
            unread = true;
            sink.notify(AppNotifications.SESSION_CHANGED, new SessionChanged(session, version, false));
        }
        return version;
    }

    /** A view went to the frontend, so the next change is notified again. */
    public void handedOut() {
        unread = false;
    }

    /** The session ended: says so once, with the last version. */
    public void closed() {
        if (!closed) {
            closed = true;
            sink.notify(AppNotifications.SESSION_CHANGED, new SessionChanged(session, version, true));
        }
    }
}
