package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import java.util.Optional;

/**
 * The selected field's doc values as a whole (ADR 0167): a sorted field's values, and for any field
 * the count of its doc values and, for a sorted one, their comparison with its terms, once asked for.
 * Both are kept for each field while the session lives, until the index is reopened.
 *
 * @param field the field
 * @param type its doc values type
 * @param values its values, if it is sorted and they are fetched
 * @param number how a numeric field's numbers are shown
 * @param stats the count, once asked for
 * @param comparison the comparison with the terms, once asked for
 * @param canCompare whether {@code compareTermsDocValues} works: the field is sorted
 * @param search the selected value, for a search for the documents that have it
 */
public record TermsDocValues(
        String field,
        DocValuesType type,
        Optional<TermsDocValueList> values,
        DocValuesNumber number,
        Optional<TermsDocValuesStats> stats,
        Optional<TermsDocValuesComparison> comparison,
        boolean canCompare,
        Optional<TermsDocValueSearch> search) {}
