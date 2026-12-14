package io.github.mfuerstenau.leia.protocol.convert;

import java.util.Optional;
import java.util.OptionalInt;

/**
 * What a copy doesn't carry over (ADR 0134); the client words it, with the Lucene of the copy's
 * runtime where it names one (ADR 0155 §7).
 *
 * @param kind what it is
 * @param subject what it is about: the segment of {@code UNSORTED_SEGMENT}, the field of {@code
 *     HNSW_REBUILT} and the {@code DOC_VALUES_*} kinds; absent for the others
 * @param count the deleted documents of {@code DELETED_DROPPED}; absent for the others
 */
public record ConvertWarning(ConvertWarningKind kind, Optional<String> subject, OptionalInt count) {

    /** A warning about nothing in particular. */
    public ConvertWarning(ConvertWarningKind kind) {
        this(kind, Optional.empty(), OptionalInt.empty());
    }
}
