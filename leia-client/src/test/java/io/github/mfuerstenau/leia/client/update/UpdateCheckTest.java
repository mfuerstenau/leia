package io.github.mfuerstenau.leia.client.update;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateInfo;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class UpdateCheckTest {

    private HttpServer server;
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicReference<String> agent = new AtomicReference<>();

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private URI serve(int status, String body) throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/latest", exchange -> {
            requests.incrementAndGet();
            agent.set(exchange.getRequestHeaders().getFirst("User-Agent"));
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/latest");
    }

    private static String release(String tag) {
        return "{\"tag_name\":\"" + tag + "\",\"html_url\":\"https://example.org/releases/" + tag
                + "\",\"draft\":false,\"prerelease\":false,\"assets\":[]}";
    }

    @Test
    void findsANewerRelease() throws IOException {
        UpdateCheck check = new UpdateCheck(serve(200, release("release/v1.3.0")), Duration.ofSeconds(5));

        assertThat(check.newer("1.2.2"))
                .contains(new UpdateInfo("1.3.0", "https://example.org/releases/release/v1.3.0"));
        assertThat(requests).hasValue(1);
        assertThat(agent.get()).isEqualTo("leia/1.2.2");
    }

    @Test
    void findsNothingForTheSameOrAnOlderRelease() throws IOException {
        UpdateCheck check = new UpdateCheck(serve(200, release("release/v1.2.2")), Duration.ofSeconds(5));

        assertThat(check.newer("1.2.2")).isEmpty();
        assertThat(check.newer("1.10.0")).isEmpty();
    }

    @Test
    void aSnapshotIsItsRelease() throws IOException {
        UpdateCheck check = new UpdateCheck(serve(200, release("release/v1.3.0")), Duration.ofSeconds(5));

        assertThat(check.newer("1.3.0-SNAPSHOT")).isEmpty();
        assertThat(check.newer("1.2.3-SNAPSHOT")).isPresent();
    }

    @Test
    void failsQuietlyAndOnce() throws IOException {
        UpdateCheck check = new UpdateCheck(serve(404, "{\"message\":\"Not Found\"}"), Duration.ofSeconds(5));

        assertThat(check.newer("1.0.0")).isEmpty();
        assertThat(requests).hasValue(1);
    }

    @Test
    void failsQuietlyOnWhatIsNoRelease() throws IOException {
        assertThat(new UpdateCheck(serve(200, "not json"), Duration.ofSeconds(5)).newer("1.0.0"))
                .isEmpty();
        stop();
        assertThat(new UpdateCheck(serve(200, "{\"tag_name\":\"nightly\"}"), Duration.ofSeconds(5)).newer("1.0.0"))
                .isEmpty();
        stop();
        assertThat(new UpdateCheck(
                                serve(200, "{\"tag_name\":\"v2.0.0\",\"html_url\":\"ftp://x\"}"), Duration.ofSeconds(5))
                        .newer("1.0.0"))
                .isEmpty();
    }

    @Test
    void failsQuietlyWithoutAServer() {
        // A port nothing listens on, as far as the test can tell.
        UpdateCheck check = new UpdateCheck(URI.create("http://127.0.0.1:1/latest"), Duration.ofSeconds(2));

        assertThat(check.newer("1.0.0")).isEmpty();
    }

    @Test
    void aVersionThatIsNoneFindsNothing() throws IOException {
        UpdateCheck check = new UpdateCheck(serve(200, release("release/v1.3.0")), Duration.ofSeconds(5));

        assertThat(check.newer("dev")).isEmpty();
        assertThat(requests).hasValue(0);
    }

    @Test
    void theUrlComesFromTheProperty() {
        assertThat(UpdateCheck.uri(null)).contains(UpdateCheck.DEFAULT_URI);
        assertThat(UpdateCheck.uri("")).isEmpty();
        assertThat(UpdateCheck.uri("  ")).isEmpty();
        assertThat(UpdateCheck.uri("http://127.0.0.1:9/x")).contains(URI.create("http://127.0.0.1:9/x"));
        assertThat(UpdateCheck.uri("not a uri ::")).isEmpty();
    }

    @Test
    void versionsCompareByNumber() {
        assertThat(UpdateCheck.version("release/v1.2.10")).contains(new int[] {1, 2, 10});
        assertThat(UpdateCheck.version("1.3.0-SNAPSHOT")).contains(new int[] {1, 3, 0});
        assertThat(UpdateCheck.version("v2")).contains(new int[] {2});
        assertThat(UpdateCheck.version("nightly")).isEqualTo(Optional.empty());
        assertThat(UpdateCheck.newer(new int[] {1, 10}, new int[] {1, 9, 9})).isTrue();
        assertThat(UpdateCheck.newer(new int[] {1, 2}, new int[] {1, 2, 0})).isFalse();
        assertThat(UpdateCheck.newer(new int[] {1, 2, 0, 1}, new int[] {1, 2})).isTrue();
    }

    @Test
    void everyOutcomeIsLoggedAtInfo() throws IOException {
        Logger logger = Logger.getLogger(UpdateCheck.class.getName());
        List<String> lines = new CopyOnWriteArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record.getLevel().intValue() >= Level.INFO.intValue()) {
                    lines.add(record.getMessage());
                }
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        };
        logger.addHandler(handler);
        try {
            UpdateCheck check = new UpdateCheck(serve(200, release("release/v1.3.0")), Duration.ofSeconds(5));
            check.newer("1.2.2");
            check.newer("1.3.0");
            stop();
            new UpdateCheck(serve(500, "oops"), Duration.ofSeconds(5)).newer("1.0.0");
            UpdateCheck.off().newer("1.0.0");
        } finally {
            logger.removeHandler(handler);
        }

        assertThat(lines)
                .anyMatch(line -> line.startsWith("Update check: a newer release, leia 1.3.0"))
                .anyMatch(line -> line.startsWith("Update check: up to date, the latest release is 1.3.0"))
                .anyMatch(line -> line.startsWith("Update check: failed, HTTP 500"))
                .anyMatch(line -> line.startsWith("Update check: off"));
    }
}
