package io.github.mfuerstenau.leia.protocol.app.documents;

/**
 * Params of {@code markDocuments} and {@code restoreDocuments} (ADR 0053, ADR 0141).
 *
 * @param session the documents screen's session
 * @param mark the mark's id, which the frontend chooses
 */
public record DocumentsMarkParams(long session, long mark) {}
