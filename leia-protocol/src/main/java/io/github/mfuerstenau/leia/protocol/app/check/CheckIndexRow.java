package io.github.mfuerstenau.leia.protocol.app.check;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetIndex;
import io.github.mfuerstenau.leia.protocol.check.IndexCheck;
import java.util.List;
import java.util.Optional;

/**
 * A listed index, with its segments (ADR 0146).
 *
 * @param name the index directory, as shown: below the opened path
 * @param target the index, as {@code getCheckTargets} lists it
 * @param mark how much of it is marked to be checked
 * @param outcome what the last check found of it; absent before one is done, or if it wasn't checked
 * @param problems what is wrong with it besides its broken segments, worded; none without an outcome
 * @param segments its segments, in commit order
 */
public record CheckIndexRow(
        String name,
        CheckTargetIndex target,
        CheckMark mark,
        Optional<IndexCheck> outcome,
        List<Message> problems,
        List<CheckSegmentRow> segments) {}
