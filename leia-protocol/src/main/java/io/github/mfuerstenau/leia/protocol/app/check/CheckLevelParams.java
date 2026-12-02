package io.github.mfuerstenau.leia.protocol.app.check;

/**
 * Params of {@code setCheckLevel} (ADR 0146).
 *
 * @param session the check screen's session
 * @param level the level of the next check, one of the levels the view offers
 */
public record CheckLevelParams(long session, int level) {}
