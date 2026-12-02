package io.github.mfuerstenau.leia.protocol.app.documents;

/**
 * Params of {@code showDocumentsSegment} (ADR 0051): shows the first document of a segment, pinned.
 *
 * @param session the documents screen's session
 * @param index the position of the segment's index directory among those opened
 * @param segment the segment's name, which the open reader must have
 */
public record DocumentsSegmentParams(long session, int index, String segment) {}
