package io.github.mfuerstenau.leia.lucene10;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.runtime.DirectoryKind;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.Stats;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.ValueCount;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.ValueEntry;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.ValuesPage;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The doc values of the demo index as a whole (ADR 0167, docs/demo-index.md): its fields of every
 * doc values type, generated, so what holds whatever was drawn.
 */
class Lucene10DocValuesTest {

    private static RuntimeIndex open() throws IOException {
        String dir = System.getProperty("leia.test.index.demo");
        if (dir == null) {
            throw new IllegalStateException("System property leia.test.index.demo is not set");
        }
        return new Lucene10Runtime().open(List.of(Path.of(dir).toAbsolutePath()), DirectoryKind.FS);
    }

    @Test
    void categoryHasItsSixValuesInByteOrderAndEachDocumentOne() throws IOException {
        try (RuntimeIndex index = open()) {
            DocValuesBrowse browse = index.docValuesBrowse().orElseThrow();
            ValuesPage page = browse.values("category", null, 100);
            assertThat(page.values()).hasSize(6);
            assertThat(page.next()).isNull();
            List<byte[]> values = page.values().stream().map(ValueEntry::value).toList();
            for (int i = 1; i < values.size(); i++) {
                assertThat(Arrays.compareUnsigned(values.get(i - 1), values.get(i)))
                        .isNegative();
            }

            ValuesPage fromThird = browse.values("category", values.get(2), 2);
            assertThat(fromThird.values()).extracting(ValueEntry::value).containsExactly(values.get(2), values.get(3));
            assertThat(fromThird.next()).isEqualTo(values.get(4));

            Stats stats = browse.stats("category", 10, _ -> {});
            assertThat(stats.type()).isEqualTo(DocValuesType.SORTED);
            assertThat(stats.several()).isZero();
            assertThat(stats.distinct()).isEqualTo(6);
            assertThat(stats.top().stream().mapToLong(ValueCount::documents).sum())
                    .isEqualTo(stats.documents());
            assertThat(stats.documents())
                    .isPositive()
                    .isLessThanOrEqualTo(index.stats().numDocs());
        }
    }

    @Test
    void everyTypeIsCounted() throws IOException {
        try (RuntimeIndex index = open()) {
            DocValuesBrowse browse = index.docValuesBrowse().orElseThrow();

            Stats tags = browse.stats("tags", 3, _ -> {});
            assertThat(tags.type()).isEqualTo(DocValuesType.SORTED_SET);
            assertThat(tags.several()).isPositive();
            assertThat(tags.documents())
                    .as("missing in about 1 in 5")
                    .isLessThan(index.stats().numDocs());
            assertThat(new String(
                            browse.values("tags", null, 1).values().getFirst().value(), UTF_8))
                    .isNotEmpty();

            Stats quantity = browse.stats("quantity", 3, _ -> {});
            assertThat(quantity.type()).isEqualTo(DocValuesType.NUMERIC);
            assertThat(quantity.range()).isNotNull();
            assertThat(quantity.range().min()).as("some negative").isNegative();
            assertThat(quantity.topNumbers()).hasSize(3);

            Stats scores = browse.stats("scores", 3, _ -> {});
            assertThat(scores.type()).isEqualTo(DocValuesType.SORTED_NUMERIC);
            assertThat(scores.range().min()).isGreaterThanOrEqualTo(-100);
            assertThat(scores.range().max()).isLessThanOrEqualTo(100);
            assertThat(scores.distinct()).isLessThanOrEqualTo(201);

            Stats checksum = browse.stats("checksum", 3, _ -> {});
            assertThat(checksum.type()).isEqualTo(DocValuesType.BINARY);
            assertThat(checksum.lengths()).isEqualTo(new DocValuesBrowse.Lengths(8, 8));
        }
    }
}
