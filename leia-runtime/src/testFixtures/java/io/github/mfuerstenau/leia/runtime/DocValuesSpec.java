package io.github.mfuerstenau.leia.runtime;

import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.Stats;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.ValuesPage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The specification of {@link DocValuesBrowse} that every runtime meets on its test indexes (ADR
 * 0167). The test indexes of Lucene 4 to 8 hold the same documents 1 to 7 in two segments, 1 to 4 and
 * 5 to 7, with document 2 deleted. Each field is written as a line by {@link #describe}: its values
 * from the first, each with its segments, and the doc values counted with the 3 values that most
 * documents have.
 */
public final class DocValuesSpec {

    /** The fields with doc values of the test indexes. */
    public static final List<String> FIELDS = List.of("dv_sorted", "dv_set", "dv_num", "dv_sorted_num", "dv_bin");

    private DocValuesSpec() {}

    /** How a test index's documents differ. */
    public enum Variant {
        /** Lucene 4: as written. */
        AS_WRITTEN,
        /** Lucene 5 and 6: document 4's {@code dv_num} updated to 400. */
        NUMBER_UPDATED,
        /**
         * Lucene 7 and 8: also document 3 soft-updated, whose old copy stays live, as in a plain
         * reader, beside the new one in the second segment.
         */
        SOFT_UPDATED
    }

    /** What {@link #describe} writes of each field of {@code variant}. */
    public static Map<String, String> expected(Variant variant) {
        boolean soft = variant == Variant.SOFT_UPDATED;
        String max = variant == Variant.AS_WRITTEN ? "7" : "400";
        String four = variant == Variant.AS_WRITTEN ? "4=1" : "5=1";
        String five = variant == Variant.AS_WRITTEN ? "5=1" : "6=1";
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(
                "dv_sorted",
                soft
                        ? "values [s0×2, s1×2, s2×2] SORTED documents=7 several=0 values=7 distinct=3 top=[s0=3, s1=3, s2=1]"
                        : "values [s0×2, s1×2, s2×2] SORTED documents=6 several=0 values=6 distinct=3 top=[s1=3, s0=2, s2=1]");
        fields.put(
                "dv_set",
                soft
                        ? "values [x×2, y1×1, y2×1, y3×2, y4×1, y5×1, y6×1, y7×1] SORTED_SET documents=7 several=7"
                                + " values=14 distinct=7 top=[x=7, y3=2, y1=1]"
                        : "values [x×2, y1×1, y2×1, y3×1, y4×1, y5×1, y6×1, y7×1] SORTED_SET documents=6 several=6"
                                + " values=12 distinct=7 top=[x=6, y1=1, y3=1]");
        fields.put(
                "dv_num",
                "NUMERIC documents=5 several=0 values=5 distinct=5 top=[1=1, " + four + ", " + five + "] range=1.."
                        + max);
        fields.put(
                "dv_sorted_num",
                soft
                        ? "SORTED_NUMERIC documents=7 several=7 values=14 distinct=12 top=[-3=2, 3=2, -7=1] range=-7..7"
                        : "SORTED_NUMERIC documents=6 several=6 values=12 distinct=12 top=[-7=1, -6=1, -5=1] range=-7..7");
        fields.put(
                "dv_bin",
                soft
                        ? "BINARY documents=7 several=0 values=7 distinct=6 top=[b3=2, b1=1, b4=1] lengths=2..2"
                        : "BINARY documents=6 several=0 values=6 distinct=6 top=[b1=1, b3=1, b4=1] lengths=2..2");
        return fields;
    }

    /** A field's values, if it is sorted, and its doc values counted, as one line. */
    public static String describe(DocValuesBrowse browse, String field) throws IOException {
        Stats stats = browse.stats(field, 3, _ -> {});
        StringBuilder line = new StringBuilder();
        if (stats.type() == RuntimeIndex.DocValuesType.SORTED
                || stats.type() == RuntimeIndex.DocValuesType.SORTED_SET) {
            line.append("values ")
                    .append(values(browse.values(field, null, 100)))
                    .append(' ');
        }
        line.append(stats.type())
                .append(" documents=")
                .append(stats.documents())
                .append(" several=")
                .append(stats.several())
                .append(" values=")
                .append(stats.values())
                .append(" distinct=")
                .append(stats.distinct())
                .append(stats.distinctCut() ? "+" : "")
                .append(" top=");
        if (stats.topNumbers().isEmpty()) {
            line.append(stats.top().stream()
                    .map(v -> text(v.value()) + "=" + v.documents())
                    .collect(Collectors.joining(", ", "[", "]")));
        } else {
            line.append(stats.topNumbers().stream()
                    .map(v -> v.value() + "=" + v.documents())
                    .collect(Collectors.joining(", ", "[", "]")));
        }
        if (stats.range() != null) {
            line.append(" range=")
                    .append(stats.range().min())
                    .append("..")
                    .append(stats.range().max());
        }
        if (stats.lengths() != null) {
            line.append(" lengths=")
                    .append(stats.lengths().shortest())
                    .append("..")
                    .append(stats.lengths().longest());
        }
        return line.toString();
    }

    /** A page of values, each with its segments. */
    public static String values(ValuesPage page) {
        return page.values().stream()
                .map(v -> text(v.value()) + "×" + v.segments())
                .collect(Collectors.joining(", ", "[", "]"));
    }

    private static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
