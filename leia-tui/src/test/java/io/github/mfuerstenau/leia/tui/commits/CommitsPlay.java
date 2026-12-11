package io.github.mfuerstenau.leia.tui.commits;

import dev.tamboui.tui.event.KeyEvent;
import io.github.mfuerstenau.leia.client.commits.CommitsSession;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsView;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitParams;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsParams;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsResult;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexCommitStats;
import io.github.mfuerstenau.leia.protocol.index.ReaderSegment;
import io.github.mfuerstenau.leia.tui.text.Words;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The commits screen over a real {@link CommitsSession} on the test's thread (ADR 0140, ADR 0145): a
 * key's operation goes to the session as {@code Session} hands it on, and the session's view goes to
 * the screen after every step. The test plays the server: it answers the commits and each commit.
 */
final class CommitsPlay {

    final ScriptedBackend server = new ScriptedBackend();
    final Commits screen;
    private final CommitsSession session;

    /** The commits screen of these index directories, with a reader of segments {@code _0} and {@code _1} of each, or without one. */
    CommitsPlay(List<String> indexes, boolean reader) {
        this(Words.english(), indexes, reader);
    }

    /** The screen in the language of {@code words}. */
    CommitsPlay(Words words, List<String> indexes, boolean reader) {
        screen = new Commits(words);
        session = new CommitsSession(
                1, server, Runnable::run, new RecordingSink(), indexes, reader ? stats(indexes) : null);
        screen.show(session.start());
    }

    /** The statistics of an open reader with segments {@code _0} and {@code _1} of each index directory. */
    private static GetIndexStatsResult stats(List<String> indexes) {
        return new GetIndexStatsResult(
                "/data",
                "fs",
                2,
                500,
                500,
                indexes.stream()
                        .map(index -> new IndexCommitStats(
                                "/data/" + index,
                                0,
                                "segments_4",
                                4,
                                12,
                                2,
                                500,
                                500,
                                10,
                                "10.5.2",
                                Optional.empty(),
                                Map.of(),
                                List.of(new ReaderSegment("_0", 0, 400, 400), new ReaderSegment("_1", 400, 100, 100))))
                        .toList(),
                List.of());
    }

    /** The session's view now. */
    CommitsView view() {
        return session.view();
    }

    /** Shows the session's view now. */
    private void refresh() {
        screen.show(session.view());
    }

    /** A key: what it asks the app for; an operation goes to the session. */
    Optional<Commits.Input> press(KeyEvent key) {
        Optional<Commits.Input> input = screen.handleKey(key);
        input.filter(Commits.Op.class::isInstance).map(Commits.Op.class::cast).ifPresent(this::apply);
        refresh();
        return input;
    }

    /** What {@code Session} does with {@code op}, on the session. */
    void apply(Commits.Op op) {
        try {
            screen.show(
                    switch (op) {
                        case Commits.Op.SelectIndex select -> session.selectIndex(select.row());
                        case Commits.Op.SelectCommit select -> session.selectCommit(select.row());
                        case Commits.Op.SelectSegment select -> session.selectSegment(select.row());
                        case Commits.Op.ReadAgain _ -> session.readAgain();
                        case Commits.Op.ShowSegment show -> session.showSegment(show.index(), show.segment());
                        case Commits.Op.Mark mark -> session.mark(mark.mark());
                        case Commits.Op.Restore restore -> session.restore(restore.mark());
                    });
        } catch (RpcException e) {
            throw new AssertionError(e);
        }
    }

    /** The fetch under way of the commits of index directory {@code index}. */
    private ScriptedBackend.Call listing(int index) {
        return server.pending(Methods.GET_COMMITS).stream()
                .filter(call -> call.params().equals(new GetCommitsParams(OptionalInt.of(index))))
                .reduce((first, second) -> second)
                .orElseThrow(() -> new AssertionError("No getCommits of " + index + " under way: " + server.names()));
    }

    /** The fetch under way of commit {@code generation} of index directory {@code index}. */
    private ScriptedBackend.Call reading(int index, long generation) {
        return server.pending(Methods.GET_COMMIT).stream()
                .filter(call -> call.params().equals(new GetCommitParams(generation, OptionalInt.of(index))))
                .reduce((first, second) -> second)
                .orElseThrow(
                        () -> new AssertionError("No getCommit of " + generation + " under way: " + server.names()));
    }

    /** Index directory {@code index} has these commits. */
    void listed(int index, GetCommitsResult result) {
        listing(index).complete(result);
        refresh();
    }

    void listFailed(int index, String message) {
        listing(index).fail(new RpcException(ErrorCode.INDEX_NOT_READABLE, message));
        refresh();
    }

    /** A commit of index directory {@code index} is read whole. */
    void read(int index, GetCommitResult result) {
        reading(index, result.commit().generation()).complete(result);
        refresh();
    }

    void readFailed(int index, long generation, String message) {
        reading(index, generation).fail(new RpcException(ErrorCode.CORRUPT_INDEX, message));
        refresh();
    }

    /** Whether commit {@code generation} of index directory {@code index} is being read. */
    boolean readsCommit(int index, long generation) {
        return server.pending(Methods.GET_COMMIT).stream()
                .anyMatch(call -> call.params().equals(new GetCommitParams(generation, OptionalInt.of(index))));
    }

    /** Whether the commits of index directory {@code index} are being listed. */
    boolean lists(int index) {
        return server.pending(Methods.GET_COMMITS).stream()
                .anyMatch(call -> call.params().equals(new GetCommitsParams(OptionalInt.of(index))));
    }

    /** The calls the session made so far, by name. */
    List<String> calls() {
        return server.names();
    }
}
