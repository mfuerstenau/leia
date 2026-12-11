package io.github.mfuerstenau.leia.tui.commits;

import dev.tamboui.style.Style;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The selected commit's segments as a bar, in the table's order, each as wide as its size and its deleted share shaded
 * at its end (CO-2). Neighbours alternate between two styles, and the selected segment is the table's selection.
 */
final class SegmentBar {

    /** A live document's share of a segment. */
    private static final String LIVE = "█";

    /**
     * The selected segment's live share: a texture of its own, which shows in a reversed selection and in a bold one,
     * where a block or a space would vanish.
     */
    private static final String SELECTED = "▓";

    /** A deleted document's share. */
    private static final String DELETED = "░";

    private SegmentBar() {}

    /**
     * The cells of each segment in {@code width}: with room for a cell each, a cell each and the rest by size, a
     * segment without a size the narrowest; else the cells by size alone, which leaves the smallest out. {@code null}
     * if no segment has a size, which leaves nothing to show.
     */
    static int @Nullable [] cells(List<Segment> segments, int width) {
        int count = segments.size();
        long[] sizes = segments.stream()
                .mapToLong(segment -> segment.sizeInBytes().orElse(-1))
                .toArray();
        if (width <= 0 || Arrays.stream(sizes).noneMatch(size -> size >= 0)) {
            return null;
        }
        boolean eachACell = count <= width;
        int[] cells = new int[count];
        if (eachACell) {
            Arrays.fill(cells, 1);
        }
        int rest = eachACell ? width - count : width;
        long total = Arrays.stream(sizes).filter(size -> size >= 0).sum();
        long sized = Arrays.stream(sizes).filter(size -> size >= 0).count();
        double[] shares = new double[count];
        for (int i = 0; i < count; i++) {
            if (sizes[i] >= 0) {
                // Sizes of 0 alone share the rest alike.
                shares[i] = total > 0 ? (double) rest * sizes[i] / total : (double) rest / sized;
            }
        }
        // Largest remainder: the floors first, then a cell each to the largest fractions, the first among equals.
        int given = 0;
        for (int i = 0; i < count; i++) {
            int floor = (int) Math.floor(shares[i]);
            cells[i] += floor;
            given += floor;
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (sizes[i] >= 0) {
                order.add(i);
            }
        }
        order.sort((a, b) -> Double.compare(shares[b] - Math.floor(shares[b]), shares[a] - Math.floor(shares[a])));
        for (int k = 0; given < rest && k < order.size(); k++, given++) {
            cells[order.get(k)]++;
        }
        return cells;
    }

    /**
     * The cells of a segment of {@code cells} that its deleted documents take: their share, rounded, but a cell at
     * least while there are some and a live one while there are those, where the segment has more than one cell.
     */
    static int deletedCells(Segment segment, int cells) {
        int maxDoc = segment.maxDoc();
        int deleted = segment.delCount();
        if (maxDoc <= 0 || deleted <= 0 || cells <= 0) {
            return 0;
        }
        int shaded = (int) Math.min(cells, Math.round((double) cells * deleted / maxDoc));
        if (cells > 1 && shaded == 0) {
            return 1;
        }
        if (cells > 1 && shaded == cells && deleted < maxDoc) {
            return cells - 1;
        }
        return shaded;
    }

    /**
     * The bar in {@code width}, the segment of row {@code selected} in the selection's style, as the table has it while
     * it has the focus or not; {@code null} if no segment has a size.
     */
    static @Nullable Line line(List<Segment> segments, int selected, boolean focused, int width) {
        int[] cells = cells(segments, width);
        if (cells == null) {
            return null;
        }
        Palette palette = Palette.current();
        List<Span> spans = new ArrayList<>();
        int drawn = 0;
        for (int i = 0; i < segments.size(); i++) {
            if (cells[i] == 0) {
                continue;
            }
            boolean isSelected = i == selected;
            Style style = isSelected ? Panels.highlight(focused) : drawn % 2 == 0 ? palette.accent() : palette.muted();
            int deleted = deletedCells(segments.get(i), cells[i]);
            int live = cells[i] - deleted;
            if (live > 0) {
                spans.add(Span.styled((isSelected ? SELECTED : LIVE).repeat(live), style));
            }
            if (deleted > 0) {
                spans.add(Span.styled(DELETED.repeat(deleted), style));
            }
            drawn++;
        }
        return Line.from(spans);
    }
}
