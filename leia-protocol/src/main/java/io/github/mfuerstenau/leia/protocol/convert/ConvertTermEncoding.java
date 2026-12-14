package io.github.mfuerstenau.leia.protocol.convert;

/** How a field's terms hold their values, as its first term tells (ADR 0166). */
public enum ConvertTermEncoding {
    /** Text: a string, or a number in decimal. */
    TEXT,
    /** Trie-encoded ints or floats of Lucene 2.9 to 5 ({@code NumericField}, {@code IntField}). */
    TRIE_INT,
    /** Trie-encoded longs or doubles of Lucene 2.9 to 5. */
    TRIE_LONG
}
