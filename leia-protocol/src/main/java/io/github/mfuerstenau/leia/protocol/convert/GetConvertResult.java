package io.github.mfuerstenau.leia.protocol.convert;

import java.util.Optional;

/**
 * Result of {@code getConvert}: where the conversion is, and its outcome once it is done (ADR 0134).
 *
 * @param segment the segment of the open index being copied, from 0
 * @param segments the segments of the open index
 * @param phase what is being read or written; absent before the first segment
 * @param done the documents or terms of the phase gone through
 * @param result the outcome; absent while the conversion runs
 */
public record GetConvertResult(
        int segment, int segments, Optional<ConvertPhase> phase, long done, Optional<ConvertResult> result) {}
