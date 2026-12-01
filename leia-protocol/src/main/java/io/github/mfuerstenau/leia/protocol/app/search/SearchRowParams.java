package io.github.mfuerstenau.leia.protocol.app.search;

/**
 * Params of {@code selectSearchRow}.
 *
 * @param session the search screen's session
 * @param list the list the row is in
 * @param row the row among all of the list's, clamped to it
 */
public record SearchRowParams(long session, SearchList list, int row) {}
