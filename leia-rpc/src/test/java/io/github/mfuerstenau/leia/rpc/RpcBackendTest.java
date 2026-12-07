package io.github.mfuerstenau.leia.rpc;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.app.AppBackend;
import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.i18n.LanguageStore;
import io.github.mfuerstenau.leia.i18n.ConfigFolder;
import io.github.mfuerstenau.leia.i18n.Origin;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.server.LeiaBackend;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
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
        app = AppBackend.start(
                server,
                new AppBackend.Services(History.load(tmp.resolve("history")))
                        .withLanguages(new LanguageStore(
                                List.of(new ConfigFolder(tmp.resolve("config"), Origin.USER)),
                                List.of(tmp.resolve("config/language")),
                                tmp.resolve("config/language"))));
        RpcServer server = new RpcServer(app);
        app.listen(server);
        rpc = new RpcClient(server);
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
    void scansTheOverviewAndHearsOfItsProgress() throws Exception {
        open();
        JsonNode started = result("startOverview", "{\"topN\":5}");
        long session = started.path("session").asLong();
        List<String> fields = StreamSupport.stream(started.path("rows").spliterator(), false)
                .filter(row -> row.path("needsScan").asBoolean())
                .map(row -> started.path("stats")
                        .path("fields")
                        .get(row.path("field").asInt())
                        .path("name")
                        .asString())
                .toList();

        JsonNode view = result(
                "scanOverviewFields",
                "{\"session\":" + session + ",\"fields\":" + Wire.MAPPER.writeValueAsString(fields) + "}");
        // A frontend fetches the view on each notification that is newer than the view it has.
        while (view.path("busy").asBoolean()) {
            JsonNode message = rpc.next();
            if (message.has("id")) {
                continue;
            }
            assertThat(message.path("method").asString()).isEqualTo("sessionChanged");
            assertThat(message.path("params").path("session").asLong()).isEqualTo(session);
            if (message.path("params").path("version").asLong()
                    > view.path("version").asLong()) {
                view = result("getOverview", "{\"session\":" + session + "}");
            }
        }

        assertThat(view.has("totalTerms")).as(view.toString()).isTrue();
        assertThat(view.path("topTerms").path("terms").size()).isBetween(1, 5);
        assertThat(result("closeSession", "{\"session\":" + session + "}")
                        .path("closed")
                        .asBoolean())
                .isTrue();
        assertThat(rpc.error(++ids, "getOverview", "{\"session\":" + session + "}")
                        .path("data")
                        .path("error")
                        .asString())
                .isEqualTo("SESSION_NOT_FOUND");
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
    void listsTheLanguagesWithTheUsersFilesAndSavesOne() throws Exception {
        Path french = tmp.resolve("config/locales/fr/language.ftl");
        Files.createDirectories(french.getParent());
        Files.writeString(french, "language-name = Français\n", StandardCharsets.UTF_8);

        JsonNode languages = result("getLanguages", "{}");

        assertThat(StreamSupport.stream(languages.path("languages").spliterator(), false)
                        .map(language -> language.path("code").asString() + " "
                                + language.path("nativeName").asString())
                        .toList())
                .containsExactly("de Deutsch", "en English", "fr Français");
        assertThat(languages.path("userFiles").get(0).path("text").asString()).isEqualTo("language-name = Français\n");
        assertThat(languages.path("userFiles").get(0).path("origin").asString()).isEqualTo("USER");
        assertThat(languages.has("saved")).as("none saved").isFalse();
        assertThat(languages.path("canSave").asBoolean()).isTrue();

        assertThat(result("setLanguage", "{\"code\":\"fr-CA\"}").path("saved").asString())
                .isEqualTo("fr");
        assertThat(result("setLanguage", "{}").has("saved")).isFalse();
        JsonNode refused = rpc.error(++ids, "setLanguage", "{\"code\":\"xx\"}");
        assertThat(refused.path("code").asInt()).isEqualTo(-32602);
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
