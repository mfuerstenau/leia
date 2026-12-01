package io.github.mfuerstenau.leia.protocol.app.search;

/**
 * The page of hits that is being fetched.
 *
 * @param more whether it continues the hits shown, rather than being a new search's first page
 * @param docsSearched how many documents were searched so far
 */
public record SearchRunning(boolean more, long docsSearched) {}
