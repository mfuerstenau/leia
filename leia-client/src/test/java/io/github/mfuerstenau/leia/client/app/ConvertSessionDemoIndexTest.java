package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertView;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertWindowState;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertWriteParams;
import io.github.mfuerstenau.leia.protocol.app.convert.StartConvertWindowParams;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.session.SessionParams;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.server.LeiaBackend;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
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
 * The convert window's session over the real backend (ADR 0134, ADR 0147), as a frontend drives it:
 * the demo index planned and copied by Lucene 10 into a new folder, and a folder that isn't empty
 * refused.
 */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class ConvertSessionDemoIndexTest {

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
    void listen() {
        app = AppBackend.start(server, new AppBackend.Services(History.inMemory(), null, null, tmp));
        app.listen(new NotificationSink() {
            @Override
            public <P> void notify(RpcNotification<P> notification, P params) {
                changes.add((SessionChanged) params);
            }
        });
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
    private ConvertView awaitView(ConvertView from, Predicate<ConvertView> wanted) throws Exception {
        ConvertView view = from;
        while (!wanted.test(view)) {
            SessionChanged change = changes.poll(30, TimeUnit.SECONDS);
            assertThat(change).as("a notification").isNotNull();
            if (change.session() == view.session() && change.version() > view.version()) {
                assertThat(change.closed()).isFalse();
                view = get(app.call(AppMethods.GET_CONVERT_WINDOW, new SessionParams(view.session())));
            }
        }
        return view;
    }

    private ConvertView planned() throws Exception {
        get(app.call(Methods.OPEN_INDEX, new OpenIndexParams(demo)));
        return awaitView(
                get(app.call(AppMethods.START_CONVERT_WINDOW, new StartConvertWindowParams())), view -> !view.busy());
    }

    @Test
    void copiesTheIndexIntoANewFolder() throws Exception {
        ConvertView ready = planned();
        assertThat(ready.error()).isEmpty();
        assertThat(ready.target())
                .hasValueSatisfying(target -> assertThat(target.runtime()).isEqualTo("lucene10"));
        assertThat(ready.folder()).isEqualTo(demo + "-lucene10");
        assertThat(ready.planSummary()).isPresent();
        assertThat(ready.startable()).isTrue();

        ConvertView done = awaitView(
                get(app.call(AppMethods.WRITE_CONVERT_COPY, new ConvertWriteParams(ready.session(), "copy"))),
                view -> view.state() != ConvertWindowState.STARTING && view.state() != ConvertWindowState.RUNNING);

        assertThat(done.state()).isEqualTo(ConvertWindowState.DONE);
        assertThat(done.result())
                .hasValueSatisfying(result ->
                        assertThat(result.path()).isEqualTo(tmp.resolve("copy").toString()));
        assertThat(done.writtenText())
                .hasValueSatisfying(text -> assertThat(text.fallback()).startsWith("Wrote "));
        assertThat(Files.list(tmp.resolve("copy")).toList()).isNotEmpty();
    }

    @Test
    void aFolderThatIsNotEmptyIsRefused() throws Exception {
        Files.createDirectories(tmp.resolve("full"));
        Files.writeString(tmp.resolve("full").resolve("x.txt"), "");
        ConvertView ready = planned();

        ConvertView refused = awaitView(
                get(app.call(AppMethods.WRITE_CONVERT_COPY, new ConvertWriteParams(ready.session(), "full"))),
                view -> view.state() == ConvertWindowState.FORM);

        assertThat(refused.folder()).isEqualTo("full");
        assertThat(refused.startError()).isPresent();
    }
}
