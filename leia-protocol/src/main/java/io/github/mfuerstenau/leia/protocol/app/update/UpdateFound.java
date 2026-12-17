package io.github.mfuerstenau.leia.protocol.app.update;

/**
 * Params of the notification {@code updateFound} (ADR 0171): sent once, when this run's check found
 * a newer release.
 *
 * @param update the release
 */
public record UpdateFound(UpdateInfo update) {}
