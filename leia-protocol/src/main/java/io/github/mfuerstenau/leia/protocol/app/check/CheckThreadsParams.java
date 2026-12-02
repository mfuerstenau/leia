package io.github.mfuerstenau.leia.protocol.app.check;

/**
 * Params of {@code setCheckThreads} (ADR 0146).
 *
 * @param session the check screen's session
 * @param threads the threads of the next check, from 1 to the last of the view's {@code
 *     threadChoices}
 */
public record CheckThreadsParams(long session, int threads) {}
