package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeService;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.history.GetHistoryResult;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.ReopenIndexResult;
import io.github.mfuerstenau.leia.protocol.job.CancelJobResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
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
     */
    public record Services(History history, @Nullable RuntimeService runtimes) {

        /** Without the runtimes' install. */
        public Services(History history) {
            this(history, null);
        }
    }

    private final Backend server;
    private final Map<RpcMethod<?, ?>, AppHandler<?, ?>> handlers;
    private final ClientJobs jobs;
    private final OpenedIndex opened;
    private final ExecutorService executor;

    /**
     * The last call that went on to the server, once this backend has taken its reply: the server
     * runs its calls in order, so the calls before it are done once it is.
     */
    private volatile CompletableFuture<?> lastServerCall = CompletableFuture.completedFuture(null);

    /**
     * @throws IllegalStateException if a method of {@link AppMethods} has no handler
     * @throws IllegalArgumentException if a handler takes a method of the server's
     */
    AppBackend(Backend server, List<AppHandler<?, ?>> handlers, ClientJobs jobs, OpenedIndex opened) {
        this.server = server;
        this.jobs = jobs;
        this.opened = opened;
        this.handlers =
                handlers.stream().collect(Collectors.toUnmodifiableMap(AppHandler::method, Function.identity()));
        List<String> taken = handlers.stream()
                .map(AppHandler::method)
                .filter(Methods.ALL::contains)
                .map(RpcMethod::name)
                .toList();
        if (!taken.isEmpty()) {
            throw new IllegalArgumentException("Methods of the server: " + taken);
        }
        List<String> unhandled = AppMethods.ALL.stream()
                .filter(method -> !this.handlers.containsKey(method))
                .map(RpcMethod::name)
                .toList();
        if (!unhandled.isEmpty()) {
            throw new IllegalStateException("No handler for " + unhandled);
        }
        this.executor = Executors.newSingleThreadExecutor(
                Thread.ofPlatform().name("leia-client").daemon().factory());
    }

    /** The client's methods for {@code services}, over the server's {@code server}. */
    public static AppBackend start(Backend server, Services services) {
        ClientJobs jobs = new ClientJobs();
        OpenedIndex opened = new OpenedIndex();
        return new AppBackend(server, handlers(server, services, jobs, opened), jobs, opened);
    }

    /** The handler of every method of {@link AppMethods}. */
    static List<AppHandler<?, ?>> handlers(Backend server, Services services, ClientJobs jobs, OpenedIndex opened) {
        History history = services.history();
        ExportHandler export = new ExportHandler(server, opened, jobs);
        InstallHandler install = new InstallHandler(services.runtimes(), jobs);
        return List.of(
                AppHandler.of(AppMethods.GET_HISTORY, _ -> new GetHistoryResult(history.paths())),
                AppHandler.of(AppMethods.ADD_HISTORY, params -> {
                    history.add(params.path());
                    return new GetHistoryResult(history.paths());
                }),
                AppHandler.of(AppMethods.FORMAT_VALUES, ValuesHandler::format),
                AppHandler.of(AppMethods.START_DOCUMENT_EXPORT, export::start),
                AppHandler.of(AppMethods.GET_DOCUMENT_EXPORT, export::get),
                AppHandler.of(AppMethods.PLAN_RUNTIMES, install::plan),
                AppHandler.of(AppMethods.START_INSTALL, install::start),
                AppHandler.of(AppMethods.GET_INSTALL, install::get),
                AppHandler.of(AppMethods.ANSWER_INSTALL, install::answer),
                AppHandler.of(AppMethods.USE_MIRROR, install::useMirror));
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
            CompletableFuture<R> call = tracked(method, server.call(method, params));
            lastServerCall = call;
            return call;
        }
        // Safe: the handler is keyed by its own method(), which equals method.
        @SuppressWarnings("unchecked")
        AppHandler<P, R> typed = (AppHandler<P, R>) handler;
        return run(method, params, () -> typed.handle(params));
    }

    /**
     * {@code call}, after which the open index is as its reply says (ADR 0137): {@code openIndex}
     * and {@code reopenIndex} put it there, {@code closeIndex} takes it away. A failure changes
     * nothing, as on the server.
     */
    private <R> CompletableFuture<R> tracked(RpcMethod<?, R> method, CompletableFuture<R> call) {
        if (method.equals(Methods.OPEN_INDEX)) {
            return call.thenApply(result -> {
                opened.opened((OpenIndexResult) result);
                return result;
            });
        }
        if (method.equals(Methods.REOPEN_INDEX)) {
            return call.thenApply(result -> {
                opened.reopened((ReopenIndexResult) result);
                return result;
            });
        }
        if (method.equals(Methods.CLOSE_INDEX)) {
            return call.thenApply(result -> {
                opened.closed();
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
            executor.execute(() -> {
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
        try {
            R value = work.run();
            LOG.fine(() -> name + " " + params + System.lineSeparator() + "-> " + value);
            result.complete(value);
        } catch (RpcException e) {
            LOG.fine(() -> name + " " + params + System.lineSeparator() + "-> " + e.code() + ": " + e.getMessage());
            result.completeExceptionally(e);
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, e, () -> "Method " + name + " failed");
            result.completeExceptionally(new RpcException(ErrorCode.INTERNAL_ERROR, "Internal error: " + e, e));
        } catch (Error e) {
            LOG.log(Level.SEVERE, e, () -> "Method " + name + " failed");
            result.completeExceptionally(e);
        }
    }

    /** Stops the client's jobs and thread; calls after this fail. The server's {@code Backend} stays open. */
    @Override
    public void close() {
        jobs.cancelAll();
        executor.shutdown();
        try {
            if (!executor.awaitTermination(CLOSE_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
                LOG.warning("The client's thread did not stop in " + CLOSE_TIMEOUT);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
