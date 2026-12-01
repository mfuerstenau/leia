package io.github.mfuerstenau.leia.client.session;

import java.util.List;

/**
 * The rows of a list that a view's window carries (ADR 0141 §1): from {@code from} to before {@code
 * to}.
 */
public record Slice(int from, int to) {

    /** The window of {@code size} rows around row {@code selected}, {@code window} rows on either side. */
    public static Slice around(int selected, int size, int window) {
        if (size == 0) {
            return new Slice(0, 0);
        }
        int at = Math.clamp(selected, 0, size - 1);
        return new Slice(Math.max(0, at - window), Math.min(size, at + window + 1));
    }

    /** The rows of {@code rows} in the window. */
    public <T> List<T> of(List<T> rows) {
        return List.copyOf(rows.subList(from, to));
    }
}
