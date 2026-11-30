package io.github.mfuerstenau.leia.protocol.app;

import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import java.util.List;
import java.util.Optional;

/**
 * The registry of the notifications that the client sends a frontend (ADR 0140), each with its
 * params record (AGENTS.md, hard rule 3). A frontend hands the client a {@code NotificationSink} to
 * get them; {@code leia --rpc} writes them as JSON-RPC notifications, without an {@code id}.
 */
public final class AppNotifications {

    /**
     * A screen session's view changed through the session's own work, such as a scan's progress, and
     * the frontend may fetch it, with the screen's {@code get<Screen>}. Coalesced: at most one per
     * session until the frontend takes a view; the last one, once the session ended, has {@code
     * closed}.
     */
    public static final RpcNotification<SessionChanged> SESSION_CHANGED =
            new RpcNotification<>("sessionChanged", SessionChanged.class);

    public static final List<RpcNotification<?>> ALL = List.of(SESSION_CHANGED);

    private AppNotifications() {}

    public static Optional<RpcNotification<?>> byName(String name) {
        return ALL.stream()
                .filter(notification -> notification.name().equals(name))
                .findFirst();
    }
}
