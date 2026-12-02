package io.github.mfuerstenau.leia.rpc;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.AppNotifications;
import io.github.mfuerstenau.leia.protocol.app.history.GetHistoryResult;
import io.github.mfuerstenau.leia.protocol.app.log.LogLevel;
import io.github.mfuerstenau.leia.protocol.app.log.LogLine;
import io.github.mfuerstenau.leia.protocol.app.log.LogView;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.job.CancelJobResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.version.JavaRuntime;
import io.github.mfuerstenau.leia.protocol.version.VersionResult;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import tools.jackson.databind.JsonNode;

/** The loop of {@code leia --rpc} over a stub backend (ADR 0138). */
@Timeout(60)
class RpcServerTest {

    private static final VersionResult VERSION =
            new VersionResult("leia", "1.2.3", "abc", "2026-11-30", new JavaRuntime("25", "Temurin", "/opt/jdk"));

    private final StubBackend backend = new StubBackend();
    private final RpcServer server = new RpcServer(backend);
    private RpcClient client;

    @AfterEach
    void end() throws Exception {
        if (client != null) {
            client.close();
        }
    }

    private RpcClient client() throws Exception {
        client = new RpcClient(server);
        return client;
    }

    @Test
    void answersAServersMethodWithItsResult() throws Exception {
        backend.answer(Methods.VERSION, _ -> CompletableFuture.completedFuture(VERSION));

        JsonNode answer = client().request(1, "version", "{}");

        assertThat(answer.toString())
                .isEqualTo("{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{\"name\":\"leia\",\"version\":\"1.2.3\","
                        + "\"commit\":\"abc\",\"commitTime\":\"2026-11-30\",\"java\":{\"version\":\"25\","
                        + "\"vendor\":\"Temurin\",\"home\":\"/opt/jdk\"}}}");
        assertThat(backend.calls).containsExactly("version");
    }

    @Test
    void answersAClientsMethodWithoutParams() throws Exception {
        backend.answer(
                AppMethods.GET_HISTORY, _ -> CompletableFuture.completedFuture(new GetHistoryResult(List.of("/a"))));

        RpcClient rpc = client();
        rpc.send("{\"jsonrpc\":\"2.0\",\"id\":\"h\",\"method\":\"getHistory\"}");

        JsonNode answer = rpc.next();
        assertThat(answer.toString()).isEqualTo("{\"jsonrpc\":\"2.0\",\"id\":\"h\",\"result\":{\"paths\":[\"/a\"]}}");
    }

    @Test
    void discoversTheMethodsOnceWithTheBackendsVersion() throws Exception {
        backend.answer(Methods.VERSION, _ -> CompletableFuture.completedFuture(VERSION));

        RpcClient rpc = client();
        JsonNode document = rpc.result(1, "rpc.discover", "{}");
        JsonNode again = rpc.result(2, "rpc.discover", "null");

        assertThat(document.path("openrpc").asString()).isEqualTo("1.3.2");
        assertThat(document.path("info").path("version").asString()).isEqualTo("1.2.3");
        assertThat(document.path("methods").size()).isEqualTo(Methods.ALL.size() + AppMethods.ALL.size());
        assertThat(again).isEqualTo(document);
        assertThat(backend.calls).containsExactly("version");
    }

    @Test
    void refusesWhatIsntARequest() throws Exception {
        RpcClient rpc = client();
        rpc.send("{not json");
        rpc.send("[{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"version\"}]");
        rpc.send("{\"jsonrpc\":\"1.0\",\"id\":2,\"method\":\"version\"}");
        rpc.send("{\"jsonrpc\":\"2.0\",\"id\":3}");
        rpc.send("{\"jsonrpc\":\"2.0\",\"id\":1.5,\"method\":\"version\"}");
        rpc.send("   ");
        rpc.send("{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"dropIndex\"}");

        List<JsonNode> errors = List.of(rpc.next(), rpc.next(), rpc.next(), rpc.next(), rpc.next(), rpc.next());

        assertThat(errors)
                .extracting(error -> error.path("error").path("code").asInt())
                .containsExactly(-32700, -32600, -32600, -32600, -32600, -32601);
        assertThat(errors)
                .extracting(error -> error.get("id").toString())
                .containsExactly("null", "null", "2", "3", "null", "4");
        assertThat(errors.get(5).path("error").path("message").asString()).isEqualTo("Method not found: dropIndex");
        assertThat(backend.calls).isEmpty();
    }

    @Test
    void refusesBadParamsWithoutCallingTheBackend() throws Exception {
        JsonNode error = client().error(1, "cancelJob", "{}");

        assertThat(error.path("code").asInt()).isEqualTo(-32602);
        assertThat(error.path("message").asString()).isEqualTo("Missing params: jobId");
        assertThat(error.path("data").path("error").asString()).isEqualTo("INVALID_PARAMS");
        assertThat(backend.calls).isEmpty();
    }

    @Test
    void answersAnExpectedFailureWithItsCodeAndName() throws Exception {
        backend.answer(
                Methods.GET_INDEX_STATS,
                _ -> CompletableFuture.failedFuture(new RpcException(ErrorCode.NO_INDEX_OPEN, "No index is open")));

        JsonNode error = client().error(1, "getIndexStats", "{}");

        assertThat(error.toString())
                .isEqualTo("{\"code\":-32004,\"message\":\"No index is open\",\"data\":{\"error\":\"NO_INDEX_OPEN\"}}");
    }

    @Test
    void answersAnyOtherFailureAsAnInternalError() throws Exception {
        backend.answer(Methods.GET_INDEX_STATS, _ -> CompletableFuture.failedFuture(new IllegalStateException("boom")));
        backend.answer(Methods.VERSION, _ -> {
            throw new IllegalStateException("The backend is closed");
        });

        RpcClient rpc = client();
        JsonNode failed = rpc.error(1, "getIndexStats", "{}");
        JsonNode thrown = rpc.error(2, "version", "{}");

        assertThat(failed.path("code").asInt()).isEqualTo(-32603);
        assertThat(failed.path("data").path("error").asString()).isEqualTo("INTERNAL_ERROR");
        assertThat(failed.path("message").asString()).contains("boom");
        assertThat(thrown.path("code").asInt()).isEqualTo(-32603);
        assertThat(thrown.path("message").asString()).contains("The backend is closed");
    }

    @Test
    void answersEachRequestWhenItsDoneMatchedByItsId() throws Exception {
        CompletableFuture<VersionResult> slow = new CompletableFuture<>();
        backend.answer(Methods.VERSION, _ -> slow);
        backend.answer(Methods.CANCEL_JOB, _ -> CompletableFuture.completedFuture(new CancelJobResult(true)));

        RpcClient rpc = client();
        rpc.sendRequest(1, "version", "{}");
        rpc.sendRequest(2, "cancelJob", "{\"jobId\":5}");
        JsonNode cancelled = rpc.next();
        slow.complete(VERSION);
        JsonNode version = rpc.next();

        assertThat(cancelled.path("id").asInt()).isEqualTo(2);
        assertThat(cancelled.path("result").path("cancelled").asBoolean()).isTrue();
        assertThat(version.path("id").asInt()).isEqualTo(1);
        assertThat(backend.calls).containsExactly("version", "cancelJob");
    }

    @Test
    void refusesAnIdThatIsStillInFlightAndTakesItOnceAnswered() throws Exception {
        CompletableFuture<VersionResult> slow = new CompletableFuture<>();
        backend.answer(Methods.VERSION, _ -> slow);

        RpcClient rpc = client();
        rpc.sendRequest(1, "version", "{}");
        rpc.sendRequest(1, "version", "{}");
        JsonNode refused = rpc.next();
        slow.complete(VERSION);
        rpc.answer(1);
        backend.answer(Methods.VERSION, _ -> CompletableFuture.completedFuture(VERSION));
        JsonNode again = rpc.request(1, "version", "{}");

        assertThat(refused.path("error").path("code").asInt()).isEqualTo(-32600);
        assertThat(refused.path("error").path("message").asString()).isEqualTo("A request with this id is in flight");
        assertThat(again.has("result")).isTrue();
    }

    @Test
    void runsNoNotification() throws Exception {
        backend.answer(Methods.VERSION, _ -> CompletableFuture.completedFuture(VERSION));

        RpcClient rpc = client();
        rpc.send("{\"jsonrpc\":\"2.0\",\"method\":\"version\"}");
        rpc.request(1, "version", "{}");

        assertThat(rpc.received()).hasSize(1);
        assertThat(backend.calls).containsExactly("version");
    }

    @Test
    void writesANotificationAsALineWithoutAnId() throws Exception {
        backend.answer(Methods.VERSION, _ -> CompletableFuture.completedFuture(VERSION));

        RpcClient rpc = client();
        // Once answered, the server serves.
        rpc.request(1, "version", "{}");
        server.notify(AppNotifications.SESSION_CHANGED, new SessionChanged(3, 17, false));

        assertThat(rpc.next().toString())
                .isEqualTo("{\"jsonrpc\":\"2.0\",\"method\":\"sessionChanged\","
                        + "\"params\":{\"session\":3,\"version\":17,\"closed\":false}}");
    }

    @Test
    void dropsANotificationBeforeItServes() throws Exception {
        backend.answer(Methods.VERSION, _ -> CompletableFuture.completedFuture(VERSION));

        server.notify(AppNotifications.SESSION_CHANGED, new SessionChanged(1, 1, false));
        RpcClient rpc = client();
        rpc.request(1, "version", "{}");

        assertThat(rpc.pending(200)).isFalse();
        assertThat(rpc.received()).hasSize(1);
    }

    @Test
    void writesNotificationsAndAnswersInTheOrderTheyWereMade() throws Exception {
        CompletableFuture<VersionResult> slow = new CompletableFuture<>();
        backend.answer(Methods.VERSION, _ -> slow);
        backend.answer(Methods.CANCEL_JOB, _ -> CompletableFuture.completedFuture(new CancelJobResult(true)));

        RpcClient rpc = client();
        rpc.request(1, "cancelJob", "{\"jobId\":5}");
        rpc.sendRequest(2, "version", "{}");
        while (backend.calls.size() < 2) {
            Thread.onSpinWait();
        }
        server.notify(AppNotifications.SESSION_CHANGED, new SessionChanged(1, 1, false));
        slow.complete(VERSION);
        server.notify(AppNotifications.SESSION_CHANGED, new SessionChanged(1, 2, false));

        assertThat(rpc.next().path("params").path("version").asInt()).isEqualTo(1);
        assertThat(rpc.next().path("id").asInt()).isEqualTo(2);
        assertThat(rpc.next().path("params").path("version").asInt()).isEqualTo(2);
    }

    @Test
    void dropsANotificationOnceStdinEnded() throws Exception {
        RpcClient rpc = client();
        rpc.end();

        server.notify(AppNotifications.SESSION_CHANGED, new SessionChanged(1, 1, false));

        assertThat(rpc.pending(100)).isFalse();
    }

    @Test
    void answersWhatIsInFlightWhenStdinEnds() throws Exception {
        CompletableFuture<VersionResult> slow = new CompletableFuture<>();
        backend.answer(Methods.VERSION, _ -> slow);

        RpcClient rpc = client();
        rpc.sendRequest(1, "version", "{}");
        // Until the backend has the call, so that the end of stdin can't come first.
        while (backend.calls.isEmpty()) {
            Thread.onSpinWait();
        }
        CompletableFuture.runAsync(() -> {
            sleep();
            slow.complete(VERSION);
        });

        assertThat(rpc.end()).isZero();
        assertThat(rpc.received())
                .singleElement()
                .satisfies(answer -> assertThat(answer.has("result")).isTrue());
    }

    @Test
    void logsNoCallOfTheLogWindowWhoseViewsWouldFeedTheLog() throws Exception {
        LogView view = new LogView(
                1,
                1,
                LogLevel.FINE,
                LogLevel.FINE,
                0,
                1,
                14,
                true,
                0,
                0,
                List.of(new LogLine("a shown record", LogLevel.FINE)),
                Optional.empty());
        backend.answer(AppMethods.GET_LOG_WINDOW, _ -> CompletableFuture.completedFuture(view));
        backend.answer(
                AppMethods.GET_HISTORY, _ -> CompletableFuture.completedFuture(new GetHistoryResult(List.of("/a"))));
        List<String> logged = new CopyOnWriteArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord logRecord) {
                logged.add(logRecord.getMessage());
            }

            @Override
            public void flush() {
                // Nothing is buffered.
            }

            @Override
            public void close() {
                // Nothing to release.
            }
        };
        Logger logger = Logger.getLogger(RpcServer.class.getName());
        Level before = logger.getLevel();
        logger.setLevel(Level.FINE);
        logger.addHandler(handler);
        try {
            RpcClient rpc = client();
            assertThat(rpc.request(1, "getLogWindow", "{\"session\":1}").toString())
                    .contains("a shown record");
            rpc.request(2, "getHistory", "{}");
        } finally {
            logger.removeHandler(handler);
            logger.setLevel(before);
        }

        assertThat(logged).noneMatch(message -> message.contains("getLogWindow") || message.contains("a shown record"));
        assertThat(logged)
                .anyMatch(message -> message.startsWith("getHistory"))
                .anyMatch(message -> message.contains("/a"));
    }

    private static void sleep() {
        try {
            Thread.sleep(200);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Answers each method with a function of its params; records the names of the calls. */
    private static final class StubBackend implements Backend {
        final List<String> calls = new CopyOnWriteArrayList<>();
        private final Map<RpcMethod<?, ?>, Function<Object, CompletableFuture<?>>> answers = new ConcurrentHashMap<>();

        <P, R> void answer(RpcMethod<P, R> method, Function<P, CompletableFuture<R>> answer) {
            @SuppressWarnings("unchecked")
            Function<Object, CompletableFuture<?>> any = params -> answer.apply((P) params);
            answers.put(method, any);
        }

        @Override
        public <P, R> CompletableFuture<R> call(RpcMethod<P, R> method, P params) {
            calls.add(method.name());
            if (method.equals(Methods.CANCEL_JOB)) {
                assertThat(params).isInstanceOf(JobParams.class);
            }
            Function<Object, CompletableFuture<?>> answer = answers.get(method);
            if (answer == null) {
                return CompletableFuture.failedFuture(new AssertionError("Unexpected call of " + method.name()));
            }
            @SuppressWarnings("unchecked")
            CompletableFuture<R> typed = (CompletableFuture<R>) answer.apply(params);
            return typed;
        }
    }
}
