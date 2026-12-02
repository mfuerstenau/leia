package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.search.PointType;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * A one-dimensional point field of the index, and the type the standard parser reads its values as
 * (ADR 0011).
 *
 * @param field the field
 * @param bytes the bytes of its values, 4 or 8
 * @param type the type, or none to leave the field to text
 */
public record SearchPoint(String field, int bytes, Optional<PointType> type) {

    /** With {@code type}, or none if null. */
    public SearchPoint(String field, int bytes, @Nullable PointType type) {
        this(field, bytes, Optional.ofNullable(type));
    }
}
