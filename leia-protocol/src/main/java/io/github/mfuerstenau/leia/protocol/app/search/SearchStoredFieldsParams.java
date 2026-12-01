package io.github.mfuerstenau.leia.protocol.app.search;

import java.util.List;

/**
 * Params of {@code setSearchStoredFields}: the fields that documents store values in, as the
 * overview's scan found them (ADR 0113), which are then the only ones the hits can show.
 *
 * @param session the search screen's session
 * @param stored the stored fields
 */
public record SearchStoredFieldsParams(long session, List<String> stored) {}
