package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.i18n.LanguageStore;
import io.github.mfuerstenau.leia.client.log.LogBuffer;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeService;
import io.github.mfuerstenau.leia.client.update.Updates;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.history.GetHistoryResult;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.ReopenIndexResult;
import io.github.mfuerstenau.leia.protocol.jars.AddJarsResult;
import io.github.mfuerstenau.leia.protocol.jars.LoadRuntimesResult;
import io.github.mfuerstenau.leia.protocol.job.CancelJobResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The {@link Backend} of a frontend that has the client's methods too (ADR 0137): a method of {@link
 * AppMethods} runs here, on the client's thread {@code leia-client}, in the order of the calls, never
 * on the backend thread; every other method goes on to the server's {@code Backend}. A method of
 * the client's waits for the server's calls made before it, so that, say, a {@code
 * startDocumentExport} right after an {@code openIndex} finds the index open; the server never waits
 * for the client, so this can't deadlock. {@code
 * cancelJob} stops a client's job, whose id is negative ({@link ClientJobs}), here, and any other on
 * the server.
 *
 * <p>It holds the screen sessions (ADR 0140), which run on the client's thread too, and sends their
 * notifications to the sink that {@link #listen} hands it. After each {@code openIndex}, {@code
 * reopenIndex} and {@code closeIndex}, they are brought up to the index.
 *
 * <p>It doesn't own the server's {@code Backend}: whoever started that closes it, after this.
 */
public final class AppBackend implements Backend, AutoCloseable {

    private static final Logger LOG = Logger.getLogger(AppBackend.class.getName());

    /** How long {@link #close} waits for the client's thread. */
    private static final Duration CLOSE_TIMEOUT = Duration.ofSeconds(10);

    /**
     * What the client's methods work with.
     *
     * @param history the recently opened paths, which only this backend uses from now on
     * @param runtimes the runtimes' install; null if leia doesn't run from {@code leia.jar}, or has no
     *     runtimes folder to write, so that the install's methods fail with {@code CANNOT_INSTALL}
     * @param home what {@code ~} in a typed path stands for (ADR 0147); null if not known
     * @param cwd what a relative typed path is resolved against
     * @param directory the {@code Directory} an open window starts with until one is chosen there
     *     (ADR 0020, ADR 0150)
     * @param log the last records leia logged, which the log windows show (ADR 0087, ADR 0151)
     * @param languages the user's languages and the language saved (ADR 0155 §8, §9)
     * @param exports the folder that an export streamed to a frontend on another machine is written
     *     to before it reads it (ADR 0158), in leia's cache folder; null if there is none, so that no
     *     export can be streamed
     * @param updates the update check's choice and the check itself (ADR 0171)
     */
    public record Services(
            History history,
            @Nullable RuntimeService runtimes,
            @Nullable Path home,
            Path cwd,
            DirectoryImpl directory,
            LogBuffer log,
            LanguageStore languages,
            @Nullable Path exports,
            Updates updates) {

        /** With a buffer that nothing logs to, and the bundled languages alone. */
        public Services(
                History history,
                @Nullable RuntimeService runtimes,
                @Nullable Path home,
                Path cwd,
                DirectoryImpl directory) {
            this(
                    history,
                    runtimes,
                    home,
                    cwd,
                    directory,
                    LogBuffer.detached(),
                    LanguageStore.none(),
                    null,
                    Updates.none());
        }

        /** With {@link DirectoryImpl#FS}. */
        public Services(History history, @Nullable RuntimeService runtimes, @Nullable Path home, Path cwd) {
            this(history, runtimes, home, cwd, DirectoryImpl.FS);
        }

        /** With the process's home and working directory. */
        public Services(History history, @Nullable RuntimeService runtimes, DirectoryImpl directory) {
            this(history, runtimes, processHome(), Path.of("").toAbsolutePath(), directory);
        }

        /** With the process's home and working directory, and {@link DirectoryImpl#FS}. */
        public Services(History history, @Nullable RuntimeService runtimes) {
            this(history, runtimes, DirectoryImpl.FS);
        }

        /** Without the runtimes' install. */
        public Services(History history) {
            this(history, null);
        }

        /** These, with the log windows showing the records of {@code log}. */
        public Services withLog(LogBuffer log) {
            return new Services(history, runtimes, home, cwd, directory, log, languages, exports, updates);
        }

        /** These, with the languages and the language saved of {@code languages}. */
        public Services withLanguages(LanguageStore languages) {
            return new Services(history, runtimes, home, cwd, directory, log, languages, exports, updates);
        }

        /** These, with the exports streamed written to {@code exports} first (ADR 0158). */
        public Services withExports(@Nullable Path exports) {
            return new Services(history, runtimes, home, cwd, directory, log, languages, exports, updates);
        }

        /** These, with the update check of {@code updates} (ADR 0171). */
        public Services withUpdates(Updates updates) {
            return new Services(history, runtimes, home, cwd, directory, log, languages, exports, updates);
        }

        /** The home of the user that runs the process; null if not known. */
        private static @Nullable Path processHome() {
            String home = System.getProperty("user.home", "");
            return home.isEmpty() ? null : Path.of(home);
        }
    }

    private final Backend server;
    private final Map<RpcMethod<?, ?>, AppHandler<?, ?>> handlers;
    private final ClientJobs jobs;
    private final OpenedIndex opened;
    private final ClientThread thread;
    private final Sessions sessions;
    private final UpdateHandler updates;

    /**
     * The last call that went on to the server, once this backend has taken its reply: the server
     * runs its calls in order, so the calls before it are done once it is.
     */
    private volatile CompletableFuture<?> lastServerCall = CompletableFuture.completedFuture(null);

    /**
     * With {@code handlers}, and those of the screen sessions.
     *
     * @throws IllegalStateException if a method of {@link AppMethods} has no handler
     * @throws IllegalArgumentException if a handler takes a method of the server's
     */
    AppBackend(Backend server, List<AppHandler<?, ?>> handlers, ClientJobs jobs, OpenedIndex opened) {
        this(server, handlers, jobs, opened, new Services(History.inMemory()));
    }

    /** As above, with the home and working directory of {@code services}, which typed paths are resolved against. */
    AppBackend(
            Backend server, List<AppHandler<?, ?>> handlers, ClientJobs jobs, OpenedIndex opened, Services services) {
        this(server, handlers, jobs, opened, services, new ClientThread());
    }

    private AppBackend(
            Backend server,
            List<AppHandler<?, ?>> handlers,
            ClientJobs jobs,
            OpenedIndex opened,
            Services services,
            ClientThread thread) {
        this.server = server;
        this.jobs = jobs;
        this.opened = opened;
        this.thread = thread;
        // The open windows open through this backend, so that the open index and the sessions follow.
        this.sessions = new Sessions(server, this::serverCall, thread, opened, services);
        List<AppHandler<?, ?>> all = new ArrayList<>(handlers);
        all.addAll(new OverviewHandler(sessions, opened).handlers());
        all.addAll(new TermsHandler(sessions, opened).handlers());
        all.addAll(new DocumentsHandler(sessions, opened).handlers());
        all.addAll(new SearchHandler(sessions, opened).handlers());
        all.addAll(new AnalysisHandler(sessions).handlers());
        all.addAll(new CommitsHandler(sessions).handlers());
        all.addAll(new CheckHandler(sessions).handlers());
        all.addAll(new ConvertHandler(sessions).handlers());
        all.addAll(new ExportWindowHandler(sessions).handlers());
        all.addAll(new RuntimesHandler(sessions).handlers());
        all.addAll(new OpenWindowHandler(sessions).handlers());
        all.addAll(new LogWindowHandler(sessions).handlers());
        this.updates = new UpdateHandler(services.updates(), server, thread);
        all.addAll(updates.handlers());
        this.handlers = all.stream().collect(Collectors.toUnmodifiableMap(AppHandler::method, Function.identity()));
        List<String> taken = all.stream()
                .map(AppHandler::method)
                .filter(Methods.ALL::contains)
                .map(RpcMethod::name)
                .toList();
        if (!taken.isEmpty()) {
            thread.close();
            throw new IllegalArgumentException("Methods of the server: " + taken);
        }
        List<String> unhandled = AppMethods.ALL.stream()
                .filter(method -> !this.handlers.containsKey(method))
                .map(RpcMethod::name)
                .toList();
        if (!unhandled.isEmpty()) {
            thread.close();
            throw new IllegalStateException("No handler for " + unhandled);
        }
        updates.start();
    }

    /** The client's methods for {@code services}, over the server's {@code server}. */
    public static AppBackend start(Backend server, Services services) {
        ClientJobs jobs = new ClientJobs();
        OpenedIndex opened = new OpenedIndex();
        return new AppBackend(server, handlers(server, services, jobs, opened), jobs, opened, services);
    }

    /** The handler of every method of {@link AppMethods}. */
    static List<AppHandler<?, ?>> handlers(Backend server, Services services, ClientJobs jobs, OpenedIndex opened) {
        History history = services.history();
        ExportHandler export = new ExportHandler(server, opened, jobs);
        InstallHandler install = new InstallHandler(services.runtimes(), jobs);
        LanguagesHandler languages = new LanguagesHandler(services.languages());
        return List.of(
                AppHandler.of(AppMethods.GET_HISTORY, _ -> new GetHistoryResult(history.paths())),
                AppHandler.of(AppMethods.ADD_HISTORY, params -> {
                    history.add(params.path());
                    return new GetHistoryResult(history.paths());
                }),
                AppHandler.of(AppMethods.GET_LANGUAGES, _ -> languages.get()),
                AppHandler.of(AppMethods.SET_LANGUAGE, languages::set),
                AppHandler.of(AppMethods.FORMAT_VALUES, ValuesHandler::format),
                AppHandler.of(AppMethods.START_DOCUMENT_EXPORT, export::start),
                AppHandler.of(AppMethods.GET_DOCUMENT_EXPORT, export::get),
                AppHandler.of(AppMethods.PLAN_RUNTIMES, install::plan),
                AppHandler.of(AppMethods.START_INSTALL, install::start),
                AppHandler.of(AppMethods.GET_INSTALL, install::get),
                AppHandler.of(AppMethods.ANSWER_INSTALL, install::answer),
                AppHandler.of(AppMethods.USE_MIRROR, install::useMirror),
                AppHandler.of(AppMethods.COMPLETE_PATH, params -> PathsHandler.complete(params, services.home())),
                AppHandler.of(AppMethods.LIST_DIRECTORY, params -> PathsHandler.list(params, services.home())),
                AppHandler.of(
                        AppMethods.CREATE_DIRECTORY,
                        params -> PathsHandler.createDirectory(
                                params,
                                services.home(),
                                opened.current()
                                        .map(OpenedIndex.State::indexDirs)
                                        .orElse(List.of()))));
    }

    /**
     * Sends the screen sessions' notifications to {@code sink} from now on (ADR 0140): on the
     * client's thread, so it must not block.
     */
    public void listen(NotificationSink sink) {
        sessions.listen(sink);
        updates.listen(sink);
    }

    @Override
    public <P, R> CompletableFuture<R> call(RpcMethod<P, R> method, P params) {
        Objects.requireNonNull(params, "params");
        if (method.equals(Methods.CANCEL_JOB) && ClientJobs.isClients(((JobParams) params).jobId())) {
            long jobId = ((JobParams) params).jobId();
            return run(method, params, () -> method.resultType().cast(new CancelJobResult(jobs.cancel(jobId))));
        }
        AppHandler<?, ?> handler = handlers.get(method);
        if (handler == null) {
            return serverCall(method, params);
        }
        // Safe: the handler is keyed by its own method(), which equals method.
        @SuppressWarnings("unchecked")
        AppHandler<P, R> typed = (AppHandler<P, R>) handler;
        return run(method, params, () -> typed.handle(params));
    }

    /** A method of the server's, after which the open index and the screen sessions follow its reply. */
    private <P, R> CompletableFuture<R> serverCall(RpcMethod<P, R> method, P params) {
        CompletableFuture<R> call = tracked(method, server.call(method, params));
        lastServerCall = call;
        return call;
    }

    /**
     * {@code call}, after which the open index is as its reply says (ADR 0137): {@code openIndex}
     * and {@code reopenIndex} put it there, {@code closeIndex} takes it away. A failure changes
     * nothing, as on the server. Then the screen sessions are brought up to it, on the client's
     * thread (ADR 0140): a method of a session after the reply finds the index as it says anyway.
     * After jars or runtimes were loaded, the analysis screens fetch their components again.
     */
    private <R> CompletableFuture<R> tracked(RpcMethod<?, R> method, CompletableFuture<R> call) {
        if (method.equals(Methods.OPEN_INDEX)) {
            return call.thenApply(result -> {
                opened.opened((OpenIndexResult) result);
                thread.execute(sessions::syncAll);
                return result;
            });
        }
        if (method.equals(Methods.REOPEN_INDEX)) {
            return call.thenApply(result -> {
                opened.reopened((ReopenIndexResult) result);
                thread.execute(sessions::syncAll);
                return result;
            });
        }
        if (method.equals(Methods.CLOSE_INDEX)) {
            return call.thenApply(result -> {
                opened.closed();
                thread.execute(sessions::syncAll);
                return result;
            });
        }
        // Jars and runtimes may bring components of analyzers (ADR 0144 §8).
        if (method.equals(Methods.ADD_JARS)) {
            return call.thenApply(result -> {
                if (!((AddJarsResult) result).jars().isEmpty()) {
                    thread.execute(sessions::extensionsChanged);
                }
                return result;
            });
        }
        if (method.equals(Methods.LOAD_RUNTIMES)) {
            return call.thenApply(result -> {
                if (!((LoadRuntimesResult) result).loaded().isEmpty()) {
                    thread.execute(sessions::extensionsChanged);
                }
                return result;
            });
        }
        return call;
    }

    /** What a call does on the client's thread. */
    @FunctionalInterface
    private interface Work<R> {
        R run() throws RpcException;
    }

    private <P, R> CompletableFuture<R> run(RpcMethod<P, R> method, P params, Work<R> work) {
        CompletableFuture<R> result = new CompletableFuture<>();
        CompletableFuture<?> before = lastServerCall;
        try {
            thread.submit(() -> {
                // Whether it succeeded or not: only that it is done.
                before.handle((_, _) -> null).join();
                complete(method, params, work, result);
            });
        } catch (RejectedExecutionException e) {
            result.completeExceptionally(new IllegalStateException("The client is closed", e));
        }
        return result;
    }

    // A LinkageError must still complete the future, as on the server (ADR 0088)
    @SuppressWarnings("java:S1181")
    private static <P, R> void complete(RpcMethod<P, R> method, P params, Work<R> work, CompletableFuture<R> result) {
        String name = method.name();
        // The log window's calls aren't logged: their views hold the log (ADR 0151).
        boolean logged = !AppMethods.UNLOGGED.contains(method);
        try {
            R value = work.run();
            if (logged) {
                LOG.fine(() -> name + " " + params + System.lineSeparator() + "-> " + value);
            }
            result.complete(value);
        } catch (RpcException e) {
            if (logged) {
                LOG.fine(() -> name + " " + params + System.lineSeparator() + "-> " + e.code() + ": " + e.getMessage());
            }
            result.completeExceptionally(e);
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, e, () -> "Method " + name + " failed");
            result.completeExceptionally(new RpcException(ErrorCode.INTERNAL_ERROR, "Internal error: " + e, e));
        } catch (Error e) {
            LOG.log(Level.SEVERE, e, () -> "Method " + name + " failed");
            result.completeExceptionally(e);
        }
    }

    /**
     * Stops the client's jobs, the screen sessions and their jobs, and the client's thread, then waits
     * for a runtimes window's install to end; calls after this fail. The server's {@code Backend}
     * stays open.
     */
    @Override
    public void close() {
        jobs.cancelAll();
        thread.execute(sessions::closeAll);
        try {
            if (!thread.close(CLOSE_TIMEOUT)) {
                LOG.warning("The client's thread did not stop in " + CLOSE_TIMEOUT);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        // A download that runs is cancelled, and leaves no unfinished file behind (ADR 0080, ADR 0148).
        sessions.running().cancelAndAwait();
    }
}
