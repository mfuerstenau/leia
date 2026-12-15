package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.ListSort;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.terms.Posting;
import io.github.mfuerstenau.leia.protocol.terms.PostingsFilter;
import java.util.List;
import java.util.Optional;

/**
 * The postings of the selected term, as far as they are fetched, as a window around the selection
 * (ADR 0141).
 *
 * @param field the term's field
 * @param term the term
 * @param filter the filter they were read through (ADR 0032)
 * @param docFreq the documents with the term
 * @param list the list's id, which changes when the list is replaced, not when a page is appended
 * @param offset the place of {@code postings}' first among the postings fetched
 * @param size how many postings are fetched
 * @param postings the postings from {@code offset} on
 * @param more whether there are postings after those fetched
 * @param error why the last page could not be fetched; no more are fetched then
 * @param selected the selected posting, among those fetched
 * @param sort how the list is sorted where it isn't in its own order (ADR 0170); its window, offset
 *     and selection are in that order
 */
public record TermsPostingList(
        String field,
        BytesValue term,
        Optional<PostingsFilter> filter,
        int docFreq,
        long list,
        int offset,
        int size,
        List<Posting> postings,
        boolean more,
        Optional<Message> error,
        int selected,
        Optional<ListSort> sort) {

    /** The list in its own order. */
    public TermsPostingList(
            String field,
            BytesValue term,
            Optional<PostingsFilter> filter,
            int docFreq,
            long list,
            int offset,
            int size,
            List<Posting> postings,
            boolean more,
            Optional<Message> error,
            int selected) {
        this(field, term, filter, docFreq, list, offset, size, postings, more, error, selected, Optional.empty());
    }
}
