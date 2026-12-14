package io.github.mfuerstenau.leia.protocol.app.export;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionView;
import io.github.mfuerstenau.leia.protocol.terms.TermDelimiter;
import io.github.mfuerstenau.leia.protocol.terms.TermExportFormat;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * What an export window shows (ADR 0022, ADR 0030, ADR 0140, ADR 0149): the result of {@code
 * startExportWindow}, {@code getExportWindow} and each of the window's operations.
 *
 * @param session the export window's session
 * @param version the version of this view, which goes up exactly when what it shows changes
 * @param kind what is exported
 * @param field the field whose terms are exported; absent for a document
 * @param docId the document exported; absent for the terms
 * @param state where the window is
 * @param file the file: the default name, or the one the frontend sent last
 * @param delimiter what separates the columns of the terms; absent for a document
 * @param format the columns of the terms; absent for a document
 * @param indexedTerms whether the document's indexed terms and points are rebuilt
 * @param rebuilds whether the index can rebuild a document's indexed terms, so that they can be
 *     switched on; false for the terms
 * @param error in the form, why the export couldn't start into {@code file}, or the question whether
 *     to overwrite it; once failed, why it failed. A frontend shows the form's while its file is
 *     {@code file}
 * @param overwriteQuestion whether {@code error} asks whether to overwrite {@code file}, which
 *     {@code writeExport} of it again does
 * @param busy whether the export is starting
 * @param termsWritten the terms written so far
 * @param documentState where a document export is; absent before it started
 * @param scanned the terms and points of the document rebuilt so far
 * @param total the terms and points of the document to rebuild, if known
 * @param progressText where the running export is, in words
 * @param writtenPath the absolute file written, once done; absent for a copy
 * @param doneText what was written or copied, in words, the path relative to the client's working
 *     directory
 * @param copy the document's JSON for the clipboard, in the first view handed out once it is done
 *     and in none after
 * @param streamedSize the bytes that {@code readExport} reads, once an export that {@code
 *     streamExport} started is done (ADR 0158); absent otherwise, and then neither {@code writtenPath}
 *     nor {@code doneText} is there: the frontend words where it wrote the bytes
 */
public record ExportView(
        long session,
        long version,
        ExportKind kind,
        Optional<String> field,
        OptionalInt docId,
        ExportWindowState state,
        String file,
        Optional<TermDelimiter> delimiter,
        Optional<TermExportFormat> format,
        boolean indexedTerms,
        boolean rebuilds,
        Optional<Message> error,
        boolean overwriteQuestion,
        boolean busy,
        long termsWritten,
        Optional<DocumentExportState> documentState,
        long scanned,
        OptionalLong total,
        Optional<Message> progressText,
        Optional<String> writtenPath,
        Optional<Message> doneText,
        Optional<String> copy,
        OptionalLong streamedSize)
        implements SessionView {}
