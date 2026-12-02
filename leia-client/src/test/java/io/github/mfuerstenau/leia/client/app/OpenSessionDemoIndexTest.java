package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.history.GetHistoryParams;
import io.github.mfuerstenau.leia.protocol.app.open.OpenOptionsParams;
import io.github.mfuerstenau.leia.protocol.app.open.OpenPathParams;
import io.github.mfuerstenau.leia.protocol.app.open.OpenView;
import io.github.mfuerstenau.leia.protocol.app.open.OpenWindowState;
import io.github.mfuerstenau.leia.protocol.app.open.StartOpenWindowParams;
import io.github.mfuerstenau.leia.protocol.app.overview.StartOverviewParams;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.session.SessionParams;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexParams;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.server.LeiaBackend;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * The open window's session over the real backend (ADR 0150), as a frontend drives it: the demo
 * index opened with a reader and without one, and a path that isn't an index.
 */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class OpenSessionDemoIndexTest {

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

    /** Opens {@code path} in a new window with {@code mode}, and answers its view once it no longer opens. */
    private OpenView open(String path, OpenMode mode) throws Exception {
        long session = get(app.call(AppMethods.START_OPEN_WINDOW, new StartOpenWindowParams()))
                .session();
        get(app.call(AppMethods.SET_OPEN_OPTIONS, new OpenOptionsParams(session, DirectoryImpl.NIO, mode)));
        OpenView view = get(app.call(AppMethods.OPEN_INDEX_PATH, new OpenPathParams(session, path)));
        while (view.state() == OpenWindowState.OPENING) {
            SessionChanged change = changes.poll(30, TimeUnit.SECONDS);
            assertThat(change).as("a notification").isNotNull();
            if (change.session() == session) {
                view = get(app.call(AppMethods.GET_OPEN_WINDOW, new SessionParams(session)));
            }
        }
        return view;
    }

    @Test
    void opensTheDemoIndexWithAReader() throws Exception {
        OpenView view = open(demo, OpenMode.READER);

        assertThat(view.state()).isEqualTo(OpenWindowState.OPENED);
        assertThat(view.opened()).hasValueSatisfying(opened -> {
            assertThat(opened.path()).isEqualTo(demo);
            assertThat(opened.mode()).isEqualTo(OpenMode.READER);
        });
        assertThat(get(app.call(AppMethods.GET_HISTORY, new GetHistoryParams())).paths())
                .containsExactly(demo);
        assertThat(get(app.call(AppMethods.START_OVERVIEW, new StartOverviewParams()))
                        .stats()
                        .directoryImpl())
                .contains("NIO");
    }

    @Test
    void opensTheDemoIndexWithoutAReader() throws Exception {
        OpenView view = open(demo, OpenMode.DIRECTORY_ONLY);

        assertThat(view.state()).isEqualTo(OpenWindowState.OPENED);
        assertThat(view.opened())
                .hasValueSatisfying(opened -> assertThat(opened.mode()).isEqualTo(OpenMode.DIRECTORY_ONLY));
    }

    @Test
    void aFolderThatIsNoIndexIsTheViewsError() throws Exception {
        Path empty = Files.createDirectory(tmp.resolve("empty"));

        OpenView view = open(empty.toString(), OpenMode.READER);

        assertThat(view.state()).isEqualTo(OpenWindowState.FORM);
        assertThat(view.error()).isPresent();
        assertThat(view.errorCode()).isPresent();
        assertThat(view.errorCode().get()).isNotEqualTo(ErrorCode.INTERNAL_ERROR);
        assertThat(view.indexClosed()).isFalse();
        assertThat(get(app.call(AppMethods.GET_HISTORY, new GetHistoryParams())).paths())
                .isEmpty();
    }
}
