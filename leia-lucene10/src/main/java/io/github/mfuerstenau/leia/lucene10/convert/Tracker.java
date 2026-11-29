package io.github.mfuerstenau.leia.lucene10.convert;

import io.github.mfuerstenau.leia.runtime.Writer;
import org.jspecify.annotations.Nullable;

/**
 * Counts what the writer reads of a source segment and reports it, every {@link
 * Writer#PROGRESS_INTERVAL} documents or terms of a phase. The report may throw to stop the write.
 */
final class Tracker {

    private final int segment;
    private final Writer.Progress progress;
    private Writer.@Nullable Phase phase;
    private long done;

    Tracker(int segment, Writer.Progress progress) {
        this.segment = segment;
        this.progress = progress;
    }

    /** One more document or term read in {@code phase}. */
    void step(Writer.Phase phase) {
        enter(phase);
        if (++done % Writer.PROGRESS_INTERVAL == 0) {
            progress.report(segment, phase, done);
        }
    }

    /** The writer is in {@code phase}; reported the first time. */
    void enter(Writer.Phase phase) {
        if (phase != this.phase) {
            this.phase = phase;
            done = 0;
            progress.report(segment, phase, 0);
        }
    }
}
