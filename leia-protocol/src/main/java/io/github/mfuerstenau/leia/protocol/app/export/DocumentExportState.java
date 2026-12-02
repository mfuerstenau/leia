package io.github.mfuerstenau.leia.protocol.app.export;

/** Where a document export is. A failed export answers with its error instead. */
public enum DocumentExportState {
    /** The document is being fetched. */
    LOADING,
    /** Its indexed terms and points are being rebuilt. */
    REBUILDING,
    /** It is put together and written. */
    WRITING,
    /** It is written, or its text is in the result. */
    DONE
}
