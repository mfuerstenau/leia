package io.github.mfuerstenau.leia.protocol.app.log;

/**
 * Params of {@code setLogLevel} (ADR 0151).
 *
 * @param session the log window's session
 * @param level the level to show the records from, which leia logs at from then on, but never less
 *     verbose than {@code leia.log.level} asked for
 */
public record LogLevelParams(long session, LogLevel level) {}
