package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import java.util.List;

/** The methods of the open window's session (ADR 0140, ADR 0150), over {@link Sessions}. */
final class OpenWindowHandler {

    private final Sessions sessions;

    OpenWindowHandler(Sessions sessions) {
        this.sessions = sessions;
    }

    /** The handler of every method of the open window. */
    List<AppHandler<?, ?>> handlers() {
        return List.of(
                AppHandler.of(AppMethods.START_OPEN_WINDOW, sessions::startOpen),
                AppHandler.of(
                        AppMethods.GET_OPEN_WINDOW,
                        params -> sessions.open(params.session()).view()),
                AppHandler.of(
                        AppMethods.BROWSE_OPEN_HISTORY,
                        params -> sessions.open(params.session()).browse(params.older(), params.typed())),
                AppHandler.of(
                        AppMethods.CLEAR_OPEN_HISTORY,
                        params -> sessions.open(params.session()).clearHistory()),
                AppHandler.of(
                        AppMethods.FORGET_OPEN_PATH,
                        params -> sessions.open(params.session()).forgetPath(params.path())),
                AppHandler.of(
                        AppMethods.SET_OPEN_OPTIONS,
                        params -> sessions.open(params.session())
                                .setOptions(
                                        params.directory().orElse(null),
                                        params.mode().orElse(null))),
                AppHandler.of(
                        AppMethods.OPEN_INDEX_PATH,
                        params -> sessions.open(params.session()).open(params.path())));
    }
}
