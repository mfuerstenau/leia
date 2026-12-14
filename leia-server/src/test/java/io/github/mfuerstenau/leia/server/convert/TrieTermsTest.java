package io.github.mfuerstenau.leia.server.convert;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.convert.ConvertTermEncoding;
import org.junit.jupiter.api.Test;

class TrieTermsTest {

    /** {@code NumericUtils.intToPrefixCoded} of Lucene 2.9 to 5, as bytes. */
    static byte[] intTerm(int value, int shift) {
        int chars = (31 - shift) / 7 + 1;
        byte[] term = new byte[chars + 1];
        term[0] = (byte) (0x60 + shift);
        int bits = (value ^ 0x80000000) >>> shift;
        for (int i = chars; i > 0; i--) {
            term[i] = (byte) (bits & 0x7f);
            bits >>>= 7;
        }
        return term;
    }

    /** {@code NumericUtils.longToPrefixCoded} of Lucene 2.9 to 5, as bytes. */
    static byte[] longTerm(long value, int shift) {
        int chars = (63 - shift) / 7 + 1;
        byte[] term = new byte[chars + 1];
        term[0] = (byte) (0x20 + shift);
        long bits = (value ^ 0x8000000000000000L) >>> shift;
        for (int i = chars; i > 0; i--) {
            term[i] = (byte) (bits & 0x7f);
            bits >>>= 7;
        }
        return term;
    }

    /** {@code NumericUtils.floatToSortableInt}. */
    static int sortable(float value) {
        int bits = Float.floatToIntBits(value);
        return bits ^ (bits >> 31) & 0x7fffffff;
    }

    /** {@code NumericUtils.doubleToSortableLong}. */
    static long sortable(double value) {
        long bits = Double.doubleToLongBits(value);
        return bits ^ (bits >> 63) & 0x7fffffffffffffffL;
    }

    @Test
    void decodesTheBytesLuceneWrote() {
        assertThat(TrieTerms.decodeInt(new byte[] {0x60, 0x08, 0, 0, 0, 0})).isZero();
        assertThat(TrieTerms.decodeInt(new byte[] {0x60, 0x08, 0, 0, 0, 1})).isEqualTo(1);
        assertThat(TrieTerms.decodeInt(new byte[] {0x60, 0x07, 0x7f, 0x7f, 0x7f, 0x7f}))
                .isEqualTo(-1);
        assertThat(TrieTerms.decodeLong(new byte[] {0x20, 0x01, 0, 0, 0, 0, 0, 0, 0, 0, 0}))
                .isZero();
    }

    @Test
    void decodesWhatItEncodes() {
        for (int value : new int[] {0, 1, -1, 10, 4711, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            assertThat(TrieTerms.decodeInt(intTerm(value, 0))).isEqualTo(value);
        }
        for (long value : new long[] {0, 1, -1, 1L << 40, Long.MIN_VALUE, Long.MAX_VALUE}) {
            assertThat(TrieTerms.decodeLong(longTerm(value, 0))).isEqualTo(value);
        }
    }

    @Test
    void floatsAndDoublesComeFromTheirSortableBits() {
        for (float value : new float[] {0f, -0f, 1.5f, -2.25f, Float.MAX_VALUE, Float.NEGATIVE_INFINITY}) {
            assertThat(TrieTerms.sortableToFloat(sortable(value))).isEqualTo(value);
        }
        for (double value : new double[] {0d, 1.5d, -2.25d, Double.MIN_VALUE, Double.POSITIVE_INFINITY}) {
            assertThat(TrieTerms.sortableToDouble(sortable(value))).isEqualTo(value);
        }
    }

    @Test
    void theFirstTermTellsTheEncoding() {
        assertThat(TrieTerms.encoding(intTerm(5, 0))).isEqualTo(ConvertTermEncoding.TRIE_INT);
        assertThat(TrieTerms.encoding(longTerm(5, 0))).isEqualTo(ConvertTermEncoding.TRIE_LONG);
        assertThat(TrieTerms.encoding("42".getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .isEqualTo(ConvertTermEncoding.TEXT);
        assertThat(TrieTerms.encoding("-1".getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .isEqualTo(ConvertTermEncoding.TEXT);
        assertThat(TrieTerms.encoding("`hello".getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .as("a backquote, but not a trie term's length and bytes")
                .isEqualTo(ConvertTermEncoding.TEXT);
        assertThat(TrieTerms.encoding(new byte[0])).isEqualTo(ConvertTermEncoding.TEXT);
    }

    @Test
    void onlyTheFullPrecisionTermsCount() {
        assertThat(TrieTerms.fullPrecision(intTerm(5, 0), ConvertTermEncoding.TRIE_INT))
                .isTrue();
        assertThat(TrieTerms.fullPrecision(intTerm(5, 4), ConvertTermEncoding.TRIE_INT))
                .isFalse();
        assertThat(TrieTerms.fullPrecision(longTerm(5, 0), ConvertTermEncoding.TRIE_INT))
                .isFalse();
        assertThat(TrieTerms.fullPrecision(longTerm(5, 0), ConvertTermEncoding.TRIE_LONG))
                .isTrue();
        assertThat(TrieTerms.fullPrecision(longTerm(5, 8), ConvertTermEncoding.TRIE_LONG))
                .isFalse();
    }
}
