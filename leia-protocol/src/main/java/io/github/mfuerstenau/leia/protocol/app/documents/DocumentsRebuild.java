package io.github.mfuerstenau.leia.protocol.app.documents;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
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
 * @param tokens once it is done, the field's tokens in position order, as the analyzer left them:
 *     those at one position joined by {@code |}, and {@code ·} where positions were skipped; empty
 *     if its terms have no positions
 * @param freqs whether the rebuilt terms have their frequencies
 */
public record DocumentsRebuild(
        String field,
        DocumentsRebuildState state,
        long scanned,
        OptionalLong total,
        Message summary,
        Optional<ReconstructedField> result,
        Optional<Message> error,
        Optional<String> tokens,
        boolean freqs) {}
