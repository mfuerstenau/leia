package io.github.mfuerstenau.leia.protocol.app.runtimes;

import java.util.List;

/**
 * Result of {@code useMirror}.
 *
 * @param mirrors the mirrors an install tries now, in order: the one chosen first
 */
public record UseMirrorResult(List<MirrorInfo> mirrors) {}
