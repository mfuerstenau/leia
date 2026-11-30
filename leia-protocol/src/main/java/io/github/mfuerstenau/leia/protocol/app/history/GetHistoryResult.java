package io.github.mfuerstenau.leia.protocol.app.history;

import java.util.List;

/**
 * Result of {@code getHistory} and of {@code addHistory}.
 *
 * @param paths the recently opened paths, newest first, at most ten
 */
public record GetHistoryResult(List<String> paths) {}
