package io.github.mfuerstenau.leia.protocol.app.check;

import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code startCheckScreen} (ADR 0146).
 *
 * @param window how many lines of the output the frontend shows, from 1 to {@code MAX_WINDOW};
 *     {@code DEFAULT_WINDOW} if empty. A view carries the output from as many lines before its anchor
 *     to as many after it
 */
public record StartCheckScreenParams(OptionalInt window) {

    /** The window unless asked for another. */
    public static final int DEFAULT_WINDOW = 100;

    /** The largest window. */
    public static final int MAX_WINDOW = 1000;

    /** With the default window. */
    public StartCheckScreenParams() {
        this(OptionalInt.empty());
    }

    /** With {@code window}, or the default if null. */
    public StartCheckScreenParams(@Nullable Integer window) {
        this(window == null ? OptionalInt.empty() : OptionalInt.of(window));
    }
}
