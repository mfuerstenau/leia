package io.github.mfuerstenau.leia.protocol.app.values;

import io.github.mfuerstenau.leia.protocol.points.PointValue;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * A point to decode (ADR 0041).
 *
 * @param point its bytes
 * @param encoding what to read it as; absent for the guess from its size, the first of {@link
 *     FormattedPoint#encodings}
 */
public record FormatPoint(PointValue point, Optional<PointEncoding> encoding) {

    /** The point read as its guess. */
    public FormatPoint(PointValue point) {
        this(point, Optional.empty());
    }

    public FormatPoint(PointValue point, @Nullable PointEncoding encoding) {
        this(point, Optional.ofNullable(encoding));
    }
}
