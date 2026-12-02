package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import java.util.List;

/** The methods of the check screen's session (ADR 0140, ADR 0146), over {@link Sessions}. */
final class CheckHandler {

    private final Sessions sessions;

    CheckHandler(Sessions sessions) {
        this.sessions = sessions;
    }

    /** The handler of every method of the check screen. */
    List<AppHandler<?, ?>> handlers() {
        return List.of(
                AppHandler.of(AppMethods.START_CHECK_SCREEN, sessions::startCheck),
                AppHandler.of(
                        AppMethods.GET_CHECK_SCREEN,
                        params -> sessions.check(params.session()).view()),
                AppHandler.of(
                        AppMethods.TOGGLE_CHECK,
                        params -> sessions.check(params.session())
                                .toggle(params.index(), params.segment().orElse(null))),
                AppHandler.of(
                        AppMethods.TOGGLE_CHECK_ALL,
                        params -> sessions.check(params.session()).toggleAll()),
                AppHandler.of(
                        AppMethods.SET_CHECK_LEVEL,
                        params -> sessions.check(params.session()).setLevel(params.level())),
                AppHandler.of(
                        AppMethods.SET_CHECK_THREADS,
                        params -> sessions.check(params.session()).setThreads(params.threads())),
                AppHandler.of(
                        AppMethods.RUN_CHECK,
                        params -> sessions.check(params.session()).run()),
                AppHandler.of(
                        AppMethods.CANCEL_CHECK,
                        params -> sessions.check(params.session()).cancel()),
                AppHandler.of(
                        AppMethods.LIST_CHECK_TARGETS_AGAIN,
                        params -> sessions.check(params.session()).listAgain()),
                AppHandler.of(
                        AppMethods.SCROLL_CHECK_OUTPUT,
                        params -> sessions.check(params.session()).scroll(params.top(), params.follow())));
    }
}
