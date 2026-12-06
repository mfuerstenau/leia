package io.github.mfuerstenau.leia.client.documents;

import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsNormLength;
import java.util.Optional;

/** The field lengths a norm stands for, as the documents screen shows them with the norm (ADR 0142). */
final class NormLengths {

    private NormLengths() {}

    /**
     * The field lengths a norm stands for if Lucene's similarities wrote it, in an index that Lucene
     * {@code createdVersionMajor} created. From Lucene 7 they all encode the number of terms with
     * {@code SmallFloat.intToByte4}, which is exact below 40 and a range above. Before 7, the default
     * and BM25 similarities stored {@code floatToByte315(boost / √length)}; the lengths are those at
     * boost 1. Empty for a norm that is not a byte, which some other similarity wrote, and before 7
     * for one that no length gives at boost 1.
     */
    static Optional<DocumentsNormLength> of(long norm, int createdVersionMajor) {
        if (norm < Byte.MIN_VALUE || norm > Byte.MAX_VALUE) {
            return Optional.empty();
        }
        int b = (int) norm & 0xff;
        if (createdVersionMajor < DocumentsModel.LENGTH_NORMS_SINCE) {
            return byte315Length(b);
        }
        long low = byte4ToInt(b);
        long high = b < 0xff ? byte4ToInt(b + 1) - 1 : low;
        return Optional.of(new DocumentsNormLength(low, high, false));
    }

    /**
     * The lengths L with {@code floatToByte315(1 / √L) == b}: those with {@code byte315ToFloat(b) ≤ 1 /
     * √L < byte315ToFloat(b + 1)}, adjusted at the edges by encoding them. Byte 255 is length 0, whose
     * norm is infinite.
     */
    private static Optional<DocumentsNormLength> byte315Length(int b) {
        if (b == 0xff) {
            return Optional.of(new DocumentsNormLength(0, 0, true));
        }
        if (b == 0) {
            return Optional.empty();
        }
        double low = 1 / Math.pow(byte315ToFloat(b + 1), 2);
        double high = 1 / Math.pow(byte315ToFloat(b), 2);
        long from = Math.max((long) Math.floor(low), 1);
        long to = Math.min((long) Math.ceil(high), Integer.MAX_VALUE);
        while (from <= to && lengthNorm(from) != b) {
            from++;
        }
        while (to >= from && lengthNorm(to) != b) {
            to--;
        }
        return from <= to ? Optional.of(new DocumentsNormLength(from, to, true)) : Optional.empty();
    }

    /** The norm byte that Lucene's {@code DefaultSimilarity} before 7 stored for {@code length} terms. */
    private static int lengthNorm(long length) {
        return floatToByte315((float) (1.0 / Math.sqrt((double) length)));
    }

    /** {@code SmallFloat.byte315ToFloat}: 3 mantissa bits, 5 exponent bits, zero exponent at 15. */
    private static float byte315ToFloat(int b) {
        if (b == 0) {
            return 0f;
        }
        int bits = (b & 0xff) << (24 - 3);
        bits += (63 - 15) << 24;
        return Float.intBitsToFloat(bits);
    }

    /** {@code SmallFloat.floatToByte315}, as an unsigned byte; it rounds down. */
    private static int floatToByte315(float f) {
        int bits = Float.floatToRawIntBits(f);
        int smallfloat = bits >> (24 - 3);
        if (smallfloat <= ((63 - 15) << 3)) {
            return bits <= 0 ? 0 : 1;
        }
        if (smallfloat >= ((63 - 15) << 3) + 0x100) {
            return 0xff;
        }
        return smallfloat - ((63 - 15) << 3);
    }

    /**
     * {@code SmallFloat.byte4ToInt}: values below 24 stand for themselves, the others are a 4-bit
     * float ({@code int4ToLong}) on top of 24.
     */
    private static long byte4ToInt(int b) {
        int numFreeValues = 24;
        if (b < numFreeValues) {
            return b;
        }
        long int4 = (long) b - numFreeValues;
        long bits = int4 & 0x07;
        long exponent = int4 >>> 3;
        long decoded = exponent == 0 ? bits : (bits | 0x08) << (exponent - 1);
        return numFreeValues + decoded;
    }
}
