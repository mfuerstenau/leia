package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import java.util.List;

/** The methods of the log window's session (ADR 0140, ADR 0151), over {@link Sessions}. */
final class LogWindowHandler {

    private final Sessions sessions;

    LogWindowHandler(Sessions sessions) {
        this.sessions = sessions;
    }

    /** The handler of every method of the log window. */
    List<AppHandler<?, ?>> handlers() {
        return List.of(
                AppHandler.of(AppMethods.START_LOG_WINDOW, sessions::startLog),
                AppHandler.of(
                        AppMethods.GET_LOG_WINDOW,
                        params -> sessions.log(params.session()).view()),
                AppHandler.of(
                        AppMethods.SET_LOG_LEVEL,
                        params -> sessions.log(params.session()).setLevel(params.level())),
                AppHandler.of(
                        AppMethods.SCROLL_LOG,
                        params -> sessions.log(params.session()).scroll(params.top(), params.follow())),
                AppHandler.of(
                        AppMethods.COPY_LOG,
                        params -> sessions.log(params.session()).copy()));
    }
}
