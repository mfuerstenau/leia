package io.github.mfuerstenau.leia.protocol.app.runtimes;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code answerInstall}.
 *
 * @param jobId the install, as {@code startInstall} returned it
 * @param answer what to do
 * @param mirror for {@link InstallAnswer#RETRY}, the URI of the mirror to retry from: one of the
 *     question's mirrors, or another {@code https} URL of a mirror of Maven Central
 */
public record AnswerInstallParams(long jobId, InstallAnswer answer, Optional<String> mirror) {

    /** An answer without a mirror: {@link InstallAnswer#SKIP} or {@link InstallAnswer#ABORT}. */
    public AnswerInstallParams(long jobId, InstallAnswer answer) {
        this(jobId, answer, Optional.empty());
    }

    public AnswerInstallParams(long jobId, InstallAnswer answer, @Nullable String mirror) {
        this(jobId, answer, Optional.ofNullable(mirror));
    }
}
