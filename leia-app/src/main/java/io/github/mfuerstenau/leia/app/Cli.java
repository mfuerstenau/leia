package io.github.mfuerstenau.leia.app;

import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.runtimes.Mirrors;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertSegments;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import java.io.Serial;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The command line of leia, as the TUI CLI contract in {@code AGENTS.md} has it. The {@code leia}
 * and {@code leia.cmd} scripts take {@code -j/--java} themselves and pass the rest on (ADR 0034 §8).
 *
 * @param help {@code -h/--help}
 * @param version {@code -V/--version}
 * @param jars {@code --jar}, in the order given
 * @param servers {@code --server}, in the order given: Elasticsearch or OpenSearch installations,
 *     whose Lucene reads the indexes of its majors (ADR 0090)
 * @param noDefaultJars {@code --no-default-jars}
 * @param directory {@code --directory}, {@link DirectoryImpl#FS} without it
 * @param noReader {@code --no-reader}
 * @param indexPath {@code INDEX_PATH}, or null without it
 * @param downloadRuntimes {@code --download-runtimes}, which needs {@code --runtime}, takes no other
 *     option, and no {@code INDEX_PATH} (ADR 0080)
 * @param runtimes {@code --runtime}, in the order given: with {@code --download-runtimes}, the
 *     runtimes' folders to install without asking, each one leia knows (ADR 0079, ADR 0080)
 * @param downloadUrls {@code --download-url}, in the order given: with {@code --download-runtimes},
 *     mirrors of Maven Central to try first, each one that {@link Mirrors#check} accepts (ADR 0124)
 * @param theme {@code --theme}, the colour theme (ADR 0095): a name that {@link Main} checks
 *     against the themes, since the user's own are known only once their folder is read (ADR 0096);
 *     null without it
 * @param lang {@code --lang}, the language of the TUI (ADR 0155 §9): a code that {@link Main}
 *     resolves against the languages, since the user's own are known only once their folder is
 *     read; every mode takes it, and only the TUI uses it; null without it
 * @param mcp {@code --mcp}: serve {@code INDEX_PATH} to an MCP client on stdin and stdout instead
 *     of starting the TUI (ADR 0100); with neither {@code --download-runtimes}, {@code --runtime},
 *     {@code --theme} nor {@code --no-reader}
 * @param mcpRoots {@code --mcp-root}, in the order given: with {@code --mcp}, the directories below
 *     which alone {@code open_index} opens (ADR 0102)
 * @param mcpPin {@code --mcp-pin}: with {@code --mcp} and {@code INDEX_PATH}, and without {@code
 *     --mcp-root}, serve that index without {@code open_index} (ADR 0102)
 * @param rpc {@code --rpc}: serve every method of leia, the server's and the client's, as JSON-RPC
 *     on stdin and stdout to a frontend in another process (ADR 0138); with no {@code INDEX_PATH},
 *     and none of the options but {@code --jar}, {@code --server} and {@code --no-default-jars}
 * @param convert {@code --convert} with {@code --to}, {@code --segments}, {@code --norms} and {@code
 *     --doc-values}: write a
 *     copy of {@code INDEX_PATH} with a newer runtime and exit (ADR 0134); null without it
 * @param writeLanguage {@code --write-language}: write the template of a language of the user's own,
 *     English's files, into the config folder and exit (ADR 0155 §8); a code that {@link Main} checks;
 *     no other option but {@code --lang}; null without it
 */
record Cli(
        boolean help,
        boolean version,
        List<Path> jars,
        List<Path> servers,
        boolean noDefaultJars,
        DirectoryImpl directory,
        boolean noReader,
        @Nullable String indexPath,
        boolean downloadRuntimes,
        List<String> runtimes,
        List<String> downloadUrls,
        @Nullable String theme,
        @Nullable String lang,
        boolean mcp,
        List<Path> mcpRoots,
        boolean mcpPin,
        boolean rpc,
        @Nullable Convert convert,
        @Nullable String writeLanguage) {

    /**
     * {@code --convert <DIR> --to <FOLDER>}: a copy of {@code INDEX_PATH} in {@code target}, written
     * by the runtime of {@code runtime} (ADR 0134).
     *
     * @param segments {@code --segments}; null for one for each segment
     * @param norms {@code --norms}; null for the plan's default
     * @param docValues {@code --doc-values}, in the order given: doc values to derive from fields'
     *     terms (ADR 0166)
     */
    record Convert(
            Path target,
            String runtime,
            @Nullable ConvertSegments segments,
            @Nullable ConvertNorms norms,
            List<ConvertDocValues> docValues) {

        Convert {
            docValues = List.copyOf(docValues);
        }

        /** Without doc values to derive. */
        Convert(Path target, String runtime, @Nullable ConvertSegments segments, @Nullable ConvertNorms norms) {
            this(target, runtime, segments, norms, List.of());
        }
    }

    static final String USAGE = "Usage: leia [OPTIONS] [INDEX_PATH]";

    /** The usage error of a {@code --theme} that isn't among {@code ids}. */
    static UsageException unknownTheme(String value, List<String> ids) {
        return new UsageException(
                "invalid value '" + value + "' for --theme <THEME>: possible values are " + String.join(", ", ids));
    }

    static final String HELP_TEXT = """
            Read-only Lucene index inspector (terminal UI)

            Usage: leia [OPTIONS] [INDEX_PATH]

            Arguments:
              [INDEX_PATH]  Index directory to open, or a directory with indexes below it

            Options:
              -j, --java <PATH>
                      The JVM that runs leia: a java executable or a JDK/JRE directory.
                      Defaults to $JAVA_HOME/bin/java, then java on PATH
                  --jar <PATH>
                      A jar with analysis components (char filters, tokenizers, token
                      filters, analyzers), codecs or formats, such as one of Lucene's
                      analysis modules, or a directory of such jars. Repeatable. X adds more
                      while leia runs
                  --server <PATH>
                      An Elasticsearch 8 or 9 or OpenSearch 2 or 3 installation, its home or
                      its lib folder, whose Lucene, codecs and formats read the indexes of
                      its Lucene's major and the one before, such as the shards in its data
                      folder. Only the jars directly in lib are loaded. Needs leia's runtime
                      for that Lucene, lucene9 or lucene10, of which only leia's own jars
                      are used. Repeatable, once per Lucene major
                  --no-default-jars
                      Don't load the jars of the default folder: $XDG_CONFIG_HOME/leia/jars,
                      else ~/.config/leia/jars on Linux, %APPDATA%\\leia\\jars on Windows;
                      only the user's, never a system-wide folder. Without this flag, they
                      are loaded after those of --jar. The runtimes, a folder for each
                      Lucene from 3.6 to 10 in the folder runtimes, are loaded always,
                      before all others; without them, an index opens only without a reader.
                      D on the start screen downloads them. Each runtime is taken from the
                      first folder runtimes that has it: the one beside leia.jar, if there
                      is one, then $XDG_DATA_HOME/leia/runtimes and
                      ~/.local/share/leia/runtimes on Linux, %LOCALAPPDATA%\\leia\\runtimes on
                      Windows, then the system-wide ones ($XDG_DATA_DIRS/leia/runtimes,
                      %PROGRAMDATA%\\leia\\runtimes), whose jars are checked against their
                      SHA-256. Downloads go to the first user folder that can be written
                  --directory <IMPL>
                      The Lucene Directory to read indexes through: fs lets Lucene choose
                      (MMapDirectory on 64-bit), mmap is MMapDirectory, nio is
                      NIOFSDirectory. Ctrl+D in the open prompt changes it [default: fs]
                      [possible values: fs, mmap, nio]
                  --no-reader
                      Open INDEX_PATH without a reader, for an index that a reader can't
                      open: only its commits can be read. Ctrl+N in the open prompt does the
                      same
                  --download-runtimes
                      Install the runtimes of --runtime into the folder runtimes (see
                      --no-default-jars) without asking, as for a script, then exit: leia's
                      own jars from leia.jar, Lucene's from Maven Central
                      (https://repo1.maven.org/maven2/) or a mirror of it, each checked
                      against its SHA-256; a jar in Maven's local repository or Gradle's
                      cache is copied from there instead (-Dleia.download.local=false turns
                      that off). Lists the Lucene jars with their URLs and SHA-256s and the
                      mirrors, then downloads them; a jar that is there and matches is kept.
                      When a download fails, asks on a terminal which mirror to retry from;
                      without one, tries the next mirror. Behind a proxy, start it with
                      LEIA_OPTS=-Djava.net.useSystemProxies=true. Takes no other option but
                      --runtime and --download-url. To choose runtimes instead, start leia
                      and press D on its start screen
                  --runtime <FOLDER>
                      With --download-runtimes, a runtime to install: lucene10, lucene9,
                      lucene7, lucene5 or lucene3. Repeatable
                  --download-url <URL>
                      With --download-runtimes, a mirror of Maven Central to try first, such
                      as https://maven-central-eu.storage-download.googleapis.com/maven2/.
                      Repeatable. After it come the mirrors of the file mirrors in the
                      config folder ($XDG_CONFIG_HOME/leia, ~/.config/leia, /etc/xdg/leia;
                      %APPDATA%\\leia), one URL per line, then leia's own list. Must be
                      https; http needs LEIA_OPTS=-Dleia.download.insecure=true
                  --convert <DIR>
                      Write a copy of INDEX_PATH into DIR, a new or empty folder, with the
                      newer Lucene of --to, then exit: postings, norms, doc values, points,
                      vectors, stored fields and term vectors as they are, without the
                      deleted documents. The index itself is only read. Goes with --jar,
                      --server, --no-default-jars and --directory. W on the overview does
                      the same
                  --to <FOLDER>
                      With --convert, the runtime that writes the copy: lucene10, lucene9,
                      lucene7 or lucene5, no older than the index's newest segment
                  --segments <HOW>
                      With --convert: keep, a segment for each, in order, or one, merged at
                      the end [default: keep] [possible values: keep, one]
                  --norms <HOW>
                      With --convert: copy them, or recompute them from each field's length,
                      as the new Lucene does; recompute is the default for an index created
                      before Lucene 7 copied to Lucene 7 or later [possible values: copy,
                      recompute]
                  --doc-values <FIELD>:<KIND>[:<NAME>]
                      With --convert, doc values derived from FIELD's terms, as Lucene's
                      FieldCache read them for a sort before doc values: KIND is sorted,
                      int, long, float or double, from text or trie-encoded numbers; a
                      document with several terms gets the last. Under NAME, a field the
                      index doesn't have, else under FIELD itself. Repeatable
                  --theme <THEME>
                      The colours: dark, the terminal's own; light, for a light background;
                      mono, none at all; nord, the Nord palette; nord-aurora, Nord with
                      Aurora's accents; solarized-dark and solarized-light, Solarized;
                      acronym, navy, blue and lime on white. Those from nord on paint their
                      own background, which needs a terminal with 24-bit colour. Or a theme
                      of your own, <THEME>.theme in $XDG_CONFIG_HOME/leia/themes or
                      ~/.config/leia/themes, or in a system-wide config folder such as
                      /etc/xdg/leia/themes. Without it, mono if NO_COLOR is set, else the
                      theme chosen last with T on the start screen, else dark [possible
                      values: dark, light, mono, nord, nord-aurora, solarized-dark,
                      solarized-light, acronym, or a theme of your own]
                  --lang <CODE>
                      The language of the terminal UI: en, English, or de, German, or a
                      language of your own, a folder <CODE> of .ftl files in
                      $XDG_CONFIG_HOME/leia/locales or ~/.config/leia/locales
                      (%APPDATA%\\leia\\locales on Windows), or in a system-wide config folder
                      such as /etc/xdg/leia/locales. de-AT is de. Without it, LEIA_LANG,
                      else the one saved, else en; an unknown code gives English. --mcp and
                      --rpc take it and ignore it
                  --write-language <CODE>
                      Write the template of a language of your own, then exit: leia's
                      English files, into locales/<CODE> of the config folder
                      ($XDG_CONFIG_HOME/leia, ~/.config/leia; %APPDATA%\\leia), to translate.
                      CODE is 2 or 3 lower-case letters, neither en nor de, whose messages a
                      file of yours overrides one by one. Takes no other option
                  --mcp
                      Serve INDEX_PATH to an MCP client, such as a coding agent, on stdin
                      and stdout instead of starting the terminal UI: tools that search,
                      show documents and their whole values, and rebuild the fields that
                      aren't stored. Without INDEX_PATH, the client opens one with
                      open_index. Goes with --jar, --server, --no-default-jars and
                      --directory; logs go to leia.log
                  --mcp-root <PATH>
                      With --mcp, a directory below which open_index opens indexes; any
                      other path is refused, also through a symbolic link. Repeatable.
                      Without it, open_index opens any path. INDEX_PATH is opened wherever
                      it is
                  --mcp-pin
                      With --mcp and INDEX_PATH, serve only that index: the client gets no
                      open_index
                  --rpc
                      Serve leia's methods to a frontend in another process on stdin and
                      stdout instead of starting the terminal UI: JSON-RPC 2.0, one request
                      per line, each a method with its params, answered when done. The
                      client opens an index with openIndex, so it takes no INDEX_PATH. Goes
                      with --jar, --server and --no-default-jars; logs go to leia.log
              -V, --version
                      Print the version and build of leia, and the Java version in use
              -h, --help
                      Print help

            The log is $XDG_STATE_HOME/leia/leia.log (~/.local/state/leia/leia.log) on
            Linux, %LOCALAPPDATA%\\leia\\leia.log on Windows, written anew at each start. Its
            level comes from the JVM option -Dleia.log.level (INFO without it). LEIA_OPTS
            passes options to the JVM, such as LEIA_OPTS=-Dleia.log.level=FINE. L in leia
            shows the log, and - there lowers its level at once.

            The fields that each segment of an index stores are cached in
            $XDG_CACHE_HOME/leia/stored-fields (~/.cache/leia/stored-fields) on Linux,
            %LOCALAPPDATA%\\leia\\cache\\stored-fields on Windows: field names and document
            numbers, never values. -Dleia.cache.dir=<PATH> moves it; an empty path turns it
            off.
            """;

    Cli {
        jars = List.copyOf(jars);
        servers = List.copyOf(servers);
        runtimes = List.copyOf(runtimes);
        downloadUrls = List.copyOf(downloadUrls);
        mcpRoots = List.copyOf(mcpRoots);
    }

    /** A wrong command line: an unknown option, a missing or bad value, a second index path. */
    static final class UsageException extends Exception {

        @Serial
        private static final long serialVersionUID = 1L;

        UsageException(String message) {
            super(message);
        }
    }

    /**
     * @throws UsageException if the command line is wrong
     */
    static Cli parse(String... args) throws UsageException {
        Parser parser = new Parser(args);
        parser.parse();
        return parser.cli();
    }

    /** What the arguments say so far, as {@link #parse} reads them one after another. */
    private static final class Parser {
        private final String[] args;
        private int i;
        private boolean help;
        private boolean version;
        private final List<Path> jars = new ArrayList<>();
        private final List<Path> servers = new ArrayList<>();
        private boolean noDefaultJars;
        private DirectoryImpl directory = DirectoryImpl.FS;
        private boolean directoryGiven;
        private boolean noReader;
        private @Nullable String indexPath;
        private boolean downloadRuntimes;
        private final List<String> runtimes = new ArrayList<>();
        private final List<String> downloadUrls = new ArrayList<>();
        private @Nullable String theme;
        private @Nullable String lang;
        private boolean mcp;
        private final List<Path> mcpRoots = new ArrayList<>();
        private boolean mcpPin;
        private boolean rpc;
        private @Nullable Path convert;
        private @Nullable String to;
        private @Nullable ConvertSegments segments;
        private @Nullable ConvertNorms norms;
        private final List<ConvertDocValues> docValues = new ArrayList<>();
        private @Nullable String writeLanguage;

        Parser(String[] args) {
            this.args = args;
        }

        void parse() throws UsageException {
            boolean options = true;
            for (i = 0; i < args.length; i++) {
                String arg = args[i];
                if (options && arg.equals("--")) {
                    options = false;
                } else if (options && arg.startsWith("-") && !arg.equals("-")) {
                    option(arg);
                } else if (indexPath != null) {
                    throw new UsageException("unexpected argument '" + arg + "': there is only one INDEX_PATH");
                } else {
                    indexPath = arg;
                }
            }
        }

        private void option(String arg) throws UsageException {
            int equals = arg.startsWith("--") ? arg.indexOf('=') : -1;
            String name = equals < 0 ? arg : arg.substring(0, equals);
            @Nullable String inline = equals < 0 ? null : arg.substring(equals + 1);
            switch (name) {
                case "-h", "--help" -> help = flag(name, inline);
                case "-V", "--version" -> version = flag(name, inline);
                case "--no-default-jars" -> noDefaultJars = flag(name, inline);
                case "--no-reader" -> noReader = flag(name, inline);
                case "--download-runtimes" -> downloadRuntimes = flag(name, inline);
                case "--mcp" -> mcp = flag(name, inline);
                case "--mcp-pin" -> mcpPin = flag(name, inline);
                case "--rpc" -> rpc = flag(name, inline);
                case "--mcp-root" -> mcpRoots.add(path(name, value(name, inline, "<PATH>")));
                case "--jar" -> jars.add(path(name, value(name, inline, "<PATH>")));
                case "--server" -> servers.add(path(name, value(name, inline, "<PATH>")));
                case "--runtime" -> runtimes.add(runtime(value(name, inline, "<FOLDER>")));
                case "--download-url" -> downloadUrls.add(downloadUrl(value(name, inline, "<URL>")));
                case "--theme" -> theme = value(name, inline, "<THEME>");
                case "--lang" -> lang = value(name, inline, "<CODE>");
                case "--write-language" -> writeLanguage = value(name, inline, "<CODE>");
                case "--convert" -> convert = path(name, value(name, inline, "<DIR>"));
                case "--to" -> to = writer(value(name, inline, "<FOLDER>"));
                case "--segments" -> segments = segments(value(name, inline, "<HOW>"));
                case "--norms" -> norms = norms(value(name, inline, "<HOW>"));
                case "--doc-values" -> docValues.add(docValues(value(name, inline, "<FIELD>:<KIND>[:<NAME>]")));
                case "--directory" -> {
                    directory = directory(value(name, inline, "<IMPL>"));
                    directoryGiven = true;
                }
                case "-j", "--java" ->
                    throw new UsageException(
                            name + " is taken by the leia script, which chooses the JVM; start leia with it");
                default -> throw new UsageException("unknown option '" + arg + "'");
            }
        }

        /** The value of option {@code name}: after its {@code =}, or else the next argument. */
        private String value(String name, @Nullable String inline, String placeholder) throws UsageException {
            return inline != null ? inline : next(args, ++i, name, placeholder);
        }

        Cli cli() throws UsageException {
            if (writeLanguage != null
                    && (indexPath != null
                            || !jars.isEmpty()
                            || !servers.isEmpty()
                            || noDefaultJars
                            || directoryGiven
                            || noReader
                            || downloadRuntimes
                            || !runtimes.isEmpty()
                            || !downloadUrls.isEmpty()
                            || theme != null
                            || mcp
                            || !mcpRoots.isEmpty()
                            || mcpPin
                            || rpc
                            || convert != null
                            || to != null
                            || segments != null
                            || norms != null
                            || !docValues.isEmpty())) {
                throw new UsageException(
                        "--write-language takes no INDEX_PATH and no other option but --lang: it writes a template"
                                + " and exits");
            }
            if (rpc
                    && (indexPath != null
                            || mcp
                            || convert != null
                            || downloadRuntimes
                            || !runtimes.isEmpty()
                            || !downloadUrls.isEmpty()
                            || theme != null
                            || noReader
                            || directoryGiven)) {
                throw new UsageException("--rpc takes no INDEX_PATH and none of --mcp, --convert, --download-runtimes,"
                        + " --runtime, --download-url, --theme, --no-reader, --directory: the client opens an"
                        + " index with openIndex");
            }
            if (downloadRuntimes
                    && (indexPath != null
                            || !jars.isEmpty()
                            || !servers.isEmpty()
                            || noDefaultJars
                            || directoryGiven
                            || noReader
                            || theme != null)) {
                throw new UsageException("--download-runtimes takes no INDEX_PATH and none of --jar, --server,"
                        + " --no-default-jars, --directory, --no-reader, --theme");
            }
            if (mcp
                    && (downloadRuntimes
                            || !runtimes.isEmpty()
                            || !downloadUrls.isEmpty()
                            || theme != null
                            || noReader)) {
                throw new UsageException("--mcp takes none of --download-runtimes, --runtime, --theme, --no-reader:"
                        + " an MCP client reads an index only with a reader");
            }
            if ((!mcpRoots.isEmpty() || mcpPin) && !mcp) {
                throw new UsageException("--mcp-root and --mcp-pin go only with --mcp");
            }
            if (mcpPin && indexPath == null && !help && !version) {
                throw new UsageException("--mcp-pin needs the INDEX_PATH to serve");
            }
            if (mcpPin && !mcpRoots.isEmpty()) {
                throw new UsageException("--mcp-pin takes no --mcp-root: the client opens no other index");
            }
            if (!runtimes.isEmpty() && !downloadRuntimes) {
                throw new UsageException("--runtime goes only with --download-runtimes");
            }
            if (!downloadUrls.isEmpty() && !downloadRuntimes) {
                throw new UsageException("--download-url goes only with --download-runtimes; in leia, m in the"
                        + " window of D chooses a mirror");
            }
            if (convert == null && (to != null || segments != null || norms != null || !docValues.isEmpty())) {
                throw new UsageException("--to, --segments, --norms and --doc-values go only with --convert");
            }
            if (convert != null
                    && (mcp
                            || downloadRuntimes
                            || !runtimes.isEmpty()
                            || !downloadUrls.isEmpty()
                            || theme != null
                            || noReader)) {
                throw new UsageException("--convert takes none of --mcp, --download-runtimes, --runtime,"
                        + " --download-url, --theme, --no-reader: it reads the index with a reader and exits");
            }
            if (convert != null && !help && !version && (to == null || indexPath == null)) {
                throw new UsageException("--convert <DIR> needs --to <FOLDER> and the INDEX_PATH to copy");
            }
            if (downloadRuntimes && runtimes.isEmpty() && !help && !version) {
                throw new UsageException("--download-runtimes needs --runtime <FOLDER>; to choose runtimes, start leia"
                        + " and press D on its start screen");
            }
            return new Cli(
                    help,
                    version,
                    jars,
                    servers,
                    noDefaultJars,
                    directory,
                    noReader,
                    indexPath,
                    downloadRuntimes,
                    runtimes.stream().distinct().toList(),
                    downloadUrls.stream().distinct().toList(),
                    theme,
                    lang,
                    mcp,
                    mcpRoots,
                    mcpPin,
                    rpc,
                    convert == null || to == null ? null : new Convert(convert, to, segments, norms, docValues),
                    writeLanguage);
        }

        private static boolean flag(String name, @Nullable String inline) throws UsageException {
            if (inline != null) {
                throw new UsageException(name + " takes no value");
            }
            return true;
        }

        private static String next(String[] args, int i, String name, String value) throws UsageException {
            if (i >= args.length) {
                throw new UsageException(name + " needs a value " + value);
            }
            return args[i];
        }

        private static Path path(String name, String value) throws UsageException {
            try {
                return Path.of(value);
            } catch (InvalidPathException e) {
                throw new UsageException(name + ": not a path: " + e.getMessage());
            }
        }

        private static String runtime(String value) throws UsageException {
            List<String> known = RuntimeCatalog.KNOWN.stream()
                    .map(RuntimeCatalog.Known::folder)
                    .toList();
            if (!known.contains(value)) {
                throw new UsageException("invalid value '" + value + "' for --runtime <FOLDER>: possible values are "
                        + String.join(", ", known));
            }
            return value;
        }

        /** A runtime that can write a copy: every one leia knows but Lucene 3's. */
        private static String writer(String value) throws UsageException {
            List<String> writers = RuntimeCatalog.KNOWN.stream()
                    .map(RuntimeCatalog.Known::folder)
                    .filter(folder -> !folder.equals("lucene3"))
                    .toList();
            if (!writers.contains(value)) {
                throw new UsageException("invalid value '" + value + "' for --to <FOLDER>: possible values are "
                        + String.join(", ", writers));
            }
            return value;
        }

        private static ConvertSegments segments(String value) throws UsageException {
            return switch (value) {
                case "keep" -> ConvertSegments.KEEP;
                case "one" -> ConvertSegments.ONE;
                default ->
                    throw new UsageException(
                            "invalid value '" + value + "' for --segments <HOW>: possible values are keep, one");
            };
        }

        private static ConvertNorms norms(String value) throws UsageException {
            return switch (value) {
                case "copy" -> ConvertNorms.COPY;
                case "recompute" -> ConvertNorms.RECOMPUTE;
                default ->
                    throw new UsageException(
                            "invalid value '" + value + "' for --norms <HOW>: possible values are copy, recompute");
            };
        }

        /**
         * {@code <FIELD>:<KIND>[:<NAME>]}, read from the right, so that a field's name may hold a colon:
         * the last part is the kind, or the one before it with the name after it.
         */
        private static ConvertDocValues docValues(String value) throws UsageException {
            String[] parts = value.split(":", -1);
            if (parts.length >= 2) {
                ConvertDocValuesKind last = docValuesKind(parts[parts.length - 1]);
                if (last != null) {
                    String field = String.join(":", java.util.Arrays.copyOf(parts, parts.length - 1));
                    if (!field.isEmpty()) {
                        return new ConvertDocValues(field, last);
                    }
                }
            }
            if (parts.length >= 3) {
                ConvertDocValuesKind kind = docValuesKind(parts[parts.length - 2]);
                String field = String.join(":", java.util.Arrays.copyOf(parts, parts.length - 2));
                String name = parts[parts.length - 1];
                if (kind != null && !field.isEmpty() && !name.isEmpty()) {
                    return new ConvertDocValues(field, kind, name);
                }
            }
            throw new UsageException("invalid value '" + value + "' for --doc-values <FIELD>:<KIND>[:<NAME>]: KIND is"
                    + " sorted, int, long, float or double, as in id:sorted or price:int:price_dv");
        }

        private static @Nullable ConvertDocValuesKind docValuesKind(String value) {
            return switch (value) {
                case "sorted" -> ConvertDocValuesKind.SORTED;
                case "int" -> ConvertDocValuesKind.INT;
                case "long" -> ConvertDocValuesKind.LONG;
                case "float" -> ConvertDocValuesKind.FLOAT;
                case "double" -> ConvertDocValuesKind.DOUBLE;
                default -> null;
            };
        }

        private static String downloadUrl(String value) throws UsageException {
            Optional<Message> problem = Mirrors.check(value);
            if (problem.isPresent()) {
                throw new UsageException("invalid value for --download-url <URL>: " + Messages.english(problem.get()));
            }
            return value;
        }

        private static DirectoryImpl directory(String value) throws UsageException {
            return switch (value) {
                case "fs", "mmap", "nio" -> DirectoryImpl.valueOf(value.toUpperCase(Locale.ROOT));
                default ->
                    throw new UsageException(
                            "invalid value '" + value + "' for --directory <IMPL>: possible values are fs, mmap, nio");
            };
        }
    }
}
