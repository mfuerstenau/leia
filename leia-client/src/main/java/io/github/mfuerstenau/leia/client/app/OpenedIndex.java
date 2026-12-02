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
 * client's methods need of it that {@code getIndexStats} doesn't say. Its {@link Stamp} tells the
 * screen sessions whether the index they show is still open, or was reopened since (ADR 0140).
 * Thread-safe.
 */
final class OpenedIndex {

    /**
     * An open index.
     *
     * @param path the path that was opened
     * @param mode how it was opened
     * @param features what works on it
     * @param indexes the index directories that were opened, in order
     * @param skipped the index directories that were found but left out, with why
     * @param luceneRuntime the version of the Lucene that reads it, such as {@code 10.5.2}; empty for
     *     one opened without a reader whose runtime isn't loaded
     * @param server the Elasticsearch or OpenSearch installation whose Lucene reads it; null if leia's
     *     own runtime does (ADR 0090)
     */
    record State(
            String path,
            OpenMode mode,
            Set<Feature> features,
            List<String> indexes,
            List<SkippedIndex> skipped,
            String luceneRuntime,
            @Nullable String server) {

        State {
            features = Set.copyOf(features);
            indexes = List.copyOf(indexes);
            skipped = List.copyOf(skipped);
        }

        /** Every index directory of the open path, opened or skipped: the client never writes there. */
        List<String> indexDirs() {
            return Stream.concat(indexes.stream(), skipped.stream().map(SkippedIndex::path))
                    .toList();
        }
    }

    /**
     * Which index is open, and how often it changed by a reopen.
     *
     * @param epoch counts the opens and closes: a screen session of another epoch ended
     * @param generation counts the reopens that changed the index: a screen session of another
     *     generation takes the new statistics
     */
    record Stamp(long epoch, long generation) {}

    /** The state and its stamp, which change together. */
    private record Current(@Nullable State state, Stamp stamp) {}

    private volatile Current current = new Current(null, new Stamp(0, 0));

    Optional<State> current() {
        return Optional.ofNullable(current.state());
    }

    Stamp stamp() {
        return current.stamp();
    }

    synchronized void opened(OpenIndexResult opened) {
        Stamp stamp = current.stamp();
        current = new Current(
                new State(
                        opened.path(),
                        opened.mode(),
                        opened.features(),
                        paths(opened.indexes()),
                        opened.skipped(),
                        opened.luceneRuntime(),
                        opened.server().orElse(null)),
                new Stamp(stamp.epoch() + 1, 0));
    }

    synchronized void reopened(ReopenIndexResult reopened) {
        Stamp stamp = current.stamp();
        // The same index, read by the same Lucene.
        State before = current.state();
        current = new Current(
                new State(
                        reopened.path(),
                        reopened.mode(),
                        reopened.features(),
                        paths(reopened.indexes()),
                        reopened.skipped(),
                        before == null ? "" : before.luceneRuntime(),
                        before == null ? null : before.server()),
                reopened.changed() ? new Stamp(stamp.epoch(), stamp.generation() + 1) : stamp);
    }

    synchronized void closed() {
        current = new Current(null, new Stamp(current.stamp().epoch() + 1, 0));
    }

    private static List<String> paths(List<IndexEntry> indexes) {
        return indexes.stream().map(IndexEntry::path).toList();
    }
}
