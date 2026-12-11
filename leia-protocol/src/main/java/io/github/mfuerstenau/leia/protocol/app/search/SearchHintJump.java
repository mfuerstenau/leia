package io.github.mfuerstenau.leia.protocol.app.search;

/** Where a {@link SearchHint} leads (ADR 0162). */
public enum SearchHintJump {
    /** Nowhere. */
    NONE,
    /** The hint's term in its field on the terms screen (TE-1), seeked to with {@code seekTerms}. */
    TERM,
    /** The hint's field of the explained document on the documents screen (DO-1). */
    DOCUMENT_FIELD
}
