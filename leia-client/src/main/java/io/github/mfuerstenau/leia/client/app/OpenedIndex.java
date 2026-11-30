package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexEntry;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.protocol.index.ReopenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.SkippedIndex;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The index that is open, as the replies to {@code openIndex}, {@code reopenIndex} and {@code
 * closeIndex} through {@link AppBackend} say (ADR 0137), as the TUI's {@code App} keeps it: what the
 * client's methods need of it that {@code getIndexStats} doesn't say. Thread-safe.
 */
final class OpenedIndex {

    /**
     * An open index.
     *
     * @param path the path that was opened
     * @param mode how it was opened
     * @param features what works on it
     * @param indexes the index directories that were opened, in order
     * @param skipped the index directories that were found but left out
     */
    record State(String path, OpenMode mode, Set<Feature> features, List<String> indexes, List<String> skipped) {

        State {
            features = Set.copyOf(features);
            indexes = List.copyOf(indexes);
            skipped = List.copyOf(skipped);
        }

        /** Every index directory of the open path, opened or skipped: the client never writes there. */
        List<String> indexDirs() {
            return Stream.concat(indexes.stream(), skipped.stream()).toList();
        }
    }

    private volatile @Nullable State state;

    Optional<State> current() {
        return Optional.ofNullable(state);
    }

    void opened(OpenIndexResult opened) {
        state = new State(
                opened.path(),
                opened.mode(),
                opened.features(),
                paths(opened.indexes()),
                skippedPaths(opened.skipped()));
    }

    void reopened(ReopenIndexResult reopened) {
        state = new State(
                reopened.path(),
                reopened.mode(),
                reopened.features(),
                paths(reopened.indexes()),
                skippedPaths(reopened.skipped()));
    }

    void closed() {
        state = null;
    }

    private static List<String> paths(List<IndexEntry> indexes) {
        return indexes.stream().map(IndexEntry::path).toList();
    }

    private static List<String> skippedPaths(List<SkippedIndex> skipped) {
        return skipped.stream().map(SkippedIndex::path).toList();
    }
}
