package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.runtimes.FakeRepository;
import io.github.mfuerstenau.leia.client.runtimes.MirrorSettings;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeInstall;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeService;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesRowParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesView;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesWindowState;
import io.github.mfuerstenau.leia.protocol.app.runtimes.StartRuntimesWindowParams;
import io.github.mfuerstenau.leia.protocol.app.session.SessionParams;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexParams;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexResult;
import io.github.mfuerstenau.leia.protocol.jars.GetRuntimesResult;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeFolder;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeState;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * The runtimes window through {@link AppBackend} (ADR 0148): its session needs no index and outlives
 * each, and the client's close waits for its install to end.
 */
@Timeout(60)
class AppBackendRuntimesTest {

    private static final List<RuntimeFolder> STATES = List.of(
            new RuntimeFolder("lucene10", List.of(9, 10), RuntimeState.LOADED, "10.3.1", null),
            new RuntimeFolder("lucene7", List.of(6, 7), RuntimeState.MISSING, null, null));

    @TempDir
    Path tmp;

    private final ScriptedBackend server = new ScriptedBackend();
    private FakeRepository repository;
    private AppBackend app;

    @BeforeEach
    void start() throws Exception {
        repository = new FakeRepository();
        server.answer(Methods.GET_RUNTIMES, _ -> new GetRuntimesResult(STATES, List.of()));
        server.answer(Methods.CLOSE_INDEX, _ -> new CloseIndexResult(Optional.empty()));
        RuntimeService service = new RuntimeService(
                new RuntimeInstall(
                        tmp.resolve("runtimes"), repository.base(), AppBackendRuntimesTest.class.getClassLoader()),
                MirrorSettings.none());
        app = AppBackend.start(server, new AppBackend.Services(History.inMemory(), service));
    }

    @AfterEach
    void stop() {
        app.close();
        repository.close();
    }

    private static <R> R get(CompletableFuture<R> future) throws Exception {
        return future.get(10, TimeUnit.SECONDS);
    }

    private RuntimesView await(long session, Predicate<RuntimesView> wanted) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            RuntimesView view = get(app.call(AppMethods.GET_RUNTIMES_WINDOW, new SessionParams(session)));
            if (wanted.test(view)) {
                return view;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("The runtimes window's view never came");
    }

    @Test
    void theWindowNeedsNoIndexAndOutlivesOne() throws Exception {
        long session = get(app.call(AppMethods.START_RUNTIMES_WINDOW, new StartRuntimesWindowParams()))
                .session();
        RuntimesView chosen = await(session, view -> view.state() == RuntimesWindowState.CHOOSE);

        get(app.call(Methods.CLOSE_INDEX, new CloseIndexParams()));

        assertThat(get(app.call(AppMethods.GET_RUNTIMES_WINDOW, new SessionParams(session))))
                .isEqualTo(chosen);
    }

    @Test
    void theClientsCloseWaitsForTheInstallToEnd() throws Exception {
        repository.holdBack();
        long session = get(app.call(AppMethods.START_RUNTIMES_WINDOW, new StartRuntimesWindowParams()))
                .session();
        await(session, view -> view.state() == RuntimesWindowState.CHOOSE);
        get(app.call(AppMethods.TOGGLE_RUNTIMES_ROW, new RuntimesRowParams(session, 0)));
        get(app.call(AppMethods.INSTALL_RUNTIMES, new SessionParams(session)));
        await(
                session,
                view -> view.progress().map(progress -> progress.done() > 0).orElse(false));

        app.close();

        try (Stream<Path> files = Files.walk(tmp.resolve("runtimes"))) {
            assertThat(files.map(Path::toString)).noneMatch(name -> name.endsWith(".part"));
        }
    }
}
