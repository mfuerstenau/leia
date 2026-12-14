package io.github.mfuerstenau.leia.protocol.docvalues;

import io.github.mfuerstenau.leia.protocol.document.BytesValue;

/** A value of a sorted or binary field, and the live documents that have it. */
public record DocValueCount(BytesValue value, long documents) {}
