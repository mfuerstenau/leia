package io.github.mfuerstenau.leia.rpc;

import io.github.mfuerstenau.leia.client.errors.Errors;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.version.VersionParams;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.NullNode;

/**
 * {@code leia --rpc} (ADR 0138): reads JSON-RPC 2.0 requests from stdin, one per line, each a method
 * of {@link Methods} or {@link AppMethods} with its params record, and answers each on stdout with
 * its result record, or an error, once its future completes. {@code rpc.discover}, OpenRPC's own
 * method, answers the document of those methods (ADR 0139).
 *
 * <p>The reading thread binds a request's params and hands it to the {@link Backend} at once, which
 * never blocks: the server runs its calls in order on its thread, and an {@code AppBackend} the
 * client's on its own. So answers may come in another order than the requests, matched by their
 * {@code id}. The thread {@code leia-rpc-out} turns the results into JSON and writes them, so that
 * neither the backend's thread nor the client's waits for stdout.
 *
 * <p>It is the {@link NotificationSink} of the client's notifications too (ADR 0140): each is
 * written as a JSON-RPC notification, without an {@code id}, on the same thread, in the order it was
 * sent with the answers. One that comes before {@link #serve} or after stdin ended is dropped.
 */
public final class RpcServer implements NotificationSink {

    private static final Logger LOG = Logger.getLogger(RpcServer.class.getName());

    /** OpenRPC's method that answers the document of the methods (ADR 0139). */
    static final String DISCOVER = "rpc.discover";

    /** How long the end of stdin waits for the answers in flight. */
    private static final Duration STOP_TIMEOUT = Duration.ofMinutes(1);

    private final Backend backend;
    private final Function<String, Optional<RpcMethod<?, ?>>> methods;

    /** The requests in flight by the JSON of their id, each with the future of its answer's writing. */
    private final Map<String, CompletableFuture<?>> inFlight = new ConcurrentHashMap<>();

    /** stdout while {@link #serve} serves; null before and after. */
    private volatile @Nullable Output serving;

    /** The OpenRPC document, once {@code rpc.discover} has made it. */
    private volatile @Nullable JsonNode document;

    private final ExecutorService writer = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("leia-rpc-out").factory());

    /** Serves every method of {@link Methods} and {@link AppMethods} through {@code backend}. */
    public RpcServer(Backend backend) {
        this(backend, RpcServer::method);
    }

    RpcServer(Backend backend, Function<String, Optional<RpcMethod<?, ?>>> methods) {
        this.backend = backend;
        this.methods = methods;
    }

    /** The method of {@code name}, the server's or the client's. */
    static Optional<RpcMethod<?, ?>> method(String name) {
        return Methods.byName(name).or(() -> AppMethods.byName(name));
    }

    /**
     * Answers the requests of {@code in} on {@code out} until {@code in} ends, then the requests in
     * flight, for up to a minute. Their jobs go on; whoever closes the backend stops them.
     *
     * @return the exit status: 0
     */
    public int serve(InputStream in, OutputStream out) throws InterruptedException {
        Output output = new Output(out);
        serving = output;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    receive(line, output);
                }
            }
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Cannot read stdin", e);
        }
        LOG.info(() -> "stdin ended; " + inFlight.size() + " requests in flight");
        try {
            CompletableFuture.allOf(inFlight.values().toArray(CompletableFuture[]::new))
                    .get(STOP_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException _) {
            LOG.warning(() -> "The last requests were not answered within " + STOP_TIMEOUT.toSeconds() + " s");
        } catch (ExecutionException e) {
            // Every answer's writing catches its own failure; nothing should come here.
            LOG.log(Level.WARNING, "An answer failed", e);
        }
        serving = null;
        writer.shutdown();
        if (!writer.awaitTermination(STOP_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
            LOG.warning("The last answers were not written");
        }
        return 0;
    }

    @Override
    public <P> void notify(RpcNotification<P> notification, P params) {
        Output output = serving;
        if (output == null) {
            LOG.fine(() -> "Notification " + notification.name() + " dropped: not serving");
            return;
        }
        JsonNode message;
        try {
            message = Wire.notification(notification.name(), Wire.MAPPER.valueToTree(params));
        } catch (JacksonException e) {
            LOG.log(Level.SEVERE, e, () -> "Cannot write the notification " + notification.name());
            return;
        }
        try {
            writer.execute(() -> output.send(message));
        } catch (RejectedExecutionException _) {
            LOG.fine(() -> "Notification " + notification.name() + " dropped: stdin ended");
        }
    }

    private void receive(String line, Output output) {
        JsonNode message;
        try {
            message = Wire.MAPPER.readTree(line);
        } catch (JacksonException e) {
            output.send(Wire.error(
                    NullNode.getInstance(), Wire.PARSE_ERROR, "Parse error: " + e.getOriginalMessage(), null));
            return;
        }
        if (message == null || !message.isObject()) {
            // A batch too: leia takes one request per line (ADR 0138 §1).
            output.send(Wire.error(NullNode.getInstance(), Wire.INVALID_REQUEST, "Not a JSON-RPC request", null));
            return;
        }
        JsonNode id = message.get("id");
        boolean idValid = id == null || id.isString() || id.isIntegralNumber();
        JsonNode method = message.get("method");
        if (!idValid || !message.path("jsonrpc").asString("").equals("2.0") || method == null || !method.isString()) {
            output.send(Wire.error(
                    idValid && id != null ? id : NullNode.getInstance(),
                    Wire.INVALID_REQUEST,
                    "Not a JSON-RPC 2.0 request: it needs \"jsonrpc\": \"2.0\", a method and an id",
                    null));
            return;
        }
        if (id == null) {
            // Every method has a result, which a notification can't get; it isn't run (ADR 0138 §1).
            LOG.warning(() -> "Notification " + method.stringValue() + " ignored: every method needs an id");
            return;
        }
        request(id, method.stringValue(), message.get("params"), output);
    }

    private void request(JsonNode id, String name, @Nullable JsonNode params, Output output) {
        // The log window's calls aren't logged, nor their answers: their views hold the log (ADR 0151).
        if (AppMethods.logged(name)) {
            LOG.fine(() -> name + " " + id + " " + params);
        }
        if (name.equals(DISCOVER)) {
            // OpenRPC's own method, of the wire, not of the backend; it takes no params (ADR 0139).
            answer(id, name, this::discover, output);
            return;
        }
        Optional<RpcMethod<?, ?>> method = methods.apply(name);
        if (method.isEmpty()) {
            output.send(Wire.error(id, Wire.METHOD_NOT_FOUND, "Method not found: " + name, null));
            return;
        }
        call(id, method.get(), params, output);
    }

    private <P, R> void call(JsonNode id, RpcMethod<P, R> method, @Nullable JsonNode params, Output output) {
        P bound;
        try {
            bound = Wire.params(method, params);
        } catch (Wire.BadParams e) {
            output.send(error(id, ErrorCode.INVALID_PARAMS, e.getMessage()));
            return;
        }
        answer(id, method.name(), () -> backend.call(method, bound), output);
    }

    /**
     * Starts {@code call} unless a request with {@code id} is in flight, and answers it once its
     * future completes, on the thread {@code leia-rpc-out}.
     */
    private void answer(JsonNode id, String name, Supplier<CompletableFuture<?>> call, Output output) {
        String key = id.toString();
        CompletableFuture<Void> answered = new CompletableFuture<>();
        if (inFlight.putIfAbsent(key, answered) != null) {
            output.send(Wire.error(id, Wire.INVALID_REQUEST, "A request with this id is in flight", null));
            return;
        }
        CompletableFuture<?> result;
        try {
            result = call.get();
        } catch (RuntimeException e) {
            // Such as a backend that is closed.
            result = CompletableFuture.failedFuture(e);
        }
        // The writing catches its own failure, so the future it returns has none to report.
        var _ = result.whenCompleteAsync(
                (value, failure) -> {
                    try {
                        JsonNode answer = failure == null ? success(id, name, value) : failure(id, name, failure);
                        // Freed before the answer goes out: a client that has it may reuse the id at once.
                        inFlight.remove(key, answered);
                        output.send(answer, AppMethods.logged(name));
                    } catch (RuntimeException e) {
                        LOG.log(Level.SEVERE, e, () -> "Cannot answer " + name + " " + id);
                    } finally {
                        inFlight.remove(key, answered);
                        answered.complete(null);
                    }
                },
                writer);
    }

    /**
     * The OpenRPC document of the methods (ADR 0139), with the version that {@code version} says,
     * made once.
     */
    private CompletableFuture<JsonNode> discover() {
        JsonNode made = document;
        if (made != null) {
            return CompletableFuture.completedFuture(made);
        }
        return backend.call(Methods.VERSION, new VersionParams()).thenApply(version -> {
            JsonNode built = RpcSchema.document(version.version());
            document = built;
            return built;
        });
    }

    private static JsonNode success(JsonNode id, String name, @Nullable Object value) {
        try {
            return Wire.response(id, Wire.MAPPER.valueToTree(value));
        } catch (JacksonException e) {
            LOG.log(Level.SEVERE, e, () -> "Cannot write the result of " + name);
            return error(id, ErrorCode.INTERNAL_ERROR, "Internal error: cannot write the result: " + e.getMessage());
        }
    }

    private static JsonNode failure(JsonNode id, String name, Throwable failure) {
        RpcException expected = Errors.expected(failure);
        if (expected != null) {
            LOG.fine(() -> name + " " + id + " failed: " + expected.code() + " " + expected.getMessage());
            return error(id, expected.code(), expected.getMessage());
        }
        Throwable cause = Errors.cause(failure);
        LOG.log(Level.SEVERE, cause, () -> name + " " + id + " failed");
        return error(id, ErrorCode.INTERNAL_ERROR, "Internal error: " + cause);
    }

    private static JsonNode error(JsonNode id, ErrorCode code, String message) {
        return Wire.error(id, code.code(), message, code.name());
    }

    /** stdout: one message per line, written whole and flushed, from either thread. */
    private static final class Output {
        private final OutputStream out;

        Output(OutputStream out) {
            this.out = out;
        }

        synchronized void send(JsonNode message) {
            send(message, true);
        }

        /** Sends {@code message}, logging it at FINE only if {@code logged}. */
        synchronized void send(JsonNode message, boolean logged) {
            String line = Wire.MAPPER.writeValueAsString(message);
            if (logged) {
                LOG.fine(() -> "-> " + line);
            }
            try {
                out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                out.flush();
            } catch (IOException e) {
                // The client is gone; stdin ends next.
                LOG.log(Level.WARNING, "Cannot write to stdout", e);
            }
        }
    }
}
