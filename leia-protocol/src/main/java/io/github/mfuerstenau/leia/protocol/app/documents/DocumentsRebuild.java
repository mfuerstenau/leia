package io.github.mfuerstenau.leia.protocol.app.documents;

import io.github.mfuerstenau.leia.protocol.document.ReconstructedField;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * The rebuild of the terms and points the selected field was indexed with (ADR 0029, ADR 0041).
 *
 * @param field the field
 * @param state where it stands
 * @param scanned the terms and points gone through, while it runs
 * @param total the terms and points to go through, if the server knows
 * @param summary one line on where it stands, or what it found
 * @param result the rebuilt field, once it is done
 * @param error why it failed
 */
public record DocumentsRebuild(
        String field,
        DocumentsRebuildState state,
        long scanned,
        OptionalLong total,
        String summary,
        Optional<ReconstructedField> result,
        Optional<String> error) {}
