package io.github.mfuerstenau.leia.protocol.app.overview;

/**
 * Params of {@code selectOverviewField} and {@code selectOverviewTerm}.
 *
 * @param session the overview's screen session
 * @param row the row to select, of the fields or of the selected field's top terms; one beyond either
 *     end selects the nearest there is
 */
public record OverviewRowParams(long session, int row) {}
