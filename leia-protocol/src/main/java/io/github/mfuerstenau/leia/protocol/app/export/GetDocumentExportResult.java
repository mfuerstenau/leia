package io.github.mfuerstenau.leia.protocol.app.export;

import java.util.Optional;
import java.util.OptionalLong;

/**
 * Result of {@code getDocumentExport}.
 *
 * @param state how far it is
 * @param scanned what the rebuild of the indexed terms went through so far
 * @param total what the rebuild goes through; absent if not known
 * @param text the JSON, once done, if no file was asked for
 * @param file the file written, once done, if one was asked for
 */
public record GetDocumentExportResult(
        DocumentExportState state, long scanned, OptionalLong total, Optional<String> text, Optional<String> file) {}
