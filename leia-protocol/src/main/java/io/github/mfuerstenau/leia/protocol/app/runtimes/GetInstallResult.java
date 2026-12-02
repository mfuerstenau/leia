package io.github.mfuerstenau.leia.protocol.app.runtimes;

import java.util.List;
import java.util.Optional;

/**
 * Result of {@code getInstall}.
 *
 * @param state where it is
 * @param runtimes the runtimes it takes on, in the plan's order
 * @param jarCount the jars to download
 * @param total the bytes to download
 * @param done the bytes downloaded so far
 * @param question what it waits for, in {@link InstallState#WAITING_FOR_MIRROR}
 * @param outcome how it ended, once {@link InstallState#DONE}
 */
public record GetInstallResult(
        InstallState state,
        List<InstallRuntimeProgress> runtimes,
        int jarCount,
        long total,
        long done,
        Optional<InstallQuestion> question,
        Optional<InstallOutcome> outcome) {}
