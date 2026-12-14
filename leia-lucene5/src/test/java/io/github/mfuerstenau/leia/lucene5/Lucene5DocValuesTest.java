package io.github.mfuerstenau.leia.lucene5;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.runtime.DirectoryKind;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.Lengths;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.NumberCount;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.Range;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.Stats;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.ValuesPage;
import io.github.mfuerstenau.leia.runtime.DocValuesSpec;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The doc values of the Lucene 4.x and 5.x test indexes as a whole (ADR 0167). Documents 1 to 7 in
 * two segments, 1 to 4 and 5 to 7; document 2 is deleted, and 5.x updates document 4's {@code dv_num}
 * to 400.
 */
class Lucene5DocValuesTest {

    private static RuntimeIndex open(String name) throws IOException {
        String dir = System.getProperty("leia.test.index." + name);
        if (dir == null) {
            throw new IllegalStateException("System property leia.test.index." + name + " is not set");
        }
        return new Lucene5Runtime().open(List.of(Path.of(dir).toAbsolutePath()), DirectoryKind.FS);
    }

    private static DocValuesBrowse browse(RuntimeIndex index) {
        return index.docValuesBrowse().orElseThrow();
    }

    private static List<String> values(ValuesPage page) {
        return page.values().stream()
                .map(v -> new String(v.value(), UTF_8) + "×" + v.segments())
                .toList();
    }

    private static List<String> top(Stats stats) {
        return stats.top().stream()
                .map(v -> new String(v.value(), UTF_8) + "=" + v.documents())
                .toList();
    }

    @ParameterizedTest
    @ValueSource(strings = {"lucene4", "lucene5"})
    void aSortedFieldsValuesComeOnceAcrossTheSegmentsAndFromASoughtOne(String name) throws IOException {
        try (RuntimeIndex index = open(name)) {
            ValuesPage all = browse(index).values("dv_sorted", null, 10);
            assertThat(values(all)).containsExactly("s0×2", "s1×2", "s2×2");
            assertThat(all.next()).isNull();

            ValuesPage set = browse(index).values("dv_set", "y3".getBytes(UTF_8), 3);
            assertThat(values(set)).containsExactly("y3×1", "y4×1", "y5×1");
            assertThat(set.next()).isEqualTo("y6".getBytes(UTF_8));
            assertThat(values(browse(index).values("dv_set", "y31".getBytes(UTF_8), 1)))
                    .containsExactly("y4×1");

            assertThatThrownBy(() -> browse(index).values("dv_num", null, 10))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("no sorted doc values");
            assertThatThrownBy(() -> browse(index).values("body", null, 10))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("no doc values");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"lucene4", "lucene5"})
    void sortedValuesAreCountedOverTheLiveDocuments(String name) throws IOException {
        try (RuntimeIndex index = open(name)) {
            Stats sorted = browse(index).stats("dv_sorted", 5, _ -> {});
            assertThat(sorted.type()).isEqualTo(DocValuesType.SORTED);
            assertThat(sorted.documents()).isEqualTo(6);
            assertThat(sorted.several()).isZero();
            assertThat(sorted.distinct()).isEqualTo(3);
            assertThat(top(sorted)).containsExactly("s1=3", "s0=2", "s2=1");

            Stats set = browse(index).stats("dv_set", 2, _ -> {});
            assertThat(set.documents()).isEqualTo(6);
            assertThat(set.several()).isEqualTo(6);
            assertThat(set.values()).isEqualTo(12);
            assertThat(set.distinct()).as("x and y1 to y7 but deleted y2").isEqualTo(7);
            assertThat(top(set)).containsExactly("x=6", "y1=1");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"lucene4", "lucene5"})
    void numbersAndBytesAreCountedWithTheirRangeAndLengths(String name) throws IOException {
        try (RuntimeIndex index = open(name)) {
            List<Long> progress = new ArrayList<>();
            Stats numbers = browse(index).stats("dv_num", 1, progress::add);
            long four = name.equals("lucene5") ? 400 : 4;
            assertThat(numbers.type()).isEqualTo(DocValuesType.NUMERIC);
            assertThat(numbers.documents()).as("not 3, not deleted 2").isEqualTo(5);
            assertThat(numbers.range()).isEqualTo(new Range(1, Math.max(four, 7)));
            assertThat(numbers.distinct()).isEqualTo(5);
            assertThat(numbers.topNumbers()).containsExactly(new NumberCount(1, 1));
            assertThat(progress).last().isEqualTo(7L);

            Stats both = browse(index).stats("dv_sorted_num", 0, _ -> {});
            assertThat(both.type()).isEqualTo(DocValuesType.SORTED_NUMERIC);
            assertThat(both.documents()).isEqualTo(6);
            assertThat(both.several()).isEqualTo(6);
            assertThat(both.range()).isEqualTo(new Range(-7, 7));

            Stats binary = browse(index).stats("dv_bin", 2, _ -> {});
            assertThat(binary.type()).isEqualTo(DocValuesType.BINARY);
            assertThat(binary.documents()).isEqualTo(6);
            assertThat(binary.distinct()).isEqualTo(6);
            assertThat(binary.lengths()).isEqualTo(new Lengths(2, 2));
            assertThat(top(binary)).containsExactly("b1=1", "b3=1");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"lucene4", "lucene5"})
    void meetsTheSpecification(String name) throws IOException {
        try (RuntimeIndex index = open(name)) {
            Map<String, String> described = new LinkedHashMap<>();
            for (String field : DocValuesSpec.FIELDS) {
                described.put(field, DocValuesSpec.describe(browse(index), field));
            }
            assertThat(described)
                    .isEqualTo(DocValuesSpec.expected(
                            name.equals("lucene4")
                                    ? DocValuesSpec.Variant.AS_WRITTEN
                                    : DocValuesSpec.Variant.NUMBER_UPDATED));
        }
    }
}
