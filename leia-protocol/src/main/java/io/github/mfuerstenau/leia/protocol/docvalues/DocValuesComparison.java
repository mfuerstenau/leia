package io.github.mfuerstenau.leia.protocol.docvalues;

import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import java.util.List;

/**
 * A sorted field's doc values compared with its terms, value by value in byte order (ADR 0167). Deleted
 * documents' values and terms count, as they are in the segments.
 *
 * @param field the field
 * @param both the values that are terms too
 * @param onlyDocValues the values that are no term
 * @param onlyTerms the terms that are no value
 * @param firstOnlyDocValues the first of {@code onlyDocValues}, in byte order
 * @param firstOnlyTerms the first of {@code onlyTerms}, in byte order
 * @param lowercaseChecked of {@code onlyDocValues}, how many the comparison looked up once lowercased;
 *     the first {@code MAX_LOWERCASE_CHECKED}
 * @param lowercaseTerms of those, how many are a term once lowercased: the terms are the values with a
 *     lowercasing analyzer or normalizer
 * @param termsLowercaseChecked of {@code onlyTerms}, how many the comparison looked up once lowercased;
 *     the first {@code MAX_LOWERCASE_CHECKED}
 * @param lowercaseValues of those, how many are a value once lowercased: the doc values are a sort key
 *     of the terms, lowercased
 */
public record DocValuesComparison(
        String field,
        long both,
        long onlyDocValues,
        long onlyTerms,
        List<BytesValue> firstOnlyDocValues,
        List<BytesValue> firstOnlyTerms,
        long lowercaseChecked,
        long lowercaseTerms,
        long termsLowercaseChecked,
        long lowercaseValues) {

    /** The most entries only in either side that are looked up once lowercased, per side. */
    public static final int MAX_LOWERCASE_CHECKED = 10_000;
}
