package io.github.mfuerstenau.leia.protocol.app.overview;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.document.StoredFields;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * The scan of the stored fields (ADR 0113), once one was started.
 *
 * @param state where it is
 * @param docsScanned the documents read so far, deleted ones included, while it runs
 * @param fields what it found, once it is done
 * @param error why it failed
 */
public record OverviewStoredFields(
        StoredFieldsScanState state,
        OptionalLong docsScanned,
        Optional<StoredFields> fields,
        Optional<Message> error) {}
