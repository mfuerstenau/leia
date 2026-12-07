package io.github.mfuerstenau.leia.protocol.app.analysis;

import io.github.mfuerstenau.leia.protocol.analysis.GetAnalysisComponentsResult;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.Optional;

/**
 * The components a custom analyzer is built from, and the analyzers to choose a preset from, as the
 * analysis screen's form offers them (ADR 0014, ADR 0015).
 *
 * @param state how far they got
 * @param components the components, once {@code LOADED}
 * @param error why they could not be fetched, if {@code FAILED}
 */
public record AnalysisComponents(
        AnalysisComponentsState state, Optional<GetAnalysisComponentsResult> components, Optional<Message> error) {}
