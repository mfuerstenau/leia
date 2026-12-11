package io.github.mfuerstenau.leia.protocol.app.analysis;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.Optional;

/**
 * Whether the terms of the analysis shown are in the shown field of the open index (ADR 0159): the
 * last step's distinct terms looked up in the field's term dictionary. A term in no document hints
 * that the index was analyzed otherwise.
 *
 * @param field the field the terms were looked up in
 * @param checking whether the lookup is under way, whose result comes with a {@code sessionChanged}
 * @param terms how many distinct terms were looked up
 * @param missing how many of them no document holds
 * @param partial whether there were more distinct terms than {@code GetTermDocFreqsParams.MAX_TERMS},
 *     of which only the first were looked up
 * @param summary the outcome in words, such as {@code 2 of 9 terms in no document of title}; none
 *     while checking or after a failure
 * @param error why the lookup failed; none otherwise
 */
public record AnalysisInIndex(
        String field,
        boolean checking,
        int terms,
        int missing,
        boolean partial,
        Optional<Message> summary,
        Optional<Message> error) {}
