package io.github.mfuerstenau.leia.protocol.search;

import java.util.List;

/**
 * Result of {@code getQueryTerms} (ADR 0162).
 *
 * @param leaves the query's terms, phrases and patterns, depth first in the query's order, without
 *     what lies under a prohibited clause; empty for a query without any, such as a KNN search
 */
public record GetQueryTermsResult(List<QueryLeaf> leaves) {}
