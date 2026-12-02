package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import java.util.List;

/** The methods of the commits screen's session (ADR 0140, ADR 0145), over {@link Sessions}. */
final class CommitsHandler {

    private final Sessions sessions;

    CommitsHandler(Sessions sessions) {
        this.sessions = sessions;
    }

    /** The handler of every method of the commits screen. */
    List<AppHandler<?, ?>> handlers() {
        return List.of(
                AppHandler.of(AppMethods.START_COMMITS_SCREEN, sessions::startCommits),
                AppHandler.of(
                        AppMethods.GET_COMMITS_SCREEN,
                        params -> sessions.commits(params.session()).view()),
                AppHandler.of(
                        AppMethods.SELECT_COMMITS_INDEX,
                        params -> sessions.commits(params.session()).selectIndex(params.row())),
                AppHandler.of(
                        AppMethods.SELECT_COMMIT,
                        params -> sessions.commits(params.session()).selectCommit(params.row())),
                AppHandler.of(
                        AppMethods.SELECT_COMMIT_SEGMENT,
                        params -> sessions.commits(params.session()).selectSegment(params.row())),
                AppHandler.of(
                        AppMethods.READ_COMMITS_AGAIN,
                        params -> sessions.commits(params.session()).readAgain()),
                AppHandler.of(
                        AppMethods.SHOW_COMMITS_SEGMENT,
                        params -> sessions.commits(params.session()).showSegment(params.index(), params.segment())),
                AppHandler.of(
                        AppMethods.MARK_COMMITS,
                        params -> sessions.commits(params.session()).mark(params.mark())),
                AppHandler.of(
                        AppMethods.RESTORE_COMMITS,
                        params -> sessions.commits(params.session()).restore(params.mark())));
    }
}
