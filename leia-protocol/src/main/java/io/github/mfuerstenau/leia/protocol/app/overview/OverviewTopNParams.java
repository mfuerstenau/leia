package io.github.mfuerstenau.leia.protocol.app.overview;

/**
 * Params of {@code setOverviewTopN}.
 *
 * @param session the overview's screen session
 * @param topN how many top terms to show, and scan for from now on, from 1 to {@code
 *     StartOverviewParams.MAX_TOP_N}
 */
public record OverviewTopNParams(long session, int topN) {}
