package io.github.mfuerstenau.leia.protocol.convert;

/** The doc values that a copy derives from a field's terms (ADR 0166). */
public enum ConvertDocValuesKind {
    /** {@code SORTED}: the term's bytes, for a sort on a string. */
    SORTED,
    /** {@code NUMERIC}: the term as an int, decimal or trie-encoded. */
    INT,
    /** {@code NUMERIC}: the term as a long, decimal or trie-encoded. */
    LONG,
    /** {@code NUMERIC}: the term as a float, decimal or trie-encoded, stored as its raw int bits. */
    FLOAT,
    /** {@code NUMERIC}: the term as a double, decimal or trie-encoded, stored as its raw long bits. */
    DOUBLE
}
