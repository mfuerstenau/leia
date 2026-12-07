package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.terms.TermEntry;
import java.util.List;
import java.util.Optional;

/**
 * The terms of the selected field, as far as they are fetched, as a window around the selection (ADR
 * 0141).
 *
 * @param field the field whose terms these are; until the first page of another field is in, the one
 *     before
 * @param from the term they start from, if it was sought
 * @param list the list's id, which changes when the list is replaced, not when a page is appended
 * @param offset the place of {@code entries}' first among the terms fetched
 * @param size how many terms are fetched
 * @param entries the terms from {@code offset} on
 * @param more whether there are terms after those fetched
 * @param error why the last page could not be fetched; no more are fetched then
 * @param selected the selected term, among those fetched
 */
public record TermsTermList(
        String field,
        Optional<BytesValue> from,
        long list,
        int offset,
        int size,
        List<TermEntry> entries,
        boolean more,
        Optional<Message> error,
        int selected) {}
