package io.github.mfuerstenau.leia.protocol.app.update;

/**
 * A release newer than the leia that runs (ADR 0171).
 *
 * @param version its version, such as {@code 1.3.0}
 * @param url its page, for a person to open
 */
public record UpdateInfo(String version, String url) {}
