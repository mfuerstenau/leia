package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.client.search.SearchSession;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHighlights;
import io.github.mfuerstenau.leia.protocol.app.search.SearchMode;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import java.util.List;

/**
 * The methods of the search screen's session (ADR 0140, ADR 0143), over {@link Sessions}: each checks
 * what the index can do, then hands the operation to the session.
 */
final class SearchHandler {

    private final Sessions sessions;
    private final OpenedIndex opened;

    SearchHandler(Sessions sessions, OpenedIndex opened) {
        this.sessions = sessions;
        this.opened = opened;
    }

    /** The handler of every method of the search screen. */
    List<AppHandler<?, ?>> handlers() {
        return List.of(
                AppHandler.of(AppMethods.START_SEARCH_SCREEN, sessions::startSearch),
                AppHandler.of(
                        AppMethods.GET_SEARCH_SCREEN,
                        params -> sessions.search(params.session()).view()),
                AppHandler.of(
                        AppMethods.SUBMIT_SEARCH,
                        params -> sessions.search(params.session())
                                .submit(
                                        params.line(),
                                        params.knnFilter(),
                                        params.k().isPresent() ? params.k().getAsInt() : null)),
                AppHandler.of(
                        AppMethods.SET_SEARCH_MODE,
                        params -> sessions.search(params.session()).setMode(params.mode())),
                AppHandler.of(
                        AppMethods.SET_SEARCH_FIELD,
                        params -> sessions.search(params.session()).setField(params.field())),
                AppHandler.of(AppMethods.SET_SEARCH_OPTIONS, params -> {
                    SearchSession session = sessions.search(params.session());
                    if (params.highlights() != SearchHighlights.OFF) {
                        supports(Feature.HIGHLIGHT, "highlight the hits");
                    }
                    return session.setOptions(
                            params.operator(),
                            params.exactCount(),
                            params.highlights(),
                            params.caseInsensitive(),
                            params.includeDeleted(),
                            params.knnExact(),
                            params.number(),
                            params.hex());
                }),
                AppHandler.of(
                        AppMethods.SET_SEARCH_PARSER,
                        params -> sessions.search(params.session()).setParser(params.parser())),
                AppHandler.of(AppMethods.SET_SEARCH_SCORING, params -> {
                    SearchSession session = sessions.search(params.session());
                    supports(Feature.SCORING, "score with another similarity or sort");
                    return session.setScoring(params.scoring());
                }),
                AppHandler.of(AppMethods.REVERSE_SEARCH_SORT, params -> {
                    SearchSession session = sessions.search(params.session());
                    supports(Feature.SCORING, "sort");
                    return session.reverseSort();
                }),
                AppHandler.of(
                        AppMethods.SET_SEARCH_LIKE,
                        params -> sessions.search(params.session()).setLike(params.like())),
                AppHandler.of(
                        AppMethods.SET_SEARCH_HIT_FIELDS,
                        params -> sessions.search(params.session()).setHitFields(params.shown())),
                AppHandler.of(
                        AppMethods.SET_SEARCH_STORED_FIELDS,
                        params -> sessions.search(params.session()).setStoredFields(params.stored())),
                AppHandler.of(
                        AppMethods.SELECT_SEARCH_ROW,
                        params -> sessions.search(params.session()).selectRow(params.list(), params.row())),
                AppHandler.of(
                        AppMethods.ORDER_SEARCH,
                        params -> sessions.search(params.session())
                                .order(params.list(), params.by().orElse(null), params.descending())),
                AppHandler.of(
                        AppMethods.SCROLL_SEARCH,
                        params -> sessions.search(params.session()).scroll(params.list(), params.row())),
                AppHandler.of(AppMethods.OPEN_SEARCH_ROW, params -> {
                    SearchSession session = sessions.search(params.session());
                    supports(Feature.DOCUMENTS, "read documents");
                    return session.open();
                }),
                AppHandler.of(
                        AppMethods.STEP_SEARCH_HIT,
                        params -> sessions.search(params.session()).step(params.forward())),
                AppHandler.of(AppMethods.EXPLAIN_SEARCH_HIT, params -> {
                    SearchSession session = sessions.search(params.session());
                    supports(Feature.EXPLAIN, "explain a hit");
                    return session.explain();
                }),
                AppHandler.of(AppMethods.EXPLAIN_SEARCH_DOCUMENT, params -> {
                    SearchSession session = sessions.search(params.session());
                    supports(Feature.EXPLAIN, "explain a document");
                    return session.explainDocument(params.docId());
                }),
                AppHandler.of(
                        AppMethods.PIN_SEARCH_EXPLAIN,
                        params -> sessions.search(params.session()).pinExplain()),
                AppHandler.of(
                        AppMethods.UNPIN_SEARCH_EXPLAIN,
                        params -> sessions.search(params.session()).unpinExplain()),
                AppHandler.of(AppMethods.VIEW_SEARCH_HIT, params -> {
                    SearchSession session = sessions.search(params.session());
                    if (session.mode() != SearchMode.REGEX) {
                        supports(Feature.HIGHLIGHT, "find the matches in a value");
                    }
                    return session.viewHit();
                }),
                AppHandler.of(
                        AppMethods.CHECK_SEARCH_RECALL,
                        params -> sessions.search(params.session()).checkRecall()),
                AppHandler.of(AppMethods.FILTER_SEARCH_DOCUMENTS, params -> {
                    SearchSession session = sessions.search(params.session());
                    supports(Feature.FILTER, "filter the documents");
                    return session.filter(params.withDeleted());
                }),
                AppHandler.of(
                        AppMethods.CANCEL_SEARCH,
                        params -> sessions.search(params.session()).cancel()),
                AppHandler.of(AppMethods.SEARCH_TERM, params -> {
                    SearchSession session = sessions.search(params.session());
                    supports(Feature.TERM_SEARCH, "search for a term");
                    return session.searchTerm(params.field(), params.term());
                }),
                AppHandler.of(AppMethods.SEARCH_LIKE, params -> {
                    SearchSession session = sessions.search(params.session());
                    supports(Feature.MORE_LIKE_THIS, "search for similar documents");
                    return session.searchLike(params.docId());
                }),
                AppHandler.of(AppMethods.SEARCH_DOC_VALUES, params -> {
                    SearchSession session = sessions.search(params.session());
                    supports(Feature.DOC_VALUES_SEARCH, "search doc values");
                    return session.searchDocValues(params.field(), params.number(), params.hex(), params.values());
                }),
                AppHandler.of(AppMethods.SEARCH_NEAREST, params -> {
                    SearchSession session = sessions.search(params.session());
                    supports(Feature.KNN_VECTORS, "search KNN vectors");
                    return session.searchNearest(params.field(), params.docId());
                }),
                AppHandler.of(
                        AppMethods.MARK_SEARCH,
                        params -> sessions.search(params.session()).mark(params.mark())),
                AppHandler.of(
                        AppMethods.RESTORE_SEARCH,
                        params -> sessions.search(params.session()).restore(params.mark())));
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
