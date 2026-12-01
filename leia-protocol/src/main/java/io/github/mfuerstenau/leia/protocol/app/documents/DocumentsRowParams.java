package io.github.mfuerstenau.leia.protocol.app.documents;

/**
 * Params of {@code selectDocumentsRow}.
 *
 * @param session the documents screen's session
 * @param row the row to select; the nearest there is
 */
public record DocumentsRowParams(long session, int row) {}
