package io.github.mfuerstenau.leia.protocol.convert;

import java.util.List;

/**
 * The outcome of a conversion (ADR 0134).
 *
 * @param path the folder of the copy
 * @param luceneVersion the Lucene that wrote it
 * @param segments the copy's segments
 * @param documents the copy's documents
 * @param warnings what wasn't carried over, as the plan said
 */
public record ConvertResult(
        String path, String luceneVersion, int segments, int documents, List<ConvertWarning> warnings) {}
