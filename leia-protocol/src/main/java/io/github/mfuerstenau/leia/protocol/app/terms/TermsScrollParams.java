package io.github.mfuerstenau.leia.protocol.app.terms;

/**
 * Params of {@code scrollTerms} (ADR 0153).
 *
 * @param session the terms screen's session
 * @param column the column scrolled: on {@code TERMS} the terms, a tree's or a graph's rows; on {@code
 *     POSTINGS} the postings or a leaf's points, as the selected field's row shows; on {@code FIELDS},
 *     whose rows come whole, nothing
 * @param row the last row the frontend shows, among all of the column's rows; one beyond either end
 *     is the nearest there is
 */
public record TermsScrollParams(long session, TermsColumn column, int row) {}
