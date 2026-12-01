package io.github.mfuerstenau.leia.protocol.app.terms;

/**
 * Params of {@code stepTermsPosting}.
 *
 * @param session the terms screen's session
 * @param forward whether to step to the next posting rather than the previous one
 */
public record TermsStepParams(long session, boolean forward) {}
