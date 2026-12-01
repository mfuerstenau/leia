package io.github.mfuerstenau.leia.tui.app;

/** A running job that the {@link Session} polls on every tick (ADR 0034 §4). */
public sealed interface Poll {

    /**
     * Ask for the lines from {@code fromLine} on, and report back with {@link App#checkProgress} or
     * {@link App#checkFailed}, under {@code checkId}.
     */
    record Check(long checkId, long jobId, int fromLine) implements Poll {}

    /** Report back with {@link App#termsExportProgress} or {@link App#exportFailed}, under {@code exportId}. */
    record ExportTerms(long exportId, long jobId) implements Poll {}

    /** Report back with {@link App#convertProgress} or {@link App#convertFailed} (ADR 0134). */
    record Convert(long jobId) implements Poll {}

    /** Report back with {@link App#autoStopWordsProgress} or {@link App#autoStopWordsFailed}, under {@code id}. */
    record AutoStopWords(long id, long jobId) implements Poll {}
}
