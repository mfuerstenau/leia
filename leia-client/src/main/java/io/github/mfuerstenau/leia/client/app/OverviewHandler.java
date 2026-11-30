package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.session.CloseSessionResult;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import java.util.List;

/**
 * The methods of the overview's screen session and {@code closeSession} (ADR 0140), over {@link
 * Sessions}: each checks what the index can do, then hands the operation to the session.
 */
final class OverviewHandler {

    private final Sessions sessions;
    private final OpenedIndex opened;

    OverviewHandler(Sessions sessions, OpenedIndex opened) {
        this.sessions = sessions;
        this.opened = opened;
    }

    /** The handler of every method of the overview, and of {@code closeSession}. */
    List<AppHandler<?, ?>> handlers() {
        return List.of(
                AppHandler.of(AppMethods.START_OVERVIEW, sessions::startOverview),
                AppHandler.of(
                        AppMethods.GET_OVERVIEW,
                        params -> sessions.overview(params.session()).view()),
                AppHandler.of(
                        AppMethods.SELECT_OVERVIEW_FIELD,
                        params -> sessions.overview(params.session()).selectField(params.row())),
                AppHandler.of(
                        AppMethods.SELECT_OVERVIEW_TERM,
                        params -> sessions.overview(params.session()).selectTerm(params.row())),
                AppHandler.of(AppMethods.SCAN_OVERVIEW_FIELDS, params -> {
                    var session = sessions.overview(params.session());
                    supports(Feature.TOP_TERMS, "count the terms of a field");
                    return session.scanFields(params.fields());
                }),
                AppHandler.of(AppMethods.SCAN_OVERVIEW_STORED_FIELDS, params -> {
                    var session = sessions.overview(params.session());
                    supports(Feature.STORED_FIELDS, "scan the stored fields");
                    return session.scanStoredFields();
                }),
                AppHandler.of(
                        AppMethods.SET_OVERVIEW_TOP_N,
                        params -> sessions.overview(params.session()).setTopN(params.topN())),
                AppHandler.of(
                        AppMethods.SORT_OVERVIEW,
                        params -> sessions.overview(params.session())
                                .sort(params.sort(), params.descending().orElse(null))),
                AppHandler.of(
                        AppMethods.CANCEL_OVERVIEW,
                        params -> sessions.overview(params.session()).cancel()),
                AppHandler.of(
                        AppMethods.CLOSE_SESSION, params -> new CloseSessionResult(sessions.close(params.session()))));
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
