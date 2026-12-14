package io.github.mfuerstenau.leia.runtime.support;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.ValueEntry;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.ValuesPage;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** The segments' sorted dictionaries merged in byte order, each value once (ADR 0167). */
class SortedMergeTest {

    /** A segment's dictionary from {@code from} on, each value counted as its length. */
    static final class ListCursor implements SortedMerge.Cursor {
        private final List<byte[]> values;
        private int at;
        int reads;

        ListCursor(@Nullable String from, String... values) {
            this.values = Arrays.stream(values).map(v -> v.getBytes(UTF_8)).toList();
            byte[] start = from == null ? new byte[0] : from.getBytes(UTF_8);
            while (at < this.values.size() && Arrays.compareUnsigned(this.values.get(at), start) < 0) {
                at++;
            }
        }

        @Override
        public byte @Nullable [] value() {
            return at < values.size() ? values.get(at) : null;
        }

        @Override
        public long count() {
            byte[] value = value();
            return value == null ? 0 : value.length;
        }

        @Override
        public void next() {
            at++;
            reads++;
        }
    }

    private static List<String> texts(ValuesPage page) {
        return page.values().stream()
                .map(v -> new String(v.value(), UTF_8) + "×" + v.segments())
                .toList();
    }

    @Test
    void valuesInSeveralSegmentsComeOnceInByteOrder() throws Exception {
        ValuesPage page = SortedMerge.page(
                List.of(
                        new ListCursor(null, "apple", "kiwi", "pear"),
                        new ListCursor(null),
                        new ListCursor(null, "Zebra", "kiwi", "ä"),
                        new ListCursor(null, "kiwi", "plum")),
                10);

        assertThat(texts(page)).containsExactly("Zebra×1", "apple×1", "kiwi×3", "pear×1", "plum×1", "ä×1");
        assertThat(page.next()).isNull();
    }

    @Test
    void aPageStopsAtItsLimitAndSaysWhereTheNextStarts() throws Exception {
        ListCursor a = new ListCursor("b", "a", "b", "c", "d", "e", "f", "g");
        ListCursor b = new ListCursor("b", "bb", "cc");

        ValuesPage page = SortedMerge.page(List.of(a, b), 3);

        assertThat(texts(page)).containsExactly("b×1", "bb×1", "c×1");
        assertThat(page.next()).isEqualTo("cc".getBytes(UTF_8));
        assertThat(a.reads).as("read only as far as the page needs").isEqualTo(2);
    }

    @Test
    void theMergeSumsTheCountsOfAValue() throws Exception {
        SortedMerge merge = new SortedMerge(List.of(new ListCursor(null, "ab", "x"), new ListCursor(null, "ab")));

        SortedMerge.Merged ab = merge.next();
        assertThat(ab).isNotNull();
        assertThat(ab.count()).isEqualTo(4);
        assertThat(ab.segments()).isEqualTo(2);
        assertThat(merge.peek()).isEqualTo("x".getBytes(UTF_8));
        assertThat(merge.next()).isNotNull();
        assertThat(merge.next()).isNull();
        assertThat(merge.peek()).isNull();
    }

    @Test
    void noCursorsNoValues() throws Exception {
        assertThat(SortedMerge.page(List.of(), 5)).isEqualTo(new ValuesPage(List.<ValueEntry>of(), null));
    }
}
