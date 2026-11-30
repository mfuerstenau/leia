package io.github.mfuerstenau.leia.protocol.app.overview;

import java.util.List;

/**
 * Params of {@code scanOverviewFields}.
 *
 * @param session the overview's screen session
 * @param fields the fields to scan, in order; those that need no scan, such as one without postings
 *     or one queued, are left out
 */
public record OverviewScanParams(long session, List<String> fields) {}
