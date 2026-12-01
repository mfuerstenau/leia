package io.github.mfuerstenau.leia.protocol.app.terms;

import java.util.OptionalInt;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code startTermsScreen}.
 *
 * @param window how many rows of a list the frontend shows, from 1 to {@code MAX_WINDOW}; {@code
 *     DEFAULT_WINDOW} if empty. A view carries each long list from as many rows before its selection
 *     to as many after it (ADR 0141)
 * @param filter the filter of the documents screen to read the postings through (ADR 0032)
 */
public record StartTermsParams(OptionalInt window, OptionalLong filter) {

    /** The window unless asked for another. */
    public static final int DEFAULT_WINDOW = 100;

    /** The largest window. */
    public static final int MAX_WINDOW = 1000;

    /** With the default window and no filter. */
    public StartTermsParams() {
        this(OptionalInt.empty(), OptionalLong.empty());
    }

    /** With {@code window}, or the default if null, and {@code filter}, or none if null. */
    public StartTermsParams(@Nullable Integer window, @Nullable Long filter) {
        this(
                window == null ? OptionalInt.empty() : OptionalInt.of(window),
                filter == null ? OptionalLong.empty() : OptionalLong.of(filter));
    }
}
