package io.github.mfuerstenau.leia.protocol.app.search;

/**
 * Params of {@code stepSearchHit}.
 *
 * @param session the search screen's session
 * @param forward to the next hit, or else the one before
 */
public record SearchStepParams(long session, boolean forward) {}
