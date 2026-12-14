package io.github.mfuerstenau.leia.protocol.app.open;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionView;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import java.util.List;
import java.util.Optional;

/**
 * What an open window shows (ADR 0020, ADR 0021, ADR 0140, ADR 0150): the result of {@code
 * startOpenWindow}, {@code getOpenWindow} and each of the window's operations.
 *
 * @param session the open window's session
 * @param version the version of this view, which goes up exactly when what it shows changes
 * @param path the path to open: where the window started, the recent path browsed to, or the path
 *     the frontend sent last
 * @param recent the recently opened paths, newest first
 * @param canBrowse whether {@code browseOpenHistory} has a recent path to step to from {@code path}
 * @param directory the {@code Directory} to open with
 * @param mode with a reader, or without one
 * @param state where the window is
 * @param error why the last open of {@code path} failed, with its code; a frontend shows it while its
 *     path is {@code path}
 * @param errorCode the code of {@code error}, from which a frontend words what can be done about it
 * @param offerNoReader whether opening {@code path} without a reader may still show its commits
 *     (ADR 0021): the open with a reader failed as a corrupt index, a missing codec or a missing runtime
 * @param indexClosed whether the open replaced the index that was open, but the statistics of the new
 *     one couldn't be read, so that the session closed it: no index is open now
 * @param opened what was opened, once {@code state} is {@link OpenWindowState#OPENED}
 */
public record OpenView(
        long session,
        long version,
        String path,
        List<String> recent,
        boolean canBrowse,
        DirectoryImpl directory,
        OpenMode mode,
        OpenWindowState state,
        Optional<Message> error,
        Optional<ErrorCode> errorCode,
        boolean offerNoReader,
        boolean indexClosed,
        Optional<OpenIndexResult> opened)
        implements SessionView {

    public OpenView {
        recent = List.copyOf(recent);
    }
}
