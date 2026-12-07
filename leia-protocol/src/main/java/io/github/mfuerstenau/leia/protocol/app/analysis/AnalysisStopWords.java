package io.github.mfuerstenau.leia.protocol.app.analysis;

import io.github.mfuerstenau.leia.protocol.analysis.AutoStopWords;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.Optional;

/**
 * The search for auto stop words of the index's fields (ADR 0039, ADR 0144 §5).
 *
 * @param running whether it runs, which {@code stopAnalysisStopWords} stops
 * @param scanned how many terms it has scanned
 * @param found the words found, by it or before; none for none
 * @param message why it failed, stopped or can't run; none otherwise
 */
public record AnalysisStopWords(
        boolean running, long scanned, Optional<AutoStopWords> found, Optional<Message> message) {}
