package io.github.mfuerstenau.leia.client.values;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.VectorEncoding;
import io.github.mfuerstenau.leia.protocol.index.VectorSimilarity;
import java.io.File;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** How a field's index structures are named in any frontend (ADR 0136). */
class IndexFormatTest {

    @Test
    void showsAPathBelowItsRoot() {
        String root = File.separator + "data" + File.separator + "idx";
        String below = root + File.separator + "a" + File.separator + "b";

        assertThat(IndexFormat.relative(root, below)).isEqualTo("a" + File.separator + "b");
        assertThat(IndexFormat.relative(root, root)).isEqualTo(".");
        assertThat(IndexFormat.relative(root, File.separator + "elsewhere")).isEqualTo(File.separator + "elsewhere");
    }

    @Test
    void theVectorColumnSaysDimensionEncodingAndSimilarity() {
        IndexField vectors = new IndexField(
                "embedding",
                0,
                IndexOptions.NONE,
                false,
                false,
                false,
                DocValuesType.NONE,
                0,
                0,
                768,
                Optional.of(VectorEncoding.BYTE),
                Optional.of(VectorSimilarity.MAXIMUM_INNER_PRODUCT),
                Optional.empty());
        IndexField none = new IndexField(
                "id",
                1,
                IndexOptions.DOCS,
                false,
                false,
                false,
                DocValuesType.NONE,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());

        assertThat(IndexFormat.vector(vectors)).isEqualTo("768d byte mip");
        assertThat(IndexFormat.vector(none)).isEqualTo("-");
    }
}
