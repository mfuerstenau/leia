package io.github.mfuerstenau.leia.protocol.convert;

import java.util.List;
import java.util.Optional;

/**
 * Result of {@code planConvert} (ADR 0134).
 *
 * @param targets the runtimes that can write a copy of the open index, newest first
 * @param plan the plan of the runtime asked for; absent if none was
 */
public record PlanConvertResult(List<ConvertTarget> targets, Optional<ConvertPlan> plan) {}
