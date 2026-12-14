package io.github.mfuerstenau.leia.runtime.support;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.Lengths;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.NumberCount;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.Range;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.Stats;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.ValueCount;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A field's doc values counted as a runtime reads them (ADR 0167). */
class DocValuesTallyTest {

    private static List<String> top(Stats stats) {
        return stats.top().stream()
                .map(v -> new String(v.value(), UTF_8) + "=" + v.documents())
                .toList();
    }

    @Test
    void numbersAreCountedWithTheirRangeAndTheMostCommonFirst() {
        DocValuesTally tally = new DocValuesTally(DocValuesType.SORTED_NUMERIC, 2, _ -> {});
        long[][] docs = {{5}, {-3, 5}, {}, {7}, {5}, {-3}};
        for (long[] doc : docs) {
            for (long value : doc) {
                tally.number(value);
            }
            tally.document(doc.length);
        }

        Stats stats = tally.stats();

        assertThat(stats.documents()).isEqualTo(5);
        assertThat(stats.several()).isEqualTo(1);
        assertThat(stats.values()).isEqualTo(6);
        assertThat(stats.distinct()).isEqualTo(3);
        assertThat(stats.distinctCut()).isFalse();
        assertThat(stats.range()).isEqualTo(new Range(-3, 7));
        assertThat(stats.topNumbers()).containsExactly(new NumberCount(5, 3), new NumberCount(-3, 2));
        assertThat(stats.top()).isEmpty();
        assertThat(stats.lengths()).isNull();
    }

    @Test
    void sortedValuesComeMergedAndKeepTheEarlierOfATie() {
        DocValuesTally tally = new DocValuesTally(DocValuesType.SORTED, 2, _ -> {});
        for (int doc = 0; doc < 6; doc++) {
            tally.document(1);
        }
        tally.sorted("a".getBytes(UTF_8), 2);
        tally.sorted("b".getBytes(UTF_8), 0);
        tally.sorted("c".getBytes(UTF_8), 3);
        tally.sorted("d".getBytes(UTF_8), 1);
        tally.sorted("e".getBytes(UTF_8), 2);

        Stats stats = tally.stats();

        assertThat(stats.distinct()).as("not b, a deleted document's").isEqualTo(4);
        assertThat(top(stats)).containsExactly("c=3", "a=2");
        assertThat(stats.range()).isNull();
    }

    @Test
    void binaryValuesAreCountedWithTheirLengths() {
        DocValuesTally tally = new DocValuesTally(DocValuesType.BINARY, 5, _ -> {});
        byte[] buffer = "xxhixxhey".getBytes(UTF_8);
        tally.bytes(buffer, 2, 2);
        tally.document(1);
        tally.bytes(buffer, 6, 3);
        tally.document(1);
        tally.bytes("hi".getBytes(UTF_8), 0, 2);
        tally.document(1);

        Stats stats = tally.stats();

        assertThat(top(stats)).containsExactly("hi=2", "hey=1");
        assertThat(stats.lengths()).isEqualTo(new Lengths(2, 3));
        assertThat(stats.distinct()).isEqualTo(2);
    }

    @Test
    void pastTheCapNewValuesArentCountedAndTheStatsSaySo() {
        DocValuesTally tally = new DocValuesTally(DocValuesType.NUMERIC, 10, _ -> {}, 2);
        for (long value : new long[] {1, 2, 3, 1}) {
            tally.number(value);
            tally.document(1);
        }

        Stats stats = tally.stats();

        assertThat(stats.distinct()).isEqualTo(2);
        assertThat(stats.distinctCut()).isTrue();
        assertThat(stats.range()).as("the range counts every value").isEqualTo(new Range(1, 3));
        assertThat(stats.documents()).isEqualTo(4);
    }

    @Test
    void manyNumbersGrowTheTable() {
        DocValuesTally tally = new DocValuesTally(DocValuesType.NUMERIC, 1, _ -> {});
        for (long value = 0; value < 100_000; value++) {
            tally.number(value * 31);
            tally.number(42 * 31);
            tally.document(1);
        }

        Stats stats = tally.stats();

        assertThat(stats.distinct()).isEqualTo(100_000);
        assertThat(stats.topNumbers()).containsExactly(new NumberCount(42 * 31, 100_001));
    }

    @Test
    void theProgressHearsOfTheDocumentsReadAndMayStopTheCount() {
        List<Long> reports = new ArrayList<>();
        DocValuesTally tally = new DocValuesTally(DocValuesType.SORTED, 1, reports::add);
        for (int doc = 0; doc < DocValuesTally.PROGRESS_INTERVAL * 2 + 1; doc++) {
            tally.document(doc % 2);
        }
        tally.stats();
        assertThat(reports)
                .containsExactly(
                        (long) DocValuesTally.PROGRESS_INTERVAL,
                        (long) DocValuesTally.PROGRESS_INTERVAL * 2,
                        (long) DocValuesTally.PROGRESS_INTERVAL * 2 + 1);

        DocValuesTally stopped = new DocValuesTally(DocValuesType.SORTED, 1, _ -> {
            throw new IllegalStateException("stop");
        });
        assertThatThrownBy(() -> {
                    for (int doc = 0; doc < DocValuesTally.PROGRESS_INTERVAL; doc++) {
                        stopped.document(1);
                    }
                })
                .hasMessage("stop");
    }

    @Test
    void aValueCountComesWhole() {
        ValueCount count = new ValueCount("v".getBytes(UTF_8), 1);
        assertThat(count.documents()).isEqualTo(1);
    }
}
