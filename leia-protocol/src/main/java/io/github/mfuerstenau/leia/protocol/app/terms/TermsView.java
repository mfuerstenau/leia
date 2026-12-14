package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionView;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * What the terms screen shows (ADR 0007, ADR 0041, ADR 0085, ADR 0140, ADR 0141): the result of
 * {@code startTermsScreen}, {@code getTermsScreen} and each of the terms screen's operations. Of the
 * selected row, it has what that row shows: its terms and postings, its BKD tree, its HNSW graphs, or
 * its doc values.
 *
 * @param session the terms screen's session
 * @param version the version of this view, which goes up exactly when what it shows changes
 * @param rows the fields with postings, points, vectors or doc values, in field number order
 * @param selectedRow the selected row of {@code rows}; empty without rows
 * @param focus the column that takes the selection's moves
 * @param filter the filter of the documents screen that the postings are read through (ADR 0032)
 * @param onlyFiltered whether only the postings in the filter are shown, rather than all of them
 *     marked
 * @param note what the last operation said, such as that a segment has no graph
 * @param loading whether a fetch is under way
 * @param waiting whether the selected row's tree or graphs are being fetched while the focus is past
 *     the fields: a frontend holds its input until they are in
 * @param stepping whether a {@code stepTermsPosting} waits for the next page of postings
 * @param canSeek whether {@code seekTerms} works: the selected row shows terms, or a sorted field's
 *     doc values
 * @param terms the selected field's terms, if its row shows terms and they are fetched
 * @param postings the selected term's postings, if they are fetched
 * @param pointTree the selected field's BKD tree, if its row shows points and it is fetched
 * @param graph the selected field's HNSW graphs, if its row shows them and they are fetched
 * @param open what Enter does on the focused column
 * @param hit the selected posting, as the documents screen shows it
 * @param document the document the focused selection points at
 * @param search the term a search from here looks for
 * @param exportField the field whose terms an export writes
 * @param docValues the selected field's doc values, if its row shows them (ADR 0167)
 */
public record TermsView(
        long session,
        long version,
        List<TermsFieldRow> rows,
        OptionalInt selectedRow,
        TermsColumn focus,
        OptionalLong filter,
        boolean onlyFiltered,
        Optional<Message> note,
        boolean loading,
        boolean waiting,
        boolean stepping,
        boolean canSeek,
        Optional<TermsTermList> terms,
        Optional<TermsPostingList> postings,
        Optional<TermsPointTree> pointTree,
        Optional<TermsKnnGraph> graph,
        TermsOpen open,
        Optional<TermsHit> hit,
        Optional<TermsDocument> document,
        Optional<TermsSearch> search,
        Optional<String> exportField,
        Optional<TermsDocValues> docValues)
        implements SessionView {}
