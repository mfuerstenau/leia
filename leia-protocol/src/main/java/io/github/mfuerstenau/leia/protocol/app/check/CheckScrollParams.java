package io.github.mfuerstenau.leia.protocol.app.check;

/**
 * Params of {@code scrollCheckOutput} (ADR 0146).
 *
 * @param session the check screen's session
 * @param top the first line of the output the frontend shows, which the view's window is around
 * @param follow whether the frontend shows the output's end as lines arrive; then {@code top} is
 *     ignored, and the window is around the last line
 */
public record CheckScrollParams(long session, int top, boolean follow) {}
