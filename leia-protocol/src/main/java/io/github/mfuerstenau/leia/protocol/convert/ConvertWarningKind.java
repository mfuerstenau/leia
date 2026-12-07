package io.github.mfuerstenau.leia.protocol.convert;

/** What a {@link ConvertWarning} is. */
public enum ConvertWarningKind {
    /** The deleted documents, {@code count} of them, are dropped, so those after them get new numbers. */
    DELETED_DROPPED,
    /** The norms are computed anew from each field's length, and index-time boosts are lost. */
    NORMS_RECOMPUTED,
    /** The numeric fields of a Lucene before 6 are trie-encoded terms, and stay terms. */
    TRIE_NUMERICS,
    /** Per-field formats, such as those of completion fields, become the copy's Lucene's defaults. */
    PER_FIELD_FORMATS,
    /** The segment {@code subject} isn't sorted by the index sort, and is sorted on write. */
    UNSORTED_SEGMENT,
    /** The HNSW graph of the field {@code subject} is built anew, with the defaults and no quantization. */
    HNSW_REBUILT
}
