package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.client.update.Updates;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.AppNotifications;
import io.github.mfuerstenau.leia.protocol.app.update.SetUpdateCheckParams;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateCheckResult;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateFound;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateInfo;
import io.github.mfuerstenau.leia.protocol.version.VersionParams;
import io.github.mfuerstenau.leia.protocol.version.VersionResult;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;
import org.jspecify.annotations.Nullable;

/**
 * The methods {@code getUpdateCheck} and {@code setUpdateCheck}, and the notification {@code
 * updateFound} (ADR 0171): the check runs once per run, at start if the user chose so, or once they
 * turn it on; what it finds goes to the frontend once, on the client's thread, even if it listens
 * only later.
 */
final class UpdateHandler {

    private final Updates updates;
    private final Backend server;
    private final Executor thread;

    /** Where {@code updateFound} goes, once a frontend listens; only on the client's thread. */
    private @Nullable NotificationSink sink;

    /** Whether {@code updateFound} went out; only on the client's thread. */
    private boolean notified;

    UpdateHandler(Updates updates, Backend server, Executor thread) {
        this.updates = updates;
        this.server = server;
        this.thread = thread;
    }

    List<AppHandler<?, ?>> handlers() {
        return List.of(
                AppHandler.of(AppMethods.GET_UPDATE_CHECK, _ -> result()),
                AppHandler.of(AppMethods.SET_UPDATE_CHECK, this::set));
    }

    /** Checks now if the user chose to check at start. */
    void start() {
        updates.startIfOn(this::version, this::found);
    }

    /** Sends {@code updateFound} to {@code sink} from now on, and now if the check found one already. */
    void listen(NotificationSink sink) {
        thread.execute(() -> {
            this.sink = sink;
            notifyFound();
        });
    }

    private UpdateCheckResult set(SetUpdateCheckParams params) {
        updates.setting().save(params.enabled());
        if (params.enabled()) {
            updates.start(this::version, this::found);
        }
        return result();
    }

    private UpdateCheckResult result() {
        return new UpdateCheckResult(
                updates.setting().choice(), updates.setting().canSave(), updates.found());
    }

    private CompletionStage<String> version() {
        return server.call(Methods.VERSION, new VersionParams()).thenApply(VersionResult::version);
    }

    private void found(UpdateInfo release) {
        thread.execute(this::notifyFound);
    }

    private void notifyFound() {
        UpdateInfo release = updates.found();
        NotificationSink listening = sink;
        if (release != null && !notified && listening != null) {
            notified = true;
            listening.notify(AppNotifications.UPDATE_FOUND, new UpdateFound(release));
        }
    }
}
