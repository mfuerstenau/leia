package io.github.mfuerstenau.leia.client.analysis;

import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import org.jspecify.annotations.Nullable;

/**
 * The client's analysis (ADR 0144 §3): the default analyzer, the fields' own and the auto stop words,
 * one per client. Every analysis screen's session edits it, and every search screen's session parses,
 * likes and highlights with it. A change is told to its {@link Listener}, with what made it.
 *
 * <p>Not thread-safe: only on the client's thread.
 */
public final class SharedAnalysis {

    /** Learns of each change of the analysis. */
    @FunctionalInterface
    public interface Listener {

        /**
         * The analysis is {@code settings} now.
         *
         * @param source what changed it, such as an analysis screen's model; null for the index
         */
        void changed(AnalysisSettings settings, @Nullable Object source);
    }

    private final Listener listener;
    private AnalysisSettings settings = new AnalysisSettings();

    /** An analysis that tells no one of its changes, such as a model's own. */
    public SharedAnalysis() {
        this((_, _) -> {});
    }

    /** An analysis that tells {@code listener} of its changes. */
    public SharedAnalysis(Listener listener) {
        this.listener = listener;
    }

    /** The analysis now. */
    public AnalysisSettings settings() {
        return settings;
    }

    /** The analysis is {@code next} from now on, which {@code source} made it; told if it changed. */
    public void set(AnalysisSettings next, @Nullable Object source) {
        if (next.equals(settings)) {
            return;
        }
        settings = next;
        listener.changed(next, source);
    }

    /**
     * The index changed: another index drops the auto stop words, which belong to the old one; a
     * reopen keeps them, marked as found before it.
     */
    public void indexChanged(boolean reopen) {
        set(settings.forIndex(reopen), null);
    }
}
