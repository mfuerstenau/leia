package io.github.mfuerstenau.leia.client.convert;

import io.github.mfuerstenau.leia.client.errors.Errors;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPhase;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertSegments;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertParams;
import io.github.mfuerstenau.leia.protocol.convert.StartConvertParams;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import java.io.PrintStream;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/**
 * What {@code leia --convert <DIR> --to <FOLDER> INDEX_PATH} does (ADR 0134): opens the index,
 * prints the plan of a copy by the runtime of {@code FOLDER}, writes it as the backend's job and
 * prints where it is, segment by segment and phase by phase. Through {@link Backend} as every
 * frontend (AGENTS.md, hard rule 2). An interrupt, such as Ctrl+C, cancels the job, which removes
 * what it wrote.
 */
public final class ConsoleConvert {

    private static final Logger LOG = Logger.getLogger(ConsoleConvert.class.getName());

    /** How long a call may take; the job itself has no limit. */
    private static final Duration CALL_TIMEOUT = Duration.ofMinutes(5);

    /** How often the job is polled. */
    private static final Duration POLL = Duration.ofMillis(200);

    private ConsoleConvert() {}

    /**
     * What to convert, and how.
     *
     * @param index {@code INDEX_PATH}
     * @param target the folder of the copy
     * @param runtime the folder of the runtime that writes it, such as {@code lucene10}
     * @param segments {@code --segments}; null for the default, one for each
     * @param norms {@code --norms}; null for the plan's default
     */
    public record Request(
            String index,
            DirectoryImpl directory,
            Path target,
            String runtime,
            @Nullable ConvertSegments segments,
            @Nullable ConvertNorms norms) {}

    /**
     * @return the exit status: 0 once the copy is written; 2 for a runtime that can't write this index
     *     or a folder or path that is refused; 1 for any other failure
     */
    public static int run(Backend backend, Request request, PrintStream out, PrintStream err) {
        try {
            call(backend.call(
                    Methods.OPEN_INDEX,
                    new OpenIndexParams(
                            request.index(), Optional.of(request.directory()), Optional.of(OpenMode.READER))));
            ConvertPlan plan = call(backend.call(Methods.PLAN_CONVERT, new PlanConvertParams(request.runtime())))
                    .plan()
                    .orElseThrow();
            print(plan, request, out);
            if (!plan.errors().isEmpty()) {
                plan.errors().forEach(error -> err.println("leia: " + error));
                err.println(
                        "leia: Lucene " + plan.target().luceneVersion() + " can't write a copy of " + request.index());
                return 2;
            }
            long jobId = call(backend.call(
                            Methods.START_CONVERT,
                            new StartConvertParams(
                                    request.target()
                                            .toAbsolutePath()
                                            .normalize()
                                            .toString(),
                                    request.runtime(),
                                    Optional.ofNullable(request.segments()),
                                    Optional.ofNullable(request.norms()))))
                    .jobId();
            Thread cancel = new Thread(() -> cancel(backend, jobId), "leia-convert-cancel");
            Runtime.getRuntime().addShutdownHook(cancel);
            try {
                ConvertResult result = follow(backend, jobId, out);
                out.println("Wrote " + count(result.documents(), "document") + " in "
                        + count(result.segments(), "segment") + " with Lucene " + result.luceneVersion() + " to "
                        + result.path());
                return 0;
            } finally {
                removeHook(cancel);
            }
        } catch (RpcException e) {
            err.println("leia: " + e.getMessage());
            return e.code() == ErrorCode.INVALID_PARAMS || e.code() == ErrorCode.OUTPUT_NOT_WRITABLE ? 2 : 1;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            err.println("leia: interrupted");
            return 1;
        }
    }

    private static void print(ConvertPlan plan, Request request, PrintStream out) {
        ConvertTarget target = plan.target();
        out.println("Copy of " + request.index() + " with Lucene " + target.luceneVersion() + " (" + target.runtime()
                + ") to " + request.target());
        out.println("  " + count(plan.documents(), "document") + " in " + count(plan.segments(), "segment")
                + (plan.deletedDocuments() > 0 ? "; " + count(plan.deletedDocuments(), "deleted one") + " dropped" : "")
                + "; norms "
                + (Objects.requireNonNullElse(request.norms(), plan.norms()) == ConvertNorms.COPY
                        ? "copied"
                        : "computed anew"));
        for (ConvertChange change : plan.changes()) {
            out.println("  change: " + change.field() + ": " + change.change());
        }
        for (String warning : plan.warnings()) {
            out.println("  warning: " + warning);
        }
    }

    /** Polls the job until it is done, printing each segment and phase as it starts. */
    private static ConvertResult follow(Backend backend, long jobId, PrintStream out)
            throws RpcException, InterruptedException {
        String shown = "";
        while (true) {
            GetConvertResult polled = call(backend.call(Methods.GET_CONVERT, new JobParams(jobId)));
            Optional<ConvertPhase> phase = polled.phase();
            if (phase.isPresent()) {
                String now = "  segment " + (polled.segment() + 1) + " of " + polled.segments() + ": "
                        + phase.get().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
                if (!now.equals(shown)) {
                    out.println(now);
                    shown = now;
                }
            }
            if (polled.result().isPresent()) {
                return polled.result().get();
            }
            Thread.sleep(POLL.toMillis());
        }
    }

    private static void cancel(Backend backend, long jobId) {
        try {
            backend.call(Methods.CANCEL_JOB, new JobParams(jobId)).get(CALL_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException e) {
            LOG.log(Level.WARNING, e, () -> "Cannot cancel the copy " + jobId);
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }
    }

    private static void removeHook(Thread hook) {
        try {
            Runtime.getRuntime().removeShutdownHook(hook);
        } catch (IllegalStateException _) {
            // The JVM is shutting down, and the hook runs.
        }
    }

    private static <T> T call(java.util.concurrent.CompletableFuture<T> call)
            throws RpcException, InterruptedException {
        try {
            return call.get(CALL_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            RpcException rpc = Errors.expected(e);
            if (rpc != null) {
                throw rpc;
            }
            throw new RpcException(ErrorCode.INTERNAL_ERROR, "Internal error: " + e.getCause(), e.getCause());
        } catch (TimeoutException e) {
            throw new RpcException(ErrorCode.INTERNAL_ERROR, "The backend didn't answer in time", e);
        }
    }

    private static String count(long n, String noun) {
        return n + " " + noun + (n == 1 ? "" : "s");
    }
}
