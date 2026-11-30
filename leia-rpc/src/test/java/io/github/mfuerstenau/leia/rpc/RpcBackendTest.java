package io.github.mfuerstenau.leia.rpc;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.app.AppBackend;
import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.server.LeiaBackend;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;

/**
 * {@code leia --rpc} over the demo index (docs/demo-index.md), through a real backend and the
 * client's methods, as a frontend in another process speaks to it (ADR 0137, ADR 0138).
 */
@Timeout(60)
class RpcBackendTest {

    private static LeiaBackend server;
    private static String demo;

    @TempDir
    Path tmp;

    private AppBackend app;
    private RpcClient rpc;
    private int ids;

    @BeforeAll
    static void startServer() throws Exception {
        server = LeiaBackend.start(null, List.of());
        demo = Path.of(System.getProperty("leia.test.index.demo"))
                .toAbsolutePath()
                .normalize()
                .toString();
    }

    @AfterAll
    static void closeServer() {
        server.close();
    }

    @BeforeEach
    void serve() throws Exception {
        app = AppBackend.start(server, new AppBackend.Services(History.load(tmp.resolve("history"))));
        rpc = new RpcClient(new RpcServer(app));
    }

    @AfterEach
    void end() throws Exception {
        rpc.close();
        app.close();
    }

    /** Sends a request, its params on one line, that must succeed, and returns its result. */
    private JsonNode result(String method, String params) throws Exception {
        return rpc.result(++ids, method, Wire.MAPPER.readTree(params).toString());
    }

    private JsonNode open() throws Exception {
        return result("openIndex", "{\"path\":" + Wire.MAPPER.writeValueAsString(demo) + "}");
    }

    /** Polls {@code method} for {@code jobId} until {@code done}. */
    private JsonNode poll(String method, long jobId, Predicate<JsonNode> done) throws Exception {
        while (true) {
            JsonNode result = result(method, "{\"jobId\":" + jobId + "}");
            if (done.test(result)) {
                return result;
            }
            Thread.sleep(10);
        }
    }

    @Test
    void opensTheIndexAndReadsADocument() throws Exception {
        JsonNode version = result("version", "{}");
        JsonNode opened = open();
        JsonNode stats = result("getIndexStats", "{}");
        JsonNode document = result("getDocument", "{\"docId\":1}");

        assertThat(version.path("version").asString()).isNotEmpty();
        assertThat(opened.path("features").isArray()).isTrue();
        assertThat(stats.path("numDocs").asLong()).isPositive();
        assertThat(StreamSupport.stream(document.path("fields").spliterator(), false)
                        .map(field -> field.path("name").asString())
                        .toList())
                .contains("id", "title");
    }

    @Test
    void discoversTheMethodsWithLeiasVersion() throws Exception {
        JsonNode version = result("version", "{}");
        JsonNode document = result("rpc.discover", "{}");

        assertThat(document.path("info").path("version")).isEqualTo(version.path("version"));
        assertThat(document.path("methods").size()).isEqualTo(Methods.ALL.size() + AppMethods.ALL.size());
    }

    @Test
    void runsAServersJobToItsEnd() throws Exception {
        open();
        JsonNode started = result("startSearch", """
                {"query": {"term": {"field": "title", "term": {"value": "lamp", "binary": false}}},
                 "similarity": {"bm25": {"k1": 1.2, "b": 0.75}},
                 "sort": [], "offset": 0, "limit": 5, "exactTotalHits": true}""");
        long jobId = started.path("jobId").asLong();

        JsonNode done = poll("getSearch", jobId, result -> result.has("results"));

        assertThat(jobId).isPositive();
        assertThat(done.path("results").path("totalHits").asLong()).isPositive();
        assertThat(done.path("results").path("hits").get(0).path("score").isNumber())
                .isTrue();
    }

    @Test
    void runsAClientsJobToItsEnd() throws Exception {
        open();
        JsonNode started = result("startDocumentExport", "{\"docId\":1,\"indexedTerms\":false,\"overwrite\":false}");
        long jobId = started.path("jobId").asLong();

        JsonNode done = poll(
                "getDocumentExport",
                jobId,
                result -> result.path("state").asString().equals("DONE"));

        assertThat(jobId).isNegative();
        assertThat(Wire.MAPPER
                        .readTree(done.path("text").asString())
                        .path("fields")
                        .isArray())
                .isTrue();
    }

    @Test
    void aClientsMethodRightAfterAServersFindsItDone() throws Exception {
        // Neither waits for the other's answer, as a frontend that pipelines its requests.
        rpc.sendRequest(1, "openIndex", "{\"path\":" + Wire.MAPPER.writeValueAsString(demo) + "}");
        rpc.sendRequest(2, "startDocumentExport", "{\"docId\":1,\"indexedTerms\":false,\"overwrite\":false}");
        ids = 2;

        JsonNode started = rpc.answer(2);

        assertThat(started.path("result").path("jobId").asLong())
                .as(started.toString())
                .isNegative();
    }

    @Test
    void cancelsAClientsJobByTheSignOfItsId() throws Exception {
        assertThat(result("cancelJob", "{\"jobId\":-99}").path("cancelled").asBoolean())
                .isFalse();
        assertThat(result("cancelJob", "{\"jobId\":99}").path("cancelled").asBoolean())
                .isFalse();
    }

    @Test
    void keepsTheHistory() throws Exception {
        result("addHistory", "{\"path\":\"/data/one\"}");
        JsonNode history = result("addHistory", "{\"path\":\"/data/two\"}");

        assertThat(result("getHistory", "{}")).isEqualTo(history);
        assertThat(history.path("paths").get(0).asString()).isEqualTo("/data/two");
    }

    @Test
    void formatsValues() throws Exception {
        JsonNode formatted = result(
                "formatValues", "{\"numbers\":[{\"number\":42,\"encoding\":\"LONG\"}],\"points\":[],\"infer\":[]}");

        assertThat(formatted.path("numbers").get(0).asString()).isEqualTo("42");
    }

    @Test
    void answersAnExpectedFailureWithItsCode() throws Exception {
        result("closeIndex", "{}");
        JsonNode error = rpc.error(++ids, "getIndexStats", "{}");

        assertThat(error.path("code").asInt()).isEqualTo(-32004);
        assertThat(error.path("data").path("error").asString()).isEqualTo("NO_INDEX_OPEN");
    }
}
