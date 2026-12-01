package io.github.mfuerstenau.leia.protocol.app.terms;

/**
 * Params of {@code selectTermsRow}.
 *
 * @param session the terms screen's session
 * @param column the column to select in: on {@code FIELDS} a field's row; on {@code TERMS} a term,
 *     a tree's row or a graph's row; on {@code POSTINGS} a posting, a leaf's point or a neighbour, as
 *     the selected field's row shows
 * @param row the row, among all of the column's rows; one beyond either end selects the nearest there
 *     is
 */
public record TermsRowParams(long session, TermsColumn column, int row) {}
