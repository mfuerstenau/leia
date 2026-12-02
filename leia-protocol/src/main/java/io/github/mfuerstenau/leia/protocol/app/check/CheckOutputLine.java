package io.github.mfuerstenau.leia.protocol.app.check;

/**
 * A line of the check's output, as shown (ADR 0146).
 *
 * @param text the line with its tabs as spaces and its other control characters dropped
 * @param tone whether it is a warning or an error
 */
public record CheckOutputLine(String text, CheckLineTone tone) {}
