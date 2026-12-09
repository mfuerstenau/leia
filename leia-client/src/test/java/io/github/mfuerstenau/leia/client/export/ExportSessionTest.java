package io.github.mfuerstenau.leia.client.export;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.export.DocumentExportState;
import io.github.mfuerstenau.leia.protocol.app.export.ExportKind;
import io.github.mfuerstenau.leia.protocol.app.export.ExportReadParams;
import io.github.mfuerstenau.leia.protocol.app.export.ExportReadResult;
import io.github.mfuerstenau.leia.protocol.app.export.ExportView;
import io.github.mfuerstenau.leia.protocol.app.export.ExportWindowState;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentParams;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentResult;
import io.github.mfuerstenau.leia.protocol.document.GetReconstructResult;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.terms.ExportTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetExportTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.StartExportTermsParams;
import io.github.mfuerstenau.leia.protocol.terms.TermDelimiter;
import io.github.mfuerstenau.leia.protocol.terms.TermExportFormat;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The export window's session (ADR 0140, ADR 0149): it starts the export of the terms of a field as
 * the server's job or of a document as the client's, follows it, answers each operation with the
 * view, hands out a copy once, and notifies what its replies and polls changed.
 */
class ExportSessionTest {

    private final ScriptedBackend server = new ScriptedBackend();
    private final RecordingSink sink = new RecordingSink();
    private final ManualScheduler scheduler = new ManualScheduler();

    @TempDir
    Path tmp;

    /** The folder of the streamed exports; null for a client without a cache folder. */
    private Path exports;

    @BeforeEach
    void exportsInTmp() {
        exports = tmp.resolve("cache/exports");
    }

    private static final GetIndexStatsResult STATS =
            new GetIndexStatsResult("/data/index", "fs", 10, 10, 0, List.of(), List.of());

    private static final Set<Feature> ALL = Set.of(Feature.values());

    private ExportSession session(ExportModel model, Set<Feature> features) {
        // A rebuild's next poll never comes during a test: each test completes the first.
        DocumentExporter exporter = new DocumentExporter(DocumentExporter.Calls.of(server), Duration.ofDays(1));
        return new ExportSession(
                5,
                server,
                exporter,
                Runnable::run,
                scheduler,
                sink,
                model,
                new ExportSession.Index("/data/index", STATS, features),
                tmp,
                exports);
    }

    private ExportSession terms() {
        return session(ExportModel.terms("body", Path.of("/home/u"), tmp), ALL);
    }

    private ExportSession document(boolean rebuilds) {
        return session(
                ExportModel.document(3, List.of("/data/index"), rebuilds, Path.of("/home/u"), tmp),
                rebuilds ? ALL : Set.of());
    }

    /** A terms export whose job 9 runs, with nothing notified since. */
    private ExportSession runningTerms() {
        ExportSession session = terms();
        session.start();
        session.write("out.tsv");
        server.last(Methods.START_EXPORT_TERMS).complete(new JobStarted(9));
        session.view();
        sink.clear();
        return session;
    }

    private static ErrorCode code(Throwable e) {
        return ((RpcException) e).code();
    }

    @Test
    void theFirstViewHasTheDefaultFileAndOptions() {
        ExportView terms = terms().start();

        assertThat(terms.session()).isEqualTo(5);
        assertThat(terms.version()).isEqualTo(1);
        assertThat(terms.kind()).isEqualTo(ExportKind.TERMS);
        assertThat(terms.field()).hasValue("body");
        assertThat(terms.state()).isEqualTo(ExportWindowState.FORM);
        assertThat(terms.file()).startsWith("terms_body_").endsWith(".out");
        assertThat(terms.delimiter()).hasValue(TermDelimiter.TAB);
        assertThat(terms.format()).hasValue(TermExportFormat.LUKE);
        assertThat(terms.busy()).isFalse();

        ExportView document = document(true).start();
        assertThat(document.kind()).isEqualTo(ExportKind.DOCUMENT);
        assertThat(document.docId()).hasValue(3);
        assertThat(document.file()).isEqualTo("doc-3.json");
        assertThat(document.indexedTerms()).isTrue();
        assertThat(document.rebuilds()).isTrue();
        assertThat(document.delimiter()).isEmpty();
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void theOptionsAreAbsoluteAndOfTheirKind() throws RpcException {
        ExportSession terms = terms();
        terms.start();

        ExportView set = terms.setOptions(TermDelimiter.COMMA, TermExportFormat.FULL, null);

        assertThat(set.version()).isEqualTo(2);
        assertThat(set.delimiter()).hasValue(TermDelimiter.COMMA);
        assertThat(set.format()).hasValue(TermExportFormat.FULL);
        assertThatThrownBy(() -> terms.setOptions(null, null, true))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));

        ExportSession cannot = document(false);
        cannot.start();
        assertThatThrownBy(() -> cannot.setOptions(TermDelimiter.TAB, null, null))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));
        assertThatThrownBy(() -> cannot.setOptions(null, null, true))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.NOT_SUPPORTED));
        assertThat(cannot.setOptions(null, null, false).indexedTerms()).isFalse();
    }

    @Test
    void theTermsAreWrittenByTheServersJobAndPolledUntilDone() throws RpcException {
        ExportSession session = terms();
        session.start();
        session.setOptions(TermDelimiter.SPACE, null, null);

        ExportView starting = session.write("~/out.tsv");

        assertThat(starting.state()).isEqualTo(ExportWindowState.STARTING);
        assertThat(starting.busy()).isTrue();
        assertThat(starting.file()).isEqualTo("~/out.tsv");
        assertThat(server.last(Methods.START_EXPORT_TERMS).params())
                .isEqualTo(new StartExportTermsParams(
                        "body",
                        "/home/u/out.tsv",
                        Optional.of(TermDelimiter.SPACE),
                        Optional.of(false),
                        Optional.of(TermExportFormat.LUKE)));
        server.last(Methods.START_EXPORT_TERMS).complete(new JobStarted(9));

        assertThat(sink.changes()).hasSize(1);
        ExportView running = session.view();
        assertThat(running.state()).isEqualTo(ExportWindowState.RUNNING);
        assertThat(running.progressText().map(Message::fallback)).hasValue("Exporting body: 0 terms");

        scheduler.advance(10);
        assertThat(server.last(Methods.GET_EXPORT_TERMS).params()).isEqualTo(new JobParams(9));
        server.last(Methods.GET_EXPORT_TERMS).complete(new GetExportTermsResult(1, Optional.empty()));
        assertThat(session.view().progressText().map(Message::fallback)).hasValue("Exporting body: 1 term");

        scheduler.advance(10);
        String written = tmp.resolve("out.tsv").toString();
        server.last(Methods.GET_EXPORT_TERMS)
                .complete(new GetExportTermsResult(1234, Optional.of(new ExportTermsResult(written, 1234, 99))));

        ExportView done = session.view();
        assertThat(done.state()).isEqualTo(ExportWindowState.DONE);
        assertThat(done.writtenPath()).hasValue(written);
        assertThat(done.doneText().map(Message::fallback)).hasValue("Exported 1,234 terms to out.tsv");
        assertThat(done.progressText()).isEmpty();

        int polls = server.calls(Methods.GET_EXPORT_TERMS).size();
        scheduler.advance(1000);
        assertThat(server.calls(Methods.GET_EXPORT_TERMS))
                .as("no polls once done")
                .hasSize(polls);
    }

    @Test
    void aFileThatExistsIsAskedAboutThenOverwritten() throws Exception {
        Files.writeString(tmp.resolve("out.tsv"), "old");
        ExportSession session = terms();
        session.start();

        ExportView asked = session.write("out.tsv");

        assertThat(asked.state()).isEqualTo(ExportWindowState.FORM);
        assertThat(asked.overwriteQuestion()).isTrue();
        assertThat(asked.error().map(Message::fallback)).hasValue("File exists: " + tmp.resolve("out.tsv"));
        assertThat(server.calls()).isEmpty();

        session.write("out.tsv");
        assertThat(server.last(Methods.START_EXPORT_TERMS).params().toString()).contains("overwrite=Optional[true]");
    }

    @Test
    void aRefusedStartGoesBackToTheFormWithItsError() {
        ExportSession session = terms();
        session.start();
        session.write("out.tsv");

        server.last(Methods.START_EXPORT_TERMS)
                .fail(new RpcException(ErrorCode.OUTPUT_NOT_WRITABLE, "Cannot write out.tsv"));

        ExportView view = session.view();
        assertThat(view.state()).isEqualTo(ExportWindowState.FORM);
        assertThat(view.error().map(Message::fallback)).hasValue("Cannot write out.tsv (OUTPUT_NOT_WRITABLE -32016)");
        assertThat(view.busy()).isFalse();
    }

    @Test
    void aFailedPollEndsTheRunningExport() {
        ExportSession session = runningTerms();

        scheduler.advance(10);
        server.last(Methods.GET_EXPORT_TERMS).fail(new RpcException(ErrorCode.OUTPUT_NOT_WRITABLE, "Disk full"));

        ExportView view = session.view();
        assertThat(view.state()).isEqualTo(ExportWindowState.FAILED);
        assertThat(view.error().map(Message::fallback)).hasValue("Disk full (OUTPUT_NOT_WRITABLE -32016)");
        scheduler.advance(1000);
        assertThat(server.calls(Methods.GET_EXPORT_TERMS)).hasSize(1);
    }

    @Test
    void aDocumentIsWrittenToItsFile() throws Exception {
        server.answer(
                Methods.GET_DOCUMENT,
                (GetDocumentParams params) -> new GetDocumentResult(params.docId(), false, List.of()));
        ExportSession session = document(false);
        session.start();

        ExportView done = session.write("doc.json");

        assertThat(done.state()).isEqualTo(ExportWindowState.DONE);
        assertThat(done.writtenPath()).hasValue(tmp.resolve("doc.json").toString());
        assertThat(done.doneText().map(Message::fallback)).hasValue("Exported document 3 to doc.json");
        assertThat(done.copy()).isEmpty();
        assertThat(Files.readString(tmp.resolve("doc.json"))).contains("\"docId\"");
    }

    @Test
    void aCopyIsInTheFirstViewHandedOutOnceDone() {
        server.unanswered(Methods.GET_DOCUMENT);
        ExportSession session = document(false);
        session.start();
        ExportView starting = session.copy();
        assertThat(starting.state()).isEqualTo(ExportWindowState.STARTING);

        server.last(Methods.GET_DOCUMENT).complete(new GetDocumentResult(3, false, List.of()));

        assertThat(sink.changes()).hasSize(1);
        ExportView done = session.view();
        assertThat(done.state()).isEqualTo(ExportWindowState.DONE);
        assertThat(done.copy()).hasValueSatisfying(json -> assertThat(json).contains("\"docId\""));
        assertThat(done.doneText().map(Message::fallback))
                .hasValueSatisfying(text -> assertThat(text).startsWith("Copied document 3 as JSON, "));
        assertThat(done.writtenPath()).isEmpty();

        ExportView after = session.view();
        assertThat(after.copy()).isEmpty();
        assertThat(after.doneText()).isEqualTo(done.doneText());
        assertThat(after.version()).isGreaterThan(done.version());
    }

    @Test
    void aDocumentRunsOnceItsRebuildHasBegun() {
        ExportSession session = document(true);
        session.start();
        session.write("doc.json");
        server.last(Methods.GET_DOCUMENT).complete(new GetDocumentResult(3, false, List.of()));
        server.last(Methods.START_RECONSTRUCT).complete(new JobStarted(4));
        server.last(Methods.GET_RECONSTRUCT)
                .complete(new GetReconstructResult(5, OptionalLong.of(40), Optional.empty()));

        scheduler.advance(10);

        ExportView running = session.view();
        assertThat(running.state()).isEqualTo(ExportWindowState.RUNNING);
        assertThat(running.documentState()).hasValue(DocumentExportState.REBUILDING);
        assertThat(running.scanned()).isEqualTo(5);
        assertThat(running.total()).hasValue(40);
        assertThat(running.progressText().map(Message::fallback)).hasValue("Exporting doc 3: 5/40 terms and points");

        session.close();
        assertThat(server.last(Methods.CANCEL_JOB).params())
                .as("the rebuild's job")
                .isEqualTo(new JobParams(4));
    }

    @Test
    void aFailedLoadOfADocumentGoesBackToTheForm() {
        ExportSession session = document(false);
        session.start();
        session.write("doc.json");

        server.last(Methods.GET_DOCUMENT).fail(new RpcException(ErrorCode.DOC_NOT_FOUND, "No document 3"));

        ExportView view = session.view();
        assertThat(view.state()).isEqualTo(ExportWindowState.FORM);
        assertThat(view.error().map(Message::fallback)).hasValue("No document 3 (DOC_NOT_FOUND -32008)");
    }

    @Test
    void aDocumentIsNotWrittenIntoAnIndex() {
        ExportSession session = document(false);
        session.start();

        ExportView view = session.write("/data/index/doc.json");

        assertThat(view.state()).isEqualTo(ExportWindowState.FORM);
        assertThat(view.error()).isPresent();
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void theChangesOfPollsAreNotifiedOnceUntilTheViewIsTaken() {
        ExportSession session = runningTerms();

        scheduler.advance(10);
        server.last(Methods.GET_EXPORT_TERMS).complete(new GetExportTermsResult(1, Optional.empty()));
        scheduler.advance(10);
        server.last(Methods.GET_EXPORT_TERMS).complete(new GetExportTermsResult(2, Optional.empty()));

        assertThat(sink.changes()).hasSize(1);
        session.view();
        scheduler.advance(10);
        server.last(Methods.GET_EXPORT_TERMS).complete(new GetExportTermsResult(3, Optional.empty()));
        assertThat(sink.changes()).hasSize(2);
    }

    @Test
    void aClosedSessionCancelsItsExportAndNotifiesNothing() {
        ExportSession session = runningTerms();

        session.close();

        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(9));
        scheduler.advance(1000);
        assertThat(server.calls(Methods.GET_EXPORT_TERMS)).isEmpty();
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void aJobThatStartsAfterTheSessionClosedIsCancelled() {
        ExportSession session = terms();
        session.start();
        session.write("out.tsv");

        session.close();

        server.last(Methods.START_EXPORT_TERMS).complete(new JobStarted(9));
        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(9));
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void aReopenStopsTheRunningExport() {
        ExportSession session = runningTerms();

        session.reopened(STATS, ALL);

        assertThat(sink.changes()).hasSize(1);
        ExportView view = session.view();
        assertThat(view.state()).isEqualTo(ExportWindowState.FAILED);
        assertThat(view.error()).hasValue(ExportModel.REOPENED);
        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(9));
    }

    @Test
    void aReopenOfTheFormTakesWhatTheIndexCanDoNow() {
        ExportSession session = document(true);
        session.start();

        session.reopened(STATS, Set.of());

        ExportView view = session.view();
        assertThat(view.rebuilds()).isFalse();
        assertThat(view.indexedTerms()).isFalse();
    }

    @Test
    void anEndedSessionSaysSoOnce() {
        ExportSession session = terms();
        session.start();

        session.ended();
        session.ended();

        assertThat(sink.changes()).containsExactly(new SessionChanged(5, 1, true));
    }

    /** A terms export streamed, whose job 9 the server started into its file. */
    private Path streamingTerms(ExportSession session) {
        session.start();
        ExportView starting = session.stream();
        assertThat(starting.state()).isEqualTo(ExportWindowState.STARTING);
        StartExportTermsParams params =
                (StartExportTermsParams) server.last(Methods.START_EXPORT_TERMS).params();
        assertThat(params.overwrite()).hasValue(true);
        server.last(Methods.START_EXPORT_TERMS).complete(new JobStarted(9));
        return Path.of(params.path());
    }

    private static String text(ExportReadResult read) {
        return new String(Base64.getDecoder().decode(read.data()), StandardCharsets.UTF_8);
    }

    @Test
    void theTermsStreamIntoAFileOfTheClientsOwnAndAreReadInParts() throws Exception {
        ExportSession session = terms();
        Path file = streamingTerms(session);

        assertThat(file.getParent()).isEqualTo(exports);
        assertThat(session.view().state()).isEqualTo(ExportWindowState.RUNNING);
        assertThatThrownBy(() -> session.read(0, 10))
                .as("nothing to read while it runs")
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));

        Files.writeString(file, "alpha\t1\nbeta\t2\n");
        scheduler.advance(10);
        server.last(Methods.GET_EXPORT_TERMS)
                .complete(new GetExportTermsResult(2, Optional.of(new ExportTermsResult(file.toString(), 2, 15))));

        ExportView done = session.view();
        assertThat(done.state()).isEqualTo(ExportWindowState.DONE);
        assertThat(done.streamedSize()).hasValue(15);
        assertThat(done.writtenPath())
                .as("the client's file is no path of the frontend's")
                .isEmpty();
        assertThat(done.doneText()).isEmpty();
        assertThat(done.termsWritten()).isEqualTo(2);

        ExportReadResult first = session.read(0, 6);
        assertThat(text(first)).isEqualTo("alpha\t");
        assertThat(first.size()).isEqualTo(15);
        assertThat(first.end()).isFalse();
        ExportReadResult rest = session.read(6, Integer.MAX_VALUE);
        assertThat(text(rest)).isEqualTo("1\nbeta\t2\n");
        assertThat(rest.end()).isTrue();
        ExportReadResult after = session.read(15, 10);
        assertThat(after.data()).isEmpty();
        assertThat(after.end()).isTrue();
        assertThatThrownBy(() -> session.read(16, 10))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));
        assertThatThrownBy(() -> session.read(-1, 10))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));

        session.close();
        assertThat(file).as("the file goes with the session").doesNotExist();
    }

    @Test
    void aDocumentStreamsAndTheNextExportDropsTheFileBefore() throws Exception {
        server.answer(
                Methods.GET_DOCUMENT,
                (GetDocumentParams params) -> new GetDocumentResult(params.docId(), false, List.of()));
        ExportSession session = document(false);
        session.start();

        ExportView done = session.stream();

        assertThat(done.state()).isEqualTo(ExportWindowState.DONE);
        assertThat(done.writtenPath()).isEmpty();
        assertThat(done.doneText()).isEmpty();
        assertThat(done.copy()).isEmpty();
        long size = done.streamedSize().orElseThrow();
        ExportReadResult whole = session.read(0, ExportReadParams.MAX_LENGTH);
        assertThat(whole.end()).isTrue();
        assertThat(whole.size()).isEqualTo(size);
        assertThat(text(whole)).contains("\"docId\"");
        try (var listed = Files.list(exports)) {
            assertThat(listed).hasSize(1);
        }

        session.ended();
        try (var listed = Files.list(exports)) {
            assertThat(listed).isEmpty();
        }
    }

    @Test
    void aFailedStreamDropsItsFile() {
        ExportSession session = terms();
        Path file = streamingTerms(session);

        scheduler.advance(10);
        server.last(Methods.GET_EXPORT_TERMS).fail(new RpcException(ErrorCode.OUTPUT_NOT_WRITABLE, "Disk full"));

        ExportView view = session.view();
        assertThat(view.state()).isEqualTo(ExportWindowState.FAILED);
        assertThat(view.streamedSize()).isEmpty();
        assertThat(file).doesNotExist();
        assertThatThrownBy(() -> session.read(0, 10))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));
    }

    @Test
    void aStreamWhoseFolderCannotBeMadeSaysWhyInTheForm() throws Exception {
        Files.writeString(Files.createDirectories(exports.getParent()).resolve("exports"), "a file");
        ExportSession session = terms();
        session.start();

        ExportView view = session.stream();

        assertThat(view.state()).isEqualTo(ExportWindowState.FORM);
        assertThat(view.error().map(Message::key)).hasValue("client-export-stream-failed");
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void aStreamWhoseFileWentBeforeItWasDoneFails() throws Exception {
        ExportSession session = terms();
        Path file = streamingTerms(session);
        Files.delete(file);

        scheduler.advance(10);
        server.last(Methods.GET_EXPORT_TERMS)
                .complete(new GetExportTermsResult(2, Optional.of(new ExportTermsResult(file.toString(), 2, 15))));

        ExportView view = session.view();
        assertThat(view.state()).isEqualTo(ExportWindowState.FAILED);
        assertThat(view.error().map(Message::key)).hasValue("client-export-stream-failed");
        assertThat(view.streamedSize()).isEmpty();
        assertThatThrownBy(() -> session.read(0, 10))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));
    }

    @Test
    void aStreamWhoseFileWentWhileItIsReadIsTheClientsFailure() throws Exception {
        ExportSession session = terms();
        Path file = streamingTerms(session);
        Files.writeString(file, "alpha\t1\n");
        scheduler.advance(10);
        server.last(Methods.GET_EXPORT_TERMS)
                .complete(new GetExportTermsResult(1, Optional.of(new ExportTermsResult(file.toString(), 1, 8))));
        assertThat(text(session.read(0, 5))).isEqualTo("alpha");

        Files.delete(file);

        assertThatThrownBy(() -> session.read(5, 3))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INTERNAL_ERROR));
    }

    @Test
    void aClientWithoutACacheFolderSaysSoInTheForm() {
        exports = null;
        ExportSession session = terms();
        session.start();

        ExportView view = session.stream();

        assertThat(view.state()).isEqualTo(ExportWindowState.FORM);
        assertThat(view.error().map(Message::key)).hasValue("client-export-stream-no-folder");
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void aStreamDropsTheFilesThatOthersLeftADayAgo() throws Exception {
        Files.createDirectories(exports);
        Path old = Files.writeString(exports.resolve("export-old.part"), "old");
        Files.setLastModifiedTime(old, FileTime.from(Instant.now().minus(Duration.ofHours(25))));
        Path recent = Files.writeString(exports.resolve("export-recent.part"), "recent");

        streamingTerms(terms());

        assertThat(old).doesNotExist();
        assertThat(recent).as("another session's, maybe").exists();
    }

    @Test
    void operationsOutsideTheirStateChangeNothing() throws RpcException {
        ExportSession session = runningTerms();
        long version = session.view().version();

        session.write("other.tsv");
        session.setOptions(TermDelimiter.COMMA, null, null);
        session.copy();
        session.stream();

        ExportView view = session.view();
        assertThat(view.version()).isEqualTo(version);
        assertThat(view.file()).isEqualTo("out.tsv");
        assertThat(view.delimiter()).hasValue(TermDelimiter.TAB);
        assertThat(server.calls(Methods.START_EXPORT_TERMS)).hasSize(1);
    }
}
