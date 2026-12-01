package io.github.mfuerstenau.leia.protocol.app.search;

/**
 * Params of {@code setSearchScoring}.
 *
 * @param session the search screen's session
 * @param scoring the similarity and the sort, whose fields are among the view's sortable ones
 */
public record SearchScoringParams(long session, SearchScoring scoring) {}
