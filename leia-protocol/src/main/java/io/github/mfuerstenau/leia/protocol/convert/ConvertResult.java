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
 * @param docValues what was derived for each field written, in the order asked (ADR 0166)
 */
public record ConvertResult(
        String path,
        String luceneVersion,
        int segments,
        int documents,
        List<ConvertWarning> warnings,
        List<ConvertDocValuesOutcome> docValues) {

    public ConvertResult {
        warnings = List.copyOf(warnings);
        docValues = List.copyOf(docValues);
    }

    /** A copy without derived doc values. */
    public ConvertResult(
            String path, String luceneVersion, int segments, int documents, List<ConvertWarning> warnings) {
        this(path, luceneVersion, segments, documents, warnings, List.of());
    }
}
