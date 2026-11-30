package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.history.AddHistoryParams;
import io.github.mfuerstenau.leia.protocol.app.history.GetHistoryParams;
import io.github.mfuerstenau.leia.protocol.job.CancelJobResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.version.JavaRuntime;
import io.github.mfuerstenau.leia.protocol.version.VersionParams;
import io.github.mfuerstenau.leia.protocol.version.VersionResult;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The client's methods behind one {@link Backend} (ADR 0137). */
class AppBackendTest {

    /** A method that only this test's handlers know. */
    private static final RpcMethod<String, String> ECHO = new RpcMethod<>("echo", String.class, String.class);

    @TempDir
    Path dir;

    private final RecordingServer server = new RecordingServer();
    private final OpenedIndex opened = new OpenedIndex();
    private final List<AppBackend> started = new ArrayList<>();

    @AfterEach
    void close() {
        started.forEach(AppBackend::close);
    }

    private AppBackend app(History history) {
        AppBackend app = AppBackend.start(server, new AppBackend.Services(history));
        started.add(app);
        return app;
    }

    private AppBackend app(List<AppHandler<?, ?>> extra) {
        ClientJobs jobs = new ClientJobs();
        List<AppHandler<?, ?>> handlers =
                new ArrayList<>(AppBackend.handlers(server, new AppBackend.Services(History.inMemory()), jobs, opened));
        handlers.addAll(extra);
        AppBackend app = new AppBackend(server, handlers, jobs, opened);
        started.add(app);
        return app;
    }

    private static <R> R get(CompletableFuture<R> future) throws Exception {
        return future.get(10, TimeUnit.SECONDS);
    }

    private static RpcException failure(CompletableFuture<?> future) {
        ExecutionException failed = org.junit.jupiter.api.Assertions.assertThrows(
                ExecutionException.class, () -> future.get(10, TimeUnit.SECONDS));
        assertThat(failed.getCause()).isInstanceOf(RpcException.class);
        return (RpcException) failed.getCause();
    }

    @Test
    void theServersMethodsGoToTheServer() throws Exception {
        AppBackend app = app(History.inMemory());

        VersionResult version = get(app.call(Methods.VERSION, new VersionParams()));

        assertThat(server.calls).containsExactly("version");
        assertThat(version).isSameAs(RecordingServer.VERSION);
    }

    @Test
    void theHistoryIsKeptNewestFirst() throws Exception {
        Path file = dir.resolve("history");
        AppBackend app = app(History.load(file));

        get(app.call(AppMethods.ADD_HISTORY, new AddHistoryParams("/a")));
        List<String> added = get(app.call(AppMethods.ADD_HISTORY, new AddHistoryParams("/b")))
                .paths();

        assertThat(added).containsExactly("/b", "/a");
        assertThat(get(app.call(AppMethods.GET_HISTORY, new GetHistoryParams())).paths())
                .containsExactly("/b", "/a");
        assertThat(Files.readAllLines(file, StandardCharsets.UTF_8)).containsExactly("/b", "/a");
        assertThat(server.calls).isEmpty();
    }

    @Test
    void aPathThatCantBeKeptIsLeftOut() throws Exception {
        AppBackend app = app(History.inMemory());

        get(app.call(AppMethods.ADD_HISTORY, new AddHistoryParams("/a")));

        assertThat(get(app.call(AppMethods.ADD_HISTORY, new AddHistoryParams("two\nlines")))
                        .paths())
                .containsExactly("/a");
        assertThat(get(app.call(AppMethods.ADD_HISTORY, new AddHistoryParams("")))
                        .paths())
                .containsExactly("/a");
    }

    @Test
    void theClientsMethodsRunOnTheClientsThreadInTheOrderOfTheCalls() throws Exception {
        List<String> seen = new ArrayList<>();
        AppBackend app = app(List.of(AppHandler.of(ECHO, text -> {
            seen.add(text + "@" + Thread.currentThread().getName());
            return text;
        })));

        CompletableFuture<String> first = app.call(ECHO, "1");
        CompletableFuture<String> second = app.call(ECHO, "2");

        assertThat(get(second)).isEqualTo("2");
        assertThat(get(first)).isEqualTo("1");
        assertThat(seen).containsExactly("1@leia-client", "2@leia-client");
        assertThat(server.calls).isEmpty();
    }

    @Test
    void aClientsMethodWaitsForTheServersCallsBeforeIt() throws Exception {
        CompletableFuture<Object> held = new CompletableFuture<>();
        server.held = held;
        List<String> seen = new java.util.concurrent.CopyOnWriteArrayList<>();
        AppBackend app = app(List.of(AppHandler.of(ECHO, text -> {
            seen.add(text);
            return text;
        })));

        CompletableFuture<VersionResult> before = app.call(Methods.VERSION, new VersionParams());
        CompletableFuture<String> after = app.call(ECHO, "after");
        Thread.sleep(100);

        assertThat(after).isNotDone();
        assertThat(seen).isEmpty();
        held.complete(RecordingServer.VERSION);
        assertThat(get(after)).isEqualTo("after");
        assertThat(before).isCompleted();
    }

    @Test
    void aClientsMethodRunsAfterAServersCallThatFailed() throws Exception {
        CompletableFuture<Object> held = new CompletableFuture<>();
        server.held = held;
        AppBackend app = app(List.of(AppHandler.of(ECHO, text -> text)));

        CompletableFuture<VersionResult> before = app.call(Methods.VERSION, new VersionParams());
        CompletableFuture<String> after = app.call(ECHO, "after");
        held.completeExceptionally(new RpcException(ErrorCode.NO_INDEX_OPEN, "No index is open"));

        assertThat(get(after)).isEqualTo("after");
        assertThat(failure(before).code()).isEqualTo(ErrorCode.NO_INDEX_OPEN);
    }

    @Test
    void anExpectedFailureKeepsItsCode() {
        AppBackend app = app(List.of(AppHandler.of(ECHO, text -> {
            throw new RpcException(ErrorCode.INVALID_PARAMS, "not " + text);
        })));

        RpcException failure = failure(app.call(ECHO, "this"));

        assertThat(failure.code()).isEqualTo(ErrorCode.INVALID_PARAMS);
        assertThat(failure).hasMessage("not this");
    }

    @Test
    void anyOtherFailureIsAnInternalError() {
        AppBackend app = app(List.of(AppHandler.of(ECHO, text -> {
            throw new IllegalStateException("broken " + text);
        })));

        RpcException failure = failure(app.call(ECHO, "this"));

        assertThat(failure.code()).isEqualTo(ErrorCode.INTERNAL_ERROR);
        assertThat(failure.getMessage()).contains("broken this");
    }

    @Test
    void everyMethodOfTheClientNeedsAHandler() {
        ClientJobs jobs = new ClientJobs();
        List<AppHandler<?, ?>> handlers =
                new ArrayList<>(AppBackend.handlers(server, new AppBackend.Services(History.inMemory()), jobs, opened));
        handlers.removeIf(handler -> handler.method().equals(AppMethods.GET_HISTORY));

        assertThatThrownBy(() -> new AppBackend(server, handlers, jobs, opened))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("getHistory");
    }

    @Test
    void aHandlerNeverTakesAMethodOfTheServer() {
        ClientJobs jobs = new ClientJobs();
        List<AppHandler<?, ?>> handlers =
                new ArrayList<>(AppBackend.handlers(server, new AppBackend.Services(History.inMemory()), jobs, opened));
        handlers.add(AppHandler.of(Methods.VERSION, _ -> RecordingServer.VERSION));

        assertThatThrownBy(() -> new AppBackend(server, handlers, jobs, opened))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("version");
    }

    @Test
    void theClientsJobsCountDownFromMinusOne() {
        ClientJobs jobs = new ClientJobs();

        long first = jobs.add(() -> false);
        long second = jobs.add(() -> false);

        assertThat(first).isEqualTo(-1);
        assertThat(second).isEqualTo(-2);
    }

    @Test
    void cancelJobOfANegativeIdStopsTheClientsJob() throws Exception {
        ClientJobs jobs = new ClientJobs();
        AtomicBoolean stopped = new AtomicBoolean();
        long id = jobs.add(() -> {
            stopped.set(true);
            return true;
        });
        AppBackend app = new AppBackend(
                server,
                AppBackend.handlers(server, new AppBackend.Services(History.inMemory()), jobs, opened),
                jobs,
                opened);
        started.add(app);

        CancelJobResult cancelled = get(app.call(Methods.CANCEL_JOB, new JobParams(id)));

        assertThat(cancelled.cancelled()).isTrue();
        assertThat(stopped).isTrue();
        assertThat(server.calls).isEmpty();
        // The job is gone, as on the server.
        assertThat(get(app.call(Methods.CANCEL_JOB, new JobParams(id))).cancelled())
                .isFalse();
        assertThat(jobs.find(id)).isEmpty();
    }

    @Test
    void cancelJobOfAnUnknownNegativeIdIsNoError() throws Exception {
        AppBackend app = app(History.inMemory());

        assertThat(get(app.call(Methods.CANCEL_JOB, new JobParams(-42))).cancelled())
                .isFalse();
        assertThat(server.calls).isEmpty();
    }

    @Test
    void cancelJobOfAPositiveIdGoesToTheServer() throws Exception {
        AppBackend app = app(History.inMemory());

        get(app.call(Methods.CANCEL_JOB, new JobParams(7)));

        assertThat(server.calls).containsExactly("cancelJob");
    }

    @Test
    void closingStopsTheClientsJobsAndRefusesCalls() {
        ClientJobs jobs = new ClientJobs();
        AtomicBoolean stopped = new AtomicBoolean();
        jobs.add(() -> {
            stopped.set(true);
            return true;
        });
        AppBackend app = new AppBackend(
                server,
                AppBackend.handlers(server, new AppBackend.Services(History.inMemory()), jobs, opened),
                jobs,
                opened);

        app.close();

        assertThat(stopped).isTrue();
        ExecutionException failed = org.junit.jupiter.api.Assertions.assertThrows(
                ExecutionException.class,
                () -> app.call(AppMethods.GET_HISTORY, new GetHistoryParams()).get(10, TimeUnit.SECONDS));
        assertThat(failed.getCause()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theClientsMethodsHaveNamesOfTheirOwn() {
        Set<String> names = new HashSet<>();
        Methods.ALL.forEach(method -> names.add(method.name()));

        assertThat(AppMethods.ALL)
                .allSatisfy(method ->
                        assertThat(names.add(method.name())).as(method.name()).isTrue());
        assertThat(AppMethods.byName("getHistory")).contains(AppMethods.GET_HISTORY);
    }

    /** A server that answers {@code version} and {@code cancelJob}, and records the calls. */
    private static final class RecordingServer implements Backend {

        static final VersionResult VERSION = new VersionResult(
                "leia", "test", "build", "2026-11-30T00:00:00Z", new JavaRuntime("25", "test", "/java"));

        final List<String> calls = new java.util.concurrent.CopyOnWriteArrayList<>();

        /** The answer of the next call, which the test completes; null answers at once. */
        volatile CompletableFuture<Object> held;

        @Override
        public <P, R> CompletableFuture<R> call(RpcMethod<P, R> method, P params) {
            calls.add(method.name());
            CompletableFuture<Object> answer = held;
            if (answer != null) {
                held = null;
                return answer.thenApply(method.resultType()::cast);
            }
            Object result = method.equals(Methods.VERSION) ? VERSION : new CancelJobResult(true);
            return CompletableFuture.completedFuture(method.resultType().cast(result));
        }
    }
}
