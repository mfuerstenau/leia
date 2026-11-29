package io.github.mfuerstenau.leia.protocol.convert;

/**
 * A change to a field to make the segments one schema, such as {@code positions dropped in _2 (only
 * freqs in _0)} (ADR 0134 §4).
 */
public record ConvertChange(String field, String change) {}
