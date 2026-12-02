package io.github.mfuerstenau.leia.protocol.app.documents;

import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;

/**
 * Params of {@code arrangeDocuments}: how the rows are shown. The selection stays on its field if it
 * is still shown.
 *
 * @param session the documents screen's session
 * @param sort what the rows are sorted by
 * @param descending whether they are sorted the other way
 * @param hideEmpty whether the fields the document has nothing in are left out; the term hit's field
 *     stays
 * @param numbers how the numbers of doc values are read (ADR 0033)
 */
public record DocumentsArrangeParams(
        long session, DocumentsSort sort, boolean descending, boolean hideEmpty, DocValuesNumber numbers) {}
