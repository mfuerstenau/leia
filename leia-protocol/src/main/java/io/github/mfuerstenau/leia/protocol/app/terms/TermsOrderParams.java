package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.app.session.ListColumn;
import java.util.Optional;

/**
 * Params of {@code orderTerms} (ADR 0170).
 *
 * @param session the terms screen's session
 * @param column the column sorted: on {@code TERMS} the terms ({@code TERM}, {@code DOC_FREQ}, {@code
 *     TOTAL_TERM_FREQ}), a sorted field's doc values ({@code VALUE}, {@code SEGMENTS}), a BKD tree's
 *     cells ({@code CELL}, {@code POINTS}) or an HNSW graph's rows ({@code NODE}); on {@code POSTINGS}
 *     the postings ({@code DOC}, {@code FREQ}) or a leaf's points ({@code DOC}, {@code VALUE}), as the
 *     selected field's row shows; on {@code FIELDS}, whose rows come whole, nothing
 * @param by the column of the list to sort by; empty for the list's own order, which also stops a
 *     sort that loads the list
 * @param descending whether the largest come first
 */
public record TermsOrderParams(long session, TermsColumn column, Optional<ListColumn> by, boolean descending) {}
