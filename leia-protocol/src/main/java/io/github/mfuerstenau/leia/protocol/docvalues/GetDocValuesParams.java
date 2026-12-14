package io.github.mfuerstenau.leia.protocol.docvalues;

import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Params of {@code getDocValues}: a page of a sorted field's doc values, as {@code getTerms} pages
 * terms (ADR 0164, ADR 0167).
 *
 * @param field a field with {@code SORTED} or {@code SORTED_SET} doc values
 * @param from the first value of the page, or else the value after it; absent for the first value
 * @param limit the most values the page has from {@code from} on, from 1 to {@code MAX_LIMIT}
 * @param before with {@code from}, up to this many of the values just before it too, from 0 to {@code
 *     MAX_BEFORE}, ahead of the page; ignored without {@code from}
 */
public record GetDocValuesParams(String field, Optional<BytesValue> from, int limit, OptionalInt before) {

    /** The largest {@code limit} the server accepts. */
    public static final int MAX_LIMIT = 1000;

    /** The largest {@code before} the server accepts. */
    public static final int MAX_BEFORE = 100;

    /** A page from {@code from} on, without the values before it. */
    public GetDocValuesParams(String field, Optional<BytesValue> from, int limit) {
        this(field, from, limit, OptionalInt.empty());
    }
}
