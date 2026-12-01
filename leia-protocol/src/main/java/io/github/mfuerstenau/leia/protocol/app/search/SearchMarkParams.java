package io.github.mfuerstenau.leia.protocol.app.search;

/**
 * Params of {@code markSearch} and {@code restoreSearch}.
 *
 * @param session the search screen's session
 * @param mark the frontend's id of the mark
 */
public record SearchMarkParams(long session, long mark) {}
