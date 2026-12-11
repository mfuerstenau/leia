package io.github.mfuerstenau.leia.protocol.app.search;

import java.util.Optional;

/**
 * A top-level clause of the query in the pinned and the shown explanation (ADR 0161).
 *
 * @param clause its label: the query it stands for, such as {@code body:lamp}
 * @param pinned its value for the pinned document; absent if it doesn't match there
 * @param shown its value for the shown document; absent if it doesn't match there
 * @param difference {@code pinned − shown}, a missing value counting as 0, with a {@code +} when
 *     positive
 */
public record SearchClauseComparison(
        String clause, Optional<String> pinned, Optional<String> shown, String difference) {}
