package io.github.mfuerstenau.leia.protocol.app.search;

/**
 * Params of {@code setSearchMode}.
 *
 * @param session the search screen's session
 * @param mode the mode, one the index has the features for
 */
public record SearchModeParams(long session, SearchMode mode) {}
