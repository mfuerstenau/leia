package io.github.mfuerstenau.leia.protocol.app.update;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Result of {@code getUpdateCheck} and {@code setUpdateCheck} (ADR 0171).
 *
 * @param choice what the user chose, or {@code UNSET} while nobody was asked
 * @param canSave whether a choice can be saved: there is a user config folder to save it in; a
 *     frontend that can't save one doesn't ask
 * @param newer the newer release that this run's check found; none while it runs, if it found none
 *     or failed, or if it didn't run
 */
public record UpdateCheckResult(UpdateCheckChoice choice, boolean canSave, Optional<UpdateInfo> newer) {

    /** With {@code newer}, or none. */
    public UpdateCheckResult(UpdateCheckChoice choice, boolean canSave, @Nullable UpdateInfo newer) {
        this(choice, canSave, Optional.ofNullable(newer));
    }
}
