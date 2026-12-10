package io.github.mfuerstenau.leia.protocol.app.search;

/**
 * Params of {@code searchLike} and {@code explainSearchDocument}: a document to find documents like, or
 * to explain for the search shown.
 *
 * @param session the search screen's session
 * @param docId the document
 */
public record SearchDocParams(long session, int docId) {}
