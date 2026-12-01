package io.github.mfuerstenau.leia.protocol.app.commits;

/**
 * Params of {@code markCommits} and {@code restoreCommits} (ADR 0054, ADR 0145).
 *
 * @param session the commits screen's session
 * @param mark the mark's id, which the frontend chooses
 */
public record CommitsMarkParams(long session, long mark) {}
