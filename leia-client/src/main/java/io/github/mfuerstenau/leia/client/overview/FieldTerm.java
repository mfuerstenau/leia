package io.github.mfuerstenau.leia.client.overview;

import io.github.mfuerstenau.leia.protocol.document.BytesValue;

/** A term of a field, as the terms and search screens take it. */
public record FieldTerm(String field, BytesValue term) {}
