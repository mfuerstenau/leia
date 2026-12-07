package io.github.mfuerstenau.leia.protocol.app.analysis;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.Optional;

/**
 * How the last {@code tryAnalysisAnalyzer} went (ADR 0144 §4): the form closes unless it failed.
 *
 * @param serial new for each try that the server answered; a frontend acts on one newer than it saw
 * @param error why the server refused the analyzer, which is then not taken; none if it took it
 */
public record AnalysisTried(long serial, Optional<Message> error) {}
