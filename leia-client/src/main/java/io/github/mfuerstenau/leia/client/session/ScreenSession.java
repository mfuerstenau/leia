package io.github.mfuerstenau.leia.client.session;

import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;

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

    /** Closes the session at the frontend's asking: stops its work, and notifies nothing. */
    void close();

    /** The session ended because the index was closed or another opened: says so. */
    void ended();
}
