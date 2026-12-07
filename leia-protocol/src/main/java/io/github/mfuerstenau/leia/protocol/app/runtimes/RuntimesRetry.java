package io.github.mfuerstenau.leia.protocol.app.runtimes;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;

/**
 * A failed download that waits for the mirror to retry from (ADR 0124, ADR 0148).
 *
 * @param folder the runtime's folder
 * @param jar the jar that failed
 * @param mirror the mirror it failed from last
 * @param reason why, in a few words
 * @param mirrors the mirrors to retry from, in order, each with why the jar failed from it
 * @param firstUntried the first of {@code mirrors} the jar hasn't failed from, where a list starts; 0
 *     if it failed from each
 */
public record RuntimesRetry(
        String folder,
        String jar,
        MirrorInfo mirror,
        Message reason,
        List<RuntimesRetryMirror> mirrors,
        int firstUntried) {}
