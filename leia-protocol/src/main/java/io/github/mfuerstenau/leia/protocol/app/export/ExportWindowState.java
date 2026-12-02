package io.github.mfuerstenau.leia.protocol.app.export;

/** Where an export window is (ADR 0149). */
public enum ExportWindowState {
    /** The file and the options, to start the export from. */
    FORM,
    /**
     * Asked to start the export, which hasn't come far enough to leave the prompt: a frontend shows
     * the prompt busy. A failure now goes back to the form, with the view's {@code error}.
     */
    STARTING,
    /**
     * The export runs: the terms job has started, or the document's indexed terms are being rebuilt.
     * A frontend may close the prompt and show the view's {@code progressText} elsewhere.
     */
    RUNNING,
    /** Written, or copied: the view's {@code doneText} says so, and {@code copy} has the text. */
    DONE,
    /** The running export failed, or a reopen of the index stopped it; the view's {@code error} says why. */
    FAILED
}
