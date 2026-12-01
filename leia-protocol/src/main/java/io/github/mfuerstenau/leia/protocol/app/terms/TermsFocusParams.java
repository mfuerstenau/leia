package io.github.mfuerstenau.leia.protocol.app.terms;

/**
 * Params of {@code focusTerms}.
 *
 * @param session the terms screen's session
 * @param column the column to take the selection's moves
 */
public record TermsFocusParams(long session, TermsColumn column) {}
