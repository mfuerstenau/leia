package io.github.mfuerstenau.leia.protocol.app.session;

import java.util.Optional;

/**
 * How a list of a view is sorted, where it isn't in its own order (ADR 0170): its window's rows, its
 * offset and its selection are in this order once {@code sorting} is empty.
 *
 * @param column the column sorted by
 * @param descending whether the largest come first; rows without a value come last either way
 * @param sorting present while the list loads whole to be sorted, or once it couldn't be: the rows are
 *     still in the list's own order then
 */
public record ListSort(ListColumn column, boolean descending, Optional<ListSorting> sorting) {

    /** A list sorted by {@code column}. */
    public ListSort(ListColumn column, boolean descending) {
        this(column, descending, Optional.empty());
    }
}
