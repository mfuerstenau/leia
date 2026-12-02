package io.github.mfuerstenau.leia.protocol.app.documents;

/**
 * Params of {@code stepDocument} and {@code stepDocumentsSegment}.
 *
 * @param session the documents screen's session
 * @param forward whether to the next document or segment, rather than the previous one
 */
public record DocumentsStepParams(long session, boolean forward) {}
