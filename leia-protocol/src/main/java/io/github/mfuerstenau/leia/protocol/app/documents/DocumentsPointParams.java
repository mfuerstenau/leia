package io.github.mfuerstenau.leia.protocol.app.documents;

/**
 * Params of {@code showDocumentsPoint}: shows a document that the terms screen points at with a
 * point (ADR 0041) or a vector (ADR 0085), with that field selected.
 *
 * @param session the documents screen's session
 * @param field the field to select
 * @param docId the document
 */
public record DocumentsPointParams(long session, String field, int docId) {}
