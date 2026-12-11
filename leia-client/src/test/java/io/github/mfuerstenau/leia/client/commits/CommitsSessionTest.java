package io.github.mfuerstenau.leia.client.commits;

import static io.github.mfuerstenau.leia.client.commits.CommitsModelTest.commit;
import static io.github.mfuerstenau.leia.client.commits.CommitsModelTest.segment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsFetch;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsJump;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsView;
import io.github.mfuerstenau.leia.protocol.app.commits.DiskGroup;
import io.github.mfuerstenau.leia.protocol.app.commits.DiskShare;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.commits.Commit;
import io.github.mfuerstenau.leia.protocol.commits.CommitFile;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitParams;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsParams;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsResult;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import io.github.mfuerstenau.leia.protocol.commits.UnreadableCommit;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexCommitStats;
import io.github.mfuerstenau.leia.protocol.index.ReaderSegment;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * The commits screen's session (ADR 0140, ADR 0145): it performs the model's fetches on the server,
 * answers each operation with the view, notifies the changes its replies made, says where the
 * selected segment's documents are, and works without a reader.
 */
class CommitsSessionTest {

    private final ScriptedBackend server = new ScriptedBackend();
    private final RecordingSink sink = new RecordingSink();

    /** An index directory whose open reader has these segments. */
    private static IndexCommitStats index(String path, String... segments) {
        return new IndexCommitStats(
                path,
                0,
                "segments_4",
                4,
                12,
                segments.length,
                500,
                500,
                10,
                "10.5.2",
                Optional.empty(),
                Map.of(),
                Arrays.stream(segments)
                        .map(name -> new ReaderSegment(name, 0, 250, 250))
                        .toList());
    }

    /** The statistics of the open path {@code /data} with these index directories. */
    private static GetIndexStatsResult stats(IndexCommitStats... indexes) {
        return new GetIndexStatsResult("/data", "fs", 2, 500, 500, List.of(indexes), List.of());
    }

    /** The two index directories {@code a} and {@code b}, the reader with {@code _0} and {@code _1} of each. */
    private static final GetIndexStatsResult TWO = stats(index("/data/a", "_0", "_1"), index("/data/b", "_0", "_1"));

    private static GetCommitResult details(long generation, boolean current, Segment... segments) {
        return new GetCommitResult(commit(generation, current), List.of(segments), List.of());
    }

    private static GetCommitResult details(long generation, boolean current) {
        return details(generation, current, segment("_0", 0, 250), segment("_1", 250, 250));
    }

    private static GetCommitsResult list(Commit... commits) {
        return new GetCommitsResult(List.of(commits), List.of());
    }

    private CommitsSession session(@Nullable GetIndexStatsResult stats) {
        return new CommitsSession(7, server, Runnable::run, sink, List.of("a", "b"), stats);
    }

    /** Answers the last fetch of the commits of index directory {@code index}. */
    private void answerList(int index, GetCommitsResult result) {
        ScriptedBackend.Call call = server.last(Methods.GET_COMMITS);
        assertThat(call.params()).isEqualTo(new GetCommitsParams(OptionalInt.of(index)));
        call.complete(result);
    }

    /** Answers the last fetch of a commit, which must be of {@code generation} in index directory {@code index}. */
    private void answerCommit(int index, GetCommitResult result) {
        ScriptedBackend.Call call = server.last(Methods.GET_COMMIT);
        assertThat(call.params()).isEqualTo(new GetCommitParams(result.commit().generation(), OptionalInt.of(index)));
        call.complete(result);
    }

    /**
     * A session of the commits 4 (opened) and 3 of {@code a}, with commit 4 whole, and nothing notified
     * or called since.
     */
    private CommitsSession loaded(@Nullable GetIndexStatsResult stats) {
        CommitsSession session = session(stats);
        session.start();
        answerList(0, list(commit(4, true), commit(3, false)));
        answerCommit(0, details(4, true));
        session.view();
        sink.clear();
        server.clear();
        return session;
    }

    private static String selectedSegment(CommitsView view) {
        return view.commit().orElseThrow().segments().get(view.segmentRow()).name();
    }

    @Test
    void theFirstViewFetchesTheListThenTheOpenedCommit() {
        CommitsSession session = session(TWO);

        CommitsView first = session.start();

        assertThat(first.session()).isEqualTo(7);
        assertThat(first.indexes()).containsExactly("a", "b");
        assertThat(first.readerOpen()).isTrue();
        assertThat(first.loading()).isTrue();
        assertThat(first.list()).isEqualTo(CommitsFetch.NOT_LOADED);
        assertThat(first.documents()).isEmpty();
        assertThat(server.names()).containsExactly("getCommits");

        answerList(0, list(commit(3, false), commit(4, true)));

        assertThat(server.names()).containsExactly("getCommits", "getCommit");
        assertThat(sink.changes()).containsExactly(new SessionChanged(7, 2, false));
        answerCommit(0, details(4, true));

        CommitsView view = session.view();
        assertThat(view.version()).isEqualTo(3);
        assertThat(view.loading()).isFalse();
        assertThat(view.list()).isEqualTo(CommitsFetch.LOADED);
        assertThat(view.commits()).extracting(Commit::generation).containsExactly(3L, 4L);
        assertThat(view.commitRow()).isEqualTo(1);
        assertThat(view.details()).isEqualTo(CommitsFetch.LOADED);
        assertThat(view.commit()).hasValue(details(4, true));
        assertThat(view.segmentRow()).isZero();
        assertThat(view.documents())
                .hasValue(CommitsJump.to(0, "_0", Messages.of("client-commits-documents", Arg.text("segment", "_0"))));
        // Coalesced: one notification until a view was taken.
        assertThat(sink.changes()).hasSize(1);
    }

    @Test
    void theViewCarriesTheMergeHintsOfTheCommitAndTheSelectedSegment() {
        CommitsSession session = session(TWO);
        session.start();
        answerList(0, list(commit(4, true)));
        // 100 of 500 deleted is allowed, but 100 of _1's 250 is not.
        answerCommit(
                0,
                details(
                        4,
                        true,
                        MergeHintsTest.segment("_0", 250, 0, 0, 2048L),
                        MergeHintsTest.segment("_1", 250, 80, 20, 2048L)));

        CommitsView first = session.view();

        assertThat(first.mergeHints())
                .extracting(Message::key)
                .containsExactly("client-commits-merge-segments-deletes");
        assertThat(first.segmentMergeHints()).isEmpty();
        assertThat(session.selectSegment(1).segmentMergeHints())
                .extracting(Message::key)
                .containsExactly("client-commits-merge-segment-deletes");
        assertThat(session.selectCommit(0).mergeHints()).hasSize(1);
    }

    @Test
    void withoutACommitThereAreNoMergeHints() {
        CommitsView first = session(TWO).start();

        assertThat(first.mergeHints()).isEmpty();
        assertThat(first.segmentMergeHints()).isEmpty();
    }

    @Test
    void theViewCarriesTheDiskUsageOfTheCommitAndTheSelectedSegment() {
        CommitsSession session = session(TWO);
        session.start();
        answerList(0, list(commit(4, true)));
        answerCommit(
                0,
                new GetCommitResult(
                        commit(4, true),
                        List.of(segment("_0", 0, 250), segment("_1", 250, 250)),
                        List.of(
                                new CommitFile("_0.fdt", Optional.of("_0"), OptionalLong.of(300)),
                                new CommitFile("_1.tim", Optional.of("_1"), OptionalLong.of(100)),
                                new CommitFile("segments_4", Optional.empty(), OptionalLong.of(100)))));

        CommitsView first = session.view();

        assertThat(first.diskUsage())
                .hasValueSatisfying(usage -> assertThat(usage.groups())
                        .extracting(DiskShare::group)
                        .containsExactly(DiskGroup.STORED_FIELDS, DiskGroup.POSTINGS, DiskGroup.OTHER));
        assertThat(first.segmentDiskUsage())
                .hasValueSatisfying(usage -> assertThat(usage.groups())
                        .extracting(DiskShare::group)
                        .containsExactly(DiskGroup.STORED_FIELDS));
        assertThat(session.selectSegment(1).segmentDiskUsage())
                .hasValueSatisfying(usage -> assertThat(usage.bytes()).isEqualTo(100));
    }

    @Test
    void withoutACommitThereIsNoDiskUsage() {
        CommitsView first = session(TWO).start();

        assertThat(first.diskUsage()).isEmpty();
        assertThat(first.segmentDiskUsage()).isEmpty();
    }

    @Test
    void withoutAReaderTheDocumentsAreNowhere() {
        CommitsSession session = loaded(null);

        CommitsView view = session.view();

        assertThat(view.readerOpen()).isFalse();
        assertThat(view.documents()).hasValue(CommitsJump.refused(0, "_0", Messages.of("client-commits-no-reader")));
    }

    @Test
    void aSegmentThatTheReaderDoesNotHaveIsNoted() {
        CommitsSession session = loaded(stats(index("/data/a", "_0"), index("/data/b", "_0")));

        CommitsView view = session.selectSegment(1);

        assertThat(selectedSegment(view)).isEqualTo("_1");
        assertThat(view.documents())
                .hasValue(CommitsJump.refused(
                        0, "_1", Messages.of("client-commits-not-in-commit", Arg.text("segment", "_1"))));
    }

    @Test
    void selectingACommitFetchesItWholeOnceAndClamps() {
        CommitsSession session = loaded(TWO);

        CommitsView reading = session.selectCommit(9);

        assertThat(reading.commitRow()).isEqualTo(1);
        assertThat(reading.details()).isEqualTo(CommitsFetch.NOT_LOADED);
        assertThat(reading.commit()).isEmpty();
        assertThat(reading.documents()).isEmpty();
        assertThat(reading.loading()).isTrue();
        answerCommit(0, details(3, false));
        assertThat(session.view().commit()).hasValue(details(3, false));

        server.clear();
        session.selectCommit(0);
        CommitsView back = session.selectCommit(1);

        assertThat(server.names()).isEmpty();
        assertThat(back.commit()).hasValue(details(3, false));
    }

    @Test
    void anUnreadableCommitIsARowAfterTheCommits() {
        CommitsSession session = session(TWO);
        session.start();
        answerList(
                0, new GetCommitsResult(List.of(commit(4, true)), List.of(new UnreadableCommit("segments_5", "bad"))));
        answerCommit(0, details(4, true));
        server.clear();

        CommitsView view = session.selectCommit(1);

        assertThat(view.commitRow()).isEqualTo(1);
        assertThat(view.unreadable()).containsExactly(new UnreadableCommit("segments_5", "bad"));
        assertThat(view.details()).isEqualTo(CommitsFetch.NOT_LOADED);
        assertThat(view.loading()).isFalse();
        assertThat(server.names()).isEmpty();
    }

    @Test
    void anotherIndexDirectoryShowsItsOpenedCommit() throws RpcException {
        CommitsSession session = loaded(TWO);

        CommitsView view = session.selectIndex(1);

        assertThat(view.indexRow()).isEqualTo(1);
        assertThat(view.list()).isEqualTo(CommitsFetch.NOT_LOADED);
        answerList(1, list(commit(8, true)));
        answerCommit(1, details(8, true));
        assertThat(session.view().commit()).hasValue(details(8, true));

        // The first directory's commits are kept.
        server.clear();
        assertThat(session.selectIndex(0).commit()).hasValue(details(4, true));
        assertThat(server.names()).isEmpty();
    }

    @Test
    void anIndexDirectoryOutOfRangeIsInvalid() {
        CommitsSession session = loaded(TWO);

        assertThatThrownBy(() -> session.selectIndex(2))
                .isInstanceOfSatisfying(
                        RpcException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_PARAMS));
        assertThatThrownBy(() -> session.showSegment(-1, "_0"))
                .isInstanceOfSatisfying(
                        RpcException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_PARAMS));
    }

    @Test
    void theDocumentsScreenAsksForASegmentOfAnotherDirectory() throws RpcException {
        CommitsSession session = loaded(TWO);
        session.selectCommit(1);
        answerCommit(0, details(3, false));

        CommitsView asked = session.showSegment(1, "_1");

        assertThat(asked.indexRow()).isEqualTo(1);
        answerList(1, list(commit(7, false), commit(8, true)));
        answerCommit(1, details(8, true));
        CommitsView view = session.view();
        assertThat(view.commitRow()).isEqualTo(1);
        assertThat(selectedSegment(view)).isEqualTo("_1");
        assertThat(view.documents())
                .hasValue(CommitsJump.to(1, "_1", Messages.of("client-commits-documents", Arg.text("segment", "_1"))));
    }

    @Test
    void theSegmentAskedForSelectsTheOpenedCommitAtOnceIfItIsIn() throws RpcException {
        CommitsSession session = loaded(TWO);
        session.selectCommit(1);
        answerCommit(0, details(3, false));

        CommitsView view = session.showSegment(0, "_1");

        assertThat(view.commitRow()).isZero();
        assertThat(selectedSegment(view)).isEqualTo("_1");
    }

    @Test
    void anOperationForgetsTheSegmentAskedFor() throws RpcException {
        CommitsSession session = loaded(TWO);

        session.showSegment(1, "_1");
        session.selectIndex(0);
        session.selectIndex(1);
        answerList(1, list(commit(8, true)));
        answerCommit(1, details(8, true));

        assertThat(session.view().segmentRow()).isZero();
    }

    @Test
    void readingAgainKeepsTheSelectedCommit() {
        CommitsSession session = loaded(TWO);
        session.selectCommit(1);
        answerCommit(0, details(3, false));
        server.clear();

        CommitsView reading = session.readAgain();

        assertThat(reading.loading()).isTrue();
        // The commits stay until the new ones are in.
        assertThat(reading.commits()).hasSize(2);
        answerList(0, list(commit(5, true), commit(4, false), commit(3, false)));
        answerCommit(0, details(3, false));

        CommitsView view = session.view();
        assertThat(view.commits()).extracting(Commit::generation).containsExactly(5L, 4L, 3L);
        assertThat(view.commitRow()).isEqualTo(2);
        assertThat(view.commit()).hasValue(details(3, false));
    }

    @Test
    void aMarkRestoresTheSelection() throws RpcException {
        CommitsSession session = loaded(TWO);
        session.selectSegment(1);
        session.mark(5);
        session.selectIndex(1);
        answerList(1, list(commit(8, true)));
        answerCommit(1, details(8, true));

        CommitsView restored = session.restore(5);

        assertThat(restored.indexRow()).isZero();
        assertThat(selectedSegment(restored)).isEqualTo("_1");
        assertThat(session.restore(6)).isEqualTo(session.view());
    }

    @Test
    void aReopenReadsEveryDirectoryAgainKeepsTheSelectionAndDropsTheMarks() throws RpcException {
        CommitsSession session = loaded(TWO);
        session.selectIndex(1);
        answerList(1, list(commit(8, true)));
        answerCommit(1, details(8, true));
        session.selectIndex(0);
        session.selectCommit(1);
        answerCommit(0, details(3, false));
        session.mark(5);
        session.view();
        server.clear();
        sink.clear();

        session.reopened(stats(index("/data/a", "_0", "_2"), index("/data/b", "_0", "_1")));

        assertThat(sink.changes())
                .containsExactly(new SessionChanged(7, session.view().version(), false));
        answerList(0, list(commit(5, true), commit(3, false)));
        answerCommit(0, details(3, false));
        CommitsView view = session.view();
        assertThat(view.commitRow()).isEqualTo(1);
        assertThat(view.commit()).hasValue(details(3, false));
        // The marks are gone, the other directory is read again when it is shown.
        session.selectIndex(1);
        assertThat(session.restore(5).indexRow()).isEqualTo(1);
        assertThat(server.names()).contains("getCommits");
    }

    @Test
    void theReaderSegmentsOfAReopenSayWhereTheDocumentsAre() {
        CommitsSession session = loaded(TWO);

        session.reopened(stats(index("/data/a", "_2"), index("/data/b", "_0")));
        answerList(0, list(commit(4, true)));
        answerCommit(0, details(4, true));

        assertThat(session.view().documents())
                .hasValue(CommitsJump.refused(
                        0, "_0", Messages.of("client-commits-not-in-commit", Arg.text("segment", "_0"))));
    }

    @Test
    void aReopenWithoutAReaderReadsTheCommitsAgain() {
        CommitsSession session = loaded(null);

        session.reopenedWithoutReader();

        assertThat(server.names()).containsExactly("getCommits");
        assertThat(sink.changes()).hasSize(1);
        assertThat(session.view().readerOpen()).isFalse();
    }

    @Test
    void failedFetchesSayWhy() {
        CommitsSession session = session(TWO);
        session.start();
        server.last(Methods.GET_COMMITS).fail(new RpcException(ErrorCode.INDEX_NOT_READABLE, "no such directory"));

        CommitsView failed = session.view();
        assertThat(failed.list()).isEqualTo(CommitsFetch.FAILED);
        assertThat(failed.listError())
                .hasValueSatisfying(error -> assertThat(error.fallback()).contains("no such directory"));
        assertThat(failed.loading()).isFalse();

        session.readAgain();
        answerList(0, list(commit(4, true)));
        server.last(Methods.GET_COMMIT).fail(new RpcException(ErrorCode.CORRUPT_INDEX, "bad commit"));

        CommitsView view = session.view();
        assertThat(view.details()).isEqualTo(CommitsFetch.FAILED);
        assertThat(view.commitError())
                .hasValueSatisfying(error -> assertThat(error.fallback()).contains("bad commit"));
    }

    @Test
    void anOperationThatChangesNothingKeepsTheVersion() {
        CommitsSession session = loaded(TWO);
        long version = session.view().version();

        assertThat(session.selectCommit(0).version()).isEqualTo(version);
        assertThat(session.selectSegment(0).version()).isEqualTo(version);
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void theEndIsNotifiedAndLaterRepliesAreDropped() {
        CommitsSession session = session(TWO);
        session.start();
        session.view();

        session.ended();
        answerList(0, list(commit(4, true)));

        assertThat(sink.changes()).containsExactly(new SessionChanged(7, 1, true));
        assertThat(server.calls(Methods.GET_COMMIT)).isEmpty();
    }

    @Test
    void aCloseNotifiesNothing() {
        CommitsSession session = session(TWO);
        session.start();

        session.close();
        answerList(0, list(commit(4, true)));

        assertThat(sink.changes()).isEmpty();
    }
}
