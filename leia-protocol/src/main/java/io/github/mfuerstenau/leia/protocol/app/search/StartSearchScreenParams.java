package io.github.mfuerstenau.leia.protocol.app.search;

import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code startSearchScreen}.
 *
 * @param window how many rows of a list the frontend shows, from 1 to {@code MAX_WINDOW}; {@code
 *     DEFAULT_WINDOW} if empty. A view carries the hits from as many rows before the selected one to
 *     as many after it (ADR 0141)
 */
public record StartSearchScreenParams(OptionalInt window) {

    /** The window unless asked for another. */
    public static final int DEFAULT_WINDOW = 100;

    /** The largest window. */
    public static final int MAX_WINDOW = 1000;

    /** With the default window. */
    public StartSearchScreenParams() {
        this(OptionalInt.empty());
    }

    /** With {@code window}, or the default if null. */
    public StartSearchScreenParams(@Nullable Integer window) {
        this(window == null ? OptionalInt.empty() : OptionalInt.of(window));
    }
}
