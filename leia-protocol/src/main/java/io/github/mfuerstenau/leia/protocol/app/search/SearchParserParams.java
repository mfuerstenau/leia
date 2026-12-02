package io.github.mfuerstenau.leia.protocol.app.search;

/**
 * Params of {@code setSearchParser}.
 *
 * @param session the search screen's session
 * @param parser the query parser's options, whose point fields are the view's
 */
public record SearchParserParams(long session, SearchParser parser) {}
