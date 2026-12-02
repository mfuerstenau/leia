package io.github.mfuerstenau.leia.protocol.app.search;

/**
 * Params of {@code filterSearchDocuments}.
 *
 * @param session the search screen's session
 * @param withDeleted whether the filter takes deleted documents too
 */
public record SearchFilterParams(long session, boolean withDeleted) {}
