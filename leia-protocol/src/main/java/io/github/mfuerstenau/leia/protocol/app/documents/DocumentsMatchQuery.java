package io.github.mfuerstenau.leia.protocol.app.documents;

import io.github.mfuerstenau.leia.protocol.search.HighlightOptions;
import io.github.mfuerstenau.leia.protocol.search.SearchQuery;

/**
 * A search's query and how it highlights, to find its matches in a hit it opened (ADR 0043).
 *
 * @param query the search's query
 * @param options how it highlights
 */
public record DocumentsMatchQuery(SearchQuery query, HighlightOptions options) {}
