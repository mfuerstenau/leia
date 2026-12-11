package io.github.mfuerstenau.leia.protocol.search;

/**
 * Params of {@code getQueryTerms} (ADR 0162).
 *
 * @param query the query, as {@code startSearch} takes it
 */
public record GetQueryTermsParams(SearchQuery query) {}
