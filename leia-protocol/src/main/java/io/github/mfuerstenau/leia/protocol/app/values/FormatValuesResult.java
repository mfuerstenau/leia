package io.github.mfuerstenau.leia.protocol.app.values;

import java.util.List;

/**
 * Result of {@code formatValues}: one entry for each of the params', in their order.
 *
 * @param numbers each number decoded; floats as Rust's {@code {:?}} prints them
 * @param points each point decoded
 * @param inferred the encoding each of {@code infer} found
 */
public record FormatValuesResult(List<String> numbers, List<FormattedPoint> points, List<InferredEncoding> inferred) {}
