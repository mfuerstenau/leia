package io.github.mfuerstenau.leia.protocol.terms;

import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Params of {@code getTerms}.
 *
 * @param field the field
 * @param from the first term of the page, or else the term after it; absent for the first term of
 *     the field. A {@code next} from an earlier page continues where that page ended.
 * @param limit the most terms the page has from {@code from} on, from 1 to {@code MAX_LIMIT}
 * @param before with {@code from}, up to this many of the terms just before it too, from 0 to {@code
 *     MAX_BEFORE}, ahead of the page (ADR 0164); ignored without {@code from}
 */
public record GetTermsParams(String field, Optional<BytesValue> from, int limit, OptionalInt before) {

    /** The largest {@code limit} the server accepts. */
    public static final int MAX_LIMIT = 1000;

    /** The largest {@code before} the server accepts. */
    public static final int MAX_BEFORE = 100;

    /** A page from {@code from} on, without the terms before it. */
    public GetTermsParams(String field, Optional<BytesValue> from, int limit) {
        this(field, from, limit, OptionalInt.empty());
    }
}
