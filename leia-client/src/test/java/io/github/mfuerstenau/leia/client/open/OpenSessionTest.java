package io.github.mfuerstenau.leia.client.open;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.open.OpenView;
import io.github.mfuerstenau.leia.protocol.app.open.OpenWindowState;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexResult;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The open window's session (ADR 0140, ADR 0150): it opens the path on the server, reads the
 * statistics of an index with a reader and closes it again if they fail, puts the path into the
 * recent paths once open, answers each operation with the view, and notifies what its replies
 * changed.
 */
class OpenSessionTest {

    private final ScriptedBackend server = new ScriptedBackend();
    private final RecordingSink sink = new RecordingSink();
    private final History history = History.inMemory();
    private final List<DirectoryImpl> chosen = new ArrayList<>();

    private static final GetIndexStatsResult STATS =
            new GetIndexStatsResult("/data/index", "fs", 0, 0, 0, List.of(), List.of());

    private static OpenIndexResult opened(String path, OpenMode mode) {
        return new OpenIndexResult(
                path,
                mode,
                OptionalInt.empty(),
                OptionalInt.empty(),
                List.of(),
                List.of(),
                Set.of(),
                "10.5.2",
                Optional.empty());
    }

    private OpenSession session(OpenModel model) {
        return new OpenSession(7, server, Runnable::run, sink, model, history, Path.of("/home/u"), chosen::add);
    }

    private OpenSession session() {
        return session(new OpenModel("/data/index"));
    }

    @Test
    void theFirstViewIsTheForm() {
        history.add("/old");
        OpenSession session =
                session(new OpenModel("/data").withRecent(history.paths()).withDirectory(DirectoryImpl.NIO));

        OpenView first = session.start();

        assertThat(first.session()).isEqualTo(7);
        assertThat(first.version()).isEqualTo(1);
        assertThat(first.path()).isEqualTo("/data");
        assertThat(first.recent()).containsExactly("/old");
        assertThat(first.canBrowse()).isTrue();
        assertThat(first.directory()).isEqualTo(DirectoryImpl.NIO);
        assertThat(first.mode()).isEqualTo(OpenMode.READER);
        assertThat(first.state()).isEqualTo(OpenWindowState.FORM);
        assertThat(first.error()).isEmpty();
        assertThat(first.opened()).isEmpty();
        assertThat(server.calls()).isEmpty();
        // Nothing changed: the same version.
        assertThat(session.view().version()).isEqualTo(1);
    }

    @Test
    void opensWithAReaderReadsTheStatisticsAndAddsThePath() throws RpcException {
        OpenSession session = session();
        session.start();
        session.setOptions(DirectoryImpl.MMAP, null);

        OpenView opening = session.open("/data/index");

        assertThat(opening.state()).isEqualTo(OpenWindowState.OPENING);
        assertThat(chosen).containsExactly(DirectoryImpl.MMAP);
        assertThat(server.last(Methods.OPEN_INDEX).params())
                .isEqualTo(new OpenIndexParams(
                        "/data/index", Optional.of(DirectoryImpl.MMAP), Optional.of(OpenMode.READER)));
        OpenIndexResult result = opened("/data/index", OpenMode.READER);
        server.last(Methods.OPEN_INDEX).complete(result);
        assertThat(history.paths()).isEmpty();
        assertThat(sink.changes()).isEmpty();

        server.last(Methods.GET_INDEX_STATS).complete(STATS);

        assertThat(history.paths()).containsExactly("/data/index");
        // The first view, the options, the open, then what was opened.
        assertThat(sink.changes()).containsExactly(new SessionChanged(7, 4, false));
        OpenView view = session.view();
        assertThat(view.state()).isEqualTo(OpenWindowState.OPENED);
        assertThat(view.opened()).hasValue(result);
        assertThat(server.calls(Methods.CLOSE_INDEX)).isEmpty();
    }

    @Test
    void opensWithoutAReaderWithoutTheStatistics() throws RpcException {
        OpenSession session = session();
        session.setOptions(null, OpenMode.DIRECTORY_ONLY);

        session.open("/data/index");
        OpenIndexResult result = opened("/data/index", OpenMode.DIRECTORY_ONLY);
        server.last(Methods.OPEN_INDEX).complete(result);

        assertThat(server.calls(Methods.GET_INDEX_STATS)).isEmpty();
        assertThat(history.paths()).containsExactly("/data/index");
        assertThat(session.view().opened()).hasValue(result);
    }

    @Test
    void aFailedOpenWithAReaderShowsWhyAndOffersOneWithout() throws RpcException {
        OpenSession session = session();
        session.start();
        session.open("/data/index");

        server.last(Methods.OPEN_INDEX).fail(new RpcException(ErrorCode.CORRUPT_INDEX, "no segments* file"));

        assertThat(sink.changes()).containsExactly(new SessionChanged(7, 3, false));
        OpenView view = session.view();
        assertThat(view.state()).isEqualTo(OpenWindowState.FORM);
        assertThat(view.error().map(Message::fallback)).hasValue("no segments* file (CORRUPT_INDEX -32003)");
        assertThat(view.errorCode()).hasValue(ErrorCode.CORRUPT_INDEX);
        assertThat(view.offerNoReader()).isTrue();
        assertThat(view.indexClosed()).isFalse();
        assertThat(history.paths()).isEmpty();
        assertThat(session.failedPath()).isEqualTo("/data/index");
    }

    @Test
    void aFailedOpenWithoutAReaderOffersNothing() throws RpcException {
        OpenSession session = session();
        session.setOptions(null, OpenMode.DIRECTORY_ONLY);
        session.open("/data/index");

        server.last(Methods.OPEN_INDEX).fail(new RpcException(ErrorCode.CORRUPT_INDEX, "unreadable"));

        assertThat(session.view().offerNoReader()).isFalse();
    }

    @Test
    void statisticsThatFailCloseTheIndexAgain() throws RpcException {
        OpenSession session = session();
        session.open("/data/index");
        server.last(Methods.OPEN_INDEX).complete(opened("/data/index", OpenMode.READER));

        server.last(Methods.GET_INDEX_STATS).fail(new RpcException(ErrorCode.MISSING_CODEC, "no codec Foo"));
        assertThat(session.view().state()).isEqualTo(OpenWindowState.OPENING);
        server.last(Methods.CLOSE_INDEX).complete(new CloseIndexResult(Optional.of("/data/index")));

        OpenView view = session.view();
        assertThat(view.state()).isEqualTo(OpenWindowState.FORM);
        assertThat(view.error().map(Message::fallback))
                .hasValue("cannot read the index statistics: no codec Foo (MISSING_CODEC -32014)");
        assertThat(view.errorCode()).hasValue(ErrorCode.MISSING_CODEC);
        assertThat(view.offerNoReader()).isFalse();
        assertThat(view.indexClosed()).isTrue();
        assertThat(history.paths()).isEmpty();
    }

    @Test
    void expandsHomeButShowsThePathAsTyped() throws RpcException {
        OpenSession session = session();

        OpenView view = session.open("~/idx");

        assertThat(view.path()).isEqualTo("~/idx");
        assertThat(((OpenIndexParams) server.last(Methods.OPEN_INDEX).params()).path())
                .isEqualTo(Path.of("/home/u").resolve("idx").toString());
    }

    @Test
    void browsesFromTheFrontendsPath() {
        OpenSession session = session(new OpenModel("/x").withRecent(List.of("/a", "/b")));

        OpenView older = session.browse(true, "/typed");
        assertThat(older.path()).isEqualTo("/a");
        assertThat(session.browse(true, "/a").path()).isEqualTo("/b");
        assertThat(session.browse(false, "/b").path()).isEqualTo("/a");
        assertThat(session.browse(false, "/a").path()).isEqualTo("/typed");
    }

    @Test
    void clearsTheRecentPathsOfTheViewAndTheHistory() {
        history.add("/b");
        history.add("/a");
        OpenSession session = session(new OpenModel("/x").withRecent(history.paths()));
        OpenView before = session.start();

        OpenView view = session.clearHistory();

        assertThat(view.recent()).isEmpty();
        assertThat(view.canBrowse()).isFalse();
        assertThat(view.version()).isGreaterThan(before.version());
        assertThat(history.paths()).isEmpty();
    }

    @Test
    void forgetsOneRecentPathHereAndBetweenStarts() {
        history.add("/a");
        history.add("/b");
        OpenSession session = session(new OpenModel("/x").withRecent(history.paths()));
        OpenView before = session.start();

        OpenView view = session.forgetPath("/b");

        assertThat(view.recent()).containsExactly("/a");
        assertThat(view.version()).isGreaterThan(before.version());
        assertThat(history.paths()).containsExactly("/a");
    }

    @Test
    void theOptionsAreAbsolute() {
        OpenSession session = session();

        session.setOptions(DirectoryImpl.NIO, OpenMode.DIRECTORY_ONLY);
        OpenView view = session.setOptions(null, null);

        assertThat(view.directory()).isEqualTo(DirectoryImpl.NIO);
        assertThat(view.mode()).isEqualTo(OpenMode.DIRECTORY_ONLY);
    }

    @Test
    void aBlankPathIsRefused() {
        OpenSession session = session();

        assertThatThrownBy(() -> session.open("  "))
                .isInstanceOfSatisfying(
                        RpcException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_PARAMS));
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void outOfTheFormAnOperationChangesNothing() throws RpcException {
        OpenSession session = session(new OpenModel("/x").withRecent(List.of("/a")));
        OpenView opening = session.open("/data/index");

        assertThat(session.open("/other")).isEqualTo(opening);
        assertThat(session.browse(true, "/data/index")).isEqualTo(opening);
        assertThat(session.setOptions(DirectoryImpl.NIO, OpenMode.DIRECTORY_ONLY))
                .isEqualTo(opening);
        assertThat(server.calls(Methods.OPEN_INDEX)).hasSize(1);
    }

    @Test
    void aCloseWhileOpeningLetsTheOpenFinishQuietly() throws RpcException {
        OpenSession session = session();
        session.open("/data/index");

        session.close();
        server.last(Methods.OPEN_INDEX).complete(opened("/data/index", OpenMode.READER));
        server.last(Methods.GET_INDEX_STATS).complete(STATS);

        assertThat(history.paths()).containsExactly("/data/index");
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void aReopenChangesNothingAndTheEndIsSaidOnce() {
        OpenSession session = session();
        OpenView first = session.start();

        session.reopened(STATS);
        assertThat(session.view()).isEqualTo(first);

        session.ended();
        assertThat(sink.changes()).containsExactly(new SessionChanged(7, 1, true));
    }
}
