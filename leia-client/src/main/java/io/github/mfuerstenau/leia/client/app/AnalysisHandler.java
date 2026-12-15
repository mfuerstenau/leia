package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.client.values.Optionals;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import java.util.List;

/**
 * The methods of the analysis screen's session (ADR 0140, ADR 0144), over {@link Sessions}: each
 * hands the operation to the session, which checks it against the open index.
 */
final class AnalysisHandler {

    private final Sessions sessions;

    AnalysisHandler(Sessions sessions) {
        this.sessions = sessions;
    }

    /** The handler of every method of the analysis screen. */
    List<AppHandler<?, ?>> handlers() {
        return List.of(
                AppHandler.of(AppMethods.START_ANALYSIS_SCREEN, sessions::startAnalysis),
                AppHandler.of(
                        AppMethods.GET_ANALYSIS_SCREEN,
                        params -> sessions.analysis(params.session()).view()),
                AppHandler.of(
                        AppMethods.SUBMIT_ANALYSIS,
                        params -> sessions.analysis(params.session()).submit(params.text())),
                AppHandler.of(
                        AppMethods.ANALYZE_ANALYSIS_VALUE,
                        params -> sessions.analysis(params.session())
                                .analyzeValue(
                                        params.label(),
                                        params.value(),
                                        params.field().orElse(null))),
                AppHandler.of(
                        AppMethods.REPEAT_ANALYSIS,
                        params -> sessions.analysis(params.session()).repeat()),
                AppHandler.of(
                        AppMethods.SET_ANALYSIS_FIELD,
                        params -> sessions.analysis(params.session())
                                .setField(params.field().orElse(null))),
                AppHandler.of(
                        AppMethods.TRY_ANALYSIS_ANALYZER,
                        params -> sessions.analysis(params.session()).tryAnalyzer(params.analyzer())),
                AppHandler.of(
                        AppMethods.DROP_ANALYSIS_FIELD_ANALYZER,
                        params -> sessions.analysis(params.session()).dropFieldAnalyzer()),
                AppHandler.of(
                        AppMethods.SELECT_ANALYSIS_STEP,
                        params -> sessions.analysis(params.session()).selectStep(params.row())),
                AppHandler.of(
                        AppMethods.SELECT_ANALYSIS_TOKEN,
                        params -> sessions.analysis(params.session()).selectToken(params.row())),
                AppHandler.of(
                        AppMethods.SCROLL_ANALYSIS,
                        params -> sessions.analysis(params.session()).scroll(params.list(), params.row())),
                AppHandler.of(
                        AppMethods.ORDER_ANALYSIS,
                        params -> sessions.analysis(params.session())
                                .order(params.by().orElse(null), params.descending())),
                AppHandler.of(
                        AppMethods.START_ANALYSIS_STOP_WORDS,
                        params -> sessions.analysis(params.session())
                                .startStopWords(
                                        params.fields(),
                                        Optionals.orNull(params.maxDocFreq()),
                                        params.maxPercentDocs().isPresent()
                                                ? params.maxPercentDocs().getAsDouble()
                                                : null)),
                AppHandler.of(
                        AppMethods.STOP_ANALYSIS_STOP_WORDS,
                        params -> sessions.analysis(params.session()).stopStopWords()),
                AppHandler.of(
                        AppMethods.CLEAR_ANALYSIS_STOP_WORDS,
                        params -> sessions.analysis(params.session()).clearStopWords()));
    }
}
