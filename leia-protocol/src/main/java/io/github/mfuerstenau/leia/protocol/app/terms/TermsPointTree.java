package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.ListSort;
import io.github.mfuerstenau.leia.protocol.points.GetPointTreeResult;
import java.util.List;
import java.util.Optional;

/**
 * The BKD tree of the selected point field (ADR 0041): its visible rows as a window around the
 * selection (ADR 0141), and the points of the leaf opened last.
 *
 * @param field the point field
 * @param tree the tree as the server sent it; empty if it could not be read
 * @param error why it could not be read
 * @param list the list's id, which changes when the tree is fetched again
 * @param offset the place of {@code rows}' first among the visible rows
 * @param size how many rows are visible: the segments, each followed by its cells as far as it is
 *     expanded
 * @param rows the visible rows from {@code offset} on
 * @param selected the selected row, among the visible ones
 * @param leaf the points of the leaf opened last
 * @param sort how the list is sorted where it isn't in its own order (ADR 0170); its window, offset
 *     and selection are in that order
 */
public record TermsPointTree(
        String field,
        Optional<GetPointTreeResult> tree,
        Optional<Message> error,
        long list,
        int offset,
        int size,
        List<PointTreeRow> rows,
        int selected,
        Optional<TermsPointLeaf> leaf,
        Optional<ListSort> sort) {

    /** The list in its own order. */
    public TermsPointTree(
            String field,
            Optional<GetPointTreeResult> tree,
            Optional<Message> error,
            long list,
            int offset,
            int size,
            List<PointTreeRow> rows,
            int selected,
            Optional<TermsPointLeaf> leaf) {
        this(field, tree, error, list, offset, size, rows, selected, leaf, Optional.empty());
    }
}
