package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.points.PointValue;
import java.util.List;
import java.util.Optional;

/**
 * A visible row of a BKD tree (ADR 0041): a segment's root cell, or a cell below an expanded one.
 *
 * @param segment the segment
 * @param path the child positions from the segment's root; empty for the root, so its length is the
 *     row's depth
 * @param name the segment's name, for a root
 * @param min the smallest value in the cell
 * @param max the largest value in the cell
 * @param size the points in the cell
 * @param leaf whether the cell is a leaf; empty until the server said so
 * @param expanded whether its children are shown
 * @param loading whether its children or points are being fetched
 * @param error why they could not be fetched
 */
public record PointTreeRow(
        int segment,
        List<Integer> path,
        Optional<String> name,
        PointValue min,
        PointValue max,
        long size,
        Optional<Boolean> leaf,
        boolean expanded,
        boolean loading,
        Optional<Message> error) {}
