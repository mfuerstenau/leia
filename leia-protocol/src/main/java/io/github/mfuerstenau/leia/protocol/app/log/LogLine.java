package io.github.mfuerstenau.leia.protocol.app.log;

/**
 * A line of the log window (ADR 0151): a record's first line, with its time, level and logger's
 * simple name before the message, or a line that continues it, indented.
 *
 * @param text the line, with its tabs as spaces
 * @param level the level of its record, as the step that shows it
 */
public record LogLine(String text, LogLevel level) {}
