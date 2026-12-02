package io.github.mfuerstenau.leia.client.terms;

import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import org.jspecify.annotations.Nullable;

/**
 * A document that contains a term: a posting, as the documents screen shows it.
 *
 * @param index the posting's place among the term's postings, from 0
 * @param freq how often the term occurs in the document; empty if frequencies are not indexed
 */
public record TermHit(
        String field,
        BytesValue term,
        int docId,
        int index,
        int docFreq,
        @Nullable Integer freq) {}
