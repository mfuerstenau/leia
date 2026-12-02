package io.github.mfuerstenau.leia.protocol.app.check;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code toggleCheck} (ADR 0146).
 *
 * @param session the check screen's session
 * @param index the index to mark or clear, by its position among the view's {@code indexes}
 * @param segment the segment of that index to mark or clear, by its name; absent marks or clears the
 *     index with all its segments
 */
public record CheckToggleParams(long session, int index, Optional<String> segment) {

    /** The index at {@code index}, or its segment {@code segment} if not null. */
    public CheckToggleParams(long session, int index, @Nullable String segment) {
        this(session, index, Optional.ofNullable(segment));
    }
}
