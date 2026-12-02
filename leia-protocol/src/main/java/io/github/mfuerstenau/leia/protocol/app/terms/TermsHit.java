package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import java.util.OptionalInt;

/**
 * The selected posting, as the documents screen shows it.
 *
 * @param field the term's field
 * @param term the term
 * @param docId the document
 * @param index the posting's place among the term's postings, from 0
 * @param docFreq the documents with the term
 * @param freq how often the term occurs in the document; empty if frequencies are not indexed
 */
public record TermsHit(String field, BytesValue term, int docId, int index, int docFreq, OptionalInt freq) {}
