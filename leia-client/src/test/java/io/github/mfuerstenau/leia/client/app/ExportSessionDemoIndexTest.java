package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.export.DocumentExport;
import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.export.ExportReadParams;
import io.github.mfuerstenau.leia.protocol.app.export.ExportReadResult;
import io.github.mfuerstenau.leia.protocol.app.export.ExportView;
import io.github.mfuerstenau.leia.protocol.app.export.ExportWindowState;
import io.github.mfuerstenau.leia.protocol.app.export.ExportWriteParams;
import io.github.mfuerstenau.leia.protocol.app.export.StartExportWindowParams;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.session.SessionParams;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsParams;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.server.LeiaBackend;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * The export window's session over the real backend (ADR 0149), as a frontend drives it: the terms
 * of a field of the demo index written to a file, a document copied with its indexed terms rebuilt,
 * and the starts and files refused.
 */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class ExportSessionDemoIndexTest {

    private static LeiaBackend server;
    private static String demo;

    @TempDir
    Path tmp;

    private final BlockingQueue<SessionChanged> changes = new LinkedBlockingQueue<>();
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
        app = AppBackend.start(
                server,
                new AppBackend.Services(History.inMemory(), null, null, tmp).withExports(tmp.resolve("exports")));
        app.listen(new NotificationSink() {
            @Override
            public <P> void notify(RpcNotification<P> notification, P params) {
                changes.add((SessionChanged) params);
            }
        });
        get(app.call(Methods.OPEN_INDEX, new OpenIndexParams(demo)));
    }

    @AfterEach
    void close() throws Exception {
        get(app.call(Methods.CLOSE_INDEX, new CloseIndexParams()));
        app.close();
    }

    private static <R> R get(CompletableFuture<R> future) throws Exception {
        return future.get(30, TimeUnit.SECONDS);
    }

    /** Fetches the view on each notification of its session, as a frontend does, until it is as {@code wanted}. */
    private ExportView awaitView(ExportView from, Predicate<ExportView> wanted) throws Exception {
        ExportView view = from;
        while (!wanted.test(view)) {
            SessionChanged change = changes.poll(30, TimeUnit.SECONDS);
            assertThat(change).as("a notification").isNotNull();
            if (change.session() == view.session() && change.version() > view.version()) {
                assertThat(change.closed()).isFalse();
                view = get(app.call(AppMethods.GET_EXPORT_WINDOW, new SessionParams(view.session())));
            }
        }
        return view;
    }

    private static boolean ended(ExportView view) {
        return view.state() == ExportWindowState.DONE || view.state() == ExportWindowState.FAILED;
    }

    private static ErrorCode failure(CompletableFuture<?> call) {
        try {
            call.get(30, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            return ((RpcException) e.getCause()).code();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        throw new AssertionError("no failure");
    }

    @Test
    void writesTheTermsOfAFieldToAFile() throws Exception {
        String field = get(app.call(Methods.GET_INDEX_STATS, new GetIndexStatsParams())).fields().stream()
                .filter(each -> each.terms().isPresent())
                .map(IndexField::name)
                .findFirst()
                .orElseThrow();
        ExportView form = get(app.call(AppMethods.START_EXPORT_WINDOW, StartExportWindowParams.terms(field)));

        ExportView done = awaitView(
                get(app.call(AppMethods.WRITE_EXPORT, new ExportWriteParams(form.session(), "terms.out"))),
                ExportSessionDemoIndexTest::ended);

        assertThat(done.state()).isEqualTo(ExportWindowState.DONE);
        assertThat(done.writtenPath()).hasValue(tmp.resolve("terms.out").toString());
        assertThat(done.doneText().map(Message::fallback))
                .hasValueSatisfying(text -> assertThat(text).endsWith(" to terms.out"));
        assertThat(Files.readAllLines(tmp.resolve("terms.out"))).isNotEmpty();
    }

    @Test
    void streamsTheTermsOfAFieldAsTheyWouldBeWritten() throws Exception {
        String field = get(app.call(Methods.GET_INDEX_STATS, new GetIndexStatsParams())).fields().stream()
                .filter(each -> each.terms().isPresent())
                .map(IndexField::name)
                .findFirst()
                .orElseThrow();
        ExportView written = awaitView(
                get(app.call(
                        AppMethods.WRITE_EXPORT,
                        new ExportWriteParams(
                                get(app.call(AppMethods.START_EXPORT_WINDOW, StartExportWindowParams.terms(field)))
                                        .session(),
                                "terms.out"))),
                ExportSessionDemoIndexTest::ended);
        assertThat(written.state()).isEqualTo(ExportWindowState.DONE);
        ExportView form = get(app.call(AppMethods.START_EXPORT_WINDOW, StartExportWindowParams.terms(field)));

        ExportView done = awaitView(
                get(app.call(AppMethods.STREAM_EXPORT, new SessionParams(form.session()))),
                ExportSessionDemoIndexTest::ended);

        assertThat(done.state()).isEqualTo(ExportWindowState.DONE);
        assertThat(done.writtenPath()).isEmpty();
        long size = done.streamedSize().orElseThrow();
        ByteArrayOutputStream fetched = new ByteArrayOutputStream();
        boolean end = false;
        while (!end) {
            ExportReadResult part =
                    get(app.call(AppMethods.READ_EXPORT, new ExportReadParams(form.session(), fetched.size(), 4096)));
            fetched.writeBytes(Base64.getDecoder().decode(part.data()));
            assertThat(part.size()).isEqualTo(size);
            end = part.end();
        }
        assertThat(fetched.toByteArray()).isEqualTo(Files.readAllBytes(tmp.resolve("terms.out")));

        get(app.call(AppMethods.CLOSE_SESSION, new SessionParams(form.session())));
        try (var left = Files.list(tmp.resolve("exports"))) {
            assertThat(left).as("the file went with the session").isEmpty();
        }
    }

    @Test
    void copiesADocumentWithItsIndexedTermsOnce() throws Exception {
        ExportView form = get(app.call(AppMethods.START_EXPORT_WINDOW, StartExportWindowParams.document(0)));
        assertThat(form.rebuilds()).isTrue();
        assertThat(form.indexedTerms()).isTrue();

        ExportView done = awaitView(
                get(app.call(AppMethods.COPY_EXPORT, new SessionParams(form.session()))),
                ExportSessionDemoIndexTest::ended);

        assertThat(done.state()).isEqualTo(ExportWindowState.DONE);
        assertThat(done.copy())
                .hasValueSatisfying(json ->
                        assertThat(DocumentExport.fromJson(json).docId()).isZero());
        ExportView again = get(app.call(AppMethods.GET_EXPORT_WINDOW, new SessionParams(form.session())));
        assertThat(again.copy()).isEmpty();
    }

    @Test
    void neverWritesADocumentIntoTheIndex() throws Exception {
        ExportView form = get(app.call(AppMethods.START_EXPORT_WINDOW, StartExportWindowParams.document(0)));

        ExportView refused = get(app.call(
                AppMethods.WRITE_EXPORT,
                new ExportWriteParams(form.session(), Path.of(demo, "doc.json").toString())));

        assertThat(refused.state()).isEqualTo(ExportWindowState.FORM);
        assertThat(refused.error()).isPresent();
        assertThat(Path.of(demo, "doc.json")).doesNotExist();
    }

    @Test
    void refusesAStartWithoutExactlyOneThingToExportOrOneTheIndexLacks() {
        assertThat(failure(app.call(
                        AppMethods.START_EXPORT_WINDOW,
                        new StartExportWindowParams(Optional.empty(), OptionalInt.empty()))))
                .isEqualTo(ErrorCode.INVALID_PARAMS);
        assertThat(failure(app.call(
                        AppMethods.START_EXPORT_WINDOW,
                        new StartExportWindowParams(Optional.of("title"), OptionalInt.of(0)))))
                .isEqualTo(ErrorCode.INVALID_PARAMS);
        assertThat(failure(app.call(AppMethods.START_EXPORT_WINDOW, StartExportWindowParams.terms("no such field"))))
                .isEqualTo(ErrorCode.FIELD_NOT_FOUND);
        assertThat(failure(app.call(AppMethods.START_EXPORT_WINDOW, StartExportWindowParams.document(1_000_000))))
                .isEqualTo(ErrorCode.DOC_NOT_FOUND);
    }
}
