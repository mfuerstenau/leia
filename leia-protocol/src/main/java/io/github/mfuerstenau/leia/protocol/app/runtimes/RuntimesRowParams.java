package io.github.mfuerstenau.leia.protocol.app.runtimes;

/**
 * Params of {@code toggleRuntimesRow} (ADR 0148).
 *
 * @param session the runtimes window's session
 * @param row the row's position in the view's list of rows
 */
public record RuntimesRowParams(long session, int row) {}
