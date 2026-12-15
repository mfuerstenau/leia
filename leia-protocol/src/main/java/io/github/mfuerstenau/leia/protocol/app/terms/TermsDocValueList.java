package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.ListSort;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueEntry;
import java.util.List;
import java.util.Optional;

/**
 * The values of the selected sorted field's doc values, as far as they are fetched, as a window around
 * the selection (ADR 0141, ADR 0167).
 *
 * @param field the field whose values these are; until the first page of another field is in, the one
 *     before
 * @param from the value they start from, if it was sought
 * @param list the list's id, which changes when the list is replaced, not when a page is appended
 * @param offset the place of {@code entries}' first among the values fetched
 * @param size how many values are fetched
 * @param entries the values from {@code offset} on, each with its segments
 * @param more whether there are values after those fetched
 * @param error why the last page could not be fetched; no more are fetched then
 * @param selected the selected value, among those fetched
 * @param sort how the list is sorted where it isn't in its own order (ADR 0170); its window, offset
 *     and selection are in that order
 */
public record TermsDocValueList(
        String field,
        Optional<BytesValue> from,
        long list,
        int offset,
        int size,
        List<DocValueEntry> entries,
        boolean more,
        Optional<Message> error,
        int selected,
        Optional<ListSort> sort) {

    /** The list in its own order. */
    public TermsDocValueList(
            String field,
            Optional<BytesValue> from,
            long list,
            int offset,
            int size,
            List<DocValueEntry> entries,
            boolean more,
            Optional<Message> error,
            int selected) {
        this(field, from, list, offset, size, entries, more, error, selected, Optional.empty());
    }
}
