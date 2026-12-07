package io.github.mfuerstenau.leia.client.check;

import static io.github.mfuerstenau.leia.client.check.CheckModelTest.checked;
import static io.github.mfuerstenau.leia.client.check.CheckModelTest.segment;
import static io.github.mfuerstenau.leia.client.check.CheckModelTest.target;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.check.CheckIndexRow;
import io.github.mfuerstenau.leia.protocol.app.check.CheckLevel;
import io.github.mfuerstenau.leia.protocol.app.check.CheckLineTone;
import io.github.mfuerstenau.leia.protocol.app.check.CheckListing;
import io.github.mfuerstenau.leia.protocol.app.check.CheckMark;
import io.github.mfuerstenau.leia.protocol.app.check.CheckOutputLine;
import io.github.mfuerstenau.leia.protocol.app.check.CheckState;
import io.github.mfuerstenau.leia.protocol.app.check.CheckTone;
import io.github.mfuerstenau.leia.protocol.app.check.CheckView;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.check.CheckIndexResult;
import io.github.mfuerstenau.leia.protocol.check.CheckTarget;
import io.github.mfuerstenau.leia.protocol.check.GetCheckIndexParams;
import io.github.mfuerstenau.leia.protocol.check.GetCheckIndexResult;
import io.github.mfuerstenau.leia.protocol.check.GetCheckTargetsResult;
import io.github.mfuerstenau.leia.protocol.check.IndexCheck;
import io.github.mfuerstenau.leia.protocol.check.StartCheckIndexParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * The check screen's session (ADR 0140, ADR 0146): it lists the targets, runs the check as a job it
 * polls, answers each operation with the view, notifies what its replies and polls changed, and
 * hands out the output as a window around an anchor.
 */
class CheckSessionTest {

    private final ScriptedBackend server = new ScriptedBackend();
    private final RecordingSink sink = new RecordingSink();
    private final ManualScheduler scheduler = new ManualScheduler();

    /** {@code /data/a} with three segments and {@code /data/b} with one. */
    private static final GetCheckTargetsResult TARGETS =
            new GetCheckTargetsResult(List.of(target("/data/a", "_0", "_1", "_2"), target("/data/b", "_0")));

    private CheckSession session(boolean features, int window) {
        return new CheckSession(7, server, Runnable::run, scheduler, sink, "/data", features, features, 6, window);
    }

    /** A session with levels and threads whose targets are listed, and nothing notified or called since. */
    private CheckSession listed(int window) {
        CheckSession session = session(true, window);
        session.start();
        server.last(Methods.GET_CHECK_TARGETS).complete(TARGETS);
        session.view();
        sink.clear();
        server.clear();
        return session;
    }

    private CheckSession listed() {
        return listed(100);
    }

    /** Starts a check and its job {@code jobId}. */
    private static void started(ScriptedBackend server, long jobId) {
        server.last(Methods.START_CHECK_INDEX).complete(new JobStarted(jobId));
    }

    private static ErrorCode code(Throwable e) {
        return ((RpcException) e).code();
    }

    private static List<String> lines(int count) {
        return IntStream.range(0, count).mapToObj(i -> "line " + i).toList();
    }

    @Test
    void theFirstViewListsTheTargets() {
        CheckSession session = session(true, 100);

        CheckView first = session.start();

        assertThat(first.session()).isEqualTo(7);
        assertThat(first.version()).isEqualTo(1);
        assertThat(first.listing()).isEqualTo(CheckListing.LOADING);
        assertThat(first.listingText().map(Message::fallback)).hasValue("Listing the segments…");
        assertThat(first.check()).isEqualTo(CheckState.IDLE);
        assertThat(first.tone()).isEqualTo(CheckTone.PLAIN);
        assertThat(first.status().fallback()).startsWith("Lucene's CheckIndex reports what is broken");
        assertThat(server.names()).containsExactly("getCheckTargets");

        server.last(Methods.GET_CHECK_TARGETS).complete(TARGETS);

        assertThat(sink.changes()).containsExactly(new SessionChanged(7, 2, false));
        CheckView listed = session.view();
        assertThat(listed.listing()).isEqualTo(CheckListing.LOADED);
        assertThat(listed.listingText()).isEmpty();
        assertThat(listed.indexes()).extracting(CheckIndexRow::name).containsExactly("a", "b");
        assertThat(listed.indexes().getFirst().segments()).hasSize(3);
        assertThat(listed.indexes().getFirst().mark()).isEqualTo(CheckMark.NONE);
        assertThat(listed.marked()).isFalse();
    }

    @Test
    void aFailedListingSaysWhyAndIsListedAgain() {
        CheckSession session = session(true, 100);
        session.start();

        server.last(Methods.GET_CHECK_TARGETS).fail(new RpcException(ErrorCode.INTERNAL_ERROR, "boom"));

        CheckView failed = session.view();
        assertThat(failed.listing()).isEqualTo(CheckListing.FAILED);
        assertThat(failed.listingText())
                .hasValueSatisfying(text -> assertThat(text.fallback())
                        .startsWith("Cannot list the segments: ")
                        .contains("boom"));
        assertThat(session.listAgain().listing()).isEqualTo(CheckListing.LOADING);
        assertThat(server.calls(Methods.GET_CHECK_TARGETS)).hasSize(2);
    }

    @Test
    void theMarksAreToggledByPositionAndName() throws RpcException {
        CheckSession session = listed();

        CheckView whole = session.toggle(0, null);
        assertThat(whole.indexes().getFirst().mark()).isEqualTo(CheckMark.ALL);
        assertThat(whole.marked()).isTrue();
        assertThat(whole.version()).isEqualTo(3);

        CheckView some = session.toggle(0, "_1");
        assertThat(some.indexes().getFirst().mark()).isEqualTo(CheckMark.SOME);
        assertThat(some.indexes().getFirst().segments().get(1).marked()).isFalse();
        assertThat(some.indexes().getFirst().segments().get(2).marked()).isTrue();

        assertThat(session.toggle(1, "_9").indexes().get(1).mark()).isEqualTo(CheckMark.NONE);
        assertThatThrownBy(() -> session.toggle(2, null))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));
        assertThatThrownBy(() -> session.toggle(-1, null))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));

        CheckView all = session.toggleAll();
        assertThat(all.indexes()).extracting(CheckIndexRow::mark).containsOnly(CheckMark.ALL);
        assertThat(session.toggleAll().marked()).isFalse();
        assertThat(server.calls()).isEmpty();
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void theLevelAndTheThreadsAreChosenFromTheView() throws RpcException {
        CheckSession session = listed();

        CheckView view = session.view();
        assertThat(view.levels())
                .containsExactly(
                        new CheckLevel(1, CheckModel.levelName(1)),
                        new CheckLevel(2, CheckModel.levelName(2)),
                        new CheckLevel(3, CheckModel.levelName(3)));
        assertThat(view.level()).isEqualTo(1);
        assertThat(view.threadChoices()).containsExactly(1, 2, 4, 6);
        assertThat(view.threads()).isEqualTo(6);

        assertThat(session.setLevel(3).level()).isEqualTo(3);
        assertThat(session.setThreads(3).threads()).isEqualTo(3);
        for (int level : new int[] {0, 4}) {
            assertThatThrownBy(() -> session.setLevel(level))
                    .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));
        }
        for (int threads : new int[] {0, 7}) {
            assertThatThrownBy(() -> session.setThreads(threads))
                    .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));
        }
    }

    @Test
    void aLuceneWithoutLevelsOrThreadsRefusesThem() {
        CheckSession session = session(false, 100);

        CheckView view = session.start();

        assertThat(view.levels()).isEmpty();
        assertThat(view.threadChoices()).isEmpty();
        assertThatThrownBy(() -> session.setLevel(2))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.NOT_SUPPORTED));
        assertThatThrownBy(() -> session.setThreads(2))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.NOT_SUPPORTED));
    }

    @Test
    void aCheckOfWhatIsMarkedIsPolledUntilItsOutcomeIsJoinedToTheTargets() throws RpcException {
        CheckSession session = listed();
        session.toggle(0, "_1");
        session.setLevel(2);

        CheckView running = session.run();

        assertThat(running.check()).isEqualTo(CheckState.RUNNING);
        assertThat(running.status().fallback()).isEqualTo("Checking… 0 lines so far.");
        assertThat(server.last(Methods.START_CHECK_INDEX).params())
                .isEqualTo(new StartCheckIndexParams(
                        OptionalInt.of(2),
                        OptionalInt.of(6),
                        Optional.of(List.of(new CheckTarget("/data/a", Optional.of(List.of("_1")))))));
        started(server, 9);

        scheduler.advance(10);
        assertThat(server.last(Methods.GET_CHECK_INDEX).params()).isEqualTo(new GetCheckIndexParams(9, 0));
        server.last(Methods.GET_CHECK_INDEX)
                .complete(new GetCheckIndexResult(2, List.of("Checking _1", "  ERROR: bad"), Optional.empty()));
        assertThat(sink.changes()).hasSize(1);
        CheckView arrived = session.view();
        assertThat(arrived.lineCount()).isEqualTo(2);
        assertThat(arrived.lines())
                .containsExactly(
                        new CheckOutputLine("Checking _1", CheckLineTone.PLAIN),
                        new CheckOutputLine("  ERROR: bad", CheckLineTone.ERROR));

        IndexCheck a = checked("/data/a", false, List.of(segment("_1", "checksum failed")));
        scheduler.advance(10);
        assertThat(server.last(Methods.GET_CHECK_INDEX).params()).isEqualTo(new GetCheckIndexParams(9, 2));
        server.last(Methods.GET_CHECK_INDEX)
                .complete(new GetCheckIndexResult(2, List.of(), Optional.of(new CheckIndexResult(List.of(a), 2500))));

        CheckView done = session.view();
        assertThat(done.check()).isEqualTo(CheckState.DONE);
        assertThat(done.tone()).isEqualTo(CheckTone.BAD);
        assertThat(done.status().fallback()).isEqualTo("BAD: problems in 1 of 1 index (took 2.5 s)");
        CheckIndexRow row = done.indexes().getFirst();
        assertThat(row.outcome()).hasValue(a);
        assertThat(row.segments().get(1).outcome()).hasValue(segment("_1", "checksum failed"));
        assertThat(row.segments().get(0).outcome()).isEmpty();
        assertThat(done.indexes().get(1).outcome()).isEmpty();

        int polls = server.calls(Methods.GET_CHECK_INDEX).size();
        scheduler.advance(1000);
        assertThat(server.calls(Methods.GET_CHECK_INDEX))
                .as("no polls once done")
                .hasSize(polls);
    }

    @Test
    void whileACheckRunsTheMarksLevelAndListStayAsTheyAre() throws RpcException {
        CheckSession session = listed();
        session.run();
        server.clear();

        session.toggle(0, null);
        session.toggleAll();
        session.setLevel(3);
        CheckView view = session.listAgain();

        assertThat(view.marked()).isFalse();
        assertThat(view.level()).isEqualTo(1);
        assertThat(server.calls(Methods.GET_CHECK_TARGETS)).isEmpty();
        assertThat(session.run().check()).isEqualTo(CheckState.RUNNING);
        assertThat(server.calls(Methods.START_CHECK_INDEX)).isEmpty();
    }

    @Test
    void aFailedStartSaysWhy() {
        CheckSession session = listed();
        session.run();

        server.last(Methods.START_CHECK_INDEX).fail(new RpcException(ErrorCode.INTERNAL_ERROR, "no way"));

        CheckView failed = session.view();
        assertThat(failed.check()).isEqualTo(CheckState.FAILED);
        assertThat(failed.tone()).isEqualTo(CheckTone.BAD);
        assertThat(failed.status().fallback()).startsWith("The check failed: ").contains("no way");
    }

    @Test
    void aCancelBeforeTheJobStartedCancelsItOnceItDoes() {
        CheckSession session = listed();
        session.run();

        CheckView stopped = session.cancel();

        assertThat(stopped.check()).isEqualTo(CheckState.STOPPED);
        assertThat(stopped.status().fallback()).isEqualTo("Cancelled.");
        assertThat(server.calls(Methods.CANCEL_JOB)).isEmpty();
        started(server, 9);
        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(9));
        scheduler.advance(1000);
        assertThat(server.calls(Methods.GET_CHECK_INDEX)).isEmpty();
    }

    @Test
    void aCancelOfARunningJobCancelsItAndDropsItsLateReplies() {
        CheckSession session = listed();
        session.run();
        started(server, 9);
        scheduler.advance(10);

        session.cancel();

        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(9));
        server.last(Methods.GET_CHECK_INDEX).complete(new GetCheckIndexResult(1, List.of("late"), Optional.empty()));
        assertThat(session.view().lineCount()).isZero();
    }

    @Test
    void theOutputIsAWindowThatFollowsItsEndOrStaysWhereTheFrontendScrolled() {
        CheckSession session = listed(2);
        session.run();
        started(server, 9);
        scheduler.advance(10);
        server.last(Methods.GET_CHECK_INDEX)
                .complete(new GetCheckIndexResult(10, List.of(lines(9).toArray(String[]::new)), Optional.empty()));
        scheduler.advance(100);
        server.last(Methods.GET_CHECK_INDEX)
                .complete(new GetCheckIndexResult(10, List.of("a\twide line"), Optional.empty()));

        CheckView tail = session.view();
        assertThat(tail.lineCount()).isEqualTo(10);
        assertThat(tail.follow()).isTrue();
        assertThat(tail.anchor()).isEqualTo(9);
        assertThat(tail.offset()).isEqualTo(7);
        assertThat(tail.lines())
                .extracting(CheckOutputLine::text)
                .containsExactly("line 7", "line 8", "a    wide line");
        assertThat(tail.widest()).isEqualTo(14);

        CheckView top = session.scroll(0, false);
        assertThat(top.follow()).isFalse();
        assertThat(top.anchor()).isZero();
        assertThat(top.offset()).isZero();
        assertThat(top.lines()).extracting(CheckOutputLine::text).containsExactly("line 0", "line 1", "line 2");

        CheckView beyond = session.scroll(50, false);
        assertThat(beyond.anchor()).isEqualTo(9);
        assertThat(session.scroll(-5, false).anchor()).isZero();

        scheduler.advance(100);
        server.last(Methods.GET_CHECK_INDEX)
                .complete(new GetCheckIndexResult(11, List.of("line 10"), Optional.empty()));
        assertThat(session.view().anchor()).as("stays where scrolled").isZero();
        assertThat(session.scroll(0, true).anchor()).isEqualTo(10);
    }

    @Test
    void aNewCheckStartsItsOutputAnewFollowingItsEnd() {
        CheckSession session = listed();
        session.run();
        started(server, 9);
        scheduler.advance(10);
        server.last(Methods.GET_CHECK_INDEX)
                .complete(new GetCheckIndexResult(1, List.of("x"), Optional.of(new CheckIndexResult(List.of(), 10))));
        session.scroll(0, false);

        CheckView again = session.run();

        assertThat(again.lineCount()).isZero();
        assertThat(again.widest()).isZero();
        assertThat(again.follow()).isTrue();
    }

    @Test
    void theChangesOfPollsAreNotifiedOnceUntilTheViewIsTaken() {
        CheckSession session = listed();
        session.run();
        started(server, 9);
        sink.clear();

        scheduler.advance(10);
        server.last(Methods.GET_CHECK_INDEX).complete(new GetCheckIndexResult(1, List.of("a"), Optional.empty()));
        scheduler.advance(10);
        server.last(Methods.GET_CHECK_INDEX).complete(new GetCheckIndexResult(2, List.of("b"), Optional.empty()));

        assertThat(sink.changes()).hasSize(1);
        session.view();
        scheduler.advance(10);
        server.last(Methods.GET_CHECK_INDEX).complete(new GetCheckIndexResult(3, List.of("c"), Optional.empty()));
        assertThat(sink.changes()).hasSize(2);
    }

    @Test
    void aReopenStopsTheCheckAndListsTheTargetsAgain() {
        CheckSession session = listed();
        session.run();
        started(server, 9);
        sink.clear();
        server.clear();

        session.reopened(new GetIndexStatsResult("/data", "fs", 0, 0, 0, List.of(), List.of()));

        assertThat(server.names()).containsExactly("getCheckTargets");
        assertThat(sink.changes()).hasSize(1);
        CheckView view = session.view();
        assertThat(view.check()).isEqualTo(CheckState.STOPPED);
        assertThat(view.status().fallback()).isEqualTo("Stopped: the index was reopened.");
        assertThat(view.listing()).isEqualTo(CheckListing.LOADING);
        scheduler.advance(1000);
        assertThat(server.calls(Methods.GET_CHECK_INDEX)).isEmpty();
    }

    @Test
    void aReopenWithoutAReaderListsTheTargetsAgainToo() throws RpcException {
        CheckSession session = listed();
        session.toggle(0, null);

        session.reopenedWithoutReader();

        assertThat(server.names()).containsExactly("getCheckTargets");
        server.last(Methods.GET_CHECK_TARGETS).complete(TARGETS);
        assertThat(session.view().indexes().getFirst().mark())
                .as("the marks stay")
                .isEqualTo(CheckMark.ALL);
    }

    @Test
    void aClosedSessionCancelsItsCheckAndNotifiesNothing() {
        CheckSession session = listed();
        session.run();
        started(server, 9);
        sink.clear();

        session.close();

        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(9));
        scheduler.advance(1000);
        assertThat(server.calls(Methods.GET_CHECK_INDEX)).isEmpty();
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void aJobThatStartsAfterTheCloseIsCancelled() {
        CheckSession session = listed();
        session.run();
        session.close();

        started(server, 9);

        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(9));
    }

    @Test
    void anEndedSessionSaysSoOnce() {
        CheckSession session = listed();

        session.ended();
        session.ended();

        assertThat(sink.changes()).containsExactly(new SessionChanged(7, 2, true));
    }

    @Test
    void anIndexNotListedIsWordedApart() {
        CheckSession session = listed();
        session.run();
        started(server, 9);
        IndexCheck other = checked("/data/z", false, List.of());
        IndexCheck a = checked("/data/a", true, List.of());
        scheduler.advance(10);
        server.last(Methods.GET_CHECK_INDEX)
                .complete(
                        new GetCheckIndexResult(0, List.of(), Optional.of(new CheckIndexResult(List.of(a, other), 1))));

        CheckView done = session.view();

        assertThat(done.unlisted()).hasSize(1);
        assertThat(done.unlisted().getFirst().name()).isEqualTo("z");
        assertThat(done.unlisted().getFirst().named()).isTrue();
        assertThat(done.unlisted().getFirst().check()).isEqualTo(other);
        assertThat(done.unlisted().getFirst().summary().fallback())
                .isEqualTo("segments_3, 1 of 3 segments broken, 10 documents would be lost");
    }

    @Test
    void aWindowOutOfRangeIsRefused() {
        for (int window : new int[] {0, 1001}) {
            assertThatThrownBy(() -> CheckSession.checkWindow(window))
                    .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));
        }
    }
}
