package io.github.mfuerstenau.leia.client.session;

import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import java.util.Set;

/**
 * A screen session (ADR 0140), as the client's sessions hold it, whatever its screen: it learns of a
 * reopen, a close and the end of its index.
 *
 * <p>Not thread-safe: only on the client's thread.
 */
public interface ScreenSession {

    /** The session's id. */
    long id();

    /** The index was reopened with these statistics: the session takes the new state, as a new version. */
    void reopened(GetIndexStatsResult stats);

    /**
     * The index was reopened with these statistics, and can do {@code features} now: a new commit can
     * add fields with doc values, points or vectors (ADR 0060). A session that offers what the
     * features allow takes them too.
     */
    default void reopened(GetIndexStatsResult stats, Set<Feature> features) {
        reopened(stats);
    }

    /**
     * The index, opened without a reader, was reopened: it has no statistics to take (ADR 0145). Only a
     * session that needs no reader is there then, such as the commits screen's.
     */
    default void reopenedWithoutReader() {
        // A session that needs a reader never sees an index without one.
    }

    /** Closes the session at the frontend's asking: stops its work, and notifies nothing. */
    void close();

    /** The session ended because the index was closed or another opened: says so. */
    void ended();
}
