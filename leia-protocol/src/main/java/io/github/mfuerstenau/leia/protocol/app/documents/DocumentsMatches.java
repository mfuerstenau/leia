package io.github.mfuerstenau.leia.protocol.app.documents;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.search.FieldMatches;
import java.util.Optional;

/**
 * The matches of the search in the hit shown (ADR 0043).
 *
 * @param finding whether they are being found
 * @param error why they could not be found
 * @param fields how many fields have matches, once they are found
 * @param selected the matches in the selected field, if it has any
 */
public record DocumentsMatches(boolean finding, Optional<Message> error, int fields, Optional<FieldMatches> selected) {}
