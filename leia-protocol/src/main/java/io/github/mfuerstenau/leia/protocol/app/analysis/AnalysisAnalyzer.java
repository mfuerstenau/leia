package io.github.mfuerstenau.leia.protocol.app.analysis;

import io.github.mfuerstenau.leia.protocol.analysis.CustomAnalyzer;
import io.github.mfuerstenau.leia.protocol.analysis.LimitTokenCount;
import io.github.mfuerstenau.leia.protocol.analysis.PresetAnalyzer;
import io.github.mfuerstenau.leia.protocol.analysis.Shingles;
import java.util.Optional;

/**
 * An analyzer as the analysis screen's form edits it (ADR 0014, ADR 0023, ADR 0144 §4): which kind is
 * used, and the preset and the custom chain both, so that switching the kind back finds them as they
 * were; then the wrappers.
 *
 * @param kind which analyzer is used
 * @param preset the preset analyzer with its options, used if {@code kind} is {@code PRESET}
 * @param custom the custom chain, used if {@code kind} is {@code CUSTOM}
 * @param shingles the analyzer in Lucene's {@code ShingleAnalyzerWrapper}; absent for none
 * @param limitTokenCount the analyzer, with its shingles, in Lucene's {@code LimitTokenCountAnalyzer};
 *     absent for none
 */
public record AnalysisAnalyzer(
        AnalysisAnalyzerKind kind,
        PresetAnalyzer preset,
        CustomAnalyzer custom,
        Optional<Shingles> shingles,
        Optional<LimitTokenCount> limitTokenCount) {}
