package io.github.mfuerstenau.leia.client.convert;

import static io.github.mfuerstenau.leia.client.convert.ConvertModelTest.LUCENE10;
import static io.github.mfuerstenau.leia.client.convert.ConvertModelTest.LUCENE9;
import static io.github.mfuerstenau.leia.client.convert.ConvertModelTest.TARGETS;
import static io.github.mfuerstenau.leia.client.convert.ConvertModelTest.plan;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertView;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertWindowState;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesOutcome;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPhase;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertSegments;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertParams;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.StartConvertParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.job.CancelJobResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The convert window's session (ADR 0140, ADR 0147): it asks for the runtimes that can write a copy
 * and the plan of the one chosen, starts the copy as a job it polls, answers each operation with the
 * view, and notifies what its replies and polls changed.
 */
class ConvertSessionTest {

    private final ScriptedBackend server = new ScriptedBackend();
    private final RecordingSink sink = new RecordingSink();
    private final ManualScheduler scheduler = new ManualScheduler();

    private static final GetIndexStatsResult STATS =
            new GetIndexStatsResult("/data/index", "fs", 0, 0, 0, List.of(), List.of());

    private ConvertSession session() {
        return new ConvertSession(
                5, server, Runnable::run, scheduler, sink, "/data/index", Path.of("/home/u"), Path.of("/work"));
    }

    /** A session in the form, with lucene10's plan, and nothing notified or called since. */
    private ConvertSession planned() {
        ConvertSession session = session();
        session.start();
        server.last(Methods.PLAN_CONVERT).complete(new PlanConvertResult(TARGETS, Optional.empty()));
        server.last(Methods.PLAN_CONVERT)
                .complete(new PlanConvertResult(TARGETS, Optional.of(plan(LUCENE10, List.of()))));
        session.view();
        sink.clear();
        server.clear();
        return session;
    }

    /** A session whose copy runs as job 9. */
    private ConvertSession running() {
        ConvertSession session = planned();
        session.write("/data/index-lucene10");
        server.last(Methods.START_CONVERT).complete(new JobStarted(9));
        session.view();
        sink.clear();
        return session;
    }

    private static ErrorCode code(Throwable e) {
        return ((RpcException) e).code();
    }

    @Test
    void theFirstViewAsksForTheTargetsThenThePlanOfTheNewest() {
        ConvertSession session = session();

        ConvertView first = session.start();

        assertThat(first.session()).isEqualTo(5);
        assertThat(first.version()).isEqualTo(1);
        assertThat(first.index()).isEqualTo("/data/index");
        assertThat(first.state()).isEqualTo(ConvertWindowState.LOADING);
        assertThat(first.busy()).isTrue();
        assertThat(server.last(Methods.PLAN_CONVERT).params()).isEqualTo(new PlanConvertParams());

        server.last(Methods.PLAN_CONVERT).complete(new PlanConvertResult(TARGETS, Optional.empty()));

        assertThat(server.last(Methods.PLAN_CONVERT).params()).isEqualTo(new PlanConvertParams("lucene10"));
        assertThat(sink.changes()).containsExactly(new SessionChanged(5, 2, false));
        ConvertView form = session.view();
        assertThat(form.state()).isEqualTo(ConvertWindowState.FORM);
        assertThat(form.targets()).containsExactly(LUCENE10, LUCENE9);
        assertThat(form.target()).hasValue(LUCENE10);
        assertThat(form.folder()).isEqualTo("/data/index-lucene10");
        assertThat(form.plan()).isEmpty();
        assertThat(form.busy()).isTrue();
        assertThat(form.startable()).isFalse();

        server.last(Methods.PLAN_CONVERT)
                .complete(new PlanConvertResult(TARGETS, Optional.of(plan(LUCENE10, List.of()))));

        ConvertView ready = session.view();
        assertThat(ready.plan()).hasValue(plan(LUCENE10, List.of()));
        assertThat(ready.planSummary().map(Message::fallback))
                .hasValue("10 documents in 2 segments; 1 deleted one dropped");
        assertThat(ready.changes())
                .extracting(Message::fallback)
                .containsExactly("body: positions dropped in _0 (only freqs in _1)");
        assertThat(ready.norms()).isEqualTo(ConvertNorms.RECOMPUTE);
        assertThat(ready.normsText().fallback()).isEqualTo("computed anew");
        assertThat(ready.normsChoosable()).isTrue();
        assertThat(ready.busy()).isFalse();
        assertThat(ready.startable()).isTrue();
        assertThat(ready.error()).isEmpty();
    }

    @Test
    void withoutATargetTheViewSaysHowToGetOne() {
        ConvertSession session = session();
        session.start();

        server.last(Methods.PLAN_CONVERT).complete(new PlanConvertResult(List.of(), Optional.empty()));

        ConvertView view = session.view();
        assertThat(view.state()).isEqualTo(ConvertWindowState.FORM);
        assertThat(view.target()).isEmpty();
        assertThat(view.error()).hasValue(ConvertModel.NO_TARGET);
        // A frontend's keys aren't the view's: each says how it installs the runtimes.
        assertThat(view.error().orElseThrow().fallback()).doesNotContain("D on the start screen");
        assertThat(view.busy()).isFalse();
        assertThat(server.calls(Methods.PLAN_CONVERT)).hasSize(1);
    }

    @Test
    void aFailedPlanSaysWhy() {
        ConvertSession session = session();
        session.start();

        server.last(Methods.PLAN_CONVERT).fail(new RpcException(ErrorCode.NO_READER, "no reader"));

        ConvertView view = session.view();
        assertThat(view.state()).isEqualTo(ConvertWindowState.FORM);
        assertThat(view.error())
                .hasValueSatisfying(error -> assertThat(error.fallback()).contains("no reader"));
        assertThat(view.busy()).isFalse();
    }

    @Test
    void anotherRuntimeIsPlannedAndItsDefaultFolderFollowsUnlessOneWasTyped() throws RpcException {
        ConvertSession session = planned();

        ConvertView chosen = session.chooseTarget("lucene9", "/data/index-lucene10");

        assertThat(chosen.target()).hasValue(LUCENE9);
        assertThat(chosen.folder()).isEqualTo("/data/index-lucene9");
        assertThat(chosen.plan()).isEmpty();
        assertThat(chosen.busy()).isTrue();
        assertThat(server.last(Methods.PLAN_CONVERT).params()).isEqualTo(new PlanConvertParams("lucene9"));
        // A late plan of the runtime chosen before is not taken.
        server.last(Methods.PLAN_CONVERT)
                .complete(new PlanConvertResult(TARGETS, Optional.of(plan(LUCENE10, List.of()))));
        assertThat(session.view().plan()).isEmpty();

        ConvertView typed = session.chooseTarget("lucene10", "~/copies/x");
        assertThat(typed.folder()).isEqualTo("~/copies/x");
        assertThat(typed.target()).hasValue(LUCENE10);
    }

    @Test
    void aRuntimeThatCannotWriteIsRefused() {
        ConvertSession session = planned();

        assertThatThrownBy(() -> session.chooseTarget("lucene3", "/x"))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void theOptionsAreAbsolute() {
        ConvertSession session = planned();

        ConvertView one = session.setOptions(ConvertSegments.ONE, ConvertNorms.COPY);
        assertThat(one.segments()).isEqualTo(ConvertSegments.ONE);
        assertThat(one.norms()).isEqualTo(ConvertNorms.COPY);
        assertThat(one.normsText().fallback()).isEqualTo("copied");

        ConvertView back = session.setOptions(ConvertSegments.KEEP, null);
        assertThat(back.segments()).isEqualTo(ConvertSegments.KEEP);
        assertThat(back.norms()).as("the plan's").isEqualTo(ConvertNorms.RECOMPUTE);
        assertThat(server.calls()).isEmpty();
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void theCopyIsWrittenToTheFolderResolvedAndPolledUntilItIsDone() {
        ConvertSession session = planned();
        session.setOptions(ConvertSegments.ONE, null);

        ConvertView starting = session.write("~/copy");

        assertThat(starting.state()).isEqualTo(ConvertWindowState.STARTING);
        assertThat(starting.folder()).isEqualTo("~/copy");
        assertThat(server.last(Methods.START_CONVERT).params())
                .isEqualTo(new StartConvertParams(
                        "/home/u/copy",
                        "lucene10",
                        Optional.of(ConvertSegments.ONE),
                        Optional.of(ConvertNorms.RECOMPUTE)));
        server.last(Methods.START_CONVERT).complete(new JobStarted(9));

        ConvertView running = session.view();
        assertThat(running.state()).isEqualTo(ConvertWindowState.RUNNING);
        assertThat(running.progressText().map(Message::fallback)).hasValue("Starting the copy…");

        scheduler.advance(10);
        assertThat(server.last(Methods.GET_CONVERT).params()).isEqualTo(new JobParams(9));
        server.last(Methods.GET_CONVERT)
                .complete(new GetConvertResult(0, 2, Optional.of(ConvertPhase.POSTINGS), 2048, Optional.empty()));
        ConvertView progress = session.view();
        assertThat(progress.progress()).isPresent();
        assertThat(progress.progressText().map(Message::fallback))
                .hasValue("Copying segment 1 of 2: terms and postings, 2,048 items");

        ConvertResult written = new ConvertResult("/home/u/copy", "10.6.0", 1, 10, List.of());
        scheduler.advance(10);
        server.last(Methods.GET_CONVERT)
                .complete(new GetConvertResult(1, 2, Optional.of(ConvertPhase.MERGE), 0, Optional.of(written)));

        ConvertView done = session.view();
        assertThat(done.state()).isEqualTo(ConvertWindowState.DONE);
        assertThat(done.result()).hasValue(written);
        assertThat(done.writtenText().map(Message::fallback))
                .hasValue("Wrote 10 documents in 1 segment with Lucene 10.6.0 to /home/u/copy");
        assertThat(done.progressText()).isEmpty();
        assertThat(done.busy()).isFalse();

        int polls = server.calls(Methods.GET_CONVERT).size();
        scheduler.advance(1000);
        assertThat(server.calls(Methods.GET_CONVERT)).as("no polls once done").hasSize(polls);
    }

    @Test
    void aRelativeFolderIsResolvedAgainstTheWorkingDirectory() {
        ConvertSession session = planned();

        session.write("../copies/new");

        assertThat(((StartConvertParams) server.last(Methods.START_CONVERT).params()).path())
                .isEqualTo(Path.of("/copies/new").toString());
    }

    @Test
    void aRefusedFolderIsTheStartErrorOfThatFolder() {
        ConvertSession session = planned();
        session.write("/data/full");

        server.last(Methods.START_CONVERT)
                .fail(new RpcException(ErrorCode.INVALID_PARAMS, "The folder /data/full isn't empty"));

        ConvertView refused = session.view();
        assertThat(refused.state()).isEqualTo(ConvertWindowState.FORM);
        assertThat(refused.folder()).isEqualTo("/data/full");
        assertThat(refused.startError())
                .hasValueSatisfying(error -> assertThat(error.fallback()).contains("isn't empty"));
        assertThat(refused.error()).isEmpty();

        assertThat(session.write("/data/empty").startError()).isEmpty();
    }

    @Test
    void aWriteWithoutAPlanOrFolderStartsNothing() throws RpcException {
        ConvertSession session = planned();
        session.chooseTarget("lucene9", "/data/index-lucene10");

        assertThat(session.write("/data/x").state()).isEqualTo(ConvertWindowState.FORM);
        server.last(Methods.PLAN_CONVERT)
                .complete(new PlanConvertResult(TARGETS, Optional.of(plan(LUCENE9, List.of()))));
        assertThat(session.write(" ").state()).isEqualTo(ConvertWindowState.FORM);
        assertThat(server.calls(Methods.START_CONVERT)).isEmpty();
    }

    @Test
    void aPlanWithErrorsCannotBeWritten() {
        ConvertSession session = session();
        session.start();
        server.last(Methods.PLAN_CONVERT).complete(new PlanConvertResult(TARGETS, Optional.empty()));
        server.last(Methods.PLAN_CONVERT)
                .complete(new PlanConvertResult(
                        TARGETS, Optional.of(plan(LUCENE10, List.of(ConvertModelTest.TWO_TYPES)))));

        ConvertView view = session.write("/data/x");

        assertThat(view.startable()).isFalse();
        assertThat(view.plan().orElseThrow().errors()).containsExactly(ConvertModelTest.TWO_TYPES);
        assertThat(view.errors())
                .extracting(Message::fallback)
                .containsExactly("rank: doc values NUMERIC in _0 but SORTED in _1");
        assertThat(server.calls(Methods.START_CONVERT)).isEmpty();
    }

    @Test
    void aStopCancelsTheJobAndDropsItsLatePolls() {
        ConvertSession session = running();
        scheduler.advance(10);

        ConvertView stopped = session.stop();

        assertThat(stopped.state()).isEqualTo(ConvertWindowState.STOPPED);
        assertThat(stopped.stoppedText()).hasValue(ConvertModel.STOPPED);
        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(9));
        server.last(Methods.GET_CONVERT)
                .complete(new GetConvertResult(1, 2, Optional.of(ConvertPhase.NORMS), 5, Optional.empty()));
        assertThat(session.view().progress()).isEmpty();
        int polls = server.calls(Methods.GET_CONVERT).size();
        scheduler.advance(1000);
        assertThat(server.calls(Methods.GET_CONVERT)).hasSize(polls);
    }

    @Test
    void aStopThatCameTooLateSaysWhereTheCopyIs(@TempDir Path tmp) throws IOException {
        ConvertSession session = planned();
        Path written = tmp.resolve("copy");
        session.write(written.toString());
        server.last(Methods.START_CONVERT).complete(new JobStarted(9));
        Files.createDirectories(written);
        Files.writeString(written.resolve("segments_1"), "");

        session.stop();
        server.last(Methods.CANCEL_JOB).complete(new CancelJobResult(false));

        ConvertView view = session.view();
        assertThat(view.state()).isEqualTo(ConvertWindowState.STOPPED);
        assertThat(view.stoppedText()).hasValue(ConvertModel.finishedBeforeStop(written.toString()));
    }

    @Test
    void aStopThatCameTooLateForAFailedCopySaysNothingIsLeft(@TempDir Path tmp) {
        ConvertSession session = planned();
        session.write(tmp.resolve("gone").toString());
        server.last(Methods.START_CONVERT).complete(new JobStarted(9));

        session.stop();
        server.last(Methods.CANCEL_JOB).complete(new CancelJobResult(false));

        assertThat(session.view().stoppedText()).hasValue(ConvertModel.STOPPED);
    }

    @Test
    void aFailedCopySaysWhyAndGoesBackToTheForm() {
        ConvertSession session = running();
        scheduler.advance(10);

        server.last(Methods.GET_CONVERT).fail(new RpcException(ErrorCode.INTERNAL_ERROR, "disk full"));

        ConvertView failed = session.view();
        assertThat(failed.state()).isEqualTo(ConvertWindowState.FAILED);
        assertThat(failed.error())
                .hasValueSatisfying(error -> assertThat(error.fallback()).contains("disk full"));
        ConvertView back = session.back();
        assertThat(back.state()).isEqualTo(ConvertWindowState.FORM);
        assertThat(back.error()).isEmpty();
        assertThat(back.startable()).isTrue();
    }

    @Test
    void theChangesOfPollsAreNotifiedOnceUntilTheViewIsTaken() {
        ConvertSession session = running();

        scheduler.advance(10);
        server.last(Methods.GET_CONVERT)
                .complete(new GetConvertResult(0, 2, Optional.of(ConvertPhase.NORMS), 1, Optional.empty()));
        scheduler.advance(10);
        server.last(Methods.GET_CONVERT)
                .complete(new GetConvertResult(0, 2, Optional.of(ConvertPhase.NORMS), 2, Optional.empty()));

        assertThat(sink.changes()).hasSize(1);
        session.view();
        scheduler.advance(10);
        server.last(Methods.GET_CONVERT)
                .complete(new GetConvertResult(0, 2, Optional.of(ConvertPhase.NORMS), 3, Optional.empty()));
        assertThat(sink.changes()).hasSize(2);
    }

    @Test
    void aReopenStopsTheCopy() {
        ConvertSession session = running();
        server.clear();

        session.reopened(STATS);

        assertThat(sink.changes()).hasSize(1);
        ConvertView view = session.view();
        assertThat(view.state()).isEqualTo(ConvertWindowState.STOPPED);
        assertThat(view.stoppedText()).hasValue(ConvertModel.REOPENED);
        assertThat(server.calls(Methods.CANCEL_JOB))
                .as("the server stopped it already")
                .isEmpty();
        scheduler.advance(1000);
        assertThat(server.calls(Methods.GET_CONVERT)).isEmpty();
    }

    @Test
    void aReopenOfTheFormPlansAgain() {
        ConvertSession session = planned();

        session.reopened(STATS);

        assertThat(server.last(Methods.PLAN_CONVERT).params()).isEqualTo(new PlanConvertParams("lucene10"));
        ConvertView view = session.view();
        assertThat(view.plan()).isEmpty();
        assertThat(view.busy()).isTrue();
    }

    @Test
    void aJobThatStartsAfterTheSessionClosedIsCancelled() {
        ConvertSession session = planned();
        session.write("/data/index-lucene10");

        session.close();

        server.last(Methods.START_CONVERT).complete(new JobStarted(9));
        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(9));
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void aClosedSessionCancelsItsCopyAndNotifiesNothing() {
        ConvertSession session = running();

        session.close();

        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(9));
        scheduler.advance(1000);
        assertThat(server.calls(Methods.GET_CONVERT)).isEmpty();
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void anEndedSessionSaysSoOnce() {
        ConvertSession session = planned();

        session.ended();
        session.ended();

        assertThat(sink.changes()).containsExactly(new SessionChanged(5, 3, true));
    }

    @Test
    void operationsOutsideTheirStateChangeNothing() throws RpcException {
        ConvertSession session = running();
        long version = session.view().version();

        session.chooseTarget("lucene9", "/x");
        session.setOptions(ConvertSegments.ONE, ConvertNorms.COPY);
        session.write("/y");
        ConvertView view = session.back();

        assertThat(view.version()).isEqualTo(version);
        assertThat(view.state()).isEqualTo(ConvertWindowState.RUNNING);
        assertThat(server.calls(Methods.PLAN_CONVERT)).isEmpty();
    }

    @Test
    void docValuesToDeriveAreSentWithThePlanAndTheCopyAndWordedAsTheyGo() {
        ConvertSession session = planned();
        List<ConvertDocValues> docValues = List.of(new ConvertDocValues("id", ConvertDocValuesKind.SORTED));

        ConvertView asked = session.setDocValues(docValues);

        assertThat(asked.docValues()).isEqualTo(docValues);
        assertThat(asked.docValuesText().stream().map(Message::fallback))
                .containsExactly("id: SORTED doc values from its terms");
        assertThat(asked.plan()).isEmpty();
        assertThat(asked.busy()).isTrue();
        assertThat(server.last(Methods.PLAN_CONVERT).params()).isEqualTo(new PlanConvertParams("lucene10", docValues));
        server.last(Methods.PLAN_CONVERT)
                .complete(new PlanConvertResult(
                        TARGETS, Optional.of(ConvertModelTest.planDeriving(LUCENE10, docValues))));

        ConvertView planned = session.view();
        assertThat(planned.derivable()).isEqualTo(ConvertModelTest.DERIVABLE);
        assertThat(planned.startable()).isTrue();
        session.write("/data/copy");
        assertThat(((StartConvertParams) server.last(Methods.START_CONVERT).params()).docValues())
                .isEqualTo(docValues);
        server.last(Methods.START_CONVERT).complete(new JobStarted(9));
        scheduler.advance(10);
        server.last(Methods.GET_CONVERT)
                .complete(new GetConvertResult(
                        0,
                        1,
                        Optional.of(ConvertPhase.COMMIT),
                        0,
                        Optional.of(new ConvertResult(
                                "/data/copy",
                                "10.6.0",
                                1,
                                10,
                                List.of(),
                                List.of(new ConvertDocValuesOutcome("id", ConvertDocValuesKind.SORTED, 10, 0, 0))))));

        assertThat(session.view().docValuesText().stream().map(Message::fallback))
                .containsExactly("id: 10 documents with a value");
    }
}
