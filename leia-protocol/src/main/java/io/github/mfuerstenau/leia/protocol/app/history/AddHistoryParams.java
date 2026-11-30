package io.github.mfuerstenau.leia.protocol.app.history;

/**
 * Params of {@code addHistory}.
 *
 * @param path the path that was opened, as the user typed it or as {@code openIndex} answered it; an
 *     empty one, or one with a line break, is left out
 */
public record AddHistoryParams(String path) {}
