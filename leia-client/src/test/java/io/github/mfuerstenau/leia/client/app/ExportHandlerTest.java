package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.export.DocumentExporter;
import io.github.mfuerstenau.leia.client.export.ExportJob;
import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.export.DocumentExportState;
import io.github.mfuerstenau.leia.protocol.app.export.GetDocumentExportResult;
import io.github.mfuerstenau.leia.protocol.app.export.StartDocumentExportParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsParams;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.server.LeiaBackend;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code startDocumentExport} and {@code getDocumentExport} (ADR 0137): the export the TUI runs in
 * its own process, as a client's job behind {@code AppBackend}, on the demo index.
 */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class ExportHandlerTest {

    private static LeiaBackend server;
    private static String demo;

    @TempDir
    Path tmp;

    private AppBackend app;

    @BeforeAll
    static void start() throws RpcException {
        server = LeiaBackend.start(null, List.of());
        demo = Path.of(System.getProperty("leia.test.index.demo"))
                .toAbsolutePath()
                .normalize()
                .toString();
    }

    @AfterAll
    static void stop() {
        server.close();
    }

    @BeforeEach
    void open() throws Exception {
        app = AppBackend.start(server, new AppBackend.Services(History.inMemory()));
        get(app.call(Methods.OPEN_INDEX, new OpenIndexParams(demo)));
    }

    @AfterEach
    void close() {
        app.close();
    }

    private static <R> R get(CompletableFuture<R> future) throws Exception {
        return future.get(30, TimeUnit.SECONDS);
    }

    private static RpcException failure(CompletableFuture<?> future) throws Exception {
        try {
            future.get(30, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            assertThat(e.getCause()).isInstanceOf(RpcException.class);
            return (RpcException) e.getCause();
        }
        throw new AssertionError("Expected a failure");
    }

    private long start(StartDocumentExportParams params) throws Exception {
        return get(app.call(AppMethods.START_DOCUMENT_EXPORT, params)).jobId();
    }

    /** Polls the export until it is done. */
    private GetDocumentExportResult done(long jobId) throws Exception {
        while (true) {
            GetDocumentExportResult result = get(app.call(AppMethods.GET_DOCUMENT_EXPORT, new JobParams(jobId)));
            if (result.state() == DocumentExportState.DONE) {
                return result;
            }
            Thread.sleep(10);
        }
    }

    /** The text the TUI's export writes for {@code docId}, run in this process as the TUI runs it. */
    private static String tuisText(int docId, boolean indexedTerms) throws Exception {
        List<IndexField> fields = server.call(Methods.GET_INDEX_STATS, new GetIndexStatsParams())
                .get()
                .fields();
        Function<String, Optional<IndexField>> schema = name ->
                fields.stream().filter(field -> field.name().equals(name)).findFirst();
        ExportJob.Snapshot done = new DocumentExporter(DocumentExporter.Calls.of(server))
                .start(new DocumentExporter.Request(
                        docId, true, indexedTerms, schema, demo, null, new DocumentExporter.Target.Text()))
                .done()
                .get(30, TimeUnit.SECONDS);
        assertThat(done.state()).isEqualTo(ExportJob.State.DONE);
        return java.util.Objects.requireNonNull(done.text());
    }

    @Test
    void aJobOfTheClientHasANegativeId() throws Exception {
        assertThat(start(new StartDocumentExportParams(1, false))).isNegative();
    }

    @Test
    void theTextIsWhatTheTuiExports() throws Exception {
        GetDocumentExportResult done = done(start(new StartDocumentExportParams(1, false)));

        assertThat(done.text()).contains(tuisText(1, false));
        assertThat(done.file()).isEmpty();
    }

    @Test
    void theRebuiltTermsAreWhatTheTuiExports() throws Exception {
        GetDocumentExportResult done = done(start(new StartDocumentExportParams(1, true)));

        assertThat(done.text()).contains(tuisText(1, true));
    }

    @Test
    void aFileIsWrittenWithTheSameText() throws Exception {
        Path file = tmp.resolve("doc-1.json");

        GetDocumentExportResult done = done(start(new StartDocumentExportParams(1, false, file.toString(), false)));

        assertThat(done.file()).contains(file.toString());
        assertThat(done.text()).isEmpty();
        assertThat(Files.readString(file, StandardCharsets.UTF_8)).isEqualTo(tuisText(1, false));
    }

    @Test
    void theOutcomeIsHandedOutOnce() throws Exception {
        long job = start(new StartDocumentExportParams(1, false));
        done(job);

        RpcException gone = failure(app.call(AppMethods.GET_DOCUMENT_EXPORT, new JobParams(job)));

        assertThat(gone.code()).isEqualTo(ErrorCode.JOB_NOT_FOUND);
    }

    @Test
    void cancelJobStopsTheExport() throws Exception {
        long job = start(new StartDocumentExportParams(1, true));

        get(app.call(Methods.CANCEL_JOB, new JobParams(job)));

        assertThat(failure(app.call(AppMethods.GET_DOCUMENT_EXPORT, new JobParams(job)))
                        .code())
                .isEqualTo(ErrorCode.JOB_NOT_FOUND);
    }

    @Test
    void aRelativeFileIsRefused() throws Exception {
        RpcException refused = failure(app.call(
                AppMethods.START_DOCUMENT_EXPORT, new StartDocumentExportParams(1, false, "doc-1.json", false)));

        assertThat(refused.code()).isEqualTo(ErrorCode.INVALID_PARAMS);
    }

    @Test
    void aFileInTheIndexIsRefused() throws Exception {
        String file = Path.of(demo).resolve("doc-1.json").toString();

        RpcException refused = failure(
                app.call(AppMethods.START_DOCUMENT_EXPORT, new StartDocumentExportParams(1, false, file, false)));

        assertThat(refused.code()).isEqualTo(ErrorCode.OUTPUT_NOT_WRITABLE);
        assertThat(Path.of(file)).doesNotExist();
    }

    @Test
    void aFileThatIsThereIsReplacedOnlyWithOverwrite() throws Exception {
        Path file = tmp.resolve("doc-1.json");
        Files.writeString(file, "before");

        RpcException refused = failure(app.call(
                AppMethods.START_DOCUMENT_EXPORT, new StartDocumentExportParams(1, false, file.toString(), false)));
        done(start(new StartDocumentExportParams(1, false, file.toString(), true)));

        assertThat(refused.code()).isEqualTo(ErrorCode.OUTPUT_NOT_WRITABLE);
        assertThat(Files.readString(file, StandardCharsets.UTF_8)).isEqualTo(tuisText(1, false));
    }

    @Test
    void aDocumentOutsideTheIndexIsNotFound() throws Exception {
        RpcException missing =
                failure(app.call(AppMethods.START_DOCUMENT_EXPORT, new StartDocumentExportParams(500, false)));

        assertThat(missing.code()).isEqualTo(ErrorCode.DOC_NOT_FOUND);
    }

    @Test
    void withoutAnIndexOpenThereIsNothingToExport() throws Exception {
        get(app.call(Methods.CLOSE_INDEX, new io.github.mfuerstenau.leia.protocol.index.CloseIndexParams()));

        RpcException none =
                failure(app.call(AppMethods.START_DOCUMENT_EXPORT, new StartDocumentExportParams(1, false)));

        assertThat(none.code()).isEqualTo(ErrorCode.NO_INDEX_OPEN);
    }
}
