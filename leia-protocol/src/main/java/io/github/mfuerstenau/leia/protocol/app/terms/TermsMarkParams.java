package io.github.mfuerstenau.leia.protocol.app.terms;

/**
 * Params of {@code markTerms} and {@code restoreTerms} (ADR 0053, ADR 0141).
 *
 * @param session the terms screen's session
 * @param mark the mark's id, which the frontend chooses
 */
public record TermsMarkParams(long session, long mark) {}
