package io.github.mfuerstenau.leia.protocol.app.log;

/**
 * A level of {@code java.util.logging} that the log window shows from (ADR 0087, ADR 0151), least
 * verbose first. A record of a level between two is shown from the more verbose one on.
 */
public enum LogLevel {
    SEVERE,
    WARNING,
    INFO,
    CONFIG,
    FINE,
    FINER,
    FINEST
}
