package io.github.mfuerstenau.leia.server.convert;

import io.github.mfuerstenau.leia.protocol.convert.ConvertPhase;
import io.github.mfuerstenau.leia.runtime.Writer;
import org.jspecify.annotations.Nullable;

/**
 * Where a conversion is, written by its job's thread and read by {@code getConvert} on the backend
 * thread.
 */
final class ConvertProgress {

    final int segments;
    private volatile int segment;
    private volatile @Nullable ConvertPhase phase;
    private volatile long done;

    ConvertProgress(int segments) {
        this.segments = segments;
    }

    /** What a writer's {@link Writer.Progress} reports. */
    void report(int segment, Writer.Phase phase, long done) {
        this.segment = segment;
        this.phase = ConvertPhase.valueOf(phase.name());
        this.done = done;
    }

    int segment() {
        return segment;
    }

    @Nullable
    ConvertPhase phase() {
        return phase;
    }

    long done() {
        return done;
    }
}
