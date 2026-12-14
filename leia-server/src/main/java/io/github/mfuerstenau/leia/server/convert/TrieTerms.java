package io.github.mfuerstenau.leia.server.convert;

import io.github.mfuerstenau.leia.protocol.convert.ConvertTermEncoding;

/**
 * The trie-encoded numeric terms of Lucene 2.9 to 5 ({@code NumericUtils}), read as bytes (ADR 0166).
 * The first byte is {@code 0x60 + shift} for an int and {@code 0x20 + shift} for a long. The groups of 7
 * bits that follow hold the value with its sign bit flipped, shifted right by {@code shift}. Lucene 3
 * kept them as chars below {@code 0x80}, which are the same bytes in UTF-8. Only a term of shift 0 holds
 * the whole value, and those sort before the others.
 */
final class TrieTerms {

    /** The first byte of an int's full-precision term. */
    static final int INT_START = 0x60;

    /** The first byte of a long's full-precision term. */
    static final int LONG_START = 0x20;

    /** The bytes of an int's full-precision term: its first and 5 groups of 7 bits. */
    private static final int INT_LENGTH = 6;

    /** The bytes of a long's full-precision term: its first and 10 groups of 7 bits. */
    private static final int LONG_LENGTH = 11;

    /** The most the first group of an int's term holds: its top 4 bits, as 32 = 4 + 4 × 7. */
    private static final int INT_TOP = 0x0f;

    /** The most the first group of a long's term holds: its top bit, as 64 = 1 + 9 × 7. */
    private static final int LONG_TOP = 0x01;

    private TrieTerms() {}

    /**
     * How the terms of a field hold their values, as its first term tells: a trie term of shift 0 sorts
     * first. Decimal text starts with a digit or a sign, never with {@code 0x20} or {@code 0x60}.
     */
    static ConvertTermEncoding encoding(byte[] firstTerm) {
        if (fullPrecision(firstTerm, ConvertTermEncoding.TRIE_INT)) {
            return ConvertTermEncoding.TRIE_INT;
        }
        if (fullPrecision(firstTerm, ConvertTermEncoding.TRIE_LONG)) {
            return ConvertTermEncoding.TRIE_LONG;
        }
        return ConvertTermEncoding.TEXT;
    }

    /** Whether {@code term} is a full-precision term of {@code encoding}, a {@code TRIE_*} one. */
    static boolean fullPrecision(byte[] term, ConvertTermEncoding encoding) {
        if (encoding == ConvertTermEncoding.TEXT) {
            return false;
        }
        boolean isInt = encoding == ConvertTermEncoding.TRIE_INT;
        int start = isInt ? INT_START : LONG_START;
        int length = isInt ? INT_LENGTH : LONG_LENGTH;
        if (term.length != length || term[0] != start || term[1] > (isInt ? INT_TOP : LONG_TOP)) {
            return false;
        }
        for (int i = 1; i < term.length; i++) {
            if (term[i] < 0) {
                return false;
            }
        }
        return true;
    }

    /** The int of a full-precision int term. */
    static int decodeInt(byte[] term) {
        int bits = 0;
        for (int i = 1; i < term.length; i++) {
            bits = (bits << 7) | term[i];
        }
        return bits ^ 0x80000000;
    }

    /** The long of a full-precision long term. */
    static long decodeLong(byte[] term) {
        long bits = 0;
        for (int i = 1; i < term.length; i++) {
            bits = (bits << 7) | term[i];
        }
        return bits ^ 0x8000000000000000L;
    }

    /** {@code NumericUtils.sortableIntToFloat}: the float whose sortable int {@code sortable} is. */
    static float sortableToFloat(int sortable) {
        return Float.intBitsToFloat(sortable ^ ((sortable >> 31) & 0x7fffffff));
    }

    /** {@code NumericUtils.sortableLongToDouble}: the double whose sortable long {@code sortable} is. */
    static double sortableToDouble(long sortable) {
        return Double.longBitsToDouble(sortable ^ ((sortable >> 63) & 0x7fffffffffffffffL));
    }
}
