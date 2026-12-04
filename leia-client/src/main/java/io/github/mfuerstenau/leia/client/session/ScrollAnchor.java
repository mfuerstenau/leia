package io.github.mfuerstenau.leia.client.session;

/**
 * Where a frontend scrolled a list to, apart from its selection (ADR 0153): the row it shows last,
 * which the list's window is around (ADR 0141 §1) until the selection moves or the list is another.
 */
public final class ScrollAnchor {

    private long list;
    private int selected = -1;
    private int row = -1;

    /** The frontend shows list {@code list} up to row {@code row}, while row {@code selected} is selected. */
    public void scrolled(long list, int selected, int row) {
        this.list = list;
        this.selected = selected;
        this.row = row;
    }

    /**
     * The row the window of list {@code list} is around, whose selection is {@code selected}: the row
     * scrolled to, if the frontend scrolled this list since its selection last moved, else the selection.
     * Once the selection moved or the list is another, the scroll is over: a selection that comes back
     * to the row it was on doesn't bring it back. Each view asks, so the move is seen.
     */
    public int centre(long list, int selected) {
        if (row >= 0 && (this.list != list || this.selected != selected)) {
            row = -1;
        }
        return row >= 0 ? row : selected;
    }
}
