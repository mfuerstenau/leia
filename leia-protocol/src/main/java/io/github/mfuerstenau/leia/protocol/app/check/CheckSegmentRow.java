package io.github.mfuerstenau.leia.protocol.app.check;

import io.github.mfuerstenau.leia.protocol.check.CheckTargetSegment;
import io.github.mfuerstenau.leia.protocol.check.SegmentCheck;
import java.util.Optional;

/**
 * A segment of a listed index (ADR 0146).
 *
 * @param target the segment, as {@code getCheckTargets} lists it
 * @param marked whether it is marked to be checked
 * @param outcome what the last check found of it; absent before one is done, or if it wasn't checked
 */
public record CheckSegmentRow(CheckTargetSegment target, boolean marked, Optional<SegmentCheck> outcome) {}
