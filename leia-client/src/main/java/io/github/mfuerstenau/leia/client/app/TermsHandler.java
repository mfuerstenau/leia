package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import java.util.List;

/**
 * The methods of the terms screen's session (ADR 0140, ADR 0141), over {@link Sessions}: each checks
 * what the index can do, then hands the operation to the session.
 */
final class TermsHandler {

    private final Sessions sessions;
    private final OpenedIndex opened;

    TermsHandler(Sessions sessions, OpenedIndex opened) {
        this.sessions = sessions;
        this.opened = opened;
    }

    /** The handler of every method of the terms screen. */
    List<AppHandler<?, ?>> handlers() {
        return List.of(
                AppHandler.of(AppMethods.START_TERMS_SCREEN, sessions::startTerms),
                AppHandler.of(
                        AppMethods.GET_TERMS_SCREEN,
                        params -> sessions.terms(params.session()).view()),
                AppHandler.of(
                        AppMethods.SELECT_TERMS_ROW,
                        params -> sessions.terms(params.session()).selectRow(params.column(), params.row())),
                AppHandler.of(
                        AppMethods.SCROLL_TERMS,
                        params -> sessions.terms(params.session()).scroll(params.column(), params.row())),
                AppHandler.of(
                        AppMethods.ORDER_TERMS,
                        params -> sessions.terms(params.session())
                                .order(params.column(), params.by().orElse(null), params.descending())),
                AppHandler.of(
                        AppMethods.FOCUS_TERMS,
                        params -> sessions.terms(params.session()).focus(params.column())),
                AppHandler.of(AppMethods.OPEN_TERMS_ROW, params -> {
                    var session = sessions.terms(params.session());
                    if (session.showsGraph()) {
                        supports(Feature.KNN_GRAPH, "read HNSW graphs");
                    }
                    return session.open();
                }),
                AppHandler.of(AppMethods.WALK_BACK_TERMS, params -> {
                    var session = sessions.terms(params.session());
                    if (session.showsGraph()) {
                        supports(Feature.KNN_GRAPH, "read HNSW graphs");
                    }
                    return session.walkBack();
                }),
                AppHandler.of(
                        AppMethods.SEEK_TERMS,
                        params -> sessions.terms(params.session()).seek(params.text())),
                AppHandler.of(AppMethods.FILTER_TERMS, params -> {
                    var session = sessions.terms(params.session());
                    if (params.onlyFiltered() && params.filter().isPresent()) {
                        supports(Feature.FILTER, "filter the postings");
                    }
                    Long filter = params.filter().isPresent() ? params.filter().getAsLong() : null;
                    return session.filter(filter, params.onlyFiltered());
                }),
                AppHandler.of(AppMethods.SHOW_TERMS_FIELD, params -> {
                    var session = sessions.terms(params.session());
                    if (params.kind() == TermsRowKind.GRAPH) {
                        supports(Feature.KNN_GRAPH, "read HNSW graphs");
                    }
                    return session.show(
                            params.field(), params.kind(), params.term().orElse(null));
                }),
                AppHandler.of(AppMethods.SHOW_TERMS_NODE, params -> {
                    var session = sessions.terms(params.session());
                    supports(Feature.KNN_GRAPH, "read HNSW graphs");
                    return session.showNode(params.field(), params.docId());
                }),
                AppHandler.of(
                        AppMethods.STEP_TERMS_POSTING,
                        params -> sessions.terms(params.session()).step(params.forward())),
                AppHandler.of(
                        AppMethods.COUNT_TERMS_DOC_VALUES,
                        params -> sessions.terms(params.session()).countDocValues()),
                AppHandler.of(
                        AppMethods.COMPARE_TERMS_DOC_VALUES,
                        params -> sessions.terms(params.session()).compareDocValues()),
                AppHandler.of(
                        AppMethods.CANCEL_TERMS_DOC_VALUES,
                        params -> sessions.terms(params.session()).cancelDocValues()),
                AppHandler.of(
                        AppMethods.NUMBER_TERMS_DOC_VALUES,
                        params -> sessions.terms(params.session()).number(params.number())),
                AppHandler.of(
                        AppMethods.MARK_TERMS,
                        params -> sessions.terms(params.session()).mark(params.mark())),
                AppHandler.of(
                        AppMethods.RESTORE_TERMS,
                        params -> sessions.terms(params.session()).restore(params.mark())));
    }

    /** @throws RpcException {@code NOT_SUPPORTED} if the open index can't do {@code feature} */
    private void supports(Feature feature, String what) throws RpcException {
        boolean supported = opened.current()
                .map(state -> state.features().contains(feature))
                .orElse(false);
        if (!supported) {
            throw new RpcException(ErrorCode.NOT_SUPPORTED, "The runtime of this index can't " + what);
        }
    }
}
