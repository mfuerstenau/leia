package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.client.errors.Errors;
import io.github.mfuerstenau.leia.client.runtimes.InstallJob;
import io.github.mfuerstenau.leia.client.runtimes.InstallRecords;
import io.github.mfuerstenau.leia.client.runtimes.MirrorChooser;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeInstall;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeService;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.runtimes.AnswerInstallParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.AnswerInstallResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.GetInstallResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallState;
import io.github.mfuerstenau.leia.protocol.app.runtimes.PlanRuntimesParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.PlanRuntimesResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.StartInstallParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.UseMirrorParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.UseMirrorResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import org.jspecify.annotations.Nullable;

/**
 * The runtimes' install through the client's methods (ADR 0137): {@code planRuntimes}, {@code
 * startInstall}, {@code getInstall}, {@code answerInstall} and {@code useMirror}, over the {@link
 * RuntimeService} that the TUI's window of {@code D} uses, in the remove-list mode of ADR 0133.
 */
final class InstallHandler {

    /** An install as a client's job. */
    private record Job(InstallJob install) implements ClientJob {

        @Override
        public boolean cancel() {
            boolean running = install.snapshot().state() != InstallJob.State.DONE;
            install.cancel();
            return running;
        }
    }

    private final @Nullable RuntimeService service;
    private final ClientJobs jobs;

    InstallHandler(@Nullable RuntimeService service, ClientJobs jobs) {
        this.service = service;
        this.jobs = jobs;
    }

    PlanRuntimesResult plan(PlanRuntimesParams params) throws RpcException {
        RuntimeService runtimes = service();
        RuntimeService.Plans plans = plans(runtimes, known(params.runtimes()), known(params.present()));
        RuntimeInstall install = runtimes.install();
        return new PlanRuntimesResult(
                install.runtimesDir().toString(),
                plans.plan().runtimes().stream().map(InstallRecords::plan).toList(),
                plans.present().stream().map(InstallRecords::plan).toList(),
                plans.unused().stream().map(InstallRecords::unused).toList(),
                InstallRecords.mirrors(install.mirrors()),
                runtimes.mirrorProblems());
    }

    JobStarted start(StartInstallParams params) throws RpcException {
        RuntimeService runtimes = service();
        List<RuntimeCatalog.Known> offered = known(params.runtimes());
        List<RuntimeCatalog.Known> chosen = known(params.chosen());
        for (RuntimeCatalog.Known known : chosen) {
            if (!offered.contains(known)) {
                throw new RpcException(
                        ErrorCode.INVALID_PARAMS, known.folder() + " is chosen, but not among the runtimes offered");
            }
        }
        RuntimeService.Plans plans = plans(runtimes, offered, List.of());
        Set<String> remove = Set.copyOf(params.remove());
        List<RuntimeInstall.Unused> removed = plans.unused().stream()
                .filter(unused -> remove.contains(unused.path().toString()))
                .toList();
        InstallJob install =
                runtimes.job(plans.plan(), Set.copyOf(chosen), removed).start();
        return new JobStarted(jobs.add(new Job(install)));
    }

    /**
     * How far install {@code params} is; once it has ended, its outcome, handed out once.
     *
     * @throws RpcException {@code JOB_NOT_FOUND} for an unknown, cancelled or fetched install
     */
    GetInstallResult get(JobParams params) throws RpcException {
        InstallJob.Snapshot now = jobs.get(params.jobId(), Job.class).install().snapshot();
        InstallState state = switch (now.state()) {
            case READY, RUNNING -> InstallState.RUNNING;
            case WAITING_FOR_MIRROR -> InstallState.WAITING_FOR_MIRROR;
            case DONE -> InstallState.DONE;
        };
        RuntimeInstall.Outcome outcome = now.outcome();
        if (state == InstallState.DONE) {
            jobs.remove(params.jobId());
        }
        InstallJob.Question question = now.question();
        return new GetInstallResult(
                state,
                now.runtimes().stream().map(InstallRecords::progress).toList(),
                now.jarCount(),
                now.total(),
                now.done(),
                question != null ? Optional.of(InstallRecords.question(question)) : Optional.empty(),
                state == InstallState.DONE && outcome != null
                        ? Optional.of(InstallRecords.outcome(outcome, now.removed()))
                        : Optional.empty());
    }

    /**
     * Answers the question of install {@code params}.
     *
     * @throws RpcException {@code JOB_NOT_FOUND}, or {@code INVALID_PARAMS} if it doesn't wait for an
     *     answer, or for a retry without a mirror or with one that can't be
     */
    AnswerInstallResult answer(AnswerInstallParams params) throws RpcException {
        InstallJob install = jobs.get(params.jobId(), Job.class).install();
        InstallJob.Question question = install.snapshot().question();
        if (question == null) {
            throw new RpcException(ErrorCode.INVALID_PARAMS, "The install doesn't wait for an answer");
        }
        MirrorChooser.Choice choice = switch (params.answer()) {
            case RETRY -> {
                String uri = params.mirror()
                        .orElseThrow(() -> new RpcException(ErrorCode.INVALID_PARAMS, "A retry needs a mirror"));
                yield new MirrorChooser.Choice.Retry(InstallRecords.mirror(uri, question.mirrors()));
            }
            case SKIP -> new MirrorChooser.Choice.Skip();
            case ABORT -> new MirrorChooser.Choice.Abort();
        };
        try {
            install.choose(choice);
        } catch (IllegalStateException e) {
            // Cancelled or answered meanwhile.
            throw new RpcException(ErrorCode.INVALID_PARAMS, "The install doesn't wait for an answer", e);
        }
        return new AnswerInstallResult();
    }

    UseMirrorResult useMirror(UseMirrorParams params) throws RpcException {
        RuntimeService runtimes = service();
        runtimes.useMirror(
                InstallRecords.mirror(params.uri(), runtimes.install().mirrors()));
        return new UseMirrorResult(InstallRecords.mirrors(runtimes.install().mirrors()));
    }

    private RuntimeService service() throws RpcException {
        if (service == null) {
            throw new RpcException(
                    ErrorCode.CANNOT_INSTALL, "leia doesn't run from leia.jar, so it has no runtimes folder");
        }
        return service;
    }

    /** {@link RuntimeService#plan}, waited for on the client's thread: it hashes the jars that are there. */
    private static RuntimeService.Plans plans(
            RuntimeService runtimes, List<RuntimeCatalog.Known> offered, List<RuntimeCatalog.Known> present)
            throws RpcException {
        Future<RuntimeService.Plans> plans = runtimes.plan(offered, present);
        try {
            return plans.get();
        } catch (ExecutionException e) {
            Throwable cause = Errors.cause(e);
            if (cause instanceof RuntimeInstall.InstallException failed) {
                throw new RpcException(ErrorCode.CANNOT_INSTALL, failed.getMessage(), failed);
            }
            throw new IllegalStateException("The plan failed", cause);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RpcException(ErrorCode.INTERNAL_ERROR, "Interrupted", e);
        }
    }

    /** The runtimes of {@code folders}, in their order, each once. */
    private static List<RuntimeCatalog.Known> known(List<String> folders) throws RpcException {
        Set<RuntimeCatalog.Known> found = new LinkedHashSet<>();
        for (String folder : folders) {
            found.add(RuntimeCatalog.KNOWN.stream()
                    .filter(known -> known.folder().equals(folder))
                    .findFirst()
                    .orElseThrow(() -> new RpcException(
                            ErrorCode.INVALID_PARAMS,
                            "No runtime " + folder + "; leia's are "
                                    + RuntimeCatalog.KNOWN.stream()
                                            .map(RuntimeCatalog.Known::folder)
                                            .toList())));
        }
        return List.copyOf(found);
    }
}
