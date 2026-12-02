package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.index.IndexField;

/**
 * A row of the fields column: a field's terms, BKD tree or HNSW graphs. A field with more than one
 * has a row for each.
 */
public record TermsFieldRow(IndexField field, TermsRowKind kind) {}
