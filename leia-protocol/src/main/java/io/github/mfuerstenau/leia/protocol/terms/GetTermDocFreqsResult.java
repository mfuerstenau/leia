package io.github.mfuerstenau.leia.protocol.terms;

import java.util.List;

/**
 * Result of {@code getTermDocFreqs} (ADR 0159).
 *
 * @param terms the terms looked up, in the order asked, each once per time asked
 */
public record GetTermDocFreqsResult(List<TermDocFreq> terms) {}
