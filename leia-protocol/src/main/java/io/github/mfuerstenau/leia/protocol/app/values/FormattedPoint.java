package io.github.mfuerstenau.leia.protocol.app.values;

import java.util.List;

/**
 * A point decoded.
 *
 * @param text such as {@code 42}, {@code [1, 2, 3]} for several dimensions, or {@code 52.52, 13.405}
 *     for a latitude and longitude; a point that doesn't fit its encoding shows in hex
 * @param encoding the encoding it was read as: the one asked for, or the guess
 * @param encodings the encodings that fit its size, in the order to cycle them; the first is the guess
 */
public record FormattedPoint(String text, PointEncoding encoding, List<PointEncoding> encodings) {}
