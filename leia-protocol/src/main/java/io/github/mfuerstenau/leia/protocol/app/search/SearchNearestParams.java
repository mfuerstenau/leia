package io.github.mfuerstenau.leia.protocol.app.search;

/**
 * Params of {@code searchNearest}: a document whose nearest vectors to search for (ADR 0040).
 *
 * @param session the search screen's session
 * @param field the field, one with KNN vectors
 * @param docId the document
 */
public record SearchNearestParams(long session, String field, int docId) {}
