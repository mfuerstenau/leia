package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import java.util.List;

/** The runtimes window's methods (ADR 0148), each on its session in {@link Sessions}. */
final class RuntimesHandler {

    private final Sessions sessions;

    RuntimesHandler(Sessions sessions) {
        this.sessions = sessions;
    }

    /** The handler of every method of the runtimes window. */
    List<AppHandler<?, ?>> handlers() {
        return List.of(
                AppHandler.of(AppMethods.START_RUNTIMES_WINDOW, _ -> sessions.startRuntimes()),
                AppHandler.of(
                        AppMethods.GET_RUNTIMES_WINDOW,
                        params -> sessions.runtimes(params.session()).view()),
                AppHandler.of(
                        AppMethods.TOGGLE_RUNTIMES_ROW,
                        params -> sessions.runtimes(params.session()).toggle(params.row())),
                AppHandler.of(
                        AppMethods.CHECK_RUNTIMES_SECTION,
                        params -> sessions.runtimes(params.session()).checkSection(params.row(), params.checked())),
                AppHandler.of(
                        AppMethods.USE_RUNTIMES_MIRROR,
                        params -> sessions.runtimes(params.session()).useMirror(params.uri())),
                AppHandler.of(
                        AppMethods.INSTALL_RUNTIMES,
                        params -> sessions.runtimes(params.session()).install()),
                AppHandler.of(
                        AppMethods.ANSWER_RUNTIMES_RETRY,
                        params -> sessions.runtimes(params.session())
                                .answerRetry(params.answer(), params.mirror().orElse(null))),
                AppHandler.of(
                        AppMethods.CANCEL_RUNTIMES_INSTALL,
                        params -> sessions.runtimes(params.session()).cancel()));
    }
}
