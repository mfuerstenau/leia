package io.github.mfuerstenau.leia.protocol.app.analysis;

import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code startAnalysisScreen}.
 *
 * @param window how many tokens the frontend shows, from 1 to {@code MAX_WINDOW}; {@code
 *     DEFAULT_WINDOW} if empty. A view carries the selected stage's tokens from as many before the
 *     selected one to as many after it (ADR 0141)
 */
public record StartAnalysisScreenParams(OptionalInt window) {

    /** The window unless asked for another. */
    public static final int DEFAULT_WINDOW = 100;

    /** The largest window. */
    public static final int MAX_WINDOW = 1000;

    /** With the default window. */
    public StartAnalysisScreenParams() {
        this(OptionalInt.empty());
    }

    /** With {@code window}, or the default if null. */
    public StartAnalysisScreenParams(@Nullable Integer window) {
        this(window == null ? OptionalInt.empty() : OptionalInt.of(window));
    }
}
