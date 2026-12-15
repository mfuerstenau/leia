package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.app.session.ListSort;
import io.github.mfuerstenau.leia.protocol.points.LeafPoint;
import java.util.List;
import java.util.Optional;

/**
 * The points of the leaf opened last, as a window around the selected one (ADR 0141).
 *
 * @param segment the leaf's segment
 * @param path the leaf's child positions from its segment's root
 * @param cellSize the points in the leaf
 * @param list the list's id, which changes when another leaf is opened
 * @param offset the place of {@code points}' first among the points fetched
 * @param size how many points are fetched
 * @param points the points from {@code offset} on
 * @param pointsCut whether the server sent fewer points than the leaf has
 * @param selected the selected point, among those fetched
 * @param sort how the list is sorted where it isn't in its own order (ADR 0170); its window, offset
 *     and selection are in that order
 */
public record TermsPointLeaf(
        int segment,
        List<Integer> path,
        long cellSize,
        long list,
        int offset,
        int size,
        List<LeafPoint> points,
        boolean pointsCut,
        int selected,
        Optional<ListSort> sort) {

    /** The list in its own order. */
    public TermsPointLeaf(
            int segment,
            List<Integer> path,
            long cellSize,
            long list,
            int offset,
            int size,
            List<LeafPoint> points,
            boolean pointsCut,
            int selected) {
        this(segment, path, cellSize, list, offset, size, points, pointsCut, selected, Optional.empty());
    }
}
