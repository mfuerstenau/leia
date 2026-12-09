package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import java.util.List;

/** The methods of the export window's session (ADR 0140, ADR 0149), over {@link Sessions}. */
final class ExportWindowHandler {

    private final Sessions sessions;

    ExportWindowHandler(Sessions sessions) {
        this.sessions = sessions;
    }

    /** The handler of every method of the export window. */
    List<AppHandler<?, ?>> handlers() {
        return List.of(
                AppHandler.of(AppMethods.START_EXPORT_WINDOW, sessions::startExport),
                AppHandler.of(
                        AppMethods.GET_EXPORT_WINDOW,
                        params -> sessions.export(params.session()).view()),
                AppHandler.of(
                        AppMethods.SET_EXPORT_OPTIONS,
                        params -> sessions.export(params.session())
                                .setOptions(
                                        params.delimiter().orElse(null),
                                        params.format().orElse(null),
                                        params.indexedTerms().orElse(null))),
                AppHandler.of(
                        AppMethods.WRITE_EXPORT,
                        params -> sessions.export(params.session()).write(params.file())),
                AppHandler.of(
                        AppMethods.COPY_EXPORT,
                        params -> sessions.export(params.session()).copy()),
                AppHandler.of(AppMethods.STREAM_EXPORT, params -> sessions.export(params.session()).stream()),
                AppHandler.of(
                        AppMethods.READ_EXPORT,
                        params -> sessions.export(params.session()).read(params.offset(), params.length())));
    }
}
