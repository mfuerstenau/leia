package io.github.mfuerstenau.leia.tui.commits;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** The selected commit's segments as a bar, each as wide as its size, its deleted share shaded (CO-2). */
class SegmentBarTest {

    static Segment segment(String name, int maxDoc, int delCount, @Nullable Long size) {
        return new Segment(
                name,
                Optional.empty(),
                maxDoc,
                0,
                delCount,
                0,
                OptionalLong.empty(),
                OptionalLong.empty(),
                OptionalLong.empty(),
                0,
                0,
                "10.5.2",
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                List.of(),
                Optional.empty(),
                false,
                false,
                Optional.empty(),
                size == null ? OptionalLong.empty() : OptionalLong.of(size),
                Map.of(),
                Map.of());
    }

    private static Segment sized(long size) {
        return segment("_" + size, 100, 0, size);
    }

    @Test
    void eachSegmentIsAsWideAsItsSizeWithACellAtLeast() {
        int[] cells = SegmentBar.cells(List.of(sized(6000), sized(3000), sized(1000)), 23);
        // A cell each, and the 20 left by size: 12, 6 and 2.
        assertThat(cells).containsExactly(13, 7, 3);
    }

    @Test
    void theCellsAlwaysFillTheWidth() {
        List<Segment> segments = List.of(sized(1000), sized(1000), sized(1000));
        assertThat(SegmentBar.cells(segments, 10)).containsExactly(4, 3, 3);
        assertThat(Arrays.stream(SegmentBar.cells(segments, 11)).sum()).isEqualTo(11);
    }

    @Test
    void aSegmentWithoutASizeIsTheNarrowest() {
        int[] cells = SegmentBar.cells(List.of(sized(500), segment("_x", 10, 0, null), sized(500)), 10);
        assertThat(cells).containsExactly(5, 1, 4);
    }

    @Test
    void withoutASizeThereIsNoBar() {
        assertThat(SegmentBar.cells(List.of(segment("_0", 10, 0, null), segment("_1", 10, 0, null)), 10))
                .isNull();
        assertThat(SegmentBar.cells(List.of(), 10)).isNull();
    }

    @Test
    void moreSegmentsThanCellsLeaveTheSmallestOut() {
        List<Segment> segments =
                IntStream.range(0, 8).mapToObj(i -> sized(i == 0 ? 10_000 : 10)).toList();
        int[] cells = SegmentBar.cells(segments, 4);
        assertThat(cells).isNotNull();
        assertThat(cells[0]).isEqualTo(4);
        assertThat(Arrays.stream(cells).sum()).isEqualTo(4);
    }

    @Test
    void theDeletedShareIsShadedAtTheEnd() {
        assertThat(SegmentBar.deletedCells(segment("_0", 100, 25, 1L), 8)).isEqualTo(2);
        assertThat(SegmentBar.deletedCells(segment("_0", 100, 0, 1L), 8)).isZero();
        // A few deleted documents show, and a few live ones too.
        assertThat(SegmentBar.deletedCells(segment("_0", 1000, 1, 1L), 8)).isEqualTo(1);
        assertThat(SegmentBar.deletedCells(segment("_0", 1000, 999, 1L), 8)).isEqualTo(7);
        assertThat(SegmentBar.deletedCells(segment("_0", 100, 100, 1L), 8)).isEqualTo(8);
        // One cell is the segment, live or not.
        assertThat(SegmentBar.deletedCells(segment("_0", 1000, 1, 1L), 1)).isZero();
    }

    @Test
    void neighboursAlternateAndTheSelectedOneIsHighlighted() {
        Palette palette = Palette.current();
        List<Segment> segments =
                List.of(segment("_0", 100, 40, 4000L), segment("_1", 100, 0, 2000L), segment("_2", 100, 0, 2000L));
        Line line = SegmentBar.line(segments, 1, true, 11);

        assertThat(line).isNotNull();
        assertThat(line.rawContent()).isEqualTo("███░░" + "▓▓▓" + "███");
        List<Span> spans = line.spans();
        assertThat(spans.stream().map(Span::style).distinct())
                .containsExactly(palette.accent(), Panels.highlight(true));
        assertThat(spans.getLast().style()).isEqualTo(palette.accent());
        assertThat(SegmentBar.line(segments, 1, false, 11).spans())
                .extracting(Span::style)
                .contains(Panels.highlight(false));
        assertThat(SegmentBar.line(segments, 2, true, 11).spans().getFirst().style())
                .isEqualTo(palette.accent());
        List<Span> lastSelected = SegmentBar.line(segments, 2, true, 11).spans();
        assertThat(lastSelected)
                .extracting(Span::content, Span::style)
                .containsExactly(
                        tuple("███", palette.accent()),
                        tuple("░░", palette.accent()),
                        tuple("███", palette.muted()),
                        tuple("▓▓▓", Panels.highlight(true)));
    }
}
