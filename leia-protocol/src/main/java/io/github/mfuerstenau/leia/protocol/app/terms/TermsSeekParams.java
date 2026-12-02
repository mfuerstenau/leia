package io.github.mfuerstenau.leia.protocol.app.terms;

/**
 * Params of {@code seekTerms}.
 *
 * @param session the terms screen's session
 * @param text the term to show the selected field's terms from; the first term if empty
 */
public record TermsSeekParams(long session, String text) {}
