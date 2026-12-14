package io.github.mfuerstenau.leia.runtime.support;

import io.github.mfuerstenau.leia.runtime.Writer;
import org.jspecify.annotations.Nullable;

/**
 * Counts what a runtime's writer reads of a source segment and reports it, every {@link
 * Writer#PROGRESS_INTERVAL} documents or terms of a phase (ADR 0134). The report may throw to stop
 * the write.
 */
public final class WriteTracker {

    private final int segment;
    private final Writer.Progress progress;
    private Writer.@Nullable Phase phase;
    private long done;

    /** Reports the progress of source segment {@code segment} to {@code progress}. */
    public WriteTracker(int segment, Writer.Progress progress) {
        this.segment = segment;
        this.progress = progress;
    }

    /** One more document or term read in {@code phase}. */
    public void step(Writer.Phase phase) {
        enter(phase);
        if (++done % Writer.PROGRESS_INTERVAL == 0) {
            progress.report(segment, phase, done);
        }
    }

    /** The writer is in {@code phase}; reported the first time. */
    public void enter(Writer.Phase phase) {
        if (phase != this.phase) {
            this.phase = phase;
            done = 0;
            progress.report(segment, phase, 0);
        }
    }
}
