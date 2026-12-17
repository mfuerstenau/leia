package io.github.mfuerstenau.leia.client.runtimes;

import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.i18n.Worded;
import io.github.mfuerstenau.leia.client.values.Units;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.runtimes.MirrorOrigin;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.Serial;
import java.net.ConnectException;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.jar.JarEntry;
import java.util.jar.JarInputStream;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * {@code leia --download-runtimes} (ADR 0073): installs runtimes' folders into the runtimes folder,
 * beside {@code leia.jar} or in the user's data folder (ADR 0098). leia's own jars, the adapter and
 * for Lucene 10 leia-core's, come from {@code leia.jar}, which embeds them under {@value
 * RuntimeCatalog#EMBEDDED}; Lucene's come from Maven Central, as the adapter's list names them, each
 * checked against the list's SHA-256 and size.
 *
 * <p>It works in two steps (ADR 0079). {@link #plan} reads what {@code leia.jar} has and what is
 * there, and writes and downloads nothing; {@link #install} then installs the runtimes that need
 * no download and those the user chose, and leaves the others alone. A runtime that fails doesn't
 * stop the others, and a cancel stops at the next buffer or jar.
 *
 * <p>A jar that is there and matches is kept; one that doesn't is replaced. A download goes to a
 * temporary file in the folder first, and moves into place only once it matches. Jars in a folder
 * that its list doesn't name, such as those of an older Lucene, are removed.
 */
public final class RuntimeInstall {

    private static final Logger LOG = Logger.getLogger(RuntimeInstall.class.getName());

    /** The suffix of a download that isn't done yet. */
    private static final String PART = ".part";

    private static final int BUFFER = 64 * 1024;
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(30);

    /** How long a mirror may take to answer, and to send the next bytes of a jar (ADR 0124). */
    static final Duration TIMEOUT = Duration.ofSeconds(60);

    private final Path runtimesDir;
    private final List<Mirror> mirrors;
    private final ClassLoader resourceLoader;
    private final Duration mirrorTimeout;
    private final LocalCaches caches;

    /**
     * @param runtimesDir the runtimes folder (ADR 0098)
     * @param mirrors the mirrors the Lucene jars are downloaded from, in order (ADR 0124); not empty
     * @param resources the class loader that sees {@value RuntimeCatalog#EMBEDDED}
     */
    public RuntimeInstall(Path runtimesDir, List<Mirror> mirrors, ClassLoader resources) {
        this(runtimesDir, mirrors, resources, LocalCaches.none());
    }

    /**
     * @param caches the local caches a Lucene jar is copied from before it is downloaded (ADR 0125)
     */
    public RuntimeInstall(Path runtimesDir, List<Mirror> mirrors, ClassLoader resources, LocalCaches caches) {
        this(runtimesDir, mirrors, resources, TIMEOUT, caches);
    }

    /** With one mirror, {@code base}, as the tests have it. */
    public RuntimeInstall(Path runtimesDir, URI base, ClassLoader resources) {
        this(runtimesDir, List.of(Mirror.of(base, Mirror.Origin.OPTION)), resources);
    }

    /**
     * @param timeout how long a mirror may take to answer, and to send the next bytes of a jar
     */
    RuntimeInstall(Path runtimesDir, List<Mirror> mirrors, ClassLoader resources, Duration timeout) {
        this(runtimesDir, mirrors, resources, timeout, LocalCaches.none());
    }

    private RuntimeInstall(
            Path runtimesDir, List<Mirror> mirrors, ClassLoader resources, Duration timeout, LocalCaches caches) {
        if (mirrors.isEmpty()) {
            throw new IllegalArgumentException("no mirror");
        }
        this.runtimesDir = runtimesDir;
        this.mirrors = List.copyOf(mirrors);
        this.resourceLoader = resources;
        this.mirrorTimeout = timeout;
        this.caches = caches;
    }

    /** The folder {@code runtimes}. */
    public Path runtimesDir() {
        return runtimesDir;
    }

    /** The mirrors the Lucene jars are downloaded from, in order: the first is tried first. */
    public List<Mirror> mirrors() {
        return mirrors;
    }

    /** The first mirror's base. */
    public URI repository() {
        return mirrors.getFirst().uri();
    }

    /** This install with {@code first} as its first mirror, and its other mirrors after it. */
    public RuntimeInstall withFirst(Mirror first) {
        return new RuntimeInstall(
                runtimesDir, Mirrors.withFirst(mirrors, first), resourceLoader, mirrorTimeout, caches);
    }

    /** A failure that ends a plan, or a runtime's install, with what to say about it. */
    public static final class InstallException extends Exception implements Worded {

        @Serial
        private static final long serialVersionUID = 1L;

        @SuppressWarnings("serial") // a record of strings and lists of records, never serialized
        private final Message words;

        @SuppressWarnings("serial") // a list of records of strings, never serialized
        private final List<Message> details;

        InstallException(Message words) {
            this(words, List.of());
        }

        InstallException(Message words, List<Message> details) {
            super(words.fallback());
            this.words = words;
            this.details = List.copyOf(details);
        }

        InstallException(String key, Arg... args) {
            this(Messages.of(key, args));
        }

        @Override
        public String getMessage() {
            return Objects.requireNonNull(super.getMessage());
        }

        @Override
        public Message words() {
            return words;
        }

        /** A line each under {@link #words}, such as each mirror's failure; empty for most. */
        public List<Message> details() {
            return details;
        }
    }

    /** The install was cancelled. */
    private static final class CancelledException extends Exception {

        @Serial
        private static final long serialVersionUID = 1L;
    }

    /** The user stopped the install after a failed download; {@code message} says why it failed. */
    private static final class AbortedException extends Exception implements Worded {

        @Serial
        private static final long serialVersionUID = 1L;

        @SuppressWarnings("serial") // a record of strings and lists of records, never serialized
        private final Message words;

        AbortedException(Message words) {
            super(words.fallback());
            this.words = words;
        }

        @Override
        public String getMessage() {
            return Objects.requireNonNull(super.getMessage());
        }

        @Override
        public Message words() {
            return words;
        }
    }

    /** One download from one mirror failed, for {@code reason}; another mirror may do. */
    private static final class DownloadFailed extends Exception implements Worded {

        @Serial
        private static final long serialVersionUID = 1L;

        /** The reason, {@code client-install-reason}. */
        @SuppressWarnings("serial") // a record of strings and lists of records, never serialized
        private final Message reason;

        /** The sentence that names the jar and its URL, {@code client-install-download-failed}. */
        @SuppressWarnings("serial") // a record of strings and lists of records, never serialized
        private final Message words;

        DownloadFailed(String jar, URI uri, Arg... reason) {
            this(jar, uri, Messages.of("client-install-reason", reason));
        }

        private DownloadFailed(String jar, URI uri, Message reason) {
            this(
                    reason,
                    Messages.embedding(
                            "client-install-download-failed",
                            reason,
                            Arg.text("jar", jar),
                            Arg.text("uri", uri.toString())));
        }

        private DownloadFailed(Message reason, Message words) {
            super(words.fallback());
            this.reason = reason;
            this.words = words;
        }

        @Override
        public String getMessage() {
            return Objects.requireNonNull(super.getMessage());
        }

        @Override
        public Message words() {
            return words;
        }
    }

    /**
     * A Lucene jar to download.
     *
     * @param folder the runtime's folder, such as {@code lucene9}
     * @param jar the jar as the adapter's list names it
     * @param uri where it is downloaded from
     * @param local a copy in a local cache that matches, which is copied instead (ADR 0125); null if
     *     no cache has one
     */
    public record Download(String folder, RuntimeCatalog.ListedJar jar, URI uri, LocalCaches.@Nullable Local local) {

        /** A jar that no local cache has. */
        public Download(String folder, RuntimeCatalog.ListedJar jar, URI uri) {
            this(folder, jar, uri, null);
        }
    }

    /**
     * A runtime's folder as {@code leia.jar} has it, and what of it needs downloading.
     *
     * @param known the runtime
     * @param adapter its adapter jar, from {@code leia.jar}
     * @param listed the jars its adapter lists, in order
     * @param downloads the Lucene jars that aren't there or don't match
     * @param kept the Lucene jars that are there and match
     */
    // Never compared, hashed or used as a key (ADR 0088)
    @SuppressWarnings("java:S6218")
    public record RuntimePlan(
            RuntimeCatalog.Known known,
            byte[] adapter,
            List<RuntimeCatalog.ListedJar> listed,
            List<Download> downloads,
            List<RuntimeCatalog.ListedJar> kept) {

        public RuntimePlan {
            listed = List.copyOf(listed);
            downloads = List.copyOf(downloads);
            kept = List.copyOf(kept);
        }

        /** Whether a Lucene jar of it needs downloading. */
        public boolean needsDownload() {
            return !downloads.isEmpty();
        }

        /** The bytes to download: the jars that no local cache has. */
        public long downloadSize() {
            return downloads.stream()
                    .filter(download -> download.local() == null)
                    .mapToLong(download -> download.jar().size())
                    .sum();
        }

        /** The jars to download that a local cache has, which are copied instead (ADR 0125). */
        public List<Download> localCopies() {
            return downloads.stream()
                    .filter(download -> download.local() != null)
                    .toList();
        }

        /** leia's own jars, which come from {@code leia.jar}: the adapter first. */
        public List<String> ownJars() {
            List<String> own = new ArrayList<>();
            own.add(known.adapterJar());
            listed.stream().filter(jar -> jar.mavenPath() == null).forEach(jar -> own.add(jar.name()));
            return own;
        }
    }

    /** What {@link #plan} found, one entry per runtime in the order asked for. */
    public record Plan(List<RuntimePlan> runtimes) {

        public Plan {
            runtimes = List.copyOf(runtimes);
        }

        /** The runtimes that need downloads, in order. */
        public List<RuntimePlan> needingDownload() {
            return runtimes.stream().filter(RuntimePlan::needsDownload).toList();
        }
    }

    /** How a runtime's install ended. */
    public sealed interface Result {

        /** Its folder is complete. */
        record Installed() implements Result {}

        /**
         * It failed, for {@code message}, with a line each of {@code details}, such as each mirror's
         * failure when no mirror had a jar.
         */
        record Failed(Message message, List<Message> details) implements Result {

            public Failed {
                details = List.copyOf(details);
            }

            /** A failure without details. */
            public Failed(Message message) {
                this(message, List.of());
            }
        }

        /** It was cancelled before it was done, or before it began. */
        record Cancelled() implements Result {}
    }

    /** How each runtime that {@link #install} took on ended, in the plan's order. */
    public record Outcome(Map<RuntimeCatalog.Known, Result> results) {

        public Outcome {
            results = Collections.unmodifiableMap(new LinkedHashMap<>(results));
        }

        /** The exit status: 0 if every runtime is installed, else 1. */
        public int status() {
            return results.values().stream().allMatch(Result.Installed.class::isInstance) ? 0 : 1;
        }

        /** A line per runtime, such as {@code lucene9: installed}, in English, for the console. */
        public List<String> summary() {
            List<String> lines = new ArrayList<>();
            results.forEach((known, result) -> lines.add(known.folder() + ": "
                    + switch (result) {
                        case Result.Installed _ -> "installed";
                        case Result.Failed failed -> "failed: " + Messages.english(failed.message());
                        case Result.Cancelled _ -> "cancelled";
                    }));
            return lines;
        }
    }

    /** What happened to a jar. */
    public enum JarDone {
        /** One of leia's, written from {@code leia.jar}. */
        WRITTEN,
        /** Downloaded, and it matches. */
        DOWNLOADED,
        /** Copied from a local cache, and it matches (ADR 0125). */
        COPIED,
        /** There already, and it matches. */
        KEPT,
        /** Not listed, or an unfinished download, and removed. */
        REMOVED
    }

    /** Hears how the install goes, on the thread that installs. */
    public interface Listener {

        /** A download of {@code size} bytes begins. */
        default void jarStarted(String folder, String jar, long size) {}

        /** {@code n} more bytes of the current download arrived. */
        default void bytes(long n) {}

        /** A jar is done; {@code size} is its size, or 0 for a removed one. */
        default void jarDone(String folder, String jar, JarDone how, long size) {}

        /** A jar was downloaded from {@code mirror}, and it matches; tells {@link #jarDone} too. */
        default void jarDownloaded(String folder, String jar, long size, Mirror mirror) {
            jarDone(folder, jar, JarDone.DOWNLOADED, size);
        }

        /** A jar was copied from a local cache, and it matches; tells {@link #jarDone} too. */
        default void jarCopied(String folder, String jar, long size, LocalCaches.Local local) {
            jarDone(folder, jar, JarDone.COPIED, size);
        }

        /** A jar's download from a mirror failed; the {@link MirrorChooser} is asked next. */
        default void mirrorFailed(MirrorChooser.Failure failure) {}

        /** A runtime failed, for {@code message}; the others go on. */
        default void runtimeFailed(String folder, Message message) {}

        /**
         * A line per jar to {@code out}, with the mirror of each download, and a line per failure to
         * {@code err}, also to {@code log}.
         */
        static Listener printing(PrintStream out, PrintStream err) {
            return new Listener() {
                private @Nullable Message lastFailure;

                @Override
                public void jarDone(String folder, String jar, JarDone how, long size) {
                    String label = folder + "/" + jar + ": ";
                    out.println(
                            switch (how) {
                                case WRITTEN -> label + "written, " + Units.size(size);
                                case DOWNLOADED -> label + "downloaded, " + Units.size(size);
                                case COPIED -> label + "copied, " + Units.size(size);
                                case KEPT -> label + "kept";
                                case REMOVED -> label + "removed";
                            });
                }

                @Override
                public void jarDownloaded(String folder, String jar, long size, Mirror mirror) {
                    out.println(folder + "/" + jar + ": downloaded, " + Units.size(size) + ", from " + mirror.name());
                }

                @Override
                public void jarCopied(String folder, String jar, long size, LocalCaches.Local local) {
                    out.println(folder + "/" + jar + ": copied, " + Units.size(size) + ", from "
                            + local.cache().name());
                }

                @Override
                public void mirrorFailed(MirrorChooser.Failure failure) {
                    lastFailure = failure.message();
                    err.println("leia: " + Messages.english(failure.message()) + " ("
                            + failure.mirror().name() + ")");
                }

                @Override
                public void runtimeFailed(String folder, Message message) {
                    // A runtime that failed on one mirror's download was named just now.
                    if (!message.equals(lastFailure)) {
                        err.println("leia: " + Messages.english(message));
                    }
                }
            };
        }

        /** A line per jar written to {@code log}, and a warning per failure. */
        static Listener logging(Logger log) {
            return new Listener() {
                @Override
                public void jarDone(String folder, String jar, JarDone how, long size) {
                    if (how == JarDone.WRITTEN) {
                        log.info(() -> "Refreshed the runtime's jar " + folder + "/" + jar + " from leia.jar");
                    }
                }

                @Override
                public void runtimeFailed(String folder, Message message) {
                    log.warning(() -> "Cannot refresh the runtime " + folder + ": " + Messages.english(message));
                }
            };
        }
    }

    /**
     * Reads the folders of {@code runtimes} from {@code leia.jar}, and finds the Lucene jars that
     * aren't there or don't match. Writes and downloads nothing.
     *
     * @throws InstallException if {@code leia.jar} lacks a runtime's jars, or a jar can't be read
     */
    public Plan plan(List<RuntimeCatalog.Known> runtimes) throws InstallException {
        List<RuntimePlan> plans = new ArrayList<>();
        for (RuntimeCatalog.Known known : runtimes) {
            plans.add(plan(known));
        }
        return new Plan(plans);
    }

    private RuntimePlan plan(RuntimeCatalog.Known known) throws InstallException {
        String folderName = known.folder();
        byte[] adapter = resource(folderName, known.adapterJar());
        List<RuntimeCatalog.ListedJar> listed = list(folderName, known.adapterJar(), adapter);
        Path folder = runtimesDir.resolve(folderName);
        List<Download> downloads = new ArrayList<>();
        List<RuntimeCatalog.ListedJar> kept = new ArrayList<>();
        for (RuntimeCatalog.ListedJar jar : listed) {
            String mavenPath = jar.mavenPath();
            if (mavenPath == null) {
                continue;
            }
            Path target = folder.resolve(jar.name());
            if (Files.isRegularFile(target) && sha256(target).equals(jar.sha256())) {
                kept.add(jar);
            } else {
                downloads.add(new Download(
                        folderName,
                        jar,
                        repository().resolve(mavenPath),
                        caches.find(mavenPath, jar).orElse(null)));
            }
        }
        return new RuntimePlan(known, adapter, listed, downloads, kept);
    }

    /** What will be downloaded for {@code chosen}, with where from and what each jar is checked against. */
    public void printListing(Plan plan, Set<RuntimeCatalog.Known> chosen, PrintStream out) {
        List<RuntimePlan> runtimes = plan.runtimes().stream()
                .filter(runtime -> chosen.contains(runtime.known()))
                .toList();
        out.println(Messages.english(source()) + ",");
        out.println("and checks each against the SHA-256 and size that leia's build recorded:");
        out.println();
        for (RuntimePlan runtime : runtimes) {
            for (Download download : runtime.downloads()) {
                out.println("  " + download.folder() + "/" + download.jar().name() + ", "
                        + Units.size(download.jar().size()));
                LocalCaches.Local local = download.local();
                out.println(
                        local != null
                                ? "    copied from " + local.file() + " ("
                                        + local.cache().name() + ")"
                                : "    " + download.uri());
                out.println("    SHA-256 " + download.jar().sha256());
            }
        }
        out.println();
        out.println("leia's own jars, the adapters and leia-core, come from leia.jar and aren't downloaded.");
        List<Download> copies = runtimes.stream()
                .flatMap(runtime -> runtime.localCopies().stream())
                .toList();
        if (!copies.isEmpty()) {
            long copied =
                    copies.stream().mapToLong(download -> download.jar().size()).sum();
            long downloaded =
                    runtimes.stream().mapToLong(RuntimePlan::downloadSize).sum();
            long all = runtimes.stream()
                    .mapToLong(runtime -> runtime.downloads().size())
                    .sum();
            out.println(Units.count(copies.size(), "jar") + ", " + Units.size(copied)
                    + ", come from local caches and aren't downloaded; "
                    + Units.count(all - copies.size(), "jar") + ", " + Units.size(downloaded)
                    + ", are.");
        }
        int kept = runtimes.stream().mapToInt(runtime -> runtime.kept().size()).sum();
        if (kept > 0) {
            out.println(
                    Units.count(kept, "jar") + " already there and matching " + (kept == 1 ? "is" : "are") + " kept.");
        }
        if (mirrors.size() > 1) {
            out.println();
            out.println("The mirrors, in the order they are tried when a download fails:");
            for (int i = 0; i < mirrors.size(); i++) {
                out.println("  " + (i + 1) + ". " + mirrors.get(i).name() + "  "
                        + mirrors.get(i).uri() + origin(mirrors.get(i)));
            }
        }
    }

    /** Where a mirror comes from, if not from leia's own list, such as {@code " (--download-url)"}. */
    public static String origin(Mirror mirror) {
        return Mirrors.origin(MirrorOrigin.valueOf(mirror.origin().name()));
    }

    /** Where the Lucene jars come from, as a sentence without its end. */
    public Message source() {
        Mirror first = mirrors.getFirst();
        Arg others = Arg.number("others", mirrors.size() - 1L);
        return first.uri().equals(Mirrors.CENTRAL)
                ? Messages.of("client-install-source-central", Arg.text("central", Mirrors.CENTRAL.toString()), others)
                : Messages.of(
                        "client-install-source-mirror",
                        Arg.text("mirror", first.label()),
                        Mirrors.originArg(MirrorOrigin.valueOf(first.origin().name())),
                        others);
    }

    /**
     * Installs the runtimes of {@code plan} that need no download, which only refreshes leia's own
     * jars and removes stale ones, and then those of {@code chosen}. Leaves every other runtime's
     * folder alone. A runtime that fails doesn't stop the others; once {@code cancelled}, the current
     * one stops at its next buffer, and the rest aren't begun.
     *
     * @return how each runtime it took on ended, in the plan's order
     */
    public Outcome install(Plan plan, Set<RuntimeCatalog.Known> chosen, Listener listener, BooleanSupplier cancelled) {
        return install(plan, chosen, listener, cancelled, MirrorChooser.fallback());
    }

    /**
     * {@link #install(Plan, Set, Listener, BooleanSupplier)}, asking {@code chooser} what to do when
     * a jar's download from a mirror fails (ADR 0124). The mirror it retries from is the one the
     * install goes on with. Once the user aborts, the runtime fails and the rest are cancelled.
     */
    public Outcome install(
            Plan plan,
            Set<RuntimeCatalog.Known> chosen,
            Listener listener,
            BooleanSupplier cancelled,
            MirrorChooser chooser) {
        return install(plan, chosen, listener, cancelled, chooser, true);
    }

    /**
     * {@link #install(Plan, Set, Listener, BooleanSupplier, MirrorChooser)}, removing the jars that
     * the lists don't name from the folders it installs into only if {@code removeStale}. The
     * window of {@code D} passes false: it proposes them through {@link #unused}, and {@link
     * #remove} removes those the user left checked (ADR 0133).
     */
    public Outcome install(
            Plan plan,
            Set<RuntimeCatalog.Known> chosen,
            Listener listener,
            BooleanSupplier cancelled,
            MirrorChooser chooser,
            boolean removeStale) {
        // Those without downloads first: they are quick, and a cancel then only stops chosen ones.
        List<RuntimePlan> taken = new ArrayList<>();
        plan.runtimes().stream().filter(runtime -> !runtime.needsDownload()).forEach(taken::add);
        plan.runtimes().stream()
                .filter(runtime -> runtime.needsDownload() && chosen.contains(runtime.known()))
                .forEach(taken::add);
        Map<RuntimeCatalog.Known, Result> results = new LinkedHashMap<>();
        HttpClient.Builder builder =
                HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).followRedirects(HttpClient.Redirect.NORMAL);
        // -Djava.net.useSystemProxies=true makes it the system's.
        ProxySelector proxies = ProxySelector.getDefault();
        if (proxies != null) {
            builder.proxy(proxies);
        }
        ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor(
                Thread.ofPlatform().daemon().name("leia-download-watchdog").factory());
        try (HttpClient client = builder.build()) {
            Run run = new Run(client, listener, cancelled, chooser, watchdog, removeStale);
            for (RuntimePlan runtime : taken) {
                if (cancelled.getAsBoolean() || run.aborted) {
                    results.put(runtime.known(), new Result.Cancelled());
                    continue;
                }
                try {
                    install(run, runtime);
                    results.put(runtime.known(), new Result.Installed());
                } catch (InstallException e) {
                    results.put(runtime.known(), new Result.Failed(e.words(), e.details()));
                    listener.runtimeFailed(runtime.known().folder(), e.words());
                } catch (AbortedException e) {
                    run.aborted = true;
                    Message message = Messages.embedding("client-install-stopped", e.words());
                    results.put(runtime.known(), new Result.Failed(message));
                    listener.runtimeFailed(runtime.known().folder(), message);
                } catch (CancelledException _) {
                    results.put(runtime.known(), new Result.Cancelled());
                }
            }
        } finally {
            watchdog.shutdownNow();
        }
        Map<RuntimeCatalog.Known, Result> ordered = new LinkedHashMap<>();
        plan.runtimes().stream()
                .map(RuntimePlan::known)
                .filter(results::containsKey)
                .forEach(known -> ordered.put(known, results.get(known)));
        return new Outcome(ordered);
    }

    /**
     * What an install goes on with from one jar to the next: the mirror that worked last, and
     * whether the user stopped it.
     */
    private final class Run {
        final HttpClient client;
        final Listener listener;
        final BooleanSupplier cancelled;
        final MirrorChooser chooser;
        final ScheduledExecutorService watchdog;
        final boolean removeStale;
        final List<Mirror> runMirrors = new ArrayList<>(mirrors);
        Mirror current = mirrors.getFirst();
        boolean aborted;

        Run(
                HttpClient client,
                Listener listener,
                BooleanSupplier cancelled,
                MirrorChooser chooser,
                ScheduledExecutorService watchdog,
                boolean removeStale) {
            this.removeStale = removeStale;
            this.client = client;
            this.listener = listener;
            this.cancelled = cancelled;
            this.chooser = chooser;
            this.watchdog = watchdog;
        }
    }

    private void install(Run run, RuntimePlan runtime) throws InstallException, CancelledException, AbortedException {
        Listener listener = run.listener;
        BooleanSupplier cancelled = run.cancelled;
        RuntimeCatalog.Known known = runtime.known();
        String folderName = known.folder();
        Path folder = runtimesDir.resolve(folderName);
        try {
            Files.createDirectories(folder);
        } catch (IOException e) {
            throw new InstallException("client-install-cannot-create", Arg.text("path", folder.toString()), error(e));
        }
        Set<String> names = new HashSet<>();
        names.add(known.adapterJar());
        writeOwn(folder, known.adapterJar(), runtime.adapter(), listener);
        Map<String, Download> downloads = new LinkedHashMap<>();
        runtime.downloads().forEach(download -> downloads.put(download.jar().name(), download));
        for (RuntimeCatalog.ListedJar jar : runtime.listed()) {
            if (cancelled.getAsBoolean()) {
                throw new CancelledException();
            }
            names.add(jar.name());
            String mavenPath = jar.mavenPath();
            if (mavenPath == null) {
                writeOwn(folder, jar.name(), resource(folderName, jar.name()), listener);
            } else if (downloads.containsKey(jar.name())) {
                LocalCaches.Local local = downloads.get(jar.name()).local();
                if (local == null || !copyLocal(run, folder, jar, local)) {
                    fetch(run, folder, jar, mavenPath);
                }
            } else {
                listener.jarDone(folderName, jar.name(), JarDone.KEPT, jar.size());
            }
        }
        if (run.removeStale) {
            removeStale(folder, names, listener);
        }
    }

    /**
     * Rewrites leia's own jars in each runtime's folder that has an adapter, where they differ from
     * those of {@code leia.jar}, as after an upgrade of leia (ADR 0098): the jars that the list names
     * without a Maven path, then the adapter, so that a failure leaves the old adapter, which the
     * backend refuses as outdated. Creates no folder, downloads nothing and removes nothing; a Lucene
     * jar that the new list names and that isn't there leaves the runtime incomplete, for {@code D}.
     *
     * @return the runtimes that failed, with why, in the order of {@link RuntimeCatalog#KNOWN}
     */
    public Map<RuntimeCatalog.Known, String> refreshOwnJars(Listener listener) {
        Map<RuntimeCatalog.Known, String> failed = new LinkedHashMap<>();
        for (RuntimeCatalog.Known known : RuntimeCatalog.KNOWN) {
            Path folder = runtimesDir.resolve(known.folder());
            if (!Files.isRegularFile(folder.resolve(known.adapterJar()))) {
                continue;
            }
            try {
                byte[] adapter = resource(known.folder(), known.adapterJar());
                for (RuntimeCatalog.ListedJar jar : list(known.folder(), known.adapterJar(), adapter)) {
                    if (jar.mavenPath() == null) {
                        writeOwn(folder, jar.name(), resource(known.folder(), jar.name()), listener);
                    }
                }
                writeOwn(folder, known.adapterJar(), adapter, listener);
            } catch (InstallException e) {
                failed.put(known, e.getMessage());
                listener.runtimeFailed(known.folder(), e.words());
            }
        }
        return failed;
    }

    /**
     * A file or folder of {@code runtimes} that no runtime of this leia lists, and that {@code D}
     * proposes to remove (ADR 0133).
     *
     * @param path the file, or for {@link Kind#FOLDER} the folder
     * @param folder the runtime's folder it is in, or for a folder its own name
     * @param size the bytes of the file, or of the folder's files
     * @param files how many files: 1 for a file
     * @param names the file names: the folder's files, in order, or the file's own name
     * @param reason why it is unused, for the details
     */
    public record Unused(
            Path path, String folder, Kind kind, long size, int files, List<String> names, Message reason) {

        /** What it is. */
        public enum Kind {
            /** A jar that the runtime's lists don't name. */
            JAR,
            /** An unfinished download. */
            PART,
            /** A folder that no runtime of this leia is called. */
            FOLDER
        }

        private static final Pattern RUNTIME_FOLDER = Pattern.compile("lucene(\\d+)");

        public Unused {
            names = List.copyOf(names);
        }

        /**
         * Whether its row starts checked: every one but the folder of a Lucene newer than leia's
         * latest, which is probably a newer leia's runtime in a user folder that the two share (ADR
         * 0098).
         */
        public boolean proposed() {
            if (kind != Kind.FOLDER) {
                return true;
            }
            Matcher newest = RUNTIME_FOLDER.matcher(RuntimeCatalog.LATEST.folder());
            Matcher mine = RUNTIME_FOLDER.matcher(folder);
            if (!newest.matches() || !mine.matches()) {
                return true;
            }
            try {
                return Integer.parseInt(mine.group(1)) <= Integer.parseInt(newest.group(1));
            } catch (NumberFormatException _) {
                return false;
            }
        }

        /** The row's name: {@code lucene9/lucene-core-9.11.1.jar}, or {@code lucene8/}. */
        public String label() {
            return kind == Kind.FOLDER ? folder + "/" : folder + "/" + path.getFileName();
        }
    }

    /**
     * What {@link #remove} did.
     *
     * @param removed what it removed completely
     * @param failures a line for each file or folder it couldn't remove, and why
     */
    public record Removed(List<Unused> removed, List<Message> failures) {

        public Removed {
            removed = List.copyOf(removed);
            failures = List.copyOf(failures);
        }

        /** The files removed: those of a folder count one by one. */
        public int fileCount() {
            return removed.stream().mapToInt(Unused::files).sum();
        }

        /** The bytes removed. */
        public long bytes() {
            return removed.stream().mapToLong(Unused::size).sum();
        }
    }

    /**
     * What {@code runtimes} holds that no runtime of this leia uses (ADR 0133). Reads only.
     *
     * <ul>
     *   <li>In each known runtime's folder, the {@code .part} files, and the {@code .jar} files that
     *       neither the adapter, nor the list of the adapter {@code leia.jar} embeds, nor the list of
     *       the adapter that is there names. The union is safe to remove: a loaded runtime's class
     *       loader holds only its adapter and the jars its list names, and an older adapter may still
     *       have open those that its own list names.
     *   <li>Each other folder that holds only {@code .jar} and {@code .part} files, with a {@code
     *       leia-*.jar} among them, as one row, for example the folder of an older leia's runtime.
     * </ul>
     *
     * Anything else is left alone.
     */
    public List<Unused> unused() {
        if (!Files.isDirectory(runtimesDir)) {
            return List.of();
        }
        List<Unused> found = new ArrayList<>();
        Set<String> known = new HashSet<>();
        for (RuntimeCatalog.Known runtime : RuntimeCatalog.KNOWN) {
            known.add(runtime.folder());
            Path folder = runtimesDir.resolve(runtime.folder());
            if (Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) {
                unusedFiles(runtime, folder, found);
            }
        }
        List<Path> others = new ArrayList<>();
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(runtimesDir)) {
            for (Path entry : entries) {
                if (!known.contains(entry.getFileName().toString())) {
                    others.add(entry);
                }
            }
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Cannot list " + runtimesDir, e);
        }
        others.sort(Comparator.comparing(entry -> entry.getFileName().toString()));
        for (Path entry : others) {
            Unused folder = unusedFolder(entry);
            if (folder != null) {
                found.add(folder);
            }
        }
        return List.copyOf(found);
    }

    private void unusedFiles(RuntimeCatalog.Known runtime, Path folder, List<Unused> found) {
        Set<String> keep = new HashSet<>();
        keep.add(runtime.adapterJar());
        try {
            byte[] embedded = resource(runtime.folder(), runtime.adapterJar());
            list(runtime.folder(), runtime.adapterJar(), embedded).forEach(jar -> keep.add(jar.name()));
        } catch (InstallException e) {
            // Without the list of this leia, nothing can be said to be unused.
            LOG.log(Level.FINE, () -> "Not looking for unused files in " + folder + ": " + e.getMessage());
            return;
        }
        Path adapter = folder.resolve(runtime.adapterJar());
        if (Files.isRegularFile(adapter)) {
            try {
                list(runtime.folder(), runtime.adapterJar(), Files.readAllBytes(adapter))
                        .forEach(jar -> keep.add(jar.name()));
            } catch (InstallException | IOException e) {
                LOG.log(Level.FINE, () -> "Cannot read the list of " + adapter + ": " + e);
            }
        }
        Message reason = Messages.of("client-install-unlisted", Arg.text("adapter", runtime.adapterJar()));
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder)) {
            entries.forEach(files::add);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Cannot list " + folder, e);
            return;
        }
        files.sort(Comparator.comparing(file -> file.getFileName().toString()));
        for (Path file : files) {
            String name = file.getFileName().toString();
            String lower = name.toLowerCase(Locale.ROOT);
            if (!Files.isRegularFile(file)) {
                continue;
            }
            boolean part = lower.endsWith(PART);
            if (part || (lower.endsWith(".jar") && !keep.contains(name))) {
                found.add(new Unused(
                        file,
                        runtime.folder(),
                        part ? Unused.Kind.PART : Unused.Kind.JAR,
                        sizeOf(file),
                        1,
                        List.of(name),
                        part ? Messages.of("client-install-unfinished") : reason));
            }
        }
    }

    /** The folder as one row if it qualifies, else null. */
    private @Nullable Unused unusedFolder(Path entry) {
        String name = entry.getFileName().toString();
        if (RuntimeCatalog.KNOWN.stream().anyMatch(known -> known.folder().equals(name))) {
            return null;
        }
        if (!Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) {
            return null;
        }
        List<String> names = new ArrayList<>();
        long size = 0;
        boolean adapter = false;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(entry)) {
            for (Path file : files) {
                String fileName = file.getFileName().toString();
                String lower = fileName.toLowerCase(Locale.ROOT);
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                        || !(lower.endsWith(".jar") || lower.endsWith(PART))) {
                    LOG.log(Level.FINE, () -> "Leaving " + entry + " alone: it holds " + fileName);
                    return null;
                }
                adapter |= lower.startsWith("leia-") && lower.endsWith(".jar");
                names.add(fileName);
                size += sizeOf(file);
            }
        } catch (IOException e) {
            LOG.log(Level.FINE, "Cannot list " + entry, e);
            return null;
        }
        if (!adapter) {
            LOG.log(Level.FINE, () -> "Leaving " + entry + " alone: it has no leia-*.jar");
            return null;
        }
        Collections.sort(names);
        return new Unused(
                entry,
                name,
                Unused.Kind.FOLDER,
                size,
                names.size(),
                names,
                Messages.of("client-install-no-such-runtime", Arg.text("folder", name)));
    }

    private static long sizeOf(Path file) {
        try {
            return Files.size(file);
        } catch (IOException _) {
            return 0;
        }
    }

    /**
     * Removes {@code chosen}, which {@link #unused} found, after checking each again: a file must
     * still be a regular file below {@code runtimes}, and a folder must still qualify. A folder goes
     * file by file, then itself. A file that can't be removed, such as a jar that Windows holds open,
     * is a line of {@link Removed#failures}, and doesn't stop the rest. Each file removed is a
     * {@link JarDone#REMOVED} to {@code listener}.
     */
    public Removed remove(List<Unused> chosen, Listener listener) {
        List<Unused> removed = new ArrayList<>();
        List<Message> failures = new ArrayList<>();
        Path root = runtimesDir.toAbsolutePath().normalize();
        for (Unused each : chosen) {
            Path path = each.path().toAbsolutePath().normalize();
            if (!isBelow(root, path, each.kind() == Unused.Kind.FOLDER ? 1 : 2)) {
                failures.add(Messages.of(
                        "client-install-not-below",
                        Arg.text("path", each.path().toString()),
                        Arg.text("kind", each.kind() == Unused.Kind.FOLDER ? "folder" : "file"),
                        Arg.text("dir", runtimesDir.toString())));
                continue;
            }
            try {
                if (each.kind() == Unused.Kind.FOLDER) {
                    if (removeFolder(each, listener)) {
                        removed.add(each);
                    }
                } else if (removeFile(each, path, listener)) {
                    removed.add(each);
                }
            } catch (IOException e) {
                failures.add(Messages.of(
                        "client-install-cannot-remove",
                        Arg.text("path", each.path().toString()),
                        error(e)));
            } catch (NotRemovable e) {
                failures.add(e.words);
            }
        }
        return new Removed(removed, failures);
    }

    /** What isn't removed because it changed since it was found. */
    private static final class NotRemovable extends Exception {

        @Serial
        private static final long serialVersionUID = 1L;

        @SuppressWarnings("serial") // a record of strings and lists of records, never serialized
        private final Message words;

        NotRemovable(String key, Path path) {
            this(Messages.of(key, Arg.text("path", path.toString())));
        }

        private NotRemovable(Message words) {
            super(words.fallback());
            this.words = words;
        }
    }

    /** @return whether it was removed; false if it was gone already */
    private boolean removeFile(Unused each, Path path, Listener listener) throws IOException, NotRemovable {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            return false;
        }
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new NotRemovable("client-install-not-a-file", each.path());
        }
        Files.delete(path);
        listener.jarDone(each.folder(), path.getFileName().toString(), JarDone.REMOVED, 0);
        return true;
    }

    /** Whether {@code path} is {@code depth} names below {@code root}. */
    private static boolean isBelow(Path root, Path path, int depth) {
        return path.startsWith(root) && path.getNameCount() == root.getNameCount() + depth;
    }

    /** @return whether it was removed; false if it was gone already */
    private boolean removeFolder(Unused each, Listener listener) throws IOException, NotRemovable {
        Path path = each.path();
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            return false;
        }
        Unused now = unusedFolder(path);
        if (now == null) {
            throw new NotRemovable("client-install-folder-changed", path);
        }
        for (String name : now.names()) {
            Files.delete(path.resolve(name));
            listener.jarDone(each.folder(), name, JarDone.REMOVED, 0);
        }
        Files.delete(path);
        return true;
    }

    /** One of leia's jars, embedded in {@code leia.jar}. */
    private byte[] resource(String folder, String jar) throws InstallException {
        String name = RuntimeCatalog.EMBEDDED + folder + "/" + jar;
        try (InputStream in = resourceLoader.getResourceAsStream(name)) {
            if (in == null) {
                throw new InstallException("client-install-lacks-resource", Arg.text("name", name));
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new InstallException("client-install-cannot-read-resource", Arg.text("name", name), error(e));
        }
    }

    /** The list in an adapter jar. */
    private static List<RuntimeCatalog.ListedJar> list(String folder, String name, byte[] adapter)
            throws InstallException {
        try (JarInputStream jar = new JarInputStream(new ByteArrayInputStream(adapter))) {
            for (JarEntry entry = jar.getNextJarEntry(); entry != null; entry = jar.getNextJarEntry()) {
                if (entry.getName().equals(RuntimeCatalog.LIST)) {
                    return RuntimeCatalog.listedJars(jar);
                }
            }
        } catch (IOException e) {
            throw new InstallException(
                    "client-install-cannot-read-list",
                    Arg.text("folder", folder),
                    Arg.text("name", name),
                    Arg.text("error", String.valueOf(e.getMessage())));
        }
        throw new InstallException(
                "client-install-no-list",
                Arg.text("folder", folder),
                Arg.text("name", name),
                Arg.text("list", RuntimeCatalog.LIST));
    }

    /** Writes one of leia's jars, unless it is there already. */
    private void writeOwn(Path folder, String name, byte[] content, Listener listener) throws InstallException {
        Path target = folder.resolve(name);
        String folderName = folder.getFileName().toString();
        if (Files.isRegularFile(target) && sha256(target).equals(sha256(content))) {
            listener.jarDone(folderName, name, JarDone.KEPT, content.length);
            return;
        }
        Path part = null;
        try {
            part = Files.createTempFile(folder, name, PART);
            Files.write(part, content);
            move(part, target);
        } catch (IOException e) {
            delete(part);
            throw new InstallException("client-install-cannot-write", Arg.text("path", target.toString()), error(e));
        }
        listener.jarDone(folderName, name, JarDone.WRITTEN, content.length);
    }

    /**
     * Copies a Lucene jar from a local cache (ADR 0125), checking it again, since the cache may have
     * changed since the plan, and moves it into place once it matches.
     *
     * @return whether it was copied; if not, the jar is downloaded instead
     */
    private boolean copyLocal(Run run, Path folder, RuntimeCatalog.ListedJar jar, LocalCaches.Local local)
            throws InstallException, CancelledException {
        String folderName = folder.getFileName().toString();
        Path part = null;
        try {
            part = Files.createTempFile(folder, jar.name(), PART);
            MessageDigest digest = newDigest();
            long size;
            try (InputStream in = new DigestInputStream(Files.newInputStream(local.file()), digest)) {
                size = Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
            }
            String sha256 = HexFormat.of().formatHex(digest.digest());
            if (run.cancelled.getAsBoolean()) {
                throw new CancelledException();
            }
            if (size != jar.size() || !sha256.equals(jar.sha256())) {
                delete(part);
                LOG.info(() -> local.file() + " no longer matches " + jar.name() + "; downloading it instead");
                return false;
            }
            move(part, folder.resolve(jar.name()));
            run.listener.jarCopied(folderName, jar.name(), size, local);
            return true;
        } catch (CancelledException e) {
            delete(part);
            throw e;
        } catch (IOException e) {
            delete(part);
            if (part == null) {
                throw new InstallException(
                        "client-install-cannot-write",
                        Arg.text("path", folder.resolve(jar.name()).toString()),
                        error(e));
            }
            LOG.info(() -> "Cannot copy " + local.file() + ": " + e + "; downloading it instead");
            return false;
        }
    }

    /**
     * Downloads a Lucene jar from the mirror the install goes on with; when that fails, asks the
     * chooser, and retries from the mirror it names until one works, or it gives up (ADR 0124).
     */
    private void fetch(Run run, Path folder, RuntimeCatalog.ListedJar jar, String mavenPath)
            throws InstallException, CancelledException, AbortedException {
        String folderName = folder.getFileName().toString();
        Set<URI> tried = new LinkedHashSet<>();
        List<Message> failures = new ArrayList<>();
        while (true) {
            Mirror mirror = run.current;
            try {
                download(run, folder, jar, mirror, mirror.resolve(mavenPath));
                return;
            } catch (DownloadFailed e) {
                MirrorChooser.Failure failure =
                        new MirrorChooser.Failure(folderName, jar.name(), mirror, e.reason, e.words);
                tried.add(mirror.uri());
                failures.add(Messages.embedding(
                        "client-install-mirror-failed", e.reason, Arg.text("mirror", mirror.name())));
                // INFO: --download-runtimes shows its warnings on stderr, where the listener named it.
                LOG.info(() -> Messages.english(failure.message()) + " (" + mirror.label() + ")");
                run.listener.mirrorFailed(failure);
                if (run.cancelled.getAsBoolean()) {
                    throw new CancelledException();
                }
                MirrorChooser.Choice choice =
                        run.chooser.choose(failure, List.copyOf(run.runMirrors), Set.copyOf(tried));
                if (run.cancelled.getAsBoolean()) {
                    throw new CancelledException();
                }
                switch (choice) {
                    case MirrorChooser.Choice.Retry retry -> {
                        if (run.runMirrors.stream()
                                .noneMatch(known ->
                                        known.uri().equals(retry.mirror().uri()))) {
                            run.runMirrors.add(retry.mirror());
                        }
                        run.current = retry.mirror();
                    }
                    case MirrorChooser.Choice.Skip _ ->
                        throw new InstallException(
                                tried.size() == 1
                                        ? e.words
                                        : Messages.of(
                                                "client-install-all-mirrors-failed",
                                                Arg.text("jar", jar.name()),
                                                Arg.number("mirrors", tried.size())),
                                tried.size() == 1 ? List.of() : failures);
                    case MirrorChooser.Choice.Abort _ -> throw new AbortedException(e.words);
                }
            }
        }
    }

    /**
     * Downloads a Lucene jar from {@code uri}, and moves it into place once it matches. Checks for
     * a cancel after each buffer, and then leaves nothing behind. A mirror that sends no byte for
     * {@link #mirrorTimeout} has timed out.
     */
    private void download(Run run, Path folder, RuntimeCatalog.ListedJar jar, Mirror mirror, URI uri)
            throws InstallException, CancelledException, DownloadFailed {
        Path target = folder.resolve(jar.name());
        String folderName = folder.getFileName().toString();
        run.listener.jarStarted(folderName, jar.name(), jar.size());
        Path part = null;
        AtomicBoolean idle = new AtomicBoolean();
        ScheduledFuture<?> watch = null;
        try {
            part = Files.createTempFile(folder, jar.name(), PART);
            HttpResponse<InputStream> response = run.client.send(
                    HttpRequest.newBuilder(uri).timeout(mirrorTimeout).GET().build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            MessageDigest digest = newDigest();
            long size = 0;
            AtomicLong lastBytes = new AtomicLong(System.nanoTime());
            InputStream raw = response.body();
            watch = watch(run.watchdog, raw, lastBytes, idle);
            try (InputStream body = new DigestInputStream(raw, digest);
                    OutputStream file = Files.newOutputStream(part)) {
                if (response.statusCode() != 200) {
                    throw new DownloadFailed(
                            jar.name(),
                            uri,
                            Arg.text("reason", "http"),
                            Arg.text("status", Integer.toString(response.statusCode())));
                }
                byte[] buffer = new byte[BUFFER];
                for (int n = body.read(buffer); n >= 0; n = body.read(buffer)) {
                    lastBytes.set(System.nanoTime());
                    file.write(buffer, 0, n);
                    size += n;
                    run.listener.bytes(n);
                    if (run.cancelled.getAsBoolean()) {
                        throw new CancelledException();
                    }
                }
            }
            String sha256 = HexFormat.of().formatHex(digest.digest());
            if (size != jar.size() || !sha256.equals(jar.sha256())) {
                throw new DownloadFailed(
                        jar.name(),
                        uri,
                        Arg.text("reason", "mismatch"),
                        Arg.text("size", Long.toString(size)),
                        Arg.text("sha256", sha256),
                        Arg.text("expected-size", Long.toString(jar.size())),
                        Arg.text("expected-sha256", jar.sha256()));
            }
            move(part, target);
            run.listener.jarDownloaded(folderName, jar.name(), size, mirror);
        } catch (DownloadFailed | CancelledException e) {
            delete(part);
            throw e;
        } catch (HttpTimeoutException _) {
            delete(part);
            throw new DownloadFailed(
                    jar.name(), uri, Arg.text("reason", "no-answer"), Arg.number("seconds", mirrorTimeout.toSeconds()));
        } catch (IOException e) {
            delete(part);
            if (idle.get()) {
                throw new DownloadFailed(
                        jar.name(),
                        uri,
                        Arg.text("reason", "no-bytes"),
                        Arg.number("seconds", mirrorTimeout.toSeconds()));
            }
            if (part == null) {
                // The folder can't be written: no mirror helps.
                throw new InstallException(
                        "client-install-cannot-download-to",
                        Arg.text("jar", jar.name()),
                        Arg.text("uri", uri.toString()),
                        Arg.text("path", target.toString()),
                        error(e));
            }
            if (e instanceof ConnectException && e.getMessage() == null) {
                throw new DownloadFailed(jar.name(), uri, Arg.text("reason", "connect"));
            }
            throw new DownloadFailed(
                    jar.name(),
                    uri,
                    Arg.text("reason", e instanceof ConnectException ? "connect-detail" : "other"),
                    Arg.text(
                            "detail",
                            e instanceof ConnectException ? String.valueOf(e.getMessage()) : String.valueOf(e)));
        } catch (InterruptedException _) {
            delete(part);
            Thread.currentThread().interrupt();
            throw new InstallException(
                    "client-install-interrupted", Arg.text("jar", jar.name()), Arg.text("uri", uri.toString()));
        } finally {
            if (watch != null) {
                watch.cancel(false);
            }
        }
    }

    /** Closes {@code body} once no bytes arrived for {@link #mirrorTimeout}, which ends a read that waits. */
    private ScheduledFuture<?> watch(
            ScheduledExecutorService watchdog, InputStream body, AtomicLong lastBytes, AtomicBoolean idle) {
        long limit = mirrorTimeout.toNanos();
        long period = Math.max(mirrorTimeout.toMillis() / 4, 10);
        return watchdog.scheduleAtFixedRate(
                () -> {
                    if (!idle.get() && System.nanoTime() - lastBytes.get() > limit) {
                        idle.set(true);
                        try {
                            body.close();
                        } catch (IOException _) {
                            // The read that waits fails either way.
                        }
                    }
                },
                period,
                period,
                TimeUnit.MILLISECONDS);
    }

    /** Removes the jars and unfinished downloads in {@code folder} that aren't {@code names}. */
    private void removeStale(Path folder, Set<String> names, Listener listener) throws InstallException {
        List<Path> stale = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder)) {
            for (Path file : files) {
                String name = file.getFileName().toString();
                String lower = name.toLowerCase(Locale.ROOT);
                if (Files.isRegularFile(file)
                        && (lower.endsWith(PART) || (lower.endsWith(".jar") && !names.contains(name)))) {
                    stale.add(file);
                }
            }
            for (Path file : stale) {
                Files.delete(file);
                listener.jarDone(
                        folder.getFileName().toString(), file.getFileName().toString(), JarDone.REMOVED, 0);
            }
        } catch (IOException e) {
            throw new InstallException(
                    "client-install-cannot-remove-old", Arg.text("path", folder.toString()), error(e));
        }
    }

    /** The JDK's words for {@code e}, as {@code $error}. */
    private static Arg error(Exception e) {
        return Arg.text("error", e.toString());
    }

    private static void move(Path part, Path target) throws IOException {
        try {
            Files.move(part, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException _) {
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void delete(@Nullable Path part) {
        if (part == null) {
            return;
        }
        try {
            Files.deleteIfExists(part);
        } catch (IOException _) {
            // Removed by the next install.
        }
    }

    static String sha256(Path file) throws InstallException {
        MessageDigest digest = newDigest();
        try (InputStream in = new DigestInputStream(Files.newInputStream(file), digest)) {
            in.transferTo(OutputStream.nullOutputStream());
        } catch (IOException e) {
            throw new InstallException("client-install-cannot-read", Arg.text("path", file.toString()), error(e));
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static String sha256(byte[] content) {
        return HexFormat.of().formatHex(newDigest().digest(content));
    }

    private static MessageDigest newDigest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java has SHA-256", e);
        }
    }
}
