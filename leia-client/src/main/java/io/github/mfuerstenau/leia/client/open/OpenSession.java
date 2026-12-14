package io.github.mfuerstenau.leia.client.open;

import io.github.mfuerstenau.leia.client.errors.Errors;
import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.platform.PathCompletion;
import io.github.mfuerstenau.leia.client.session.Failures;
import io.github.mfuerstenau.leia.client.session.ViewSession;
import io.github.mfuerstenau.leia.client.session.ViewVersion;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.open.OpenView;
import io.github.mfuerstenau.leia.protocol.app.open.OpenWindowState;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexParams;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/**
 * The open window's session (ADR 0020, ADR 0021, ADR 0140, ADR 0150): holds an {@link OpenModel},
 * opens its path on the server, reads the statistics of an index opened with a reader and closes it
 * again if they can't be read, so that no index stays open unseen, and puts the path into the
 * recent paths once it is open. It needs no index, and outlives each, its own open included: the
 * frontend closes it, once it has started the screens of what was opened. An operation answers the
 * view it made; a reply that changed the view is notified through its {@link ViewVersion}.
 *
 * <p>The server's calls go through the client's {@code Backend}, so that the open, and the close
 * after statistics that fail, bring the client's open index and screen sessions up to the server
 * before the session's reply runs.
 *
 * <p>Not thread-safe: everything runs on the client's thread, which {@code clientThread} runs the
 * replies on.
 */
public final class OpenSession extends ViewSession<OpenView> {

    private static final Logger LOG = Logger.getLogger(OpenSession.class.getName());

    private final Backend server;
    private final OpenModel model;
    private final History history;
    private final @Nullable Path home;
    private final Consumer<DirectoryImpl> directoryChosen;

    /**
     * @param id the session's id
     * @param server the client's backend, which opens, reads the statistics and closes on the server
     * @param clientThread runs the replies of the server's calls on the client's thread
     * @param sink where the changes are notified
     * @param model the path, the recent paths and the options to start from
     * @param history the recent paths, which the path goes into once it is open
     * @param home what {@code ~} in a path stands for; null if not known
     * @param directoryChosen learns the {@code Directory} of each open, which the next window starts with
     */
    public OpenSession(
            long id,
            Backend server,
            Executor clientThread,
            NotificationSink sink,
            OpenModel model,
            History history,
            @Nullable Path home,
            Consumer<DirectoryImpl> directoryChosen) {
        super(id, sink, clientThread);
        this.server = server;
        this.model = model;
        this.history = history;
        this.home = home;
        this.directoryChosen = directoryChosen;
    }

    /** The first view. */
    public OpenView start() {
        return answer();
    }

    /** The view now, which the frontend takes: the next change is notified again. */
    public OpenView view() {
        return answer();
    }

    /** Steps to an older or newer recent path from {@code typed}, the frontend's path; only in the form. */
    public OpenView browse(boolean older, String typed) {
        model.browse(older, typed);
        return answer();
    }

    /** Forgets the recent paths, the window's and those kept between starts (OP-1). */
    public OpenView clearHistory() {
        history.clear();
        model.clearRecent();
        return answer();
    }

    /** Forgets one recent path, the window's and the one kept between starts (OP-1). */
    public OpenView forgetPath(String path) {
        history.remove(path);
        model.forgetRecent(path);
        return answer();
    }

    /** The {@code Directory} and whether a reader is opened, each absolute, null unchanged; only in the form. */
    public OpenView setOptions(@Nullable DirectoryImpl directory, @Nullable OpenMode mode) {
        model.setOptions(directory, mode);
        return answer();
    }

    /**
     * Opens {@code path}, exactly as typed but for a leading {@code ~}; only in the form.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a blank path
     */
    public OpenView open(String path) throws RpcException {
        if (path.isBlank()) {
            throw new RpcException(ErrorCode.INVALID_PARAMS, "Give a path to open");
        }
        model.open(path).ifPresent(typed -> {
            directoryChosen.accept(model.directory());
            openIndex(PathCompletion.expandHome(typed, home));
        });
        return answer();
    }

    /** The path whose open failed, while the window shows why; null otherwise. */
    public @Nullable String failedPath() {
        return model.state() == OpenWindowState.FORM && model.error() != null ? model.path() : null;
    }

    private void openIndex(String path) {
        OpenIndexParams params = new OpenIndexParams(path, Optional.of(model.directory()), Optional.of(model.mode()));
        replied(server.call(Methods.OPEN_INDEX, params), (result, error) -> {
            if (result == null) {
                model.failed(Failures.of(error, "An open"), code(error), false);
                changed();
            } else if (result.mode() == OpenMode.DIRECTORY_ONLY) {
                opened(result);
            } else {
                readStats(result);
            }
        });
    }

    /** Reads the statistics of {@code result}, and closes it again if they can't be read. */
    private void readStats(OpenIndexResult result) {
        CompletableFuture<GetIndexStatsResult> stats = server.call(Methods.GET_INDEX_STATS, new GetIndexStatsParams());
        replied(stats, (read, error) -> {
            if (read != null) {
                opened(result);
                return;
            }
            Message message = Messages.embedding("client-open-stats-failed", Failures.of(error, "The statistics"));
            ErrorCode code = code(error);
            replied(server.call(Methods.CLOSE_INDEX, new CloseIndexParams()), (_, closeError) -> {
                if (closeError != null) {
                    LOG.log(Level.WARNING, closeError, () -> "Cannot close " + result.path() + " again");
                }
                model.failed(message, code, closeError == null);
                changed();
            });
        });
    }

    private void opened(OpenIndexResult result) {
        history.add(result.path());
        model.opened(result);
        changed();
    }

    /** The code of an expected failure; {@code INTERNAL_ERROR} for any other. */
    private static ErrorCode code(@Nullable Throwable error) {
        RpcException expected = error == null ? null : Errors.expected(error);
        return expected == null ? ErrorCode.INTERNAL_ERROR : expected.code();
    }

    /** The open window needs no index: a reopen changes nothing in it. */
    @Override
    public void reopened(GetIndexStatsResult stats) {
        // Nothing of the index is shown.
    }

    /**
     * Closes the session. An open that runs can't be undone, so it goes on: the index opens, its
     * statistics are read and the path goes into the recent paths, but nothing is notified.
     */
    @Override
    public void close() {
        markClosed();
    }

    @Override
    protected OpenView view(long version) {
        return new OpenView(
                id(),
                version,
                model.path(),
                model.recent(),
                model.canBrowse(),
                model.directory(),
                model.mode(),
                model.state(),
                Optional.ofNullable(model.error()),
                Optional.ofNullable(model.errorCode()),
                model.offerNoReader(),
                model.indexClosed(),
                Optional.ofNullable(model.opened()));
    }
}
