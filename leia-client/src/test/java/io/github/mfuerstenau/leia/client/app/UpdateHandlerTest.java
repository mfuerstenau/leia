package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.update.UpdateCheck;
import io.github.mfuerstenau.leia.client.update.UpdateSetting;
import io.github.mfuerstenau.leia.client.update.Updates;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.AppNotifications;
import io.github.mfuerstenau.leia.protocol.app.update.GetUpdateCheckParams;
import io.github.mfuerstenau.leia.protocol.app.update.SetUpdateCheckParams;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateCheckChoice;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateCheckResult;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateFound;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateInfo;
import io.github.mfuerstenau.leia.protocol.version.JavaRuntime;
import io.github.mfuerstenau.leia.protocol.version.VersionResult;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** {@code getUpdateCheck}, {@code setUpdateCheck} and {@code updateFound} (ADR 0171). */
class UpdateHandlerTest {

    @TempDir
    Path tmp;

    private HttpServer github;
    private final AtomicInteger requests = new AtomicInteger();
    private final List<UpdateFound> found = new CopyOnWriteArrayList<>();
    private AppBackend app;

    @BeforeEach
    void serve() throws IOException {
        github = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        github.createContext("/latest", exchange -> {
            requests.incrementAndGet();
            byte[] bytes = "{\"tag_name\":\"release/v9.9.9\",\"html_url\":\"https://example.org/9.9.9\"}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        github.start();
    }

    @AfterEach
    void close() {
        if (app != null) {
            app.close();
        }
        github.stop(0);
    }

    private AppBackend app() {
        Path file = tmp.resolve("update-check");
        URI uri = URI.create("http://127.0.0.1:" + github.getAddress().getPort() + "/latest");
        Updates updates =
                new Updates(new UpdateSetting(List.of(file), file), new UpdateCheck(uri, Duration.ofSeconds(5)));
        app = AppBackend.start(
                UpdateHandlerTest::server, new AppBackend.Services(History.inMemory()).withUpdates(updates));
        app.listen(new NotificationSink() {
            @Override
            public <P> void notify(RpcNotification<P> notification, P params) {
                if (notification.equals(AppNotifications.UPDATE_FOUND)) {
                    found.add((UpdateFound) params);
                }
            }
        });
        return app;
    }

    /** A server that knows its version alone. */
    @SuppressWarnings("unchecked")
    private static <P, R> CompletableFuture<R> server(RpcMethod<P, R> method, P params) {
        if (method.equals(Methods.VERSION)) {
            return CompletableFuture.completedFuture(
                    (R) new VersionResult("leia", "1.2.2", "abc", "now", new JavaRuntime("25", "x", "y")));
        }
        return CompletableFuture.failedFuture(new AssertionError("No server call: " + method.name()));
    }

    private void awaitFound() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (found.isEmpty() && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertThat(found).hasSize(1);
    }

    private static <R> R get(CompletableFuture<R> future) throws Exception {
        return future.get(10, TimeUnit.SECONDS);
    }

    @Test
    void unsetChecksNothing() throws Exception {
        UpdateCheckResult result = get(app().call(AppMethods.GET_UPDATE_CHECK, new GetUpdateCheckParams()));

        assertThat(result).isEqualTo(new UpdateCheckResult(UpdateCheckChoice.UNSET, true, (UpdateInfo) null));
        Thread.sleep(200);
        assertThat(requests).hasValue(0);
    }

    @Test
    void turnedOnItChecksOnceAndTellsOnce() throws Exception {
        AppBackend app = app();

        UpdateCheckResult on = get(app.call(AppMethods.SET_UPDATE_CHECK, new SetUpdateCheckParams(true)));
        assertThat(on.choice()).isEqualTo(UpdateCheckChoice.ON);
        awaitFound();
        get(app.call(AppMethods.SET_UPDATE_CHECK, new SetUpdateCheckParams(true)));

        UpdateCheckResult result = get(app.call(AppMethods.GET_UPDATE_CHECK, new GetUpdateCheckParams()));
        assertThat(result.newer()).contains(new UpdateInfo("9.9.9", "https://example.org/9.9.9"));
        Thread.sleep(200);
        assertThat(requests).hasValue(1);
        assertThat(found).containsExactly(new UpdateFound(new UpdateInfo("9.9.9", "https://example.org/9.9.9")));
        assertThat(Files.readString(tmp.resolve("update-check"))).isEqualTo("yes\n");
    }

    @Test
    void onAtStartChecksAtStart() throws Exception {
        Files.writeString(tmp.resolve("update-check"), "yes\n");

        app();

        awaitFound();
        assertThat(requests).hasValue(1);
    }

    @Test
    void offChecksNothingAndSavesNo() throws Exception {
        Files.writeString(tmp.resolve("update-check"), "no\n");
        AppBackend app = app();

        UpdateCheckResult off = get(app.call(AppMethods.SET_UPDATE_CHECK, new SetUpdateCheckParams(false)));

        assertThat(off.choice()).isEqualTo(UpdateCheckChoice.OFF);
        assertThat(Files.readString(tmp.resolve("update-check"))).isEqualTo("no\n");
        Thread.sleep(200);
        assertThat(requests).hasValue(0);
        assertThat(found).isEmpty();
    }
}
