package io.github.mfuerstenau.leia.protocol.app.documents;

/**
 * Params of {@code showDocument}.
 *
 * @param session the documents screen's session
 * @param docId the document to show, from 0 to the index's {@code maxDoc - 1}; with a filter, its
 *     nearest match
 */
public record DocumentsDocParams(long session, int docId) {}
