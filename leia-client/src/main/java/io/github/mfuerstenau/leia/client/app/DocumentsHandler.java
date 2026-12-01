package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import java.util.List;

/**
 * The methods of the documents screen's session (ADR 0140, ADR 0142), over {@link Sessions}: each
 * checks what the index can do, then hands the operation to the session.
 */
final class DocumentsHandler {

    private final Sessions sessions;
    private final OpenedIndex opened;

    DocumentsHandler(Sessions sessions, OpenedIndex opened) {
        this.sessions = sessions;
        this.opened = opened;
    }

    /** The handler of every method of the documents screen. */
    List<AppHandler<?, ?>> handlers() {
        return List.of(
                AppHandler.of(AppMethods.START_DOCUMENTS_SCREEN, sessions::startDocuments),
                AppHandler.of(
                        AppMethods.GET_DOCUMENTS_SCREEN,
                        params -> sessions.documents(params.session()).view()),
                AppHandler.of(
                        AppMethods.SHOW_DOCUMENT,
                        params -> sessions.documents(params.session()).show(params.docId())),
                AppHandler.of(
                        AppMethods.STEP_DOCUMENT,
                        params -> sessions.documents(params.session()).step(params.forward())),
                AppHandler.of(
                        AppMethods.STEP_DOCUMENTS_SEGMENT,
                        params -> sessions.documents(params.session()).stepSegment(params.forward())),
                AppHandler.of(
                        AppMethods.PIN_DOCUMENTS_SEGMENT,
                        params -> sessions.documents(params.session()).pin(params.pinned())),
                AppHandler.of(
                        AppMethods.SHOW_DOCUMENTS_SEGMENT,
                        params -> sessions.documents(params.session()).showSegment(params.index(), params.segment())),
                AppHandler.of(
                        AppMethods.SELECT_DOCUMENTS_ROW,
                        params -> sessions.documents(params.session()).selectRow(params.row())),
                AppHandler.of(
                        AppMethods.SEEK_DOCUMENTS_FIELD,
                        params -> sessions.documents(params.session()).seek(params.text())),
                AppHandler.of(
                        AppMethods.ARRANGE_DOCUMENTS,
                        params -> sessions.documents(params.session())
                                .arrange(params.sort(), params.descending(), params.hideEmpty(), params.numbers())),
                AppHandler.of(AppMethods.OPEN_DOCUMENTS_ROW, params -> {
                    var session = sessions.documents(params.session());
                    supports(Feature.TERM_VECTORS, "read term vectors");
                    return session.openRow();
                }),
                AppHandler.of(AppMethods.REBUILD_DOCUMENTS_FIELD, params -> {
                    var session = sessions.documents(params.session());
                    supports(Feature.RECONSTRUCT, "rebuild a field's terms");
                    return session.rebuild();
                }),
                AppHandler.of(
                        AppMethods.CANCEL_DOCUMENTS,
                        params -> sessions.documents(params.session()).cancel()),
                AppHandler.of(AppMethods.FILTER_DOCUMENTS, params -> {
                    var session = sessions.documents(params.session());
                    supports(Feature.FILTER, "filter the documents");
                    return session.filter(params.label(), params.filter(), params.startDoc());
                }),
                AppHandler.of(
                        AppMethods.CLEAR_DOCUMENTS_FILTER,
                        params -> sessions.documents(params.session()).clearFilter()),
                AppHandler.of(
                        AppMethods.SHOW_DOCUMENTS_HIT,
                        params -> sessions.documents(params.session()).showHit(params.hit())),
                AppHandler.of(
                        AppMethods.SHOW_DOCUMENTS_POINT,
                        params -> sessions.documents(params.session()).showPoint(params.field(), params.docId())),
                AppHandler.of(
                        AppMethods.SHOW_DOCUMENTS_SEARCH_HIT,
                        params -> sessions.documents(params.session())
                                .showSearchHit(params.docId(), params.matches().orElse(null))),
                AppHandler.of(
                        AppMethods.VIEW_DOCUMENTS_MATCHES,
                        params -> sessions.documents(params.session())
                                .viewMatches(
                                        params.docId(),
                                        params.matches().orElse(null),
                                        params.field(),
                                        params.index(),
                                        params.spans(),
                                        params.matchCount())),
                AppHandler.of(
                        AppMethods.MARK_DOCUMENTS,
                        params -> sessions.documents(params.session()).mark(params.mark())),
                AppHandler.of(
                        AppMethods.RESTORE_DOCUMENTS,
                        params -> sessions.documents(params.session()).restore(params.mark())));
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
