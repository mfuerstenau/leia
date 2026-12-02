package io.github.mfuerstenau.leia.protocol.app.values;

import java.util.List;

/**
 * Params of {@code formatValues}: every list may be empty, and each is answered in its order.
 *
 * @param numbers the raw numbers of doc values to decode
 * @param points the points to decode
 * @param infer the numbers whose encoding the stored values may confirm
 */
public record FormatValuesParams(List<FormatNumber> numbers, List<FormatPoint> points, List<InferEncoding> infer) {}
