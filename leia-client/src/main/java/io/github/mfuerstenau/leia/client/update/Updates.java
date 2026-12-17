package io.github.mfuerstenau.leia.client.update;

import io.github.mfuerstenau.leia.client.platform.Platform;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateCheckChoice;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateInfo;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/**
 * The update check of a run (ADR 0171): the choice, and the check, at most once per run, on a
 * thread of its own, whose newer release, if it finds one, is kept.
 */
public final class Updates {

    private static final Logger LOG = Logger.getLogger(Updates.class.getName());

    private final UpdateSetting setting;
    private final UpdateCheck check;
    private final AtomicBoolean started = new AtomicBoolean();
    private volatile @Nullable UpdateInfo found;

    public Updates(UpdateSetting setting, UpdateCheck check) {
        this.setting = setting;
        this.check = check;
    }

    /** The platform's choice, and the check of {@code -Dleia.update.url} or GitHub's. */
    public static Updates of(Platform platform) {
        return new Updates(UpdateSetting.of(platform), UpdateCheck.fromProperties());
    }

    /** Nothing chosen, nothing saved, and no check: for MCP mode and the tests. */
    public static Updates none() {
        return new Updates(UpdateSetting.none(), UpdateCheck.off());
    }

    public UpdateSetting setting() {
        return setting;
    }

    /** The newer release this run's check found; null while it runs, or if it found none. */
    public @Nullable UpdateInfo found() {
        return found;
    }

    /** {@link #start} if the user chose to check at start. */
    public void startIfOn(Supplier<CompletionStage<String>> version, Consumer<UpdateInfo> onFound) {
        UpdateCheckChoice choice = setting.choice();
        if (choice == UpdateCheckChoice.ON) {
            start(version, onFound);
        } else {
            LOG.info(() -> "Update check: not at start, the choice is " + choice);
        }
    }

    /**
     * Checks, unless a check of this run started already, once {@code version}, the version that
     * runs, is known; {@code onFound} gets a newer release, on the check's thread.
     */
    public void start(Supplier<CompletionStage<String>> version, Consumer<UpdateInfo> onFound) {
        if (!check.enabled()) {
            LOG.info(() -> "Update check: off, -D" + UpdateCheck.URL_PROPERTY + " is empty");
            return;
        }
        if (!started.compareAndSet(false, true)) {
            return;
        }
        version.get().whenComplete((current, failure) -> {
            if (failure != null) {
                LOG.info(() -> "Update check: failed, the version is unknown: " + failure);
                return;
            }
            Thread.ofVirtual()
                    .name("leia-update-check")
                    .start(() -> check.newer(current).ifPresent(release -> {
                        found = release;
                        onFound.accept(release);
                    }));
        });
    }
}
