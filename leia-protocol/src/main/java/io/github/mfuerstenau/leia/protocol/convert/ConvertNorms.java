package io.github.mfuerstenau.leia.protocol.convert;

/** What becomes of the norms in the copy (ADR 0134 §5). */
public enum ConvertNorms {
    /** As the open index stored them. */
    COPY,
    /**
     * Computed from each field's length, as the copy's Lucene computes them by default: for an index
     * created before Lucene 7, whose norms are encoded differently.
     */
    RECOMPUTE
}
