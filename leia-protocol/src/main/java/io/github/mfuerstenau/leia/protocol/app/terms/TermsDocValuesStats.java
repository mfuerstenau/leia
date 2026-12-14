package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesStats;
import java.util.List;
import java.util.Optional;

/**
 * The count of the selected field's doc values (ADR 0167): running, done or failed.
 *
 * @param running whether the count runs
 * @param documentsRead the documents read so far
 * @param stats the outcome, once done; its numbers as Lucene keeps them
 * @param numbers of a numeric field, the numbers that most documents have, in the row's format
 * @param min of a numeric field, its smallest number in the row's format
 * @param max of a numeric field, its largest number in the row's format
 * @param error why the count failed
 */
public record TermsDocValuesStats(
        boolean running,
        long documentsRead,
        Optional<DocValuesStats> stats,
        List<TermsDocValueNumber> numbers,
        Optional<String> min,
        Optional<String> max,
        Optional<Message> error) {}
