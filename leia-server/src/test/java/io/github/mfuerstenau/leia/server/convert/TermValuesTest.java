package io.github.mfuerstenau.leia.server.convert;

import static io.github.mfuerstenau.leia.server.convert.TrieTermsTest.intTerm;
import static io.github.mfuerstenau.leia.server.convert.TrieTermsTest.longTerm;
import static io.github.mfuerstenau.leia.server.convert.TrieTermsTest.sortable;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesKind;
import io.github.mfuerstenau.leia.runtime.FakeSegmentSource;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.server.job.ScanProgress;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class TermValuesTest {

    private static SegmentSource.FieldSpec indexed(String name) {
        return new SegmentSource.FieldSpec(
                name, 0, RuntimeIndex.IndexOptions.DOCS, false, false, false, RuntimeIndex.DocValuesType.NONE);
    }

    /** Each document's ordinal's value, by document. */
    private static Map<Integer, String> sorted(SegmentSource.SortedCursor cursor) throws IOException {
        Map<Integer, String> values = new LinkedHashMap<>();
        for (int doc = cursor.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = cursor.nextDoc()) {
            values.put(doc, new String(cursor.lookupOrd(cursor.ordValue()), StandardCharsets.UTF_8));
        }
        return values;
    }

    private static List<String> dictionary(SegmentSource.SortedCursor cursor) throws IOException {
        List<String> values = new ArrayList<>();
        for (int ord = 0; ord < cursor.valueCount(); ord++) {
            values.add(new String(cursor.lookupOrd(ord), StandardCharsets.UTF_8));
        }
        return values;
    }

    private static Map<Integer, Long> numbers(SegmentSource.NumericCursor cursor) throws IOException {
        Map<Integer, Long> values = new LinkedHashMap<>();
        for (int doc = cursor.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = cursor.nextDoc()) {
            values.put(doc, cursor.longValue());
        }
        return values;
    }

    @Test
    void aStringFieldBecomesEachDocumentsTerm() throws IOException {
        SegmentSource source = FakeSegmentSource.builder("_0", 4)
                .field(indexed("id"))
                .posting("id", "b", 0, 1)
                .posting("id", "a", 1, 1)
                .posting("id", "c", 3, 1)
                .build();

        TermValues.Sorted values = TermValues.sorted(source, "id", ScanProgress.NONE);

        assertThat(sorted(values.cursor())).containsExactly(Map.entry(0, "b"), Map.entry(1, "a"), Map.entry(3, "c"));
        assertThat(dictionary(values.cursor())).containsExactly("a", "b", "c");
        assertThat(values.counts()).isEqualTo(new TermValues.Counts(3, 0, 0));
    }

    @Test
    void severalTermsKeepTheLastInTermOrderAndTheDictionaryHasNoHoles() throws IOException {
        SegmentSource source = FakeSegmentSource.builder("_0", 3)
                .field(indexed("tag"))
                .posting("tag", "alpha", 0, 1)
                .posting("tag", "beta", 0, 1)
                .posting("tag", "gamma", 0, 1)
                .posting("tag", "beta", 1, 1)
                .build();

        TermValues.Sorted values = TermValues.sorted(source, "tag", ScanProgress.NONE);

        assertThat(sorted(values.cursor())).containsExactly(Map.entry(0, "gamma"), Map.entry(1, "beta"));
        assertThat(dictionary(values.cursor()))
                .as("alpha is no document's last term, and CheckIndex refuses an ordinal no document has")
                .containsExactly("beta", "gamma");
        assertThat(values.counts()).isEqualTo(new TermValues.Counts(2, 1, 0));
    }

    @Test
    void theCountsLeaveOutTheDeletedDocuments() throws IOException {
        SegmentSource source = FakeSegmentSource.builder("_0", 3)
                .field(indexed("tag"))
                .posting("tag", "a", 0, 1)
                .posting("tag", "b", 0, 1)
                .posting("tag", "a", 1, 1)
                .posting("tag", "b", 2, 1)
                .delete(0)
                .build();

        TermValues.Sorted values = TermValues.sorted(source, "tag", ScanProgress.NONE);

        assertThat(sorted(values.cursor())).containsKeys(0, 1, 2);
        assertThat(values.counts()).isEqualTo(new TermValues.Counts(2, 0, 0));
    }

    @Test
    void aFieldWithoutTermsHasNoValues() throws IOException {
        SegmentSource source =
                FakeSegmentSource.builder("_0", 2).field(indexed("id")).build();

        assertThat(sorted(TermValues.sorted(source, "id", ScanProgress.NONE).cursor()))
                .isEmpty();
        assertThat(numbers(TermValues.numbers(source, "id", ConvertDocValuesKind.LONG, ScanProgress.NONE)
                        .cursor()))
                .isEmpty();
    }

    @Test
    void decimalTextIsParsedAsTheKindSays() throws IOException {
        SegmentSource source = FakeSegmentSource.builder("_0", 4)
                .field(indexed("n"))
                .posting("n", "-7", 0, 1)
                .posting("n", "12", 1, 1)
                .posting("n", "2.5", 2, 1)
                .posting("n", "abc", 3, 1)
                .build();

        TermValues.Numbers ints = TermValues.numbers(source, "n", ConvertDocValuesKind.INT, ScanProgress.NONE);
        assertThat(numbers(ints.cursor())).containsExactly(Map.entry(0, -7L), Map.entry(1, 12L));
        assertThat(ints.counts()).isEqualTo(new TermValues.Counts(2, 0, 2));

        TermValues.Numbers doubles = TermValues.numbers(source, "n", ConvertDocValuesKind.DOUBLE, ScanProgress.NONE);
        assertThat(numbers(doubles.cursor()))
                .containsExactly(
                        Map.entry(0, Double.doubleToRawLongBits(-7d)),
                        Map.entry(1, Double.doubleToRawLongBits(12d)),
                        Map.entry(2, Double.doubleToRawLongBits(2.5d)));
        assertThat(doubles.counts()).isEqualTo(new TermValues.Counts(3, 0, 1));

        TermValues.Numbers floats = TermValues.numbers(source, "n", ConvertDocValuesKind.FLOAT, ScanProgress.NONE);
        assertThat(numbers(floats.cursor()))
                .as("a float as FloatDocValuesField stores it: its raw int bits, widened")
                .containsEntry(2, (long) Float.floatToRawIntBits(2.5f))
                .containsEntry(0, (long) Float.floatToRawIntBits(-7f));
    }

    @Test
    void severalDecimalTermsKeepTheLastInTermOrder() throws IOException {
        SegmentSource source = FakeSegmentSource.builder("_0", 1)
                .field(indexed("n"))
                .posting("n", "10", 0, 1)
                .posting("n", "9", 0, 1)
                .build();

        TermValues.Numbers values = TermValues.numbers(source, "n", ConvertDocValuesKind.INT, ScanProgress.NONE);

        assertThat(numbers(values.cursor()))
                .as("FieldCache took the last term in term order, \"9\" after \"10\"")
                .containsExactly(Map.entry(0, 9L));
        assertThat(values.counts()).isEqualTo(new TermValues.Counts(1, 1, 0));
    }

    @Test
    void trieIntsTakeTheFullPrecisionTermsOnly() throws IOException {
        SegmentSource source = FakeSegmentSource.builder("_0", 3)
                .field(indexed("price"))
                .posting("price", intTerm(-5, 0), 0, 1)
                .posting("price", intTerm(10, 0), 1, 1)
                .posting("price", intTerm(20, 0), 2, 1)
                .posting("price", intTerm(-5, 4), 0, 1)
                .posting("price", intTerm(10, 4), 1, 1)
                .posting("price", intTerm(20, 4), 2, 1)
                .posting("price", intTerm(20, 8), 2, 1)
                .build();

        TermValues.Numbers values = TermValues.numbers(source, "price", ConvertDocValuesKind.INT, ScanProgress.NONE);

        assertThat(numbers(values.cursor())).containsExactly(Map.entry(0, -5L), Map.entry(1, 10L), Map.entry(2, 20L));
        assertThat(values.counts())
                .as("the lower precisions are no second value")
                .isEqualTo(new TermValues.Counts(3, 0, 0));
    }

    @Test
    void trieFloatsAndDoublesBecomeTheirRawBits() throws IOException {
        SegmentSource floats = FakeSegmentSource.builder("_0", 1)
                .field(indexed("f"))
                .posting("f", intTerm(sortable(1.5f), 0), 0, 1)
                .build();
        SegmentSource doubles = FakeSegmentSource.builder("_0", 1)
                .field(indexed("d"))
                .posting("d", longTerm(sortable(-2.25d), 0), 0, 1)
                .build();

        assertThat(numbers(TermValues.numbers(floats, "f", ConvertDocValuesKind.FLOAT, ScanProgress.NONE)
                        .cursor()))
                .containsExactly(Map.entry(0, (long) Float.floatToRawIntBits(1.5f)));
        assertThat(numbers(TermValues.numbers(doubles, "d", ConvertDocValuesKind.DOUBLE, ScanProgress.NONE)
                        .cursor()))
                .containsExactly(Map.entry(0, Double.doubleToRawLongBits(-2.25d)));
    }

    @Test
    void trieLongsDecodeAsLongs() throws IOException {
        SegmentSource source = FakeSegmentSource.builder("_0", 2)
                .field(indexed("t"))
                .posting("t", longTerm(1L << 40, 0), 0, 1)
                .posting("t", longTerm(-3, 0), 1, 1)
                .posting("t", longTerm(1L << 40, 16), 0, 1)
                .build();

        assertThat(numbers(TermValues.numbers(source, "t", ConvertDocValuesKind.LONG, ScanProgress.NONE)
                        .cursor()))
                .containsExactly(Map.entry(0, 1L << 40), Map.entry(1, -3L));
    }

    @Test
    void aTrieOfTheOtherWidthIsRefused() {
        SegmentSource source = FakeSegmentSource.builder("_0", 1)
                .field(indexed("t"))
                .posting("t", longTerm(1, 0), 0, 1)
                .build();

        assertThatThrownBy(() -> TermValues.numbers(source, "t", ConvertDocValuesKind.INT, ScanProgress.NONE))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reportsItsProgressAndStopsWhenItThrows() {
        FakeSegmentSource.Builder builder =
                FakeSegmentSource.builder("_0", 5000).field(indexed("id"));
        for (int doc = 0; doc < 5000; doc++) {
            builder.posting("id", "t" + doc, doc, 1);
        }
        SegmentSource source = builder.build();
        AtomicLong reported = new AtomicLong();

        assertThatThrownBy(() -> TermValues.sorted(source, "id", scanned -> {
                    reported.set(scanned);
                    if (scanned >= 2048) {
                        throw new CancellationException();
                    }
                }))
                .isInstanceOf(CancellationException.class);
        assertThat(reported.get()).isEqualTo(2048);
    }
}
