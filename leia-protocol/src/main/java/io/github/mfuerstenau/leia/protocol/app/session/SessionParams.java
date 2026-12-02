package io.github.mfuerstenau.leia.protocol.app.session;

/**
 * Params of a screen session's method (ADR 0140), such as {@code getOverview} or {@code
 * closeSession}.
 *
 * @param session the session's id, from the view that its {@code start<Screen>} answered
 */
public record SessionParams(long session) {}
