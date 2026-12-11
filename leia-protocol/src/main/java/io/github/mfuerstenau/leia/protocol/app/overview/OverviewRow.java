package io.github.mfuerstenau.leia.protocol.app.overview;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * A row of the overview's table of fields: a field, and what was found out about it.
 *
 * @param field the field, as an index into the view's {@code stats.fields()}
 * @param scan where its term scan is
 * @param termsScanned the terms counted so far, while the scan runs
 * @param uniqueTerms the field's terms, once the scan is done
 * @param error why the scan failed
 * @param needsScan whether it can be scanned: it has postings, and no scan, a failed one, or one for
 *     fewer top terms than the view shows
 * @param storedDocs the live documents with a stored value in the field, once the stored fields are
 *     scanned and some document stores one
 * @param schema where the field's schema differs across the segments (ADR 0160); empty if it
 *     agrees or the schema wasn't checked
 */
public record OverviewRow(
        int field,
        TermScanState scan,
        OptionalLong termsScanned,
        OptionalLong uniqueTerms,
        Optional<Message> error,
        boolean needsScan,
        OptionalInt storedDocs,
        List<Message> schema) {

    public OverviewRow {
        schema = List.copyOf(schema);
    }
}
