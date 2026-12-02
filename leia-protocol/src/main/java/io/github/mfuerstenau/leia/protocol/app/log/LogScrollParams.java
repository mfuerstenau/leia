package io.github.mfuerstenau.leia.protocol.app.log;

/**
 * Params of {@code scrollLog} (ADR 0151).
 *
 * @param session the log window's session
 * @param top the first line the frontend shows, which the view's window is around
 * @param follow whether the frontend shows the end as records arrive; then {@code top} is ignored,
 *     and the window is around the last line
 */
public record LogScrollParams(long session, int top, boolean follow) {}
