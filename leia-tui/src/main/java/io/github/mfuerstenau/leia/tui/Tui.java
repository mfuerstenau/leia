package io.github.mfuerstenau.leia.tui;

import dev.tamboui.terminal.KeyboardProtocol;
import dev.tamboui.tui.TuiConfig;
import dev.tamboui.tui.TuiRunner;
import io.github.mfuerstenau.leia.client.app.AppBackend;
import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.i18n.LanguageStore;
import io.github.mfuerstenau.leia.client.log.LeiaLog;
import io.github.mfuerstenau.leia.client.platform.DefaultJars;
import io.github.mfuerstenau.leia.client.platform.Platform;
import io.github.mfuerstenau.leia.client.platform.RuntimesDirs;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeService;
import io.github.mfuerstenau.leia.client.update.Updates;
import io.github.mfuerstenau.leia.i18n.BrokenFile;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LangChoice;
import io.github.mfuerstenau.leia.i18n.LocaleLoader;
import io.github.mfuerstenau.leia.i18n.Locales;
import io.github.mfuerstenau.leia.i18n.Tr;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.protocol.version.VersionResult;
import io.github.mfuerstenau.leia.tui.app.Action;
import io.github.mfuerstenau.leia.tui.app.App;
import io.github.mfuerstenau.leia.tui.app.Session;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.theme.Theme;
import io.github.mfuerstenau.leia.tui.theme.ThemeFile;
import io.github.mfuerstenau.leia.tui.theme.Themes;
import java.io.PrintStream;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The TUI (ADR 0034), as leia-app starts it once the backend runs (ADR 0126). Until the TUI takes
 * the terminal, problems go to stderr; after that, everything goes into {@code leia.log} (§7).
 *
 * <p>With {@code -Dleia.exitAfterFirstFrame=true} it quits as soon as the first frame is on
 * the screen and prints the startup times, so that they can be measured without a person.
 */
public final class Tui {

    private Tui() {}

    /**
     * The TUI's language, as {@code Main} chose it, and its translator (ADR 0155 §9).
     *
     * @param choice the language and what chose it
     * @param tr the translator into it
     * @param languages the languages that {@code N} on the start screen cycles, the user's among them
     * @param leftOut the language files left out, which the start screen names once (ADR 0155 §8)
     * @param store where the languages come from and {@code N} saves the one chosen
     */
    public record Language(
            LangChoice choice, Tr tr, List<Lang> languages, List<BrokenFile> leftOut, LanguageStore store) {

        public Language {
            languages = List.copyOf(languages);
            leftOut = List.copyOf(leftOut);
        }

        /** The language chosen among {@code locales}, the languages that {@code store} read. */
        public static Language of(LanguageStore store, Locales locales, LangChoice choice) {
            return new Language(choice, locales.tr(choice.lang()), locales.languages(), locales.broken(), store);
        }

        /** English, chosen by nothing, among the bundled languages, with nowhere to save another. */
        public static Language english() {
            return new Language(
                    new LangChoice(Lang.EN, LangChoice.Source.DEFAULT, null),
                    Words.englishTr(),
                    LocaleLoader.bundled().languages(),
                    List.of(),
                    LanguageStore.none());
        }
    }

    /**
     * What the TUI runs with.
     *
     * @param indexPath the index to open once the first frame is on the screen, if any
     * @param mode how to open it
     * @param directory the {@code Directory} the open prompt starts with
     * @param theme the theme of {@code --theme}, among {@code themes}
     * @param language the language chosen (ADR 0155 §9)
     * @param log the log, which the log window shows (ADR 0087)
     * @param runtimes the install of the window of {@code D}; null if leia doesn't run from {@code
     *     leia.jar} (ADR 0080)
     * @param started when leia started, for {@code leia.exitAfterFirstFrame}
     */
    public record Start(
            Platform platform,
            @Nullable String indexPath,
            OpenMode mode,
            DirectoryImpl directory,
            RuntimesDirs runtimesDirs,
            DefaultJars defaultJars,
            Themes themes,
            @Nullable Theme theme,
            Language language,
            Backend backend,
            LeiaLog.Opened log,
            @Nullable RuntimeService runtimes,
            Updates updates,
            Instant started) {}

    /** The bundled themes and the user's own of {@code platform}'s config folders (ADR 0096, ADR 0122). */
    public static Themes themes(Platform platform) {
        return Themes.bundled().withDirs(platform.themesDirs());
    }

    /**
     * Runs the TUI until the user quits.
     *
     * @return the exit status: 1 if something unexpected ended it
     */
    public static int run(Start start, PrintStream out, PrintStream err) throws Exception {
        selectBackend();
        return run(start, out, err, Boolean.getBoolean("leia.exitAfterFirstFrame"), TuiConfig.builder());
    }

    /**
     * The config of the TUI's terminal: the tick rate, the log for errors, and TamboUI's legacy
     * keyboard protocol. Since 0.7.0 TamboUI asks a terminal for the Kitty protocol by default
     * ({@code AUTO}); leia stays on the legacy one, so that the keys of ADR 0034 are as they were.
     */
    static TuiConfig config(TuiConfig.Builder terminal, PrintStream log) {
        return terminal.tickRate(Duration.ofMillis(100))
                .errorOutput(log)
                .keyboardProtocol(KeyboardProtocol.LEGACY)
                .build();
    }

    /**
     * Runs the TUI on the terminal of {@code terminal} until the user quits, or until the first frame
     * is on the screen if {@code exitAfterFirstFrame}.
     *
     * @param terminal the config to start from, such as with a test's backend
     */
    // It keeps the CLI's own streams (ADR 0088)
    @SuppressWarnings("java:S106")
    static int run(
            Start start, PrintStream out, PrintStream err, boolean exitAfterFirstFrame, TuiConfig.Builder terminal)
            throws Exception {
        Platform platform = start.platform();
        Backend backend = start.backend();
        PrintStream log = start.log().stream();
        VersionResult version = Session.version(backend);
        History history = History.of(platform);
        ThemeFile themeFile = new ThemeFile(
                platform.themeFile().or(platform::themeWriteFile).orElse(null),
                platform.themeWriteFile().orElse(null));
        Palette.use(themeFile.resolve(start.theme(), platform.env().apply("NO_COLOR"), start.themes()));
        App app = new App(version, platform.home())
                .withDefaultJars(start.defaultJars())
                .withThemes(start.themes(), themeFile)
                .withLanguage(
                        start.language().choice(),
                        start.language().tr(),
                        start.language().languages(),
                        start.language().leftOut())
                .withRuntimeFolders(start.runtimesDirs())
                .withLogFile(platform.logFile().orElse(null));
        app.runtimesLoaded(Session.runtimes(backend));
        // The client's methods, the screen sessions among them (ADR 0140), with the history, the
        // Directory that the open window starts with (ADR 0150) and the records that the log window
        // shows (ADR 0151); it closes before the backend, whose
        // calls it may wait for. Its close cancels a download that runs, and waits for it to leave no
        // unfinished file (ADR 0080, ADR 0148).
        try (AppBackend client = AppBackend.start(
                backend,
                new AppBackend.Services(history, start.runtimes(), start.directory())
                        .withLog(start.log().buffer())
                        .withLanguages(start.language().store())
                        .withUpdates(start.updates()))) {
            return run(start, out, err, exitAfterFirstFrame, terminal, app, client, log);
        }
    }

    // It keeps the CLI's own streams (ADR 0088)
    @SuppressWarnings({"java:S106", "java:S107"})
    private static int run(
            Start start,
            PrintStream out,
            PrintStream err,
            boolean exitAfterFirstFrame,
            TuiConfig.Builder terminal,
            App app,
            AppBackend client,
            PrintStream log)
            throws Exception {
        Session session = new Session(app, client);
        // The first frame shows the path being opened.
        String indexPath = start.indexPath();
        Action open = indexPath == null ? null : app.openPath(indexPath, start.mode());
        PrintStream stdout = System.out;
        PrintStream stderr = System.err;
        Instant[] firstFrame = new Instant[1];
        Instant terminalReady;
        TuiConfig config = config(terminal, log);
        try (TuiRunner runner = TuiRunner.create(config)) {
            terminalReady = Instant.now();
            session.listen(runner);
            // The terminal has its own streams now; anything else that prints goes to the log
            // instead of over the screen (ADR 0034 §7).
            System.setOut(log);
            System.setErr(log);
            // Runs right after the first frame is drawn and flushed.
            runner.runLater(() -> {
                firstFrame[0] = Instant.now();
                if (exitAfterFirstFrame) {
                    runner.quit();
                    return;
                }
                // The analysis screen needs no index, and its session outlives each (ADR 0144).
                runner.dispatch(new Session.Reply(started -> Optional.of(started.startAnalysis())));
                // Asks once whether to look for a newer release at start (ADR 0171).
                runner.dispatch(Session.perform(new Action.LoadUpdateCheck()));
                if (open != null) {
                    runner.dispatch(Session.perform(open));
                }
            });
            runner.run(session::handle, session::render);
        } finally {
            System.setOut(stdout);
            System.setErr(stderr);
        }
        if (exitAfterFirstFrame) {
            out.printf(
                    "terminal ready %d ms, first frame %d ms%n",
                    Duration.between(start.started(), terminalReady).toMillis(),
                    firstFrame[0] == null
                            ? -1
                            : Duration.between(start.started(), firstFrame[0]).toMillis());
        }
        Optional<Throwable> failure = session.failure();
        if (failure.isPresent()) {
            err.println("leia: internal error: " + failure.get() + " (see leia.log)");
            return 1;
        }
        return 0;
    }

    /**
     * Panama, and JLine if Panama can't create a terminal (ADR 0034 §1). TamboUI tries the providers
     * of a comma-separated {@code tamboui.backend} in order. An explicit {@code -Dtamboui.backend}
     * or {@code TAMBOUI_BACKEND} still wins.
     */
    static void selectBackend() {
        String property = System.getProperty("tamboui.backend");
        String env = System.getenv("TAMBOUI_BACKEND");
        if ((property == null || property.isEmpty()) && (env == null || env.isEmpty())) {
            System.setProperty("tamboui.backend", "panama,jline3");
        }
    }
}
