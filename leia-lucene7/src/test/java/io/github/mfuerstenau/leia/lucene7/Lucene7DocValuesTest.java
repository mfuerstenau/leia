package io.github.mfuerstenau.leia.lucene7;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.runtime.DirectoryKind;
import io.github.mfuerstenau.leia.runtime.DocValuesSpec;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The doc values of the Lucene 6.x and 7.x test indexes as a whole, as {@link DocValuesSpec} has them (ADR 0167). */
class Lucene7DocValuesTest {

    private static RuntimeIndex open(String name) throws IOException {
        String dir = System.getProperty("leia.test.index." + name);
        if (dir == null) {
            throw new IllegalStateException("System property leia.test.index." + name + " is not set");
        }
        return new Lucene7Runtime().open(List.of(Path.of(dir).toAbsolutePath()), DirectoryKind.FS);
    }

    @ParameterizedTest
    @ValueSource(strings = {"lucene6", "lucene7"})
    void meetsTheSpecification(String name) throws IOException {
        try (RuntimeIndex index = open(name)) {
            Map<String, String> described = new LinkedHashMap<>();
            for (String field : DocValuesSpec.FIELDS) {
                described.put(
                        field, DocValuesSpec.describe(index.docValuesBrowse().orElseThrow(), field));
            }
            assertThat(described)
                    .isEqualTo(DocValuesSpec.expected(
                            name.equals("lucene6")
                                    ? DocValuesSpec.Variant.NUMBER_UPDATED
                                    : DocValuesSpec.Variant.SOFT_UPDATED));
        }
    }
}
