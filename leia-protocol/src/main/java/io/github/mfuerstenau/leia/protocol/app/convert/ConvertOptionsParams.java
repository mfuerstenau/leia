package io.github.mfuerstenau.leia.protocol.app.convert;

import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertSegments;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code setConvertOptions} (ADR 0147).
 *
 * @param session the convert window's session
 * @param segments how the segments become the copy's
 * @param norms what becomes of the norms; absent for the plan's default. Taken only once the plan is
 *     in
 */
public record ConvertOptionsParams(long session, ConvertSegments segments, Optional<ConvertNorms> norms) {

    /** With {@code norms}, or the plan's default if null. */
    public ConvertOptionsParams(long session, ConvertSegments segments, @Nullable ConvertNorms norms) {
        this(session, segments, Optional.ofNullable(norms));
    }
}
