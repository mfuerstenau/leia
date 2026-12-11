package io.github.mfuerstenau.leia.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.app.AppBackend;
import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.i18n.LanguageStore;
import io.github.mfuerstenau.leia.client.platform.Platform;
import io.github.mfuerstenau.leia.i18n.BrokenFile;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LangChoice;
import io.github.mfuerstenau.leia.i18n.Locales;
import io.github.mfuerstenau.leia.i18n.Origin;
import io.github.mfuerstenau.leia.i18n.Reason;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.i18n.BrokenLocaleFile;
import io.github.mfuerstenau.leia.protocol.app.i18n.GetLanguagesParams;
import io.github.mfuerstenau.leia.protocol.app.i18n.GetLanguagesResult;
import io.github.mfuerstenau.leia.protocol.app.i18n.LanguageInfo;
import io.github.mfuerstenau.leia.protocol.app.i18n.LocaleOrigin;
import io.github.mfuerstenau.leia.protocol.app.i18n.LocaleProblem;
import io.github.mfuerstenau.leia.protocol.app.i18n.UserLocaleFile;
import io.github.mfuerstenau.leia.tui.Tui;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.LogManager;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** What leia does before the TUI takes the terminal. A test that gets to the TUI times out. */
@Timeout(30)
class MainTest {

    @TempDir
    Path tmp;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();
    private Path configDir;
    private Path logFile;
    private Platform platform;

    @BeforeEach
    void platform() {
        configDir = tmp.resolve("config");
        logFile = tmp.resolve("state/leia/leia.log");
        platform = new Platform(
                Map.of("XDG_STATE_HOME", tmp.resolve("state").toString(), "XDG_CONFIG_HOME", configDir.toString())::get,
                null,
                false,
                null);
    }

    @AfterEach
    void resetLogging() {
        LogManager.getLogManager().reset();
    }

    @Test
    void reportsAWrongCommandLine() throws Exception {
        assertThat(run("--frobnicate")).isEqualTo(2);

        assertThat(err()).contains("leia: unknown option '--frobnicate'", Cli.USAGE, "--help");
        assertThat(out()).isEmpty();
    }

    @Test
    void printsHelp() throws Exception {
        assertThat(run("--help", "--frobnicate-is-not-reached")).isEqualTo(2);
        assertThat(run("--help")).isZero();

        assertThat(out()).isEqualTo(Cli.HELP_TEXT);
    }

    @Test
    void printsTheVersionOfLeiaAndJava() throws Exception {
        assertThat(run("--version", "--jar", "missing.jar")).isZero();

        assertThat(out().lines())
                .satisfiesExactly(
                        leia -> assertThat(leia).matches("leia \\S+ \\(\\S+, \\S+\\)"),
                        java -> assertThat(java).startsWith("Java " + Runtime.version() + " ("));
        assertThat(err()).isEmpty();
        // Not into the log, which keeps the last session's.
        assertThat(logFile).doesNotExist();
    }

    @Test
    void refusesTheDownloadWithABadLineInTheMirrorsFile() throws Exception {
        Files.createDirectories(configDir.resolve("leia"));
        Files.writeString(configDir.resolve("leia/mirrors"), "# ours\nhttp://maven.example.com/\n");

        assertThat(run("--download-runtimes", "--runtime", "lucene9")).isEqualTo(2);

        assertThat(err())
                .contains(
                        "leia: " + configDir.resolve("leia/mirrors") + ", line 2: 'http://maven.example.com/' is http");
    }

    @Test
    void downloadsTheRuntimesOnlyFromLeiaJar() throws Exception {
        assertThat(run("--download-runtimes", "--runtime", "lucene9")).isEqualTo(1);

        assertThat(err())
                .contains("leia: --download-runtimes installs into the folder runtimes, which leia has only when it");
        assertThat(logFile).doesNotExist();
    }

    @Test
    void downloadsOnlyTheRuntimesNamed() throws Exception {
        Path leiaJar = Files.writeString(tmp.resolve("leia.jar"), "");
        platform = new Platform(platform.env(), null, false, leiaJar);

        assertThat(run("--download-runtimes")).isEqualTo(2);

        assertThat(err())
                .contains(
                        "leia: --download-runtimes needs --runtime <FOLDER>; to choose runtimes, start leia and press D"
                                + " on its start screen");
        assertThat(tmp.resolve("runtimes")).doesNotExist();
        assertThat(logFile).doesNotExist();
    }

    @Test
    void refusesTheDownloadWithAnIndexPath() throws Exception {
        assertThat(run("--download-runtimes", "/data/index")).isEqualTo(2);

        assertThat(err()).contains("--download-runtimes takes no INDEX_PATH");
    }

    @Test
    void refusesYes() throws Exception {
        assertThat(run("--download-runtimes", "--runtime", "lucene9", "--yes")).isEqualTo(2);

        assertThat(err()).contains("leia: unknown option '--yes'");
    }

    @Test
    void reportsAnUnknownTheme() throws Exception {
        assertThat(run("--theme", "bogus")).isEqualTo(2);

        assertThat(err())
                .contains(
                        "leia: invalid value 'bogus' for --theme <THEME>: possible values are dark, light, mono, nord, nord-aurora, solarized-dark, solarized-light, acronym",
                        Cli.USAGE);
        assertThat(out()).isEmpty();
    }

    @Test
    void namesTheUsersThemesAmongThePossibleValues() throws Exception {
        Path themes = Files.createDirectories(configDir.resolve("leia/themes"));
        Files.writeString(themes.resolve("broken.theme"), "base = none\n");
        try (var nord = Main.class.getResourceAsStream("/io/github/mfuerstenau/leia/tui/theme/nord.theme")) {
            Files.copy(nord, themes.resolve("solar.theme"));
        }

        assertThat(run("--theme", "bogus")).isEqualTo(2);

        assertThat(err())
                .contains(
                        "possible values are dark, light, mono, nord, nord-aurora, solarized-dark, solarized-light, acronym, solar"
                                + System.lineSeparator());
        // A broken theme goes to the log, not the terminal.
        assertThat(err()).doesNotContain("broken");
        assertThat(Files.readString(logFile)).contains("broken.theme: missing error");
    }

    @Test
    void saysWhyAThemeNamedByThemeWasLeftOut() throws Exception {
        Path themes = Files.createDirectories(configDir.resolve("leia/themes"));
        Files.writeString(themes.resolve("broken.theme"), "base = none\n");

        assertThat(run("--theme", "broken")).isEqualTo(2);

        assertThat(err()).contains("leia: theme broken left out: ").contains("broken.theme: missing error");
        assertThat(err()).doesNotContain("possible values");
    }

    @Test
    void saysWhyALanguageNamedByLangWasLeftOut() throws Exception {
        Path fr = Files.createDirectories(configDir.resolve("leia/locales/fr"));
        Files.writeString(fr.resolve("common.ftl"), "common-ok = OK\ncommon-n = { NUMBER($n) }\n");

        assertThat(run("--lang", "fr-CA")).isEqualTo(2);

        assertThat(err())
                .contains("leia: language fr-CA left out: " + fr.resolve("common.ftl") + ":2: FUNCTION", Cli.USAGE);
        assertThat(out()).isEmpty();
    }

    @Test
    void rpcModeIgnoresTheLanguage() throws Exception {
        Path fr = Files.createDirectories(configDir.resolve("leia/locales/fr"));
        Files.writeString(fr.resolve("common.ftl"), "common-n = { NUMBER($n) }\n");

        assertThat(runMcpUntilStdinEnds("--rpc", "--lang", "fr")).isZero();

        assertThat(err()).isEmpty();
    }

    @Test
    void theLanguageOfLangThenLeiaLangThenTheSavedOne() throws Exception {
        Files.createDirectories(configDir.resolve("leia"));
        Files.writeString(configDir.resolve("leia/language"), "de\n");
        LanguageStore store = LanguageStore.of(platform);
        Locales locales = store.locales();
        Platform withEnv = new Platform(
                Map.of("XDG_CONFIG_HOME", configDir.toString(), "LEIA_LANG", "en-GB")::get, null, false, null);

        assertThat(Main.language(Cli.parse("--lang", "de-AT"), withEnv, locales, store))
                .isEqualTo(new LangChoice(new Lang("de"), LangChoice.Source.FLAG, null));
        assertThat(Main.language(Cli.parse(), withEnv, locales, store))
                .isEqualTo(new LangChoice(Lang.EN, LangChoice.Source.ENV, null));
        assertThat(Main.language(Cli.parse(), platform, locales, store))
                .isEqualTo(new LangChoice(new Lang("de"), LangChoice.Source.SAVED, null));
        assertThat(Main.language(Cli.parse("--lang", "xx"), platform, locales, store))
                .isEqualTo(new LangChoice(Lang.EN, LangChoice.Source.FLAG, "xx"));
    }

    @Test
    void writesTheTemplateOfALanguageOfTheUsersOwn() throws Exception {
        assertThat(run("--write-language", "fr", "--lang", "de")).isZero();

        Path fr = configDir.resolve("leia/locales/fr");
        assertThat(out()).contains("Wrote 6 files to " + fr, "common.ftl", "language.ftl", "tui.ftl", "--lang fr");
        assertThat(err()).isEmpty();
        assertThat(fr.resolve("language.ftl")).content().contains("language-name = fr\n");
        assertThat(fr.resolve("tui.ftl")).content().contains("tui-key-quit = quit\n");
    }

    @Test
    void refusesTheTemplateOfABundledLanguageOrABadCodeOrAFolderWithFiles() throws Exception {
        assertThat(run("--write-language", "de")).isEqualTo(2);
        assertThat(err()).contains("leia: --write-language de: de is one of leia's own languages", "only the messages");
        err.reset();

        assertThat(run("--write-language", "fr-CA")).isEqualTo(2);
        assertThat(err()).contains("leia: --write-language fr-CA: not a language code", Cli.USAGE);
        err.reset();

        assertThat(run("--write-language", "fr")).isZero();
        assertThat(run("--write-language", "fr")).isEqualTo(2);
        assertThat(err())
                .contains("leia: --write-language fr: " + configDir.resolve("leia/locales/fr") + " holds .ftl files");
        assertThat(configDir.resolve("leia/locales")).isDirectoryContaining(path -> path.endsWith("fr"));
    }

    @Test
    void failsWithoutAConfigFolderToWriteTheTemplateInto() throws Exception {
        Path file = Files.writeString(tmp.resolve("blocked"), "");
        platform = new Platform(Map.of("XDG_CONFIG_HOME", file.resolve("x").toString())::get, null, false, null);

        assertThat(run("--write-language", "fr")).isEqualTo(1);
        assertThat(err()).contains("leia: --write-language fr: no config folder can be written");
    }

    /**
     * A user's language from its template to the TUI (ADR 0155 §8): written, translated in part,
     * chosen with {@code --lang}, seen by {@code getLanguages}, with a German message of the user's
     * and a file left out.
     */
    @Test
    void aUsersLanguageFromItsTemplateToTheTui() throws Exception {
        platform = new Platform(
                Map.of(
                        "XDG_STATE_HOME", tmp.resolve("state").toString(),
                        "XDG_CONFIG_HOME", configDir.toString(),
                        "XDG_CONFIG_DIRS", tmp.resolve("etc").toString())::get,
                null,
                false,
                null);
        assertThat(run("--write-language", "fr")).isZero();
        Path fr = configDir.resolve("leia/locales/fr");
        replace(fr.resolve("language.ftl"), "language-name = fr", "language-name = Français");
        replace(fr.resolve("tui.ftl"), "tui-key-quit = quit", "tui-key-quit = quitter");
        Path broken = Files.writeString(fr.resolve("broken.ftl"), "tui-key-open = { NUMBER($n) }\n");
        Path mine =
                Files.createDirectories(configDir.resolve("leia/locales/de")).resolve("mine.ftl");
        Files.writeString(mine, "tui-key-quit = schließen\n");

        LanguageStore store = LanguageStore.of(platform);
        Locales locales = store.locales();
        LangChoice choice = Main.language(Cli.parse("--lang", "fr-CA"), platform, locales, store);
        Tui.Language language = Tui.Language.of(store, locales, choice);

        assertThat(choice).isEqualTo(new LangChoice(new Lang("fr"), LangChoice.Source.FLAG, null));
        assertThat(language.tr().t("tui-key-quit")).isEqualTo("quitter");
        assertThat(language.tr().t("tui-key-open")).isEqualTo("open");
        assertThat(language.tr().languageName()).isEqualTo("Français");
        assertThat(language.tr().withLang(new Lang("de")).t("tui-key-quit")).isEqualTo("schließen");
        assertThat(language.tr().withLang(new Lang("de")).t("tui-key-open")).isEqualTo("öffnen");
        assertThat(language.languages()).containsExactly(new Lang("de"), Lang.EN, new Lang("fr"));
        assertThat(language.leftOut())
                .containsExactly(new BrokenFile(broken.toString(), "fr", Origin.USER, 1, Reason.FUNCTION));

        try (AppBackend app = AppBackend.start(
                MainTest::noServer, new AppBackend.Services(History.inMemory()).withLanguages(store))) {
            GetLanguagesResult result =
                    app.call(AppMethods.GET_LANGUAGES, new GetLanguagesParams()).get(10, TimeUnit.SECONDS);
            assertThat(result.languages())
                    .containsExactly(
                            new LanguageInfo("de", "Deutsch", List.of(LocaleOrigin.USER, LocaleOrigin.BUNDLED)),
                            new LanguageInfo("en", "English", List.of(LocaleOrigin.BUNDLED)),
                            new LanguageInfo("fr", "Français", List.of(LocaleOrigin.USER)));
            assertThat(result.userFiles())
                    .extracting(UserLocaleFile::path)
                    .contains(mine.toString(), fr.resolve("tui.ftl").toString());
            assertThat(result.broken())
                    .containsExactly(new BrokenLocaleFile(
                            broken.toString(), "fr", LocaleOrigin.USER, OptionalInt.of(1), LocaleProblem.FUNCTION));
        }
    }

    /** No server: the languages are the client's alone. */
    private static <P, R> CompletableFuture<R> noServer(RpcMethod<P, R> method, P params) {
        return CompletableFuture.failedFuture(new AssertionError("No server call: " + method.name()));
    }

    private static void replace(Path file, String from, String to) throws Exception {
        String text = Files.readString(file);
        assertThat(text).contains(from);
        Files.writeString(file, text.replace(from, to));
    }

    @Test
    void reportsAJarThatDoesNotExist() throws Exception {
        Path missing = tmp.resolve("missing.jar");

        assertThat(run("--jar", missing.toString())).isEqualTo(1);

        assertThat(err()).isEqualTo("leia: --jar " + missing + ": no such jar or directory" + System.lineSeparator());
    }

    @Test
    void reportsAServerThatIsNoInstallation() throws Exception {
        Path missing = tmp.resolve("elasticsearch");

        assertThat(run("--server", missing.toString())).isEqualTo(1);
        assertThat(err()).isEqualTo("leia: --server " + missing + ": no such directory" + System.lineSeparator());

        Path empty = Files.createDirectories(missing);
        err.reset();
        assertThat(run("--server", empty.toString())).isEqualTo(1);
        assertThat(err()).startsWith("leia: --server " + empty + ": no lucene-core jar in " + empty.resolve("lib"));
    }

    @Test
    void reportsAServerWhoseLuceneLeiaDoesntRead() throws Exception {
        Path lib = Files.createDirectories(tmp.resolve("elasticsearch-7/lib"));
        Files.createFile(lib.resolve("lucene-core-8.11.4.jar"));

        assertThat(run("--server", lib.getParent().toString())).isEqualTo(1);

        assertThat(err())
                .startsWith(
                        "leia: Cannot read with the server " + lib.getParent() + ": its Lucene is 8.11.4; leia reads"
                                + " the indexes of Elasticsearch 8 and 9 and OpenSearch 2 and 3");
    }

    @Test
    void reportsJarsThatCantBeLoaded() throws Exception {
        Path notAJar = Files.writeString(tmp.resolve("notes.txt"), "no jar");

        assertThat(run("--jar", notAJar.toString())).isEqualTo(1);

        assertThat(err()).startsWith("leia: Cannot load the jars: ").doesNotContain("--no-default-jars");
        assertThat(Files.readString(logFile)).contains("Cannot start");
    }

    @Test
    void namesTheDefaultFolderIfItsJarsCantBeLoaded() throws Exception {
        Path jarsDir = Files.createDirectories(configDir.resolve("leia/jars"));
        brokenJar(jarsDir.resolve("broken.jar"));

        assertThat(run()).isEqualTo(1);

        assertThat(err()).contains("leia: Cannot load the jars: ", jarsDir.toString(), "--no-default-jars");
    }

    @Test
    void reportsAnIndexPathThatMcpModeCantOpen() throws Exception {
        Path missing = tmp.resolve("missing");

        assertThat(run("--mcp", missing.toString())).isEqualTo(1);

        assertThat(err()).contains("leia: cannot open " + missing, "INDEX_NOT_FOUND");
        assertThat(out()).isEmpty();
    }

    @Test
    void refusesAnMcpRootThatIsntADirectory() throws Exception {
        Path missing = tmp.resolve("missing");

        assertThat(run("--mcp", "--mcp-root", missing.toString())).isEqualTo(1);

        assertThat(err()).contains("leia: --mcp-root " + missing + ": no such directory");
        assertThat(out()).isEmpty();
    }

    @Test
    void downloadsNowhereWithoutAFolderRuntimesCanBeWrittenTo() throws Exception {
        Path notAFolder = Files.writeString(tmp.resolve("not-a-folder"), "");
        Path leiaJar = Files.writeString(tmp.resolve("leia.jar"), "");
        platform = new Platform(
                Map.of(
                        "XDG_STATE_HOME", tmp.resolve("state").toString(),
                        "XDG_CONFIG_HOME", configDir.toString(),
                        "XDG_DATA_HOME", notAFolder.toString())::get,
                null,
                false,
                leiaJar);

        assertThat(run("--download-runtimes", "--runtime", "lucene9")).isEqualTo(1);

        assertThat(err()).contains("leia: --download-runtimes finds no runtimes folder it can write to: ");
    }

    @Test
    void acceptsAnMcpRootThatIsADirectory() throws Exception {
        Path root = Files.createDirectories(tmp.resolve("indexes"));

        assertThat(runMcpUntilStdinEnds("--mcp", "--mcp-root", root.toString())).isZero();

        assertThat(err()).isEmpty();
        assertThat(out()).isEmpty();
    }

    @Test
    void bringsLeiasOwnJarsInTheUsersRuntimesFolderInLineBeforeMcpMode() throws Exception {
        Path data = tmp.resolve("data");
        Files.createDirectories(data.resolve("leia/runtimes"));
        Path leiaJar = Files.writeString(tmp.resolve("leia.jar"), "");
        platform = new Platform(
                Map.of(
                        "XDG_STATE_HOME", tmp.resolve("state").toString(),
                        "XDG_CONFIG_HOME", configDir.toString(),
                        "XDG_DATA_HOME", data.toString())::get,
                null,
                false,
                leiaJar);

        assertThat(runMcpUntilStdinEnds("--mcp")).isZero();

        assertThat(err()).isEmpty();
    }

    @Test
    void speaksOnlyMcpOnStdoutAndEndsWithStdin() throws Exception {
        String initialize = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":"
                + "{\"protocolVersion\":\"2025-06-18\",\"capabilities\":{},"
                + "\"clientInfo\":{\"name\":\"test\",\"version\":\"0\"}}}\n"
                + "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}\n"
                + "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"ping\"}\n";

        int status = Main.run(
                new String[] {"--mcp"},
                new ByteArrayInputStream(initialize.getBytes(StandardCharsets.UTF_8)),
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8),
                platform);

        assertThat(status).isZero();
        assertThat(out().lines().toList())
                .hasSize(2)
                .allSatisfy(line -> assertThat(line).startsWith("{\"jsonrpc\":\"2.0\",\"id\":"))
                .satisfies(lines -> {
                    assertThat(lines.get(0)).contains("\"protocolVersion\":\"2025-06-18\"");
                    assertThat(lines.get(1)).isEqualTo("{\"jsonrpc\":\"2.0\",\"id\":2,\"result\":{}}");
                });
        assertThat(err()).isEmpty();
        assertThat(Files.readString(logFile)).contains("MCP mode", "stdin ended");
    }

    @Test
    void speaksOnlyJsonRpcOnStdoutAndEndsWithStdin() throws Exception {
        String requests = """
                {"jsonrpc":"2.0","id":1,"method":"version"}
                {"jsonrpc":"2.0","id":2,"method":"addHistory","params":{"path":"/data/index"}}
                {"jsonrpc":"2.0","id":3,"method":"getIndexStats"}
                """;

        int status = Main.run(
                new String[] {"--rpc"},
                new ByteArrayInputStream(requests.getBytes(StandardCharsets.UTF_8)),
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8),
                platform);

        assertThat(status).isZero();
        // Each answer when it's done, so not necessarily in the order of the requests.
        assertThat(out().lines().sorted().toList())
                .satisfiesExactly(
                        version ->
                                assertThat(version).startsWith("{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{\"name\":"),
                        history -> assertThat(history)
                                .isEqualTo("{\"jsonrpc\":\"2.0\",\"id\":2,\"result\":{\"paths\":[\"/data/index\"]}}"),
                        stats -> assertThat(stats)
                                .startsWith("{\"jsonrpc\":\"2.0\",\"id\":3,\"error\":{\"code\":-32004,"));
        assertThat(err()).isEmpty();
        assertThat(Files.readString(logFile)).contains("RPC mode", "stdin ended");
        // The history the TUI reads too.
        assertThat(Files.readString(tmp.resolve("state/leia/history"))).contains("/data/index");
    }

    @Test
    void refusesRpcModeWithAnIndexPath() throws Exception {
        assertThat(run("--rpc", tmp.toString())).isEqualTo(2);

        assertThat(err()).contains("--rpc takes no INDEX_PATH");
        assertThat(out()).isEmpty();
    }

    private int run(String... args) throws Exception {
        return Main.run(
                args,
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8),
                platform);
    }

    private int runMcpUntilStdinEnds(String... args) throws Exception {
        return Main.run(
                args,
                new ByteArrayInputStream(new byte[0]),
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8),
                platform);
    }

    /** A jar that names a factory that isn't in it. */
    private static void brokenJar(Path path) throws Exception {
        try (ZipOutputStream jar = new ZipOutputStream(Files.newOutputStream(path))) {
            jar.putNextEntry(new ZipEntry("META-INF/services/org.apache.lucene.analysis.TokenizerFactory"));
            jar.write("com.example.MissingTokenizerFactory\n".getBytes(StandardCharsets.UTF_8));
        }
    }

    private String out() {
        return out.toString(StandardCharsets.UTF_8);
    }

    private String err() {
        return err.toString(StandardCharsets.UTF_8);
    }
}
