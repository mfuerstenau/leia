package io.github.mfuerstenau.leia.protocol.app.documents;

/**
 * Params of {@code pinDocumentsSegment} (ADR 0051).
 *
 * @param session the documents screen's session
 * @param pinned whether {@code stepDocument} stays in the document's segment, rather than in none
 */
public record DocumentsPinParams(long session, boolean pinned) {}
