package io.github.mfuerstenau.leia.protocol;

/**
 * Where the client sends its notifications (ADR 0140), such as {@code sessionChanged}: {@code leia
 * --rpc} writes each as a JSON-RPC notification, the TUI hands it to its UI thread.
 *
 * <p>Called on the client's thread, so an implementation hands the notification on and never
 * blocks.
 */
public interface NotificationSink {

    /** A sink that drops every notification, for a frontend that doesn't listen. */
    NotificationSink NONE = new NotificationSink() {
        @Override
        public <P> void notify(RpcNotification<P> notification, P params) {
            // Nobody listens.
        }
    };

    /** Sends {@code notification} with {@code params}. */
    <P> void notify(RpcNotification<P> notification, P params);
}
