package io.github.mfuerstenau.leia.client.overview;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.terms.FieldTerms;

/** Where a field's term scan is. */
public sealed interface FieldScan {

    /** Waits for the scan before it. */
    record Queued() implements FieldScan {}

    record Running(long termsScanned) implements FieldScan {}

    /**
     * @param topN the number of top terms the scan asked for
     * @param selected the selected row of the top terms
     */
    record Done(FieldTerms terms, int topN, int selected) implements FieldScan {}

    record Failed(Message error) implements FieldScan {}

    /**
     * Whether a scan that asked for {@code asked} top terms has the top {@code topN}: it asked for as
     * many, or it got every term of the field.
     */
    static boolean hasTopTerms(FieldTerms terms, int asked, int topN) {
        return asked >= topN || terms.topTerms().size() >= terms.uniqueTerms();
    }
}
