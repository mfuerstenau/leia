package io.github.mfuerstenau.leia.client.documents;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsNormLength;
import org.junit.jupiter.api.Test;

class NormLengthsTest {

    private static DocumentsNormLength length(long low, long high) {
        return new DocumentsNormLength(low, high, false);
    }

    private static DocumentsNormLength atBoost(long low, long high) {
        return new DocumentsNormLength(low, high, true);
    }

    @Test
    void decodesNormsToFieldLengths() {
        // From Lucene's SmallFloat.intToByte4 and byte4ToInt.
        assertThat(NormLengths.of(0, 10)).hasValue(length(0, 0));
        assertThat(NormLengths.of(23, 10)).hasValue(length(23, 23));
        assertThat(NormLengths.of(39, 10)).hasValue(length(39, 39));
        assertThat(NormLengths.of(40, 10)).hasValue(length(40, 41));
        assertThat(NormLengths.of(57, 10)).hasValue(length(96, 103));
        assertThat(NormLengths.of(88, 10)).hasValue(length(1048, 1175));
        assertThat(NormLengths.of(-89, 10)).hasValue(length(983_064, 1_048_599));
        assertThat(NormLengths.of(-1, 10)).hasValue(length(2_013_265_944, 2_013_265_944));
        assertThat(NormLengths.of(128, 10)).isEmpty();
        assertThat(NormLengths.of(7, 7)).hasValue(length(7, 7));
    }

    @Test
    void decodesNormsBeforeLucene7AsBoostOverTheRootOfTheLength() {
        // From Lucene's SmallFloat.floatToByte315 and byte315ToFloat: 118 is 0.375, 1/√6 to 1/√7.
        assertThat(NormLengths.of(118, 5)).hasValue(atBoost(6, 7));
        assertThat(NormLengths.of(120, 4)).hasValue(atBoost(3, 4));
        assertThat(NormLengths.of(124, 3)).hasValue(atBoost(1, 1));
        assertThat(NormLengths.of(-1, 6)).hasValue(atBoost(0, 0));
        // Byte 3 is far below 1/√Integer.MAX_VALUE: no length gives it.
        assertThat(NormLengths.of(3, 4)).isEmpty();
        assertThat(NormLengths.of(0, 5)).isEmpty();
        assertThat(NormLengths.of(125, 5)).isEmpty();
        assertThat(NormLengths.of(-2, 5)).isEmpty();
        assertThat(NormLengths.of(128, 5)).isEmpty();
    }
}
