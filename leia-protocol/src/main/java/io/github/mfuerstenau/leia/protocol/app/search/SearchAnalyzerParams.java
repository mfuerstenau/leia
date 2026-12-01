package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.analysis.Analyzer;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code setSearchAnalyzer}: the analysis screen's analyzer, which queries are analyzed with
 * from now on (ADR 0143 §4).
 *
 * @param session the search screen's session
 * @param analyzer the analyzer
 * @param text how the analysis screen names it; none for the standard analyzer
 */
public record SearchAnalyzerParams(long session, Analyzer analyzer, Optional<String> text) {

    /** With {@code text}, or none if null. */
    public SearchAnalyzerParams(long session, Analyzer analyzer, @Nullable String text) {
        this(session, analyzer, Optional.ofNullable(text));
    }
}
