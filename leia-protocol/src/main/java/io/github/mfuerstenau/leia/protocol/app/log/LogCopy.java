package io.github.mfuerstenau.leia.protocol.app.log;

/**
 * The records shown, for the clipboard (ADR 0151), as {@code leia.log} has them: with the loggers'
 * full names and the stack traces as Java prints them.
 *
 * @param text the records, each line ending with a line break; empty if none is shown
 * @param records how many records the text has
 */
public record LogCopy(String text, int records) {}
