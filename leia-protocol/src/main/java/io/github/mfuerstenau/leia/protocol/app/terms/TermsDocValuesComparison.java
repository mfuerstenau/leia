package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesComparison;
import java.util.Optional;

/**
 * The selected sorted field's doc values compared with its terms (ADR 0167): running, done or failed.
 *
 * @param running whether the comparison runs
 * @param read the values and terms read so far
 * @param comparison the outcome, once done
 * @param summary what the outcome says in a line, such as that the terms are the values lowercased
 * @param error why the comparison failed
 */
public record TermsDocValuesComparison(
        boolean running,
        long read,
        Optional<DocValuesComparison> comparison,
        Optional<Message> summary,
        Optional<Message> error) {}
