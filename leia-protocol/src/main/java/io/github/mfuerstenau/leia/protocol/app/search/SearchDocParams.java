package io.github.mfuerstenau.leia.protocol.app.search;

/**
 * Params of {@code searchLike}: a document to find documents like.
 *
 * @param session the search screen's session
 * @param docId the document
 */
public record SearchDocParams(long session, int docId) {}
