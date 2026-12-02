package io.github.mfuerstenau.leia.protocol.app.log;

import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code startLogWindow} (ADR 0151).
 *
 * @param window how many lines the frontend shows, from 1 to {@code MAX_WINDOW}; {@code
 *     DEFAULT_WINDOW} if empty. A view carries the lines from as many before its anchor to as many
 *     after it
 */
public record StartLogWindowParams(OptionalInt window) {

    /** The window unless asked for another. */
    public static final int DEFAULT_WINDOW = 100;

    /** The largest window. */
    public static final int MAX_WINDOW = 1000;

    /** With the default window. */
    public StartLogWindowParams() {
        this(OptionalInt.empty());
    }

    /** With {@code window}, or the default if null. */
    public StartLogWindowParams(@Nullable Integer window) {
        this(window == null ? OptionalInt.empty() : OptionalInt.of(window));
    }
}
