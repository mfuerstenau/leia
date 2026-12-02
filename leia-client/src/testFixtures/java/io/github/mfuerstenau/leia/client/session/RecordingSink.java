package io.github.mfuerstenau.leia.client.session;

import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppNotifications;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import java.util.ArrayList;
import java.util.List;

/** A sink that keeps the notifications it got. */
public final class RecordingSink implements NotificationSink {

    private final List<SessionChanged> changes = new ArrayList<>();

    @Override
    public synchronized <P> void notify(RpcNotification<P> notification, P params) {
        if (!notification.equals(AppNotifications.SESSION_CHANGED)) {
            throw new AssertionError("Unknown notification " + notification);
        }
        changes.add((SessionChanged) params);
    }

    /** The {@code sessionChanged} notifications so far. */
    public synchronized List<SessionChanged> changes() {
        return List.copyOf(changes);
    }

    /** Forgets them. */
    public synchronized void clear() {
        changes.clear();
    }
}
