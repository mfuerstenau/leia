package io.github.mfuerstenau.leia.protocol.app.commits;

/**
 * Params of {@code showCommitsSegment} (ADR 0052, ADR 0145): the segment of a document, in the
 * opened commit of its index directory.
 *
 * @param session the commits screen's session
 * @param index the position of the segment's index directory among those opened
 * @param segment the segment's name
 */
public record CommitsSegmentParams(long session, int index, String segment) {}
