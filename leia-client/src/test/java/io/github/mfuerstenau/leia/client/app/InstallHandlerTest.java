package io.github.mfuerstenau.leia.client.app;

import static io.github.mfuerstenau.leia.client.runtimes.FakeRepository.known;
import static io.github.mfuerstenau.leia.client.runtimes.FakeRepository.lucene;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.runtimes.FakeRepository;
import io.github.mfuerstenau.leia.client.runtimes.Mirror;
import io.github.mfuerstenau.leia.client.runtimes.MirrorSettings;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeInstall;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeService;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.runtimes.AnswerInstallParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.GetInstallResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallAnswer;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallJarState;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallResultKind;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallRuntimeResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallState;
import io.github.mfuerstenau.leia.protocol.app.runtimes.MirrorInfo;
import io.github.mfuerstenau.leia.protocol.app.runtimes.MirrorOrigin;
import io.github.mfuerstenau.leia.protocol.app.runtimes.PlanRuntimesParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.PlanRuntimesResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimePlanInfo;
import io.github.mfuerstenau.leia.protocol.app.runtimes.StartInstallParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.UnusedFile;
import io.github.mfuerstenau.leia.protocol.app.runtimes.UnusedKind;
import io.github.mfuerstenau.leia.protocol.app.runtimes.UseMirrorParams;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * The runtimes' install through the client's methods (ADR 0137): planned, run as a client's job,
 * asked and answered after a failed download, cancelled, and the mirror chosen.
 */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class InstallHandlerTest {

    @TempDir
    Path tmp;

    private FakeRepository first;
    private FakeRepository second;
    private Path runtimes;
    private Path savedMirror;
    private AppBackend app;

    @BeforeEach
    void serve() throws IOException {
        first = new FakeRepository();
        second = new FakeRepository();
        runtimes = tmp.resolve("runtimes");
        savedMirror = tmp.resolve("config/mirror");
        app = app(new RuntimeService(
                new RuntimeInstall(
                        runtimes,
                        List.of(mirror(first, "First"), mirror(second, "Second")),
                        InstallHandlerTest.class.getClassLoader()),
                new MirrorSettings(List.of(Messages.verbatim("mirrors, line 2: not a URL")), savedMirror)));
    }

    @AfterEach
    void stop() {
        app.close();
        first.close();
        second.close();
    }

    private static AppBackend app(@Nullable RuntimeService runtimes) {
        return AppBackend.start(new NoServer(), new AppBackend.Services(History.inMemory(), runtimes));
    }

    private static Mirror mirror(FakeRepository repository, String name) {
        return new Mirror(repository.base(), name, Mirror.Origin.OPTION);
    }

    private static <R> R get(CompletableFuture<R> future) throws Exception {
        return future.get(30, TimeUnit.SECONDS);
    }

    private static RpcException failure(CompletableFuture<?> future) throws Exception {
        try {
            future.get(30, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            assertThat(e.getCause()).isInstanceOf(RpcException.class);
            return (RpcException) e.getCause();
        }
        throw new AssertionError("Expected a failure");
    }

    private PlanRuntimesResult plan(List<String> offered, List<String> present) throws Exception {
        return get(app.call(AppMethods.PLAN_RUNTIMES, new PlanRuntimesParams(offered, present)));
    }

    private long install(List<String> offered, List<String> chosen, List<String> remove) throws Exception {
        return get(app.call(AppMethods.START_INSTALL, new StartInstallParams(offered, chosen, remove)))
                .jobId();
    }

    /** Polls the install until {@code until} holds. */
    private GetInstallResult poll(long jobId, Predicate<GetInstallResult> until) throws Exception {
        while (true) {
            GetInstallResult result = get(app.call(AppMethods.GET_INSTALL, new JobParams(jobId)));
            if (until.test(result)) {
                return result;
            }
            Thread.sleep(10);
        }
    }

    private GetInstallResult done(long jobId) throws Exception {
        return poll(jobId, result -> result.state() == InstallState.DONE);
    }

    private static InstallRuntimeResult result(GetInstallResult done, String folder) {
        return done.outcome().orElseThrow().runtimes().stream()
                .filter(runtime -> runtime.folder().equals(folder))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void thePlanSaysWhatToDownloadAndWritesNothing() throws Exception {
        PlanRuntimesResult plan = plan(List.of("lucene9"), List.of("lucene7"));

        assertThat(plan.runtimesDir()).isEqualTo(runtimes.toString());
        RuntimePlanInfo lucene9 = plan.runtimes().getFirst();
        assertThat(plan.runtimes()).singleElement();
        assertThat(lucene9.folder()).isEqualTo("lucene9");
        assertThat(lucene9.name()).isEqualTo(known("lucene9").name());
        assertThat(lucene9.ownJars().getFirst()).isEqualTo("leia-lucene9.jar");
        assertThat(lucene9.downloads())
                .extracting(download -> download.name())
                .containsExactlyElementsOf(lucene(known("lucene9")).stream()
                        .map(RuntimeCatalog.ListedJar::name)
                        .toList());
        assertThat(lucene9.downloads()).allSatisfy(download -> {
            assertThat(download.url()).startsWith(first.base().toString());
            assertThat(download.sha256()).hasSize(64);
            assertThat(download.size()).isPositive();
        });
        assertThat(lucene9.downloadSize()).isPositive();
        assertThat(plan.present()).extracting(RuntimePlanInfo::folder).containsExactly("lucene7");
        assertThat(plan.mirrors())
                .containsExactly(
                        new MirrorInfo(first.base().toString(), "First", MirrorOrigin.OPTION),
                        new MirrorInfo(second.base().toString(), "Second", MirrorOrigin.OPTION));
        assertThat(plan.mirrorProblems()).extracting(Message::fallback).containsExactly("mirrors, line 2: not a URL");
        assertThat(runtimes).doesNotExist();
    }

    @Test
    void thePlanListsTheUnusedFiles() throws Exception {
        Path old = Files.createDirectories(runtimes.resolve("lucene8"));
        Files.writeString(old.resolve("leia-lucene8.jar"), "a");

        PlanRuntimesResult plan = plan(List.of("lucene7"), List.of());

        assertThat(plan.unused()).singleElement().satisfies(unused -> {
            assertThat(unused.path()).isEqualTo(old.toString());
            assertThat(unused.kind()).isEqualTo(UnusedKind.FOLDER);
            assertThat(unused.label()).isEqualTo("lucene8/");
            assertThat(unused.proposed()).isTrue();
        });
    }

    @Test
    void aFolderThatIsNoRuntimeIsInvalid() throws Exception {
        RpcException invalid =
                failure(app.call(AppMethods.PLAN_RUNTIMES, new PlanRuntimesParams(List.of("lucene4"), List.of())));

        assertThat(invalid.code()).isEqualTo(ErrorCode.INVALID_PARAMS);
        assertThat(invalid.getMessage()).contains("lucene4");
    }

    @Test
    void withoutARuntimesFolderNothingCanBeInstalled() throws Exception {
        try (AppBackend without = app(null)) {
            assertThat(failure(without.call(
                                    AppMethods.PLAN_RUNTIMES, new PlanRuntimesParams(List.of("lucene7"), List.of())))
                            .code())
                    .isEqualTo(ErrorCode.CANNOT_INSTALL);
            assertThat(failure(without.call(
                                    AppMethods.START_INSTALL,
                                    new StartInstallParams(List.of("lucene7"), List.of("lucene7"), List.of())))
                            .code())
                    .isEqualTo(ErrorCode.CANNOT_INSTALL);
            assertThat(failure(without.call(
                                    AppMethods.USE_MIRROR,
                                    new UseMirrorParams(first.base().toString())))
                            .code())
                    .isEqualTo(ErrorCode.CANNOT_INSTALL);
        }
    }

    @Test
    void anInstallDownloadsTheChosenRuntimeAsAClientsJob() throws Exception {
        long job = install(List.of("lucene7"), List.of("lucene7"), List.of());

        GetInstallResult done = done(job);

        assertThat(job).isNegative();
        assertThat(result(done, "lucene7").result()).isEqualTo(InstallResultKind.INSTALLED);
        assertThat(done.runtimes().getFirst().jars()).allSatisfy(jar -> {
            assertThat(jar.state()).isEqualTo(InstallJarState.DOWNLOADED);
            assertThat(jar.source()).contains("First");
        });
        assertThat(done.total()).isEqualTo(done.done()).isPositive();
        assertThat(runtimes.resolve("lucene7/leia-lucene7.jar")).exists();
        for (RuntimeCatalog.ListedJar jar : lucene(known("lucene7"))) {
            assertThat(runtimes.resolve("lucene7").resolve(jar.name())).exists();
        }
    }

    @Test
    void theOutcomeIsHandedOutOnce() throws Exception {
        long job = install(List.of("lucene7"), List.of("lucene7"), List.of());
        done(job);

        assertThat(failure(app.call(AppMethods.GET_INSTALL, new JobParams(job))).code())
                .isEqualTo(ErrorCode.JOB_NOT_FOUND);
    }

    @Test
    void aChosenRuntimeMustBeOffered() throws Exception {
        RpcException invalid = failure(app.call(
                AppMethods.START_INSTALL, new StartInstallParams(List.of("lucene7"), List.of("lucene9"), List.of())));

        assertThat(invalid.code()).isEqualTo(ErrorCode.INVALID_PARAMS);
    }

    @Test
    void aFailedDownloadAsksAndARetryGoesOnFromTheMirrorChosen() throws Exception {
        RuntimeCatalog.ListedJar missing = lucene(known("lucene7")).getFirst();
        first.served.remove(missing.mavenPath());
        long job = install(List.of("lucene7"), List.of("lucene7"), List.of());

        GetInstallResult asking = poll(job, result -> result.state() == InstallState.WAITING_FOR_MIRROR);

        assertThat(asking.question()).hasValueSatisfying(question -> {
            assertThat(question.folder()).isEqualTo("lucene7");
            assertThat(question.jar()).isEqualTo(missing.name());
            assertThat(question.reason().fallback()).isEqualTo("HTTP 404");
            assertThat(question.mirror().name()).isEqualTo("First");
            assertThat(question.mirrors()).extracting(MirrorInfo::name).containsExactly("First", "Second");
            assertThat(question.tried()).containsExactly(first.base().toString());
        });

        get(app.call(
                AppMethods.ANSWER_INSTALL,
                new AnswerInstallParams(job, InstallAnswer.RETRY, second.base().toString())));
        GetInstallResult done = done(job);

        assertThat(result(done, "lucene7").result()).isEqualTo(InstallResultKind.INSTALLED);
        assertThat(done.question()).isEmpty();
    }

    @Test
    void aSkippedRuntimeFailsWithItsReason() throws Exception {
        first.served.remove(lucene(known("lucene7")).getFirst().mavenPath());
        long job = install(List.of("lucene7"), List.of("lucene7"), List.of());
        poll(job, result -> result.question().isPresent());

        get(app.call(AppMethods.ANSWER_INSTALL, new AnswerInstallParams(job, InstallAnswer.SKIP)));
        GetInstallResult done = done(job);

        assertThat(result(done, "lucene7").result()).isEqualTo(InstallResultKind.FAILED);
        assertThat(result(done, "lucene7").message()).isPresent();
    }

    @Test
    void anAnswerNeedsAQuestionAndARetryAMirror() throws Exception {
        first.served.remove(lucene(known("lucene7")).getFirst().mavenPath());
        long job = install(List.of("lucene7"), List.of("lucene7"), List.of());
        poll(job, result -> result.question().isPresent());

        RpcException noMirror =
                failure(app.call(AppMethods.ANSWER_INSTALL, new AnswerInstallParams(job, InstallAnswer.RETRY)));
        get(app.call(AppMethods.ANSWER_INSTALL, new AnswerInstallParams(job, InstallAnswer.ABORT)));
        GetInstallResult aborted = done(job);
        RpcException gone =
                failure(app.call(AppMethods.ANSWER_INSTALL, new AnswerInstallParams(job, InstallAnswer.SKIP)));

        assertThat(noMirror.code()).isEqualTo(ErrorCode.INVALID_PARAMS);
        assertThat(result(aborted, "lucene7").result()).isEqualTo(InstallResultKind.FAILED);
        assertThat(gone.code()).isEqualTo(ErrorCode.JOB_NOT_FOUND);
    }

    @Test
    void cancelJobStopsTheInstall() throws Exception {
        first.holdBack();
        long job = install(List.of("lucene9"), List.of("lucene9"), List.of());
        poll(job, result -> result.done() > 0);

        get(app.call(Methods.CANCEL_JOB, new JobParams(job)));
        first.release();

        // cancelJob forgets the job, as on the server.
        assertThat(failure(app.call(AppMethods.GET_INSTALL, new JobParams(job))).code())
                .isEqualTo(ErrorCode.JOB_NOT_FOUND);
    }

    @Test
    void theUnusedFilesNamedAreRemoved() throws Exception {
        Path old = Files.createDirectories(runtimes.resolve("lucene8"));
        Files.writeString(old.resolve("leia-lucene8.jar"), "a");
        List<String> unused = plan(List.of(), List.of()).unused().stream()
                .map(UnusedFile::path)
                .toList();

        GetInstallResult done = done(install(List.of(), List.of(), unused));

        assertThat(done.outcome().orElseThrow().removed()).hasValueSatisfying(removed -> {
            assertThat(removed.removed()).containsExactly(old.toString());
            assertThat(removed.files()).isEqualTo(1);
            assertThat(removed.failures()).isEmpty();
        });
        assertThat(old).doesNotExist();
    }

    @Test
    void theMirrorUsedIsFirstFromNowOnAndSaved() throws Exception {
        List<MirrorInfo> mirrors = get(app.call(
                        AppMethods.USE_MIRROR, new UseMirrorParams(second.base().toString())))
                .mirrors();

        assertThat(mirrors).extracting(MirrorInfo::name).containsExactly("Second", "First");
        assertThat(plan(List.of("lucene7"), List.of()).mirrors().getFirst().name())
                .isEqualTo("Second");
        assertThat(Files.readString(savedMirror)).contains(second.base().toString());
    }

    @Test
    void aMirrorThatIsntHttpsIsRefused() throws Exception {
        RpcException refused =
                failure(app.call(AppMethods.USE_MIRROR, new UseMirrorParams("http://mirror.example/maven2/")));

        assertThat(refused.code()).isEqualTo(ErrorCode.INVALID_PARAMS);
    }

    /** No server: the install's methods never call it. */
    private static final class NoServer implements Backend {

        @Override
        public <P, R> CompletableFuture<R> call(RpcMethod<P, R> method, P params) {
            return CompletableFuture.failedFuture(new AssertionError("No server for " + method.name()));
        }
    }
}
