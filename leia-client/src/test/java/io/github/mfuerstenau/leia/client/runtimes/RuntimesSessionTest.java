package io.github.mfuerstenau.leia.client.runtimes;

import static io.github.mfuerstenau.leia.client.runtimes.FakeRepository.known;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallAnswer;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallResultKind;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallRuntimeResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimeJar;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesLine;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesLineTone;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesRow;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesRowKind;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesView;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesWindowState;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.jars.GetRuntimesParams;
import io.github.mfuerstenau.leia.protocol.jars.GetRuntimesResult;
import io.github.mfuerstenau.leia.protocol.jars.LoadRuntimesParams;
import io.github.mfuerstenau.leia.protocol.jars.LoadRuntimesResult;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeFolder;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeState;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * The runtimes window's session (ADR 0140, ADR 0148): it reads the runtimes' states from the server,
 * plans them off the client's thread, runs the install and polls it, asks after a failed download,
 * loads the new runtimes, and answers each operation with the view.
 */
@Timeout(60)
class RuntimesSessionTest {

    private static final List<RuntimeFolder> STATES = List.of(
            new RuntimeFolder("lucene10", List.of(9, 10), RuntimeState.LOADED, "10.3.1", null),
            new RuntimeFolder("lucene9", List.of(8), RuntimeState.LOADED, "9.12.3", null),
            new RuntimeFolder("lucene7", List.of(6, 7), RuntimeState.MISSING, null, null),
            new RuntimeFolder("lucene5", List.of(4, 5), RuntimeState.RESTART, null, null),
            new RuntimeFolder("lucene3", List.of(2, 3), RuntimeState.REFUSED, null, "its API is 0"));

    @TempDir
    Path tmp;

    private final ScriptedBackend server = new ScriptedBackend();
    private final RecordingSink sink = new RecordingSink();
    private final ManualScheduler scheduler = new ManualScheduler();

    /** The client's thread: the replies wait here until the test runs them. */
    private final LinkedBlockingQueue<Runnable> clientThread = new LinkedBlockingQueue<>();

    private final RunningInstall running = new RunningInstall();
    private final AtomicInteger extensionsChanged = new AtomicInteger();

    private FakeRepository repository;
    private RuntimeService service;

    @BeforeEach
    void serve() throws Exception {
        repository = new FakeRepository();
        service = new RuntimeService(
                new RuntimeInstall(
                        tmp.resolve("runtimes"), repository.base(), RuntimesSessionTest.class.getClassLoader()),
                MirrorSettings.none());
    }

    @AfterEach
    void stop() {
        running.cancelAndAwait();
        repository.close();
    }

    private RuntimesSession session(long id) {
        return new RuntimesSession(
                id, server, service, clientThread::add, scheduler, sink, running, extensionsChanged::incrementAndGet);
    }

    /** Runs what reaches the client's thread, and polls, until {@code done} holds of the view. */
    private RuntimesView until(RuntimesSession session, Predicate<RuntimesView> done) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            Runnable next = clientThread.poll(10, TimeUnit.MILLISECONDS);
            if (next != null) {
                next.run();
            }
            scheduler.advance(100);
            RuntimesView view = session.view();
            if (done.test(view)) {
                return view;
            }
        }
        throw new AssertionError("The view never came: " + session.view());
    }

    /** A session that offers lucene7, shows the others, and has nothing notified since. */
    private RuntimesSession planned() throws InterruptedException {
        RuntimesSession session = session(4);
        session.start();
        server.last(Methods.GET_RUNTIMES).complete(new GetRuntimesResult(STATES, List.of()));
        until(session, view -> view.state() == RuntimesWindowState.CHOOSE);
        sink.clear();
        return session;
    }

    private static ErrorCode code(Throwable e) {
        return ((RpcException) e).code();
    }

    @Test
    void theFirstViewReadsTheStatesThenPlansOffTheClientsThread() throws Exception {
        RuntimesSession session = session(4);

        RuntimesView first = session.start();

        assertThat(first.session()).isEqualTo(4);
        assertThat(first.version()).isEqualTo(1);
        assertThat(first.state()).isEqualTo(RuntimesWindowState.PLANNING);
        assertThat(first.runtimesDir()).isEqualTo(tmp.resolve("runtimes").toString());
        assertThat(first.mirrors()).isNotEmpty();
        assertThat(server.last(Methods.GET_RUNTIMES).params()).isEqualTo(new GetRuntimesParams());

        server.last(Methods.GET_RUNTIMES).complete(new GetRuntimesResult(STATES, List.of()));
        // The states came back on the client's thread; the plan runs on a thread of its own.
        clientThread.take().run();
        assertThat(session.view().state()).isEqualTo(RuntimesWindowState.PLANNING);

        RuntimesView chosen = until(session, view -> view.state() == RuntimesWindowState.CHOOSE);
        assertThat(sink.changes()).isNotEmpty();
        assertThat(sink.changes().getLast().session()).isEqualTo(4);
        assertThat(chosen.downloads()).isTrue();
        assertThat(chosen.rows())
                .extracting(RuntimesRow::kind, RuntimesRow::folder, RuntimesRow::checked)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(RuntimesRowKind.OFFERED, "lucene7", false),
                        org.assertj.core.groups.Tuple.tuple(RuntimesRowKind.PRESENT, "lucene10", true),
                        org.assertj.core.groups.Tuple.tuple(RuntimesRowKind.PRESENT, "lucene9", true),
                        org.assertj.core.groups.Tuple.tuple(RuntimesRowKind.PRESENT, "lucene5", true),
                        org.assertj.core.groups.Tuple.tuple(RuntimesRowKind.PRESENT, "lucene3", true));
        RuntimesRow offered = chosen.rows().getFirst();
        assertThat(offered.jars()).isPositive();
        assertThat(offered.size()).isPositive();
        assertThat(offered.downloads())
                .allSatisfy(jar ->
                        assertThat(jar.url()).startsWith(repository.base().toString()));
        assertThat(offered.ownJars()).contains(known("lucene7").adapterJar());
        RuntimesRow restart = chosen.rows().get(3);
        assertThat(restart.state()).hasValue("loads on restart");
        assertThat(restart.runtime())
                .hasValueSatisfying(state -> assertThat(state.state()).isEqualTo(RuntimeState.RESTART));
        assertThat(restart.listed())
                .isNotEmpty()
                .allSatisfy(jar -> assertThat(jar.mismatched()).isTrue());
        assertThat(chosen.runtimes()).isEqualTo(STATES);
    }

    @Test
    void statesThatCannotBeReadFailThePlan() throws Exception {
        RuntimesSession session = session(4);
        session.start();

        server.last(Methods.GET_RUNTIMES).fail(new RpcException(ErrorCode.INTERNAL_ERROR, "broken"));

        RuntimesView failed = until(session, view -> view.state() == RuntimesWindowState.PLAN_FAILED);
        assertThat(failed.planError())
                .hasValueSatisfying(error -> assertThat(error).contains("broken"));
    }

    @Test
    void aRowIsToggledAndASectionCheckedByItsPosition() throws Exception {
        RuntimesSession session = planned();

        RuntimesView toggled = session.toggle(0);
        assertThat(toggled.rows().getFirst().checked()).isTrue();
        assertThat(toggled.checked().runtimes()).isEqualTo(1);
        assertThat(toggled.checked().files()).isPositive();
        assertThat(session.checkSection(0, false).checked().runtimes()).isZero();
        assertThat(session.checkSection(0, true).checked().runtimes()).isEqualTo(1);
        // The operations' answers carry the change: nothing to notify.
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void aPresentRowSaysItHasNothingToDownloadUntilTheNextOperation() throws Exception {
        RuntimesSession session = planned();

        RuntimesView hinted = session.toggle(1);

        assertThat(hinted.hint()).hasValue("lucene10 is loaded; there is nothing to download for it");
        assertThat(session.toggle(0).hint()).isEmpty();
    }

    @Test
    void aRowOutOfTheListIsInvalid() throws Exception {
        RuntimesSession session = planned();

        assertThatThrownBy(() -> session.toggle(5))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));
        assertThatThrownBy(() -> session.checkSection(-1, true))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));
    }

    @Test
    void anOperationOutOfItsStateChangesNothing() throws Exception {
        RuntimesSession session = session(4);
        RuntimesView first = session.start();

        assertThat(session.toggle(0)).isEqualTo(first);
        assertThat(session.install()).isEqualTo(first);
        assertThat(session.cancel()).isEqualTo(first);
        assertThat(session.answerRetry(InstallAnswer.SKIP, null)).isEqualTo(first);
    }

    @Test
    void installWithNothingCheckedSaysSo() throws Exception {
        RuntimesSession session = planned();

        RuntimesView view = session.install();

        assertThat(view.state()).isEqualTo(RuntimesWindowState.CHOOSE);
        assertThat(view.hint()).hasValue(RuntimesModel.NOTHING_CHECKED);
    }

    @Test
    void theMirrorChosenIsTheFirstAndTheURLsFollowIt() throws Exception {
        RuntimesSession session = planned();

        assertThatThrownBy(() -> session.useMirror("ftp://mirror.example/"))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));

        RuntimesView view = session.useMirror("https://mirror.example/maven2");

        assertThat(view.mirrors().getFirst().uri()).isEqualTo("https://mirror.example/maven2/");
        assertThat(view.rows().getFirst().downloads())
                .extracting(RuntimeJar::url)
                .allSatisfy(url -> assertThat(url).startsWith("https://mirror.example/maven2/"));
        assertThat(service.install().mirrors().getFirst().uri().toString()).isEqualTo("https://mirror.example/maven2/");
    }

    @Test
    void theInstallIsPolledThenTheNewRuntimesAreLoaded() throws Exception {
        RuntimesSession session = planned();
        session.toggle(0);

        RuntimesView installing = session.install();

        assertThat(installing.state()).isEqualTo(RuntimesWindowState.INSTALLING);
        assertThat(installing.progress()).isPresent();
        RuntimesView loading = until(session, view -> view.state() == RuntimesWindowState.LOADING);
        assertThat(loading.outcome())
                .hasValueSatisfying(outcome -> assertThat(outcome.runtimes())
                        .containsExactly(new InstallRuntimeResult(
                                "lucene7", InstallResultKind.INSTALLED, java.util.Optional.empty())));
        assertThat(loading.summary()).isNotEmpty();
        assertThat(server.last(Methods.LOAD_RUNTIMES).params()).isEqualTo(new LoadRuntimesParams());
        sink.clear();

        List<RuntimeFolder> after = List.of(
                new RuntimeFolder("lucene10", List.of(9, 10), RuntimeState.LOADED, "10.3.1", null),
                new RuntimeFolder("lucene7", List.of(6, 7), RuntimeState.LOADED, "7.7.3", null));
        server.last(Methods.LOAD_RUNTIMES).complete(new LoadRuntimesResult(List.of("lucene7"), after));

        RuntimesView done = until(session, view -> view.state() == RuntimesWindowState.DONE);
        assertThat(done.loadLines())
                .containsExactly(
                        new RuntimesLine(RuntimesLineTone.SUCCESS, "Loaded lucene7 (Lucene 7.7.3)"),
                        new RuntimesLine(
                                RuntimesLineTone.PLAIN, "Open the index again (o) to read it with the new runtime."));
        assertThat(done.runtimes()).extracting(RuntimeFolder::folder).contains("lucene7");
        assertThat(done.runtimes())
                .filteredOn(state -> state.folder().equals("lucene7"))
                .extracting(RuntimeFolder::state)
                .containsExactly(RuntimeState.LOADED);
        assertThat(extensionsChanged).hasValue(1);
        assertThat(sink.changes()).isNotEmpty();
        assertThat(running.current()).isNull();
    }

    @Test
    void aFailedDownloadAsksForTheMirrorToRetryFrom() throws Exception {
        RuntimesSession session = planned();
        RuntimeCatalog.ListedJar jar = FakeRepository.lucene(known("lucene7")).getFirst();
        byte[] body = repository.served.remove(jar.mavenPath());
        session.toggle(0);
        session.install();

        RuntimesView asked = until(session, view -> view.state() == RuntimesWindowState.RETRY);

        assertThat(asked.retry()).hasValueSatisfying(retry -> {
            assertThat(retry.folder()).isEqualTo("lucene7");
            assertThat(retry.jar()).isEqualTo(jar.name());
            assertThat(retry.mirrors()).isNotEmpty();
            assertThat(retry.mirrors().getFirst().failure()).isPresent();
        });
        assertThatThrownBy(() -> session.answerRetry(InstallAnswer.RETRY, null))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));

        repository.served.put(jar.mavenPath(), body);
        RuntimesView retried =
                session.answerRetry(InstallAnswer.RETRY, repository.base().toString());

        assertThat(retried.state()).isEqualTo(RuntimesWindowState.INSTALLING);
        assertThat(retried.retry()).isEmpty();
        RuntimesView loading = until(session, view -> view.state() == RuntimesWindowState.LOADING);
        assertThat(loading.outcome())
                .hasValueSatisfying(outcome ->
                        assertThat(outcome.runtimes().getFirst().result()).isEqualTo(InstallResultKind.INSTALLED));
    }

    @Test
    void aCancelledInstallEndsByItselfAndLoadsNothing() throws Exception {
        RuntimesSession session = planned();
        repository.holdBack();
        session.toggle(0);
        session.install();

        RuntimesView cancelling = session.cancel();

        assertThat(cancelling.progress())
                .hasValueSatisfying(progress -> assertThat(progress.cancelled()).isTrue());
        repository.release();
        RuntimesView done = until(session, view -> view.state() == RuntimesWindowState.DONE);
        assertThat(done.outcome())
                .hasValueSatisfying(outcome ->
                        assertThat(outcome.runtimes().getFirst().result()).isEqualTo(InstallResultKind.CANCELLED));
        assertThat(server.calls(Methods.LOAD_RUNTIMES)).isEmpty();
    }

    @Test
    void anotherWindowCannotInstallWhileOneDoes() throws Exception {
        RuntimesSession first = planned();
        RuntimesSession second = session(5);
        second.start();
        server.last(Methods.GET_RUNTIMES).complete(new GetRuntimesResult(STATES, List.of()));
        until(second, view -> view.state() == RuntimesWindowState.CHOOSE);
        repository.holdBack();
        first.toggle(0);
        first.install();
        second.toggle(0);

        assertThatThrownBy(second::install).satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.CANNOT_INSTALL));
    }

    @Test
    void closingTheWindowCancelsItsInstall() throws Exception {
        RuntimesSession session = planned();
        repository.holdBack();
        session.toggle(0);
        session.install();
        sink.clear();

        session.close();
        repository.release();

        InstallJob job = running.current();
        assertThat(job).isNotNull();
        assertThat(job.await().results().get(known("lucene7"))).isInstanceOf(RuntimeInstall.Result.Cancelled.class);
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void theSessionOutlivesTheIndex() throws Exception {
        RuntimesSession session = planned();
        RuntimesView before = session.view();

        session.reopened(new io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult(
                "/data/index", "fs", 0, 0, 0, List.of(), List.of()));

        assertThat(session.view()).isEqualTo(before);
        assertThat(sink.changes()).isEmpty();
        assertThat(sink.changes()).doesNotContain(new SessionChanged(4, before.version(), true));
    }
}
