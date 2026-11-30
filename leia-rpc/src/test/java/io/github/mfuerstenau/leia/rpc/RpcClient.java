package io.github.mfuerstenau.leia.rpc;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import tools.jackson.databind.JsonNode;

/**
 * A client of an {@link RpcServer} that serves on a thread of its own: writes lines to its stdin and
 * reads the messages of its stdout, each of which must be one line of JSON.
 */
final class RpcClient {

    private static final long TIMEOUT_SECONDS = 30;

    private final PipedOutputStream stdin = new PipedOutputStream();
    private final BlockingQueue<JsonNode> messages = new LinkedBlockingQueue<>();
    private final List<JsonNode> received = new ArrayList<>();
    private final CompletableFuture<Integer> status;

    RpcClient(RpcServer server) throws IOException {
        PipedInputStream in = new PipedInputStream(stdin, 1 << 16);
        // A daemon of its own, as McpClient's: serve blocks for the whole test.
        status = CompletableFuture.supplyAsync(
                () -> {
                    try {
                        return server.serve(in, new Lines());
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(e);
                    }
                },
                task -> Thread.ofPlatform().daemon().name("rpc-client").start(task));
    }

    void send(String line) throws IOException {
        stdin.write((line + "\n").getBytes(StandardCharsets.UTF_8));
        stdin.flush();
    }

    /** Sends a request without waiting for its answer. */
    void sendRequest(int id, String method, String params) throws IOException {
        send("{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"method\":\"" + method + "\",\"params\":" + params + "}");
    }

    /** Sends a request and returns its answer. */
    JsonNode request(int id, String method, String params) throws Exception {
        sendRequest(id, method, params);
        return answer(id);
    }

    /** Sends a request that must succeed, and returns its result. */
    JsonNode result(int id, String method, String params) throws Exception {
        JsonNode answer = request(id, method, params);
        assertThat(answer.has("result")).as(answer.toString()).isTrue();
        return answer.get("result");
    }

    /** Sends a request that must fail, and returns its error. */
    JsonNode error(int id, String method, String params) throws Exception {
        JsonNode answer = request(id, method, params);
        assertThat(answer.has("error")).as(answer.toString()).isTrue();
        return answer.get("error");
    }

    /** The next message, waiting for it. */
    JsonNode next() throws InterruptedException {
        JsonNode message = messages.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(message).as("a message").isNotNull();
        received.add(message);
        return message;
    }

    /** The message with {@code id}, waiting for it; the messages before it are kept in {@link #received}. */
    JsonNode answer(int id) throws InterruptedException {
        while (true) {
            JsonNode message = next();
            if (message.path("id").isIntegralNumber() && message.path("id").asInt() == id) {
                return message;
            }
        }
    }

    /** Every message received so far. */
    List<JsonNode> received() {
        return received;
    }

    /** Whether a message came that wasn't read yet, waiting {@code millis} for one. */
    boolean pending(long millis) throws InterruptedException {
        JsonNode message = messages.poll(millis, TimeUnit.MILLISECONDS);
        if (message == null) {
            return false;
        }
        received.add(message);
        return true;
    }

    /** Ends stdin, and returns what {@code serve} returned; the messages left go to {@link #received}. */
    int end() throws Exception {
        stdin.close();
        int exit = status.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        messages.drainTo(received);
        return exit;
    }

    /** Ends stdin unless {@link #end} did. */
    void close() throws Exception {
        if (!status.isDone()) {
            end();
        }
    }

    /** stdout, which hands each line to {@link #messages} as JSON. */
    private final class Lines extends OutputStream {
        private final ByteArrayOutputStream line = new ByteArrayOutputStream();

        @Override
        public synchronized void write(int b) {
            if (b == '\n') {
                messages.add(Wire.MAPPER.readTree(line.toString(StandardCharsets.UTF_8)));
                line.reset();
            } else {
                line.write(b);
            }
        }
    }
}
