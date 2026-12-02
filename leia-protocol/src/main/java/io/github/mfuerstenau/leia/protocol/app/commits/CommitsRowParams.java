package io.github.mfuerstenau.leia.protocol.app.commits;

/**
 * Params of {@code selectCommitsIndex}, {@code selectCommit} and {@code selectCommitSegment} (ADR
 * 0145).
 *
 * @param session the commits screen's session
 * @param row the row to select
 */
public record CommitsRowParams(long session, int row) {}
