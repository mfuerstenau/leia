package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import java.util.List;

/** The methods of the convert window's session (ADR 0140, ADR 0147), over {@link Sessions}. */
final class ConvertHandler {

    private final Sessions sessions;

    ConvertHandler(Sessions sessions) {
        this.sessions = sessions;
    }

    /** The handler of every method of the convert window. */
    List<AppHandler<?, ?>> handlers() {
        return List.of(
                AppHandler.of(AppMethods.START_CONVERT_WINDOW, sessions::startConvert),
                AppHandler.of(
                        AppMethods.GET_CONVERT_WINDOW,
                        params -> sessions.convert(params.session()).view()),
                AppHandler.of(
                        AppMethods.CHOOSE_CONVERT_TARGET,
                        params -> sessions.convert(params.session()).chooseTarget(params.runtime(), params.folder())),
                AppHandler.of(
                        AppMethods.SET_CONVERT_OPTIONS,
                        params -> sessions.convert(params.session())
                                .setOptions(params.segments(), params.norms().orElse(null))),
                AppHandler.of(
                        AppMethods.SET_CONVERT_DOC_VALUES,
                        params -> sessions.convert(params.session()).setDocValues(params.docValues())),
                AppHandler.of(
                        AppMethods.WRITE_CONVERT_COPY,
                        params -> sessions.convert(params.session()).write(params.folder())),
                AppHandler.of(
                        AppMethods.STOP_CONVERT_COPY,
                        params -> sessions.convert(params.session()).stop()),
                AppHandler.of(
                        AppMethods.BACK_CONVERT_WINDOW,
                        params -> sessions.convert(params.session()).back()));
    }
}
