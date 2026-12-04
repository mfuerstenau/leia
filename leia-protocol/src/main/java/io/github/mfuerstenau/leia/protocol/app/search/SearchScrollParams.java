package io.github.mfuerstenau.leia.protocol.app.search;

/**
 * Params of {@code scrollSearch} (ADR 0153).
 *
 * @param session the search screen's session
 * @param list the list scrolled: the hits or the regex scan's; the recall check's rows come whole, and
 *     a scroll of them changes nothing
 * @param row the last row the frontend shows, among all of the list's rows; one beyond either end is
 *     the nearest there is
 */
public record SearchScrollParams(long session, SearchList list, int row) {}
