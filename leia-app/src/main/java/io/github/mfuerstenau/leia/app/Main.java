package io.github.mfuerstenau.leia.app;

import io.github.mfuerstenau.leia.catalog.RuntimesDir;
import io.github.mfuerstenau.leia.client.app.AppBackend;
import io.github.mfuerstenau.leia.client.convert.ConsoleConvert;
import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.i18n.LanguageStore;
import io.github.mfuerstenau.leia.client.i18n.LanguageTemplate;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.log.LeiaLog;
import io.github.mfuerstenau.leia.client.platform.DefaultJars;
import io.github.mfuerstenau.leia.client.platform.Platform;
import io.github.mfuerstenau.leia.client.platform.RuntimesDirs;
import io.github.mfuerstenau.leia.client.runtimes.ConsoleChooser;
import io.github.mfuerstenau.leia.client.runtimes.LocalCaches;
import io.github.mfuerstenau.leia.client.runtimes.MirrorChooser;
import io.github.mfuerstenau.leia.client.runtimes.MirrorSettings;
import io.github.mfuerstenau.leia.client.runtimes.Mirrors;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeDownload;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeInstall;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeService;
import io.github.mfuerstenau.leia.client.update.Updates;
import io.github.mfuerstenau.leia.i18n.BrokenFile;
import io.github.mfuerstenau.leia.i18n.LangChoice;
import io.github.mfuerstenau.leia.i18n.Locales;
import io.github.mfuerstenau.leia.mcp.McpServer;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.protocol.version.JavaRuntime;
import io.github.mfuerstenau.leia.protocol.version.VersionParams;
import io.github.mfuerstenau.leia.protocol.version.VersionResult;
import io.github.mfuerstenau.leia.rpc.RpcServer;
import io.github.mfuerstenau.leia.server.LeiaBackend;
import io.github.mfuerstenau.leia.server.runtime.ServerRuntimes;
import io.github.mfuerstenau.leia.tui.Tui;
import io.github.mfuerstenau.leia.tui.theme.Theme;
import io.github.mfuerstenau.leia.tui.theme.Themes;
import java.io.BufferedReader;
import java.io.Console;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/**
 * Starts leia, after {@link Launcher} has checked the Java version: parses the command line, loads
 * the jars and servers into the backend and runs the TUI (ADR 0034), or with {@code --mcp} serves
 * the index to an MCP client on stdin and stdout (ADR 0100), or with {@code --rpc} leia's methods to
 * a frontend in another process (ADR 0138). Until the TUI takes the terminal, or the MCP or RPC loop
 * starts, problems go to stderr, and exit with a non-zero status; after that,
 * everything goes into {@code leia.log} (§7).
 *
 * <p>With {@code -Dleia.exitAfterFirstFrame=true} it quits as soon as the first frame is on
 * the screen and prints the startup times, so that they can be measured without a person.
 */
public final class Main {

    private static final Logger LOG = Logger.getLogger(Main.class.getName());

    private Main() {}

    // The CLI's own output (ADR 0088)
    @SuppressWarnings("java:S106")
    public static void main(String[] args) throws Exception {
        int status = run(args, System.in, System.out, System.err, Platform.current(Main.class));
        if (status != 0) {
            System.exit(status);
        }
    }

    /** As {@link #run(String[], InputStream, PrintStream, PrintStream, Platform)}, with an empty stdin. */
    static int run(String[] args, PrintStream out, PrintStream err, Platform platform) throws Exception {
        return run(args, InputStream.nullInputStream(), out, err, platform);
    }

    /**
     * Runs leia with the command line {@code args}.
     *
     * @param in stdin, which only MCP mode and RPC mode read (ADR 0100, ADR 0138)
     * @return the exit status: 0, 1 for a failure, 2 for a wrong command line
     */
    static int run(String[] args, InputStream in, PrintStream out, PrintStream err, Platform platform)
            throws Exception {
        // From the launcher, not ProcessHandle's start instant, which is off by hundreds of
        // milliseconds on WSL. The JVM's own start before the launcher (some 40 ms) is not in it.
        // Set by Launcher, which Main cannot see: it is in its own source set.
        String launcherStarted = System.getProperty("leia.launcher.started");
        Instant started =
                launcherStarted == null ? Instant.now() : Instant.ofEpochMilli(Long.parseLong(launcherStarted));
        Cli cli;
        try {
            cli = Cli.parse(args);
        } catch (Cli.UsageException e) {
            err.println("leia: " + e.getMessage());
            err.println(Cli.USAGE);
            err.println("For more information, try '--help'.");
            return 2;
        }
        if (cli.help()) {
            out.print(Cli.HELP_TEXT);
            return 0;
        }
        if (cli.version()) {
            return printVersion(out, err);
        }
        if (cli.downloadRuntimes()) {
            return downloadRuntimes(platform, cli, out, err);
        }
        String template = cli.writeLanguage();
        if (template != null) {
            return writeLanguage(platform, template, out, err);
        }
        for (Path jar : cli.jars()) {
            if (!Files.exists(jar)) {
                err.println("leia: --jar " + jar + ": no such jar or directory");
                return 1;
            }
        }
        for (Path server : cli.servers()) {
            if (!Files.isDirectory(server)) {
                err.println("leia: --server " + server + ": no such directory");
                return 1;
            }
            if (ServerRuntimes.lib(server).isEmpty()) {
                err.println("leia: --server " + server + ": no lucene-core jar in " + server.resolve("lib") + " or "
                        + server + "; give an Elasticsearch or OpenSearch installation, or its lib folder");
                return 1;
            }
        }
        // Real paths, which open_index compares the real path of an index with (ADR 0102).
        List<Path> mcpRoots = new ArrayList<>();
        for (Path root : cli.mcpRoots()) {
            if (!Files.isDirectory(root)) {
                err.println("leia: --mcp-root " + root + ": no such directory");
                return 1;
            }
            mcpRoots.add(root.toRealPath());
        }
        // The runtimes come first (ADR 0044, ADR 0073, ADR 0098); the default folder's jars come
        // after those of --jar, which win a clash of names (ADR 0024).
        RuntimesDirs runtimeFolders = new RuntimesDirs(
                platform.runtimesDirs().stream().map(RuntimesDir::path).toList());
        DefaultJars defaultJars = DefaultJars.find(platform.defaultJarsDir().orElse(null), cli.noDefaultJars());
        List<Path> jars = new ArrayList<>(cli.jars());
        defaultJars.loadedDir().ifPresent(jars::add);

        try (LeiaLog.Opened log = LeiaLog.toFile(platform.logFile().orElse(null))) {
            LOG.info(() -> "leia started with " + List.of(args));
            if (cli.mcp()) {
                return runMcp(cli, platform, defaultJars, jars, mcpRoots, log, in, out, err);
            }
            if (cli.rpc()) {
                return runRpc(cli, platform, defaultJars, jars, log, in, out, err);
            }
            Cli.Convert convert = cli.convert();
            if (convert != null) {
                return runConvert(cli, convert, platform, defaultJars, jars, out, err);
            }
            // In the log, which a broken theme of the user's goes to (ADR 0096).
            Themes themes = Tui.themes(platform);
            @Nullable Theme theme = null;
            String wanted = cli.theme();
            if (wanted != null) {
                Optional<Theme> found = themes.find(wanted);
                if (found.isEmpty()) {
                    Optional<String> refused = themes.leftOut().stream()
                            .filter(left -> left.id().equals(wanted))
                            .map(Themes.LeftOut::reason)
                            .findFirst();
                    err.println("leia: "
                            + (refused.isPresent()
                                    ? "theme " + wanted + " left out: " + refused.get()
                                    : Cli.unknownTheme(wanted, themes.ids()).getMessage()));
                    err.println(Cli.USAGE);
                    err.println("For more information, try '--help'.");
                    return 2;
                }
                theme = found.get();
            }
            // In the TUI alone: --mcp and --rpc take --lang and ignore it (ADR 0155 §9).
            LanguageStore languages = LanguageStore.of(platform);
            Locales locales = languages.locales();
            LangChoice language = language(cli, platform, locales, languages);
            List<BrokenFile> broken = language.broken(locales);
            if (language.source() == LangChoice.Source.FLAG && !broken.isEmpty()) {
                BrokenFile first = broken.getFirst();
                err.println("leia: language " + language.unknown() + " left out: " + first.path() + ":" + first.line()
                        + ": " + first.reason());
                err.println(Cli.USAGE);
                err.println("For more information, try '--help'.");
                return 2;
            }
            if (language.unknown() != null) {
                // The TUI says so on its start screen; stderr would be under its screen.
                LOG.warning(() -> "Language " + language.unknown() + " of " + language.source()
                        + " is no language's; English instead");
            }
            refreshOwnJars(platform);
            Optional<LeiaBackend> backend = startBackend(cli, platform, defaultJars, jars, err);
            if (backend.isEmpty()) {
                return 1;
            }
            try (LeiaBackend running = backend.get()) {
                return runTui(
                        cli,
                        platform,
                        runtimeFolders,
                        defaultJars,
                        themes,
                        theme,
                        Tui.Language.of(languages, locales, language),
                        running,
                        log,
                        out,
                        err,
                        started);
            }
        }
    }

    /**
     * {@code --write-language}: the template of a language of the user's own, English's files in
     * {@code locales/<code>/} of the config folder (ADR 0155 §8). Exit 2 for a code that takes none
     * or a folder that has files, 1 if nothing can be written.
     */
    private static int writeLanguage(Platform platform, String code, PrintStream out, PrintStream err) {
        String prefix = "leia: --write-language " + code + ": ";
        return switch (LanguageTemplate.write(platform.configWriteDir().orElse(null), code)) {
            case LanguageTemplate.Outcome.Written written -> {
                out.println("Wrote " + written.files().size() + " files to " + written.folder() + ":");
                out.println("  "
                        + String.join(
                                " ",
                                written.files().stream()
                                        .map(file -> String.valueOf(file.getFileName()))
                                        .toList()));
                out.println("Translate them, and set language-name and the plural rule in language.ftl;");
                out.println("then start leia with --lang " + code + ", or press N on its start screen.");
                yield 0;
            }
            case LanguageTemplate.Outcome.Refused refused ->
                switch (refused.problem()) {
                    case BAD_CODE -> {
                        err.println(prefix + "not a language code: 2 or 3 lower-case letters, such as fr");
                        err.println(Cli.USAGE);
                        err.println("For more information, try '--help'.");
                        yield 2;
                    }
                    case BUNDLED -> {
                        err.println(prefix + code + " is one of leia's own languages; to change some of its"
                                + " words, put a file with only the messages you change into locales/" + code
                                + " of the config folder");
                        yield 2;
                    }
                    case NOT_EMPTY -> {
                        err.println(prefix + refused.detail() + " holds .ftl files; leia leaves them as they are");
                        yield 2;
                    }
                    case NO_FOLDER -> {
                        err.println(prefix + "no config folder can be written");
                        yield 1;
                    }
                    case FAILED -> {
                        err.println(prefix + refused.detail());
                        yield 1;
                    }
                };
        };
    }

    /**
     * The TUI's language (ADR 0155 §9): {@code --lang}, then {@code LEIA_LANG}, then the one saved,
     * then English; an unknown code gives English and stops there.
     */
    static LangChoice language(Cli cli, Platform platform, Locales locales, LanguageStore store) {
        return LangChoice.resolve(
                locales,
                cli.lang(),
                platform.env().apply("LEIA_LANG"),
                store.saved().orElse(null));
    }

    /**
     * {@code --convert} (ADR 0134): writes a copy of {@code INDEX_PATH} with the runtime of {@code
     * --to}, printing the plan and the progress, and exits.
     *
     * @return the exit status: 0 once written, 2 for a copy that can't or mustn't be written there,
     *     1 for any other failure
     */
    private static int runConvert(
            Cli cli,
            Cli.Convert convert,
            Platform platform,
            DefaultJars defaultJars,
            List<Path> jars,
            PrintStream out,
            PrintStream err) {
        refreshOwnJars(platform);
        Optional<LeiaBackend> backend = startBackend(cli, platform, defaultJars, jars, err);
        if (backend.isEmpty()) {
            return 1;
        }
        try (LeiaBackend started = backend.get()) {
            return ConsoleConvert.run(
                    started,
                    new ConsoleConvert.Request(
                            Objects.requireNonNull(cli.indexPath()),
                            cli.directory(),
                            convert.target(),
                            convert.runtime(),
                            convert.segments(),
                            convert.norms(),
                            convert.docValues()),
                    out,
                    err);
        }
    }

    /**
     * Starts the backend with the runtimes, the jars and the servers; if that fails, says why on
     * {@code err}.
     */
    private static Optional<LeiaBackend> startBackend(
            Cli cli, Platform platform, DefaultJars defaultJars, List<Path> jars, PrintStream err) {
        try {
            return Optional.of(LeiaBackend.startWith(
                    platform.runtimesDirs(),
                    jars,
                    cli.servers(),
                    platform.cacheDir().orElse(null)));
        } catch (RpcException e) {
            LOG.log(Level.SEVERE, "Cannot start", e);
            err.println("leia: " + e.getMessage());
            defaultJars
                    .loadedDir()
                    .ifPresent(dir -> err.println("The jars of the default folder " + dir
                            + " are loaded too; --no-default-jars leaves them out."));
            return Optional.empty();
        }
    }

    /**
     * {@code --mcp} (ADR 0100): serves {@code cli}'s index path, if any, to an MCP client on {@code
     * in} and {@code out} until {@code in} ends. stdout carries the protocol only, so {@code
     * System.out} and {@code System.err} go into the log from here on, before anything is loaded;
     * {@code err} is the real stderr, for what fails before the loop starts.
     *
     * @return the exit status: 1 if the backend can't start or the index path can't be opened
     */
    // Separate parts of the start; it keeps the CLI's own streams (ADR 0088)
    @SuppressWarnings({"java:S106", "java:S107"})
    private static int runMcp(
            Cli cli,
            Platform platform,
            DefaultJars defaultJars,
            List<Path> jars,
            List<Path> mcpRoots,
            LeiaLog.Opened log,
            InputStream in,
            PrintStream out,
            PrintStream err)
            throws Exception {
        PrintStream stdout = System.out;
        PrintStream stderr = System.err;
        System.setOut(log.stream());
        System.setErr(log.stream());
        try {
            refreshOwnJars(platform);
            Optional<LeiaBackend> backend = startBackend(cli, platform, defaultJars, jars, err);
            if (backend.isEmpty()) {
                return 1;
            }
            try (LeiaBackend started = backend.get()) {
                VersionResult version =
                        started.call(Methods.VERSION, new VersionParams()).get();
                McpServer server =
                        new McpServer(started, version, cli.directory(), platform.home(), mcpRoots, cli.mcpPin());
                String path = cli.indexPath();
                if (path != null) {
                    try {
                        server.open(path);
                    } catch (RpcException e) {
                        LOG.log(Level.SEVERE, e, () -> "Cannot open " + path);
                        err.println("leia: cannot open " + path + ": " + e.getMessage() + " ("
                                + e.code().name() + ")");
                        return 1;
                    }
                }
                LOG.info("MCP mode: serving on stdin and stdout");
                return server.serve(in, out);
            }
        } finally {
            System.setOut(stdout);
            System.setErr(stderr);
        }
    }

    /**
     * {@code --rpc} (ADR 0138): serves every method of {@code Methods} and {@code AppMethods} on
     * {@code in} and {@code out}, through an {@link AppBackend} over the backend, with the history,
     * the runtimes' install and the log's last records the TUI has, until {@code in} ends. As in MCP mode, stdout carries
     * the protocol only, so {@code System.out} and {@code System.err} go into the log from here on;
     * {@code err} is the real stderr, for what fails before the loop starts.
     *
     * @return the exit status: 1 if the backend can't start
     */
    // Separate parts of the start; it keeps the CLI's own streams (ADR 0088)
    @SuppressWarnings({"java:S106", "java:S107"})
    private static int runRpc(
            Cli cli,
            Platform platform,
            DefaultJars defaultJars,
            List<Path> jars,
            LeiaLog.Opened log,
            InputStream in,
            PrintStream out,
            PrintStream err)
            throws InterruptedException {
        PrintStream stdout = System.out;
        PrintStream stderr = System.err;
        System.setOut(log.stream());
        System.setErr(log.stream());
        try {
            refreshOwnJars(platform);
            Optional<LeiaBackend> backend = startBackend(cli, platform, defaultJars, jars, err);
            if (backend.isEmpty()) {
                return 1;
            }
            // The client's thread stops before the backend's, whose calls it may wait for.
            try (LeiaBackend started = backend.get();
                    AppBackend app = AppBackend.start(
                            started,
                            new AppBackend.Services(History.of(platform), runtimeService(platform))
                                    .withLog(log.buffer())
                                    .withLanguages(LanguageStore.of(platform))
                                    // The frontend asks once whether to check (ADR 0171).
                                    .withUpdates(Updates.of(platform))
                                    // A frontend on another machine fetches its exports from here (ADR 0158).
                                    .withExports(platform.cacheDir()
                                            .map(dir -> dir.resolve("exports"))
                                            .orElse(null)))) {
                LOG.info("RPC mode: serving on stdin and stdout");
                RpcServer rpc = new RpcServer(app);
                // The screen sessions' notifications go out as JSON-RPC notifications (ADR 0140).
                app.listen(rpc);
                return rpc.serve(in, out);
            }
        } finally {
            System.setOut(stdout);
            System.setErr(stderr);
        }
    }

    /**
     * The runtimes' install of the window of {@code D} and of {@code leia --rpc} (ADR 0080, ADR
     * 0137), with the mirrors to download from; null if leia has no runtimes folder to write, such as
     * when it doesn't run from {@code leia.jar}.
     */
    private static @Nullable RuntimeService runtimeService(Platform platform) {
        Mirrors.Loaded mirrors = mirrors(platform, List.of());
        mirrors.problems().forEach(problem -> LOG.warning(() -> "Mirror left out: " + Messages.english(problem)));
        MirrorSettings mirrorSettings = new MirrorSettings(
                mirrors.problems(), platform.mirrorWriteFile().orElse(null));
        return platform.runtimesInstallDir()
                .map(dir -> new RuntimeService(
                        new RuntimeInstall(dir, mirrors.mirrors(), Main.class.getClassLoader(), localCaches(platform)),
                        mirrorSettings))
                .orElse(null);
    }

    /**
     * Brings leia's own jars in the runtimes folder in line with {@code leia.jar}, before the backend
     * loads them, since the folder outlives an upgrade (ADR 0098). Only from {@code leia.jar}, which
     * embeds them; into the log, as is a failure, whose runtime the backend then refuses as outdated.
     */
    private static void refreshOwnJars(Platform platform) {
        if (platform.leiaJar() == null) {
            return;
        }
        // The user's folders only, and only those that exist and are writable: a system folder is
        // another leia's too, and rewriting it would break that one (ADR 0122).
        for (Path dir : platform.userRuntimesDirs()) {
            if (Files.isDirectory(dir) && Files.isWritable(dir)) {
                // Downloads nothing, so the mirrors don't matter.
                new RuntimeInstall(dir, Mirrors.builtIn(), Main.class.getClassLoader())
                        .refreshOwnJars(RuntimeInstall.Listener.logging(LOG));
            }
        }
    }

    /**
     * {@code --version}: leia's name, version and build, and the Java it runs on. The jars don't
     * matter to it, so the backend starts without them.
     */
    private static int printVersion(PrintStream out, PrintStream err) throws InterruptedException {
        // Not into leia.log, which would lose the last session's log; only problems show.
        LeiaLog.toStderr(Level.WARNING);
        try (LeiaBackend backend = LeiaBackend.start(null, List.of())) {
            VersionResult version =
                    backend.call(Methods.VERSION, new VersionParams()).get();
            out.println("leia " + version.version() + " (" + version.commit() + ", " + version.commitTime() + ")");
            JavaRuntime java = version.java();
            out.println("Java " + java.version() + " (" + java.vendor() + ") in " + java.home());
            return 0;
        } catch (RpcException | ExecutionException e) {
            err.println("leia: cannot read the version: " + e.getMessage());
            return 1;
        }
    }

    /**
     * {@code --download-runtimes --runtime …} (ADR 0073, ADR 0080): an unattended install, before any
     * jar is loaded, so that none of the runtimes' jars is open, which Windows wouldn't let it
     * replace. It asks nothing; the window inside leia (D on the start screen) is where a user chooses.
     */
    // System.console() may still be null (-Djdk.console=java.base); isTerminal() decides
    @SuppressWarnings("SystemConsoleNull")
    private static int downloadRuntimes(Platform platform, Cli cli, PrintStream out, PrintStream err) {
        // Not into leia.log, which would lose the last session's log; only problems show.
        LeiaLog.toStderr(Level.WARNING);
        // A bad mirror is a wrong command line, or as good as one (ADR 0124).
        Mirrors.Loaded mirrors = mirrors(platform, cli.downloadUrls());
        if (!mirrors.problems().isEmpty()) {
            mirrors.problems().forEach(problem -> err.println("leia: " + Messages.english(problem)));
            return 2;
        }
        Optional<Path> runtimesDir = platform.runtimesInstallDir();
        if (platform.runtimesDirs().isEmpty()) {
            err.println("leia: --download-runtimes installs into the folder runtimes, which leia has only when it"
                    + " runs from leia.jar");
            return 1;
        }
        if (runtimesDir.isEmpty()) {
            err.println("leia: --download-runtimes finds no runtimes folder it can write to: "
                    + platform.userRuntimesDirs());
            return 1;
        }
        // Asks which mirror to retry from only on a terminal; a script gets the next one (ADR 0124).
        Console console = System.console();
        MirrorChooser chooser = console != null && console.isTerminal()
                ? new ConsoleChooser(new BufferedReader(console.reader()), out)
                : MirrorChooser.fallback();
        return RuntimeDownload.run(
                new RuntimeInstall(
                        runtimesDir.get(), mirrors.mirrors(), Main.class.getClassLoader(), localCaches(platform)),
                cli.runtimes(),
                out,
                err,
                chooser);
    }

    /**
     * The local Maven and Gradle caches that a Lucene jar is copied from before it is downloaded
     * (ADR 0125); none with {@code -Dleia.download.local=false}.
     */
    private static LocalCaches localCaches(Platform platform) {
        LocalCaches caches = LocalCaches.detect(System::getenv, System::getProperty, platform.home());
        caches.caches()
                .forEach(cache -> LOG.info(() ->
                        "Lucene jars are copied from " + cache.name() + ", " + cache.root() + ", where they match"));
        return caches;
    }

    /**
     * The mirrors to download the runtimes' Lucene jars from, in order (ADR 0124): {@code
     * -Dleia.download.url}, {@code --download-url}, the mirror chosen last, the {@code mirrors}
     * file, then leia's own list.
     */
    private static Mirrors.Loaded mirrors(Platform platform, List<String> downloadUrls) {
        return Mirrors.resolve(
                System.getProperty("leia.download.url"),
                downloadUrls,
                platform.mirrorFile().orElse(null),
                platform.mirrorsFile().orElse(null));
    }

    /**
     * Runs the TUI until the user quits (ADR 0034): with the runtimes' install of the window of
     * {@code D}, if leia runs from {@code leia.jar} (ADR 0080, ADR 0126).
     *
     * @param theme the theme of {@code --theme}, among {@code themes}, or null without it
     * @param language the language chosen, with its translator (ADR 0155 §9)
     * @return the exit status: 1 if something unexpected ended it
     */
    // Separate options (ADR 0088)
    @SuppressWarnings("java:S107")
    private static int runTui(
            Cli cli,
            Platform platform,
            RuntimesDirs runtimeFolders,
            DefaultJars defaultJars,
            Themes themes,
            @Nullable Theme theme,
            Tui.Language language,
            LeiaBackend backend,
            LeiaLog.Opened leiaLog,
            PrintStream out,
            PrintStream err,
            Instant started)
            throws Exception {
        RuntimeService runtimes = runtimeService(platform);
        return Tui.run(
                new Tui.Start(
                        platform,
                        cli.indexPath(),
                        cli.noReader() ? OpenMode.DIRECTORY_ONLY : OpenMode.READER,
                        cli.directory(),
                        runtimeFolders,
                        defaultJars,
                        themes,
                        theme,
                        language,
                        backend,
                        leiaLog,
                        runtimes,
                        // The TUI asks once whether to check, and checks at start if so (ADR 0171).
                        Updates.of(platform),
                        started),
                out,
                err);
    }
}
