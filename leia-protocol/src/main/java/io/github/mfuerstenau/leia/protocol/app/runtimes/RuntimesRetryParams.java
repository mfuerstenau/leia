package io.github.mfuerstenau.leia.protocol.app.runtimes;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code answerRuntimesRetry} (ADR 0124, ADR 0148).
 *
 * @param session the runtimes window's session
 * @param answer what the install does with the failed jar
 * @param mirror for {@link InstallAnswer#RETRY}, the mirror to retry from, one of the retry's or a URL
 *     of the user's own; it is the first from then on
 */
public record RuntimesRetryParams(long session, InstallAnswer answer, Optional<String> mirror) {

    public RuntimesRetryParams(long session, InstallAnswer answer, @Nullable String mirror) {
        this(session, answer, Optional.ofNullable(mirror));
    }
}
