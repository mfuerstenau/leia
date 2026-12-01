package io.github.mfuerstenau.leia.protocol.app.analysis;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code setAnalysisField}.
 *
 * @param session the analysis screen's session
 * @param field an indexed field of the open index to analyze the text for; none for the default
 *     analyzer
 */
public record AnalysisFieldParams(long session, Optional<String> field) {

    /** For {@code field}, or the default analyzer if null. */
    public AnalysisFieldParams(long session, @Nullable String field) {
        this(session, Optional.ofNullable(field));
    }
}
