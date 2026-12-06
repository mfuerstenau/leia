package io.github.mfuerstenau.leia.protocol.app.analysis;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code analyzeAnalysisValue}.
 *
 * @param session the analysis screen's session
 * @param label where the value is from, such as {@code doc 3 · title}
 * @param value the value, cut to the start that the server takes
 * @param field the field the value is of, which the value is analyzed for if it is an indexed field of
 *     the open index; else, or without one, for the shown field
 */
public record AnalysisValueParams(long session, String label, String value, Optional<String> field) {

    /** A value analyzed for the shown field. */
    public AnalysisValueParams(long session, String label, String value) {
        this(session, label, value, Optional.empty());
    }

    /** A value of {@code field}, null for the shown field. */
    public AnalysisValueParams(long session, String label, String value, @Nullable String field) {
        this(session, label, value, Optional.ofNullable(field));
    }
}
