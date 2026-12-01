package io.github.mfuerstenau.leia.protocol.app.search;

import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code submitSearch}: the lines as typed, which the search reads.
 *
 * @param session the search screen's session
 * @param line the query line; a line other than the one shown is text, no binary term
 * @param knnFilter the KNN mode's filter, in classic syntax; blank for none
 * @param k how many nearest documents an approximate KNN query finds, clamped from 1 to the most it
 *     takes; empty keeps the one before
 */
public record SearchSubmitParams(long session, String line, String knnFilter, OptionalInt k) {

    /** Keeping the k. */
    public SearchSubmitParams(long session, String line, String knnFilter) {
        this(session, line, knnFilter, OptionalInt.empty());
    }

    /** With {@code k}, or the one before if null. */
    public SearchSubmitParams(long session, String line, String knnFilter, @Nullable Integer k) {
        this(session, line, knnFilter, k == null ? OptionalInt.empty() : OptionalInt.of(k));
    }
}
