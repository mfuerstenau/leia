package io.github.mfuerstenau.leia.tui.app;

import dev.tamboui.terminal.Frame;
import dev.tamboui.tui.TuiRunner;
import dev.tamboui.tui.event.Event;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.tui.event.TickEvent;
import io.github.mfuerstenau.leia.client.app.AppBackend;
import io.github.mfuerstenau.leia.client.errors.Errors;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.AppNotifications;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisAnalyzerParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisFieldParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisRowParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisStopWordsParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisSubmitParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisValueParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisView;
import io.github.mfuerstenau.leia.protocol.app.analysis.StartAnalysisScreenParams;
import io.github.mfuerstenau.leia.protocol.app.check.CheckLevelParams;
import io.github.mfuerstenau.leia.protocol.app.check.CheckScrollParams;
import io.github.mfuerstenau.leia.protocol.app.check.CheckThreadsParams;
import io.github.mfuerstenau.leia.protocol.app.check.CheckToggleParams;
import io.github.mfuerstenau.leia.protocol.app.check.CheckView;
import io.github.mfuerstenau.leia.protocol.app.check.StartCheckScreenParams;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsMarkParams;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsRowParams;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsSegmentParams;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsView;
import io.github.mfuerstenau.leia.protocol.app.commits.StartCommitsParams;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertDocValuesParams;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertOptionsParams;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertTargetParams;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertView;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertWriteParams;
import io.github.mfuerstenau.leia.protocol.app.convert.StartConvertWindowParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsArrangeParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsDocParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsFilterParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsHitParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsMarkParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsPinParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsPointParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsRowParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsSearchHitParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsSeekParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsSegmentParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsStepParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsView;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsViewMatchesParams;
import io.github.mfuerstenau.leia.protocol.app.documents.StartDocumentsParams;
import io.github.mfuerstenau.leia.protocol.app.export.ExportOptionsParams;
import io.github.mfuerstenau.leia.protocol.app.export.ExportView;
import io.github.mfuerstenau.leia.protocol.app.export.ExportWriteParams;
import io.github.mfuerstenau.leia.protocol.app.i18n.SetLanguageParams;
import io.github.mfuerstenau.leia.protocol.app.log.LogLevelParams;
import io.github.mfuerstenau.leia.protocol.app.log.LogScrollParams;
import io.github.mfuerstenau.leia.protocol.app.log.LogView;
import io.github.mfuerstenau.leia.protocol.app.log.StartLogWindowParams;
import io.github.mfuerstenau.leia.protocol.app.open.OpenBrowseParams;
import io.github.mfuerstenau.leia.protocol.app.open.OpenOptionsParams;
import io.github.mfuerstenau.leia.protocol.app.open.OpenPathParams;
import io.github.mfuerstenau.leia.protocol.app.open.OpenView;
import io.github.mfuerstenau.leia.protocol.app.open.StartOpenWindowParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewRowParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewScanParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewSortParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewTopNParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.overview.StartOverviewParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesMirrorParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesRetryParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesRowParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesSectionParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesView;
import io.github.mfuerstenau.leia.protocol.app.runtimes.StartRuntimesWindowParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchDocParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchDocValuesParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchFieldParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchFilterParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHitFieldsParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchLikeParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchMarkParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchModeParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchNearestParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchOptionsParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchParserParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchRowParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchScoringParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchStepParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchStoredFieldsParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchSubmitParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchTermParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchView;
import io.github.mfuerstenau.leia.protocol.app.search.StartSearchScreenParams;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.session.SessionParams;
import io.github.mfuerstenau.leia.protocol.app.terms.StartTermsParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsFilterParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsFocusParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsMarkParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsNodeParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsNumberParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsSeekParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsShowParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsStepParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
import io.github.mfuerstenau.leia.protocol.document.GetStoredValueParams;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.protocol.index.ReopenIndexParams;
import io.github.mfuerstenau.leia.protocol.jars.AddJarsParams;
import io.github.mfuerstenau.leia.protocol.jars.GetJarsParams;
import io.github.mfuerstenau.leia.protocol.jars.GetRuntimesParams;
import io.github.mfuerstenau.leia.protocol.jars.GetRuntimesResult;
import io.github.mfuerstenau.leia.protocol.version.VersionParams;
import io.github.mfuerstenau.leia.protocol.version.VersionResult;
import io.github.mfuerstenau.leia.tui.Osc52;
import io.github.mfuerstenau.leia.tui.analysis.Analysis;
import io.github.mfuerstenau.leia.tui.check.Check;
import io.github.mfuerstenau.leia.tui.commits.Commits;
import io.github.mfuerstenau.leia.tui.convert.ConvertWindow;
import io.github.mfuerstenau.leia.tui.log.LogWindow;
import io.github.mfuerstenau.leia.tui.prompt.ErrorHints;
import io.github.mfuerstenau.leia.tui.prompt.ExportPrompt;
import io.github.mfuerstenau.leia.tui.prompt.PathPrompt;
import io.github.mfuerstenau.leia.tui.runtimes.RuntimeWindow;
import io.github.mfuerstenau.leia.tui.search.Search;
import io.github.mfuerstenau.leia.tui.terms.Terms;
import io.github.mfuerstenau.leia.tui.text.Words;
import java.io.IOException;
import java.util.Optional;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/**
 * Runs leia's {@link App} on a {@link TuiRunner}: hands it the keys, makes the calls of its {@link
 * Action}s on the {@link Backend}, and reports their outcome back on the UI thread (ADR 0034
 * §3). The app is only ever touched on the UI thread: the backend's futures complete on the backend
 * thread, so each outcome comes back as a {@link Reply}.
 */
// The handler of each backend call's whenComplete takes its failure, and the timer's tasks dispatch; nothing waits on
// the futures
@SuppressWarnings("FutureReturnValueIgnored")
public final class Session {

    private static final Logger LOG = Logger.getLogger(Session.class.getName());

    /** Something to do with the app on the UI thread, and the action that follows, if any. */
    public record Reply(Function<App, Optional<Action>> apply) implements Event {}

    private final App ui;

    /** The client's methods over the server's (ADR 0137): the overview's screen session among them (ADR 0140). */
    private final AppBackend backend;

    /** The words of the app, in its language. */
    private final Words words;

    /** What made leia quit, if not the user: set on the UI thread. */
    private @Nullable Throwable failure;

    public Session(App app, AppBackend backend) {
        this.ui = app;
        this.backend = backend;
        this.words = app.words();
    }

    /**
     * Hands the screen sessions' notifications (ADR 0140) to the app on the UI thread of {@code
     * runner}, from now on.
     */
    public void listen(TuiRunner runner) {
        backend.listen(new NotificationSink() {
            @Override
            public <P> void notify(RpcNotification<P> notification, P params) {
                if (notification.equals(AppNotifications.SESSION_CHANGED)) {
                    SessionChanged change = (SessionChanged) params;
                    reply(runner, app -> app.sessionChanged(change));
                }
            }
        });
    }

    /** An event that performs {@code action}, for an action that no key started. */
    public static Reply perform(Action action) {
        return new Reply(app -> Optional.of(action));
    }

    /** What made leia quit, if it wasn't the user. */
    public Optional<Throwable> failure() {
        return Optional.ofNullable(failure);
    }

    /** Handles an event on the UI thread; returns whether to redraw. */
    public boolean handle(Event event, TuiRunner runner) {
        return handleEvent(event, runner);
    }

    private boolean handleEvent(Event event, TuiRunner runner) {
        return switch (event) {
            case KeyEvent key -> {
                Optional<Action> next = ui.handleKey(key);
                performQueued(runner);
                next.ifPresent(action -> perform(action, runner));
                yield true;
            }
            case Reply reply -> {
                Optional<Action> next = reply.apply().apply(ui);
                performQueued(runner);
                next.ifPresent(action -> perform(action, runner));
                yield true;
            }
            case TickEvent _ -> ui.tick();
            default -> false;
        };
    }

    /** Performs what the app queued to go before the action it returned, such as a mark of the terms screen. */
    private void performQueued(TuiRunner runner) {
        for (Action queued : ui.takeQueued()) {
            perform(queued, runner);
        }
    }

    public void render(Frame frame) {
        ui.render(frame);
    }

    // The dispatch over the sealed Action (ADR 0088)
    @SuppressWarnings("java:S1479")
    private void perform(Action action, TuiRunner runner) {
        switch (action) {
            case Action.Quit _ -> runner.quit();
            case Action.StartOpenWindow start ->
                openCall(
                        backend.call(
                                AppMethods.START_OPEN_WINDOW, StartOpenWindowParams.of(start.path(), start.mode())),
                        runner,
                        App::openStarted);
            case Action.FetchOpen fetch ->
                backend.call(AppMethods.GET_OPEN_WINDOW, new SessionParams(fetch.session()))
                        .whenComplete((view, error) -> {
                            if (error == null) {
                                reply(runner, app -> app.openFetched(view));
                            } else if (rpcException(error, runner) != null) {
                                reply(runner, changing(App::openFetchFailed));
                            }
                        });
            case Action.OpenOp op -> openCall(openOp(op.session(), op.op()), runner, App::openAnswered);
            case Action.StartScreens screens -> startScreens(screens, runner);
            case Action.Close _ ->
                backend.call(Methods.CLOSE_INDEX, new CloseIndexParams()).whenComplete((closed, error) -> {
                    if (error != null) {
                        fail(error, runner);
                    } else {
                        reply(runner, app -> {
                            app.closed();
                            return Optional.empty();
                        });
                    }
                });
            case Action.Reopen _ -> reopen(runner);
            case Action.FetchOverview fetch ->
                backend.call(AppMethods.GET_OVERVIEW, new SessionParams(fetch.session()))
                        .whenComplete((view, error) -> {
                            if (error == null) {
                                reply(runner, app -> app.overviewFetched(view));
                            } else if (rpcException(error, runner) != null) {
                                reply(runner, changing(App::overviewFetchFailed));
                            }
                        });
            case Action.SelectOverviewField select ->
                overviewCall(
                        backend.call(
                                AppMethods.SELECT_OVERVIEW_FIELD,
                                new OverviewRowParams(select.session(), select.row())),
                        runner);
            case Action.SelectOverviewTerm select ->
                overviewCall(
                        backend.call(
                                AppMethods.SELECT_OVERVIEW_TERM, new OverviewRowParams(select.session(), select.row())),
                        runner);
            case Action.ScanOverviewFields scan ->
                overviewCall(
                        backend.call(
                                AppMethods.SCAN_OVERVIEW_FIELDS, new OverviewScanParams(scan.session(), scan.fields())),
                        runner);
            case Action.ScanOverviewStoredFields scan ->
                overviewCall(
                        backend.call(AppMethods.SCAN_OVERVIEW_STORED_FIELDS, new SessionParams(scan.session())),
                        runner);
            case Action.SetOverviewTopN top ->
                overviewCall(
                        backend.call(AppMethods.SET_OVERVIEW_TOP_N, new OverviewTopNParams(top.session(), top.topN())),
                        runner);
            case Action.SortOverview sort ->
                overviewCall(
                        backend.call(
                                AppMethods.SORT_OVERVIEW,
                                new OverviewSortParams(
                                        sort.session(), sort.sort(), Optional.ofNullable(sort.descending()))),
                        runner);
            case Action.CancelOverview cancel ->
                overviewCall(backend.call(AppMethods.CANCEL_OVERVIEW, new SessionParams(cancel.session())), runner);
            case Action.FetchTerms fetch ->
                backend.call(AppMethods.GET_TERMS_SCREEN, new SessionParams(fetch.session()))
                        .whenComplete((view, error) -> {
                            if (error == null) {
                                reply(runner, app -> app.termsFetched(view));
                            } else if (rpcException(error, runner) != null) {
                                reply(runner, changing(App::termsFetchFailed));
                            }
                        });
            case Action.SelectTermsRow select ->
                termsCall(
                        backend.call(
                                AppMethods.SELECT_TERMS_ROW,
                                new TermsRowParams(select.session(), select.column(), select.row())),
                        runner);
            case Action.FocusTerms focus ->
                termsCall(
                        backend.call(AppMethods.FOCUS_TERMS, new TermsFocusParams(focus.session(), focus.column())),
                        runner);
            case Action.OpenTermsRow open ->
                termsCall(backend.call(AppMethods.OPEN_TERMS_ROW, new SessionParams(open.session())), runner);
            case Action.WalkBackTerms walk ->
                termsCall(backend.call(AppMethods.WALK_BACK_TERMS, new SessionParams(walk.session())), runner);
            case Action.CountTermsDocValues count ->
                termsCall(backend.call(AppMethods.COUNT_TERMS_DOC_VALUES, new SessionParams(count.session())), runner);
            case Action.CompareTermsDocValues compare ->
                termsCall(
                        backend.call(AppMethods.COMPARE_TERMS_DOC_VALUES, new SessionParams(compare.session())),
                        runner);
            case Action.CancelTermsDocValues cancel ->
                termsCall(
                        backend.call(AppMethods.CANCEL_TERMS_DOC_VALUES, new SessionParams(cancel.session())), runner);
            case Action.NumberTermsDocValues number ->
                termsCall(
                        backend.call(
                                AppMethods.NUMBER_TERMS_DOC_VALUES,
                                new TermsNumberParams(number.session(), number.number())),
                        runner);
            case Action.SeekTerms seek ->
                termsCall(
                        backend.call(AppMethods.SEEK_TERMS, new TermsSeekParams(seek.session(), seek.text())), runner);
            case Action.FilterTerms filter ->
                termsCall(
                        backend.call(
                                AppMethods.FILTER_TERMS,
                                new TermsFilterParams(filter.session(), filter.filter(), filter.onlyFiltered())),
                        runner);
            case Action.ShowTermsField show ->
                termsCall(
                        backend.call(
                                AppMethods.SHOW_TERMS_FIELD,
                                new TermsShowParams(show.session(), show.field(), show.kind(), show.term())),
                        runner);
            case Action.ShowTermsNode show ->
                termsCall(
                        backend.call(
                                AppMethods.SHOW_TERMS_NODE,
                                new TermsNodeParams(show.session(), show.field(), show.docId())),
                        runner);
            case Action.StepTermsPosting step ->
                termsCall(
                        backend.call(
                                AppMethods.STEP_TERMS_POSTING, new TermsStepParams(step.session(), step.forward())),
                        runner);
            case Action.MarkTerms mark ->
                termsCall(
                        backend.call(AppMethods.MARK_TERMS, new TermsMarkParams(mark.session(), mark.mark())), runner);
            case Action.RestoreTerms restore ->
                termsCall(
                        backend.call(AppMethods.RESTORE_TERMS, new TermsMarkParams(restore.session(), restore.mark())),
                        runner);
            case Action.FetchCommits fetch ->
                backend.call(AppMethods.GET_COMMITS_SCREEN, new SessionParams(fetch.session()))
                        .whenComplete((view, error) -> {
                            if (error == null) {
                                reply(runner, app -> app.commitsFetched(view));
                            } else if (rpcException(error, runner) != null) {
                                reply(runner, changing(App::commitsFetchFailed));
                            }
                        });
            case Action.CommitsOp op -> commitsCall(commitsOp(op.session(), op.op()), runner);
            case Action.StartCheckScreen _ ->
                checkCall(
                        backend.call(AppMethods.START_CHECK_SCREEN, new StartCheckScreenParams(Check.WINDOW)),
                        runner,
                        App::checkStarted);
            case Action.FetchCheck fetch ->
                backend.call(AppMethods.GET_CHECK_SCREEN, new SessionParams(fetch.session()))
                        .whenComplete((view, error) -> {
                            if (error == null) {
                                reply(runner, app -> app.checkFetched(view));
                            } else if (rpcException(error, runner) != null) {
                                reply(runner, changing(App::checkFetchFailed));
                            }
                        });
            case Action.CheckOp op -> checkCall(checkOp(op.session(), op.op()), runner, App::checkAnswered);
            case Action.StartAnalysis _ ->
                backend.call(AppMethods.START_ANALYSIS_SCREEN, new StartAnalysisScreenParams(Analysis.WINDOW))
                        .whenComplete((view, error) -> {
                            if (error == null) {
                                reply(runner, app -> app.analysisStarted(view));
                                return;
                            }
                            RpcException rpc = rpcException(error, runner);
                            if (rpc != null) {
                                String message = words.text(Errors.message(rpc));
                                reply(runner, app -> {
                                    app.analysisStartFailed(message);
                                    return Optional.empty();
                                });
                            }
                        });
            case Action.FetchAnalysis fetch ->
                backend.call(AppMethods.GET_ANALYSIS_SCREEN, new SessionParams(fetch.session()))
                        .whenComplete((view, error) -> {
                            if (error == null) {
                                reply(runner, app -> app.analysisFetched(view));
                            } else if (rpcException(error, runner) != null) {
                                reply(runner, changing(App::analysisFetchFailed));
                            }
                        });
            case Action.AnalysisOp op -> analysisCall(analysisOp(op.session(), op.op()), runner);
            case Action.FetchDocuments fetch ->
                backend.call(AppMethods.GET_DOCUMENTS_SCREEN, new SessionParams(fetch.session()))
                        .whenComplete((view, error) -> {
                            if (error == null) {
                                reply(runner, app -> app.documentsFetched(view));
                            } else if (rpcException(error, runner) != null) {
                                reply(runner, changing(App::documentsFetchFailed));
                            }
                        });
            case Action.ShowDocument show ->
                documentsCall(
                        backend.call(AppMethods.SHOW_DOCUMENT, new DocumentsDocParams(show.session(), show.docId())),
                        runner);
            case Action.StepDocument step ->
                documentsCall(
                        backend.call(AppMethods.STEP_DOCUMENT, new DocumentsStepParams(step.session(), step.forward())),
                        runner);
            case Action.StepDocumentsSegment step ->
                documentsCall(
                        backend.call(
                                AppMethods.STEP_DOCUMENTS_SEGMENT,
                                new DocumentsStepParams(step.session(), step.forward())),
                        runner);
            case Action.PinDocumentsSegment pin ->
                documentsCall(
                        backend.call(
                                AppMethods.PIN_DOCUMENTS_SEGMENT, new DocumentsPinParams(pin.session(), pin.pinned())),
                        runner);
            case Action.ShowDocumentsSegment show ->
                documentsCall(
                        backend.call(
                                AppMethods.SHOW_DOCUMENTS_SEGMENT,
                                new DocumentsSegmentParams(show.session(), show.index(), show.segment())),
                        runner);
            case Action.SelectDocumentsRow select ->
                documentsCall(
                        backend.call(
                                AppMethods.SELECT_DOCUMENTS_ROW,
                                new DocumentsRowParams(select.session(), select.row())),
                        runner);
            case Action.SeekDocumentsField seek ->
                documentsCall(
                        backend.call(
                                AppMethods.SEEK_DOCUMENTS_FIELD, new DocumentsSeekParams(seek.session(), seek.text())),
                        runner);
            case Action.ArrangeDocuments arrange ->
                documentsCall(
                        backend.call(
                                AppMethods.ARRANGE_DOCUMENTS,
                                new DocumentsArrangeParams(
                                        arrange.session(),
                                        arrange.sort(),
                                        arrange.descending(),
                                        arrange.hideEmpty(),
                                        arrange.numbers())),
                        runner);
            case Action.OpenDocumentsRow open ->
                documentsCall(backend.call(AppMethods.OPEN_DOCUMENTS_ROW, new SessionParams(open.session())), runner);
            case Action.RebuildDocumentsField rebuild ->
                documentsCall(
                        backend.call(AppMethods.REBUILD_DOCUMENTS_FIELD, new SessionParams(rebuild.session())), runner);
            case Action.CancelDocuments cancel ->
                documentsCall(backend.call(AppMethods.CANCEL_DOCUMENTS, new SessionParams(cancel.session())), runner);
            case Action.FilterDocuments filter ->
                documentsCall(
                        backend.call(
                                AppMethods.FILTER_DOCUMENTS,
                                new DocumentsFilterParams(
                                        filter.session(), filter.label(), filter.params(), filter.startDoc())),
                        runner);
            case Action.ClearDocumentsFilter clear ->
                documentsCall(
                        backend.call(AppMethods.CLEAR_DOCUMENTS_FILTER, new SessionParams(clear.session())), runner);
            case Action.ShowDocumentsHit show ->
                documentsCall(
                        backend.call(AppMethods.SHOW_DOCUMENTS_HIT, new DocumentsHitParams(show.session(), show.hit())),
                        runner);
            case Action.ShowDocumentsPoint show ->
                documentsCall(
                        backend.call(
                                AppMethods.SHOW_DOCUMENTS_POINT,
                                new DocumentsPointParams(show.session(), show.field(), show.docId())),
                        runner);
            case Action.ShowDocumentsSearchHit show ->
                documentsCall(
                        backend.call(
                                AppMethods.SHOW_DOCUMENTS_SEARCH_HIT,
                                new DocumentsSearchHitParams(show.session(), show.docId(), show.matches())),
                        runner);
            case Action.ViewDocumentsMatches view ->
                documentsCall(
                        backend.call(
                                AppMethods.VIEW_DOCUMENTS_MATCHES,
                                new DocumentsViewMatchesParams(
                                        view.session(),
                                        view.docId(),
                                        view.matches(),
                                        view.field(),
                                        view.index(),
                                        view.spans(),
                                        view.matchCount())),
                        runner);
            case Action.MarkDocuments mark ->
                documentsCall(
                        backend.call(AppMethods.MARK_DOCUMENTS, new DocumentsMarkParams(mark.session(), mark.mark())),
                        runner);
            case Action.RestoreDocuments restore ->
                documentsCall(
                        backend.call(
                                AppMethods.RESTORE_DOCUMENTS,
                                new DocumentsMarkParams(restore.session(), restore.mark())),
                        runner);
            case Action.LoadStoredValue load ->
                complete(
                        backend.call(
                                Methods.GET_STORED_VALUE,
                                new GetStoredValueParams(load.docId(), load.field(), load.index())),
                        runner,
                        result -> changing(
                                app -> app.storedValueLoaded(load.docId(), load.field(), load.index(), result.value())),
                        message -> changing(
                                app -> app.storedValueFailed(load.docId(), load.field(), load.index(), message)));
            case Action.Copy copy -> copy(copy.text(), runner);
            case Action.FetchSearch fetch ->
                backend.call(AppMethods.GET_SEARCH_SCREEN, new SessionParams(fetch.session()))
                        .whenComplete((view, error) -> {
                            if (error == null) {
                                reply(runner, app -> app.searchFetched(view));
                            } else if (rpcException(error, runner) != null) {
                                reply(runner, changing(App::searchFetchFailed));
                            }
                        });
            case Action.SearchOp op -> searchCall(searchOp(op.session(), op.op()), runner);
            case Action.StartExportWindow start ->
                exportCall(backend.call(AppMethods.START_EXPORT_WINDOW, start.params()), runner, App::exportStarted);
            case Action.FetchExport fetch ->
                backend.call(AppMethods.GET_EXPORT_WINDOW, new SessionParams(fetch.session()))
                        .whenComplete((view, error) -> {
                            if (error == null) {
                                reply(runner, app -> app.exportFetched(view));
                            } else if (rpcException(error, runner) != null) {
                                reply(runner, changing(App::exportFetchFailed));
                            }
                        });
            case Action.ExportOp op -> exportCall(exportOp(op.session(), op.op()), runner, App::exportAnswered);
            case Action.FinishExport finish -> {
                String text = finish.copy();
                if (text != null) {
                    copy(text, runner);
                }
                perform(new Action.CloseSession(finish.session()), runner);
            }
            case Action.StartConvertWindow _ ->
                convertCall(
                        backend.call(AppMethods.START_CONVERT_WINDOW, new StartConvertWindowParams()),
                        runner,
                        App::convertStarted);
            case Action.FetchConvert fetch ->
                backend.call(AppMethods.GET_CONVERT_WINDOW, new SessionParams(fetch.session()))
                        .whenComplete((view, error) -> {
                            if (error == null) {
                                reply(runner, app -> app.convertFetched(view));
                            } else if (rpcException(error, runner) != null) {
                                reply(runner, changing(App::convertFetchFailed));
                            }
                        });
            case Action.ConvertOp op -> convertCall(convertOp(op.session(), op.op()), runner, App::convertAnswered);
            case Action.CloseSession close ->
                backend.call(AppMethods.CLOSE_SESSION, new SessionParams(close.session()))
                        .whenComplete((_, error) -> {
                            if (error != null) {
                                rpcException(error, runner);
                            }
                        });
            case Action.LoadJars _ ->
                complete(
                        backend.call(Methods.GET_JARS, new GetJarsParams()),
                        runner,
                        result -> changing(app -> app.jarsLoaded(result.jars())),
                        message -> changing(app -> app.jarsFailed(message)));
            case Action.AddJars add -> addJars(add, runner);
            case Action.SaveLanguage save ->
                backend.call(AppMethods.SET_LANGUAGE, new SetLanguageParams(Optional.of(save.code())))
                        .whenComplete((_, error) -> {
                            if (error != null) {
                                LOG.log(Level.WARNING, "Cannot save the language " + save.code(), error);
                            }
                        });
            case Action.StartRuntimesWindow _ ->
                runtimesCall(
                        backend.call(AppMethods.START_RUNTIMES_WINDOW, new StartRuntimesWindowParams()),
                        runner,
                        App::runtimesStarted);
            case Action.FetchRuntimes fetch ->
                backend.call(AppMethods.GET_RUNTIMES_WINDOW, new SessionParams(fetch.session()))
                        .whenComplete((view, error) -> {
                            if (error == null) {
                                reply(runner, app -> app.runtimesFetched(view));
                            } else if (rpcException(error, runner) != null) {
                                reply(runner, changing(App::runtimesFetchFailed));
                            }
                        });
            case Action.RuntimesOp op -> runtimesCall(runtimesOp(op.session(), op.op()), runner, App::runtimesAnswered);
            case Action.StartLogWindow _ ->
                logCall(
                        backend.call(AppMethods.START_LOG_WINDOW, new StartLogWindowParams(LogWindow.WINDOW)),
                        runner,
                        App::logStarted);
            case Action.FetchLog fetch ->
                backend.call(AppMethods.GET_LOG_WINDOW, new SessionParams(fetch.session()))
                        .whenComplete((view, error) -> {
                            if (error == null) {
                                reply(runner, app -> app.logFetched(view));
                            } else if (rpcException(error, runner) != null) {
                                reply(runner, changing(App::logFetchFailed));
                            }
                        });
            case Action.LogOp op -> logCall(logOp(op.session(), op.op()), runner, App::logAnswered);
        }
    }

    /** The version of the backend and its Java, which the TUI asks for before it starts. */
    public static VersionResult version(Backend backend) throws InterruptedException, ExecutionException {
        return backend.call(Methods.VERSION, new VersionParams()).get();
    }

    /** The runtimes as the backend loaded them, which the TUI asks for before it starts (ADR 0072). */
    public static GetRuntimesResult runtimes(Backend backend) throws InterruptedException, ExecutionException {
        return backend.call(Methods.GET_RUNTIMES, new GetRuntimesParams()).get();
    }

    private void addJars(Action.AddJars add, TuiRunner runner) {
        backend.call(Methods.ADD_JARS, new AddJarsParams(add.paths())).whenComplete((result, error) -> {
            if (error == null) {
                reply(runner, app -> {
                    app.jarsAdded(result);
                    return Optional.empty();
                });
                // The jars may hold a runtime (ADR 0072).
                loadRuntimes(runner);
                return;
            }
            RpcException rpc = rpcException(error, runner);
            if (rpc != null) {
                String message = words.text(Errors.message(rpc));
                reply(runner, app -> {
                    app.addJarsFailed(message);
                    return Optional.empty();
                });
            }
        });
    }

    /** Hands the app the runtime jars that are loaded and missing now, for the about screen. */
    private void loadRuntimes(TuiRunner runner) {
        backend.call(Methods.GET_RUNTIMES, new GetRuntimesParams()).whenComplete((result, error) -> {
            if (error == null) {
                reply(runner, app -> {
                    app.runtimesLoaded(result);
                    return Optional.empty();
                });
            } else {
                RpcException rpc = rpcException(error, runner);
                if (rpc != null) {
                    LOG.log(Level.WARNING, "Cannot list the runtimes", rpc);
                }
            }
        });
    }

    /**
     * Hands the app the outcome of {@code call} on the UI thread: its result through {@code done}, or
     * the message of an expected failure through {@code failed}. An unexpected failure ends leia.
     */
    private <R> void complete(
            CompletionStage<R> call,
            TuiRunner runner,
            Function<R, Function<App, Optional<Action>>> done,
            Function<String, Function<App, Optional<Action>>> failed) {
        complete(call, runner, apply -> reply(runner, apply), done, failed);
    }

    private <R> void complete(
            CompletionStage<R> call,
            TuiRunner runner,
            Consumer<Function<App, Optional<Action>>> deliver,
            Function<R, Function<App, Optional<Action>>> done,
            Function<String, Function<App, Optional<Action>>> failed) {
        call.whenComplete((result, error) -> {
            if (error == null) {
                deliver.accept(done.apply(result));
                return;
            }
            RpcException rpc = rpcException(error, runner);
            if (rpc != null) {
                deliver.accept(failed.apply(words.text(Errors.message(rpc))));
            }
        });
    }

    /** A reply that only changes the app. */
    private static Function<App, Optional<Action>> changing(Consumer<App> change) {
        return app -> {
            change.accept(app);
            return Optional.empty();
        };
    }

    /**
     * Puts {@code text} on the terminal's clipboard: written on the UI thread, between two frames,
     * so the sequence can't land inside one. A terminal that can't take it ignores it.
     */
    private static void copy(String text, TuiRunner runner) {
        try {
            runner.backend().writeRaw(Osc52.of(text));
            runner.backend().flush();
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Cannot copy to the clipboard", e);
        }
    }

    /**
     * The answer of an operation of the overview's screen session (ADR 0140): its view, or why it
     * failed; nothing to say for a session that ended meanwhile.
     */
    private void overviewCall(CompletionStage<OverviewView> call, TuiRunner runner) {
        call.whenComplete((view, error) -> {
            if (error == null) {
                reply(runner, app -> app.overviewAnswered(view));
                return;
            }
            RpcException rpc = rpcException(error, runner);
            if (rpc != null) {
                String message = rpc.code() == ErrorCode.SESSION_NOT_FOUND ? null : words.text(Errors.message(rpc));
                reply(runner, changing(app -> app.overviewFailed(message)));
            }
        });
    }

    /**
     * The answer of an operation of the terms screen's session (ADR 0140): its view, or why it
     * failed; nothing to say for a session that ended meanwhile.
     */
    private void termsCall(CompletionStage<TermsView> call, TuiRunner runner) {
        call.whenComplete((view, error) -> {
            if (error == null) {
                reply(runner, app -> app.termsAnswered(view));
                return;
            }
            RpcException rpc = rpcException(error, runner);
            if (rpc != null) {
                String message = rpc.code() == ErrorCode.SESSION_NOT_FOUND ? null : words.text(Errors.message(rpc));
                reply(runner, app -> app.termsFailed(message));
            }
        });
    }

    /**
     * The answer of an operation of the documents screen's session (ADR 0140): its view, or why it
     * failed; nothing to say for a session that ended meanwhile.
     */
    private void documentsCall(CompletionStage<DocumentsView> call, TuiRunner runner) {
        call.whenComplete((view, error) -> {
            if (error == null) {
                reply(runner, app -> app.documentsAnswered(view));
                return;
            }
            RpcException rpc = rpcException(error, runner);
            if (rpc != null) {
                String message = rpc.code() == ErrorCode.SESSION_NOT_FOUND ? null : words.text(Errors.message(rpc));
                reply(runner, app -> app.documentsFailed(message));
            }
        });
    }

    /**
     * The answer of an operation of the search screen's session (ADR 0143): its view, or why it
     * failed; nothing to say for a session that ended meanwhile.
     */
    private void searchCall(CompletionStage<SearchView> call, TuiRunner runner) {
        call.whenComplete((view, error) -> {
            if (error == null) {
                reply(runner, app -> app.searchAnswered(view));
                return;
            }
            RpcException rpc = rpcException(error, runner);
            if (rpc != null) {
                String message = rpc.code() == ErrorCode.SESSION_NOT_FOUND ? null : words.text(Errors.message(rpc));
                reply(runner, app -> app.searchFailed(message));
            }
        });
    }

    /**
     * The answer of an operation of the analysis screen's session (ADR 0144): its view, or why it
     * failed.
     */
    private void analysisCall(CompletionStage<AnalysisView> call, TuiRunner runner) {
        call.whenComplete((view, error) -> {
            if (error == null) {
                reply(runner, app -> app.analysisAnswered(view));
                return;
            }
            RpcException rpc = rpcException(error, runner);
            if (rpc != null) {
                String message = rpc.code() == ErrorCode.SESSION_NOT_FOUND ? null : words.text(Errors.message(rpc));
                reply(runner, app -> app.analysisFailed(message));
            }
        });
    }

    /**
     * The answer of an operation of the commits screen's session (ADR 0145): its view, or why it
     * failed; nothing to say for a session that ended meanwhile.
     */
    private void commitsCall(CompletionStage<CommitsView> call, TuiRunner runner) {
        call.whenComplete((view, error) -> {
            if (error == null) {
                reply(runner, app -> app.commitsAnswered(view));
                return;
            }
            RpcException rpc = rpcException(error, runner);
            if (rpc != null) {
                String message = rpc.code() == ErrorCode.SESSION_NOT_FOUND ? null : words.text(Errors.message(rpc));
                reply(runner, app -> app.commitsFailed(message));
            }
        });
    }

    /** The call of the analysis screen's session that {@code op} asks for (ADR 0144). */
    private CompletionStage<AnalysisView> analysisOp(long session, Analysis.Op op) {
        return switch (op) {
            case Analysis.Op.Submit submit ->
                backend.call(AppMethods.SUBMIT_ANALYSIS, new AnalysisSubmitParams(session, submit.text()));
            case Analysis.Op.AnalyzeValue value ->
                backend.call(
                        AppMethods.ANALYZE_ANALYSIS_VALUE,
                        new AnalysisValueParams(session, value.label(), value.value(), value.field()));
            case Analysis.Op.Repeat _ -> backend.call(AppMethods.REPEAT_ANALYSIS, new SessionParams(session));
            case Analysis.Op.SetField field ->
                backend.call(AppMethods.SET_ANALYSIS_FIELD, new AnalysisFieldParams(session, field.field()));
            case Analysis.Op.TryAnalyzer tried ->
                backend.call(AppMethods.TRY_ANALYSIS_ANALYZER, new AnalysisAnalyzerParams(session, tried.analyzer()));
            case Analysis.Op.DropFieldAnalyzer _ ->
                backend.call(AppMethods.DROP_ANALYSIS_FIELD_ANALYZER, new SessionParams(session));
            case Analysis.Op.SelectStep step ->
                backend.call(AppMethods.SELECT_ANALYSIS_STEP, new AnalysisRowParams(session, step.row()));
            case Analysis.Op.SelectToken token ->
                backend.call(AppMethods.SELECT_ANALYSIS_TOKEN, new AnalysisRowParams(session, token.row()));
            case Analysis.Op.StartStopWords start ->
                backend.call(
                        AppMethods.START_ANALYSIS_STOP_WORDS,
                        new AnalysisStopWordsParams(
                                session,
                                start.params().fields(),
                                start.params().maxDocFreq(),
                                start.params().maxPercentDocs()));
            case Analysis.Op.StopStopWords _ ->
                backend.call(AppMethods.STOP_ANALYSIS_STOP_WORDS, new SessionParams(session));
            case Analysis.Op.ClearStopWords _ ->
                backend.call(AppMethods.CLEAR_ANALYSIS_STOP_WORDS, new SessionParams(session));
        };
    }

    /** The call of the search screen's session that {@code op} asks for (ADR 0143). */
    // The dispatch over the sealed Op (ADR 0088)
    @SuppressWarnings("java:S1479")
    private CompletionStage<SearchView> searchOp(long session, Search.Op op) {
        return switch (op) {
            case Search.Op.Submit submit ->
                backend.call(
                        AppMethods.SUBMIT_SEARCH,
                        new SearchSubmitParams(session, submit.line(), submit.knnFilter(), submit.k()));
            case Search.Op.SetMode mode ->
                backend.call(AppMethods.SET_SEARCH_MODE, new SearchModeParams(session, mode.mode()));
            case Search.Op.SetField field ->
                backend.call(AppMethods.SET_SEARCH_FIELD, new SearchFieldParams(session, field.field()));
            case Search.Op.SetOptions o ->
                backend.call(
                        AppMethods.SET_SEARCH_OPTIONS,
                        new SearchOptionsParams(
                                session,
                                o.operator(),
                                o.exactCount(),
                                o.highlights(),
                                o.caseInsensitive(),
                                o.includeDeleted(),
                                o.knnExact(),
                                o.number(),
                                o.hex()));
            case Search.Op.SetParser parser ->
                backend.call(AppMethods.SET_SEARCH_PARSER, new SearchParserParams(session, parser.parser()));
            case Search.Op.SetScoring scoring ->
                backend.call(AppMethods.SET_SEARCH_SCORING, new SearchScoringParams(session, scoring.scoring()));
            case Search.Op.ReverseSort _ -> backend.call(AppMethods.REVERSE_SEARCH_SORT, new SessionParams(session));
            case Search.Op.SetLike like ->
                backend.call(AppMethods.SET_SEARCH_LIKE, new SearchLikeParams(session, like.like()));
            case Search.Op.SetHitFields fields ->
                backend.call(AppMethods.SET_SEARCH_HIT_FIELDS, new SearchHitFieldsParams(session, fields.shown()));
            case Search.Op.SetStoredFields stored ->
                backend.call(
                        AppMethods.SET_SEARCH_STORED_FIELDS, new SearchStoredFieldsParams(session, stored.stored()));
            case Search.Op.SelectRow row ->
                backend.call(AppMethods.SELECT_SEARCH_ROW, new SearchRowParams(session, row.list(), row.row()));
            case Search.Op.Open _ -> backend.call(AppMethods.OPEN_SEARCH_ROW, new SessionParams(session));
            case Search.Op.Step step ->
                backend.call(AppMethods.STEP_SEARCH_HIT, new SearchStepParams(session, step.forward()));
            case Search.Op.Explain _ -> backend.call(AppMethods.EXPLAIN_SEARCH_HIT, new SessionParams(session));
            case Search.Op.ExplainDocument doc ->
                backend.call(AppMethods.EXPLAIN_SEARCH_DOCUMENT, new SearchDocParams(session, doc.docId()));
            case Search.Op.Pin _ -> backend.call(AppMethods.PIN_SEARCH_EXPLAIN, new SessionParams(session));
            case Search.Op.View _ -> backend.call(AppMethods.VIEW_SEARCH_HIT, new SessionParams(session));
            case Search.Op.CheckRecall _ -> backend.call(AppMethods.CHECK_SEARCH_RECALL, new SessionParams(session));
            case Search.Op.Filter filter ->
                backend.call(AppMethods.FILTER_SEARCH_DOCUMENTS, new SearchFilterParams(session, filter.withDeleted()));
            case Search.Op.Cancel _ -> backend.call(AppMethods.CANCEL_SEARCH, new SessionParams(session));
            case Search.Op.Term term ->
                backend.call(AppMethods.SEARCH_TERM, new SearchTermParams(session, term.field(), term.term()));
            case Search.Op.Like like ->
                backend.call(AppMethods.SEARCH_LIKE, new SearchDocParams(session, like.docId()));
            case Search.Op.DocValues values ->
                backend.call(
                        AppMethods.SEARCH_DOC_VALUES,
                        new SearchDocValuesParams(
                                session, values.field(), values.number(), values.hex(), values.values()));
            case Search.Op.Nearest nearest ->
                backend.call(
                        AppMethods.SEARCH_NEAREST, new SearchNearestParams(session, nearest.field(), nearest.docId()));
            case Search.Op.Mark mark ->
                backend.call(AppMethods.MARK_SEARCH, new SearchMarkParams(session, mark.mark()));
            case Search.Op.Restore restore ->
                backend.call(AppMethods.RESTORE_SEARCH, new SearchMarkParams(session, restore.mark()));
        };
    }

    /**
     * The answer of the start or an operation of the check screen's session (ADR 0146): its view, which
     * {@code answered} shows, or why it failed; nothing to say for a session that ended meanwhile.
     */
    private void checkCall(
            CompletionStage<CheckView> call, TuiRunner runner, BiFunction<App, CheckView, Optional<Action>> answered) {
        call.whenComplete((view, error) -> {
            if (error == null) {
                reply(runner, app -> answered.apply(app, view));
                return;
            }
            RpcException rpc = rpcException(error, runner);
            if (rpc != null) {
                String message = rpc.code() == ErrorCode.SESSION_NOT_FOUND ? null : words.text(Errors.message(rpc));
                reply(runner, app -> app.checkFailed(message));
            }
        });
    }

    /** The call of {@code op} on the check screen's session {@code session} (ADR 0146). */
    private CompletionStage<CheckView> checkOp(long session, Check.Op op) {
        return switch (op) {
            case Check.Op.Toggle toggle ->
                backend.call(AppMethods.TOGGLE_CHECK, new CheckToggleParams(session, toggle.index(), toggle.segment()));
            case Check.Op.ToggleAll _ -> backend.call(AppMethods.TOGGLE_CHECK_ALL, new SessionParams(session));
            case Check.Op.SetLevel level ->
                backend.call(AppMethods.SET_CHECK_LEVEL, new CheckLevelParams(session, level.level()));
            case Check.Op.SetThreads threads ->
                backend.call(AppMethods.SET_CHECK_THREADS, new CheckThreadsParams(session, threads.threads()));
            case Check.Op.Run _ -> backend.call(AppMethods.RUN_CHECK, new SessionParams(session));
            case Check.Op.Cancel _ -> backend.call(AppMethods.CANCEL_CHECK, new SessionParams(session));
            case Check.Op.ListAgain _ -> backend.call(AppMethods.LIST_CHECK_TARGETS_AGAIN, new SessionParams(session));
            case Check.Op.ScrollOutput scroll ->
                backend.call(
                        AppMethods.SCROLL_CHECK_OUTPUT, new CheckScrollParams(session, scroll.top(), scroll.follow()));
        };
    }

    /**
     * The answer of the start or an operation of the export window's session (ADR 0149): its view,
     * which {@code answered} shows, or why it failed; nothing to say for a session that ended
     * meanwhile.
     */
    private void exportCall(
            CompletionStage<ExportView> call,
            TuiRunner runner,
            BiFunction<App, ExportView, Optional<Action>> answered) {
        call.whenComplete((view, error) -> {
            if (error == null) {
                reply(runner, app -> answered.apply(app, view));
                return;
            }
            RpcException rpc = rpcException(error, runner);
            if (rpc != null) {
                String message = rpc.code() == ErrorCode.SESSION_NOT_FOUND ? null : words.text(Errors.message(rpc));
                reply(runner, app -> app.exportCallFailed(message));
            }
        });
    }

    /** The call of {@code op} on the export window's session {@code session} (ADR 0149). */
    private CompletionStage<ExportView> exportOp(long session, ExportPrompt.Op op) {
        return switch (op) {
            case ExportPrompt.Op.Options options ->
                backend.call(
                        AppMethods.SET_EXPORT_OPTIONS,
                        new ExportOptionsParams(
                                session,
                                Optional.ofNullable(options.delimiter()),
                                Optional.ofNullable(options.format()),
                                Optional.ofNullable(options.indexedTerms())));
            case ExportPrompt.Op.Write write ->
                backend.call(AppMethods.WRITE_EXPORT, new ExportWriteParams(session, write.file()));
            case ExportPrompt.Op.Copy _ -> backend.call(AppMethods.COPY_EXPORT, new SessionParams(session));
        };
    }

    /**
     * The answer of the start or an operation of the convert window's session (ADR 0147): its view,
     * which {@code answered} shows, or why it failed; nothing to say for a session that ended
     * meanwhile.
     */
    private void convertCall(
            CompletionStage<ConvertView> call,
            TuiRunner runner,
            BiFunction<App, ConvertView, Optional<Action>> answered) {
        call.whenComplete((view, error) -> {
            if (error == null) {
                reply(runner, app -> answered.apply(app, view));
                return;
            }
            RpcException rpc = rpcException(error, runner);
            if (rpc != null) {
                String message = rpc.code() == ErrorCode.SESSION_NOT_FOUND ? null : words.text(Errors.message(rpc));
                reply(runner, app -> app.convertFailed(message));
            }
        });
    }

    /**
     * The answer of the start or an operation of the runtimes window's session (ADR 0148): its view,
     * which {@code answered} shows, or why it failed; nothing to say for a session that ended
     * meanwhile.
     */
    private void runtimesCall(
            CompletionStage<RuntimesView> call,
            TuiRunner runner,
            BiFunction<App, RuntimesView, Optional<Action>> answered) {
        call.whenComplete((view, error) -> {
            if (error == null) {
                reply(runner, app -> answered.apply(app, view));
                return;
            }
            RpcException rpc = rpcException(error, runner);
            if (rpc != null) {
                String message = rpc.code() == ErrorCode.SESSION_NOT_FOUND ? null : words.text(Errors.message(rpc));
                reply(runner, app -> app.runtimesFailed(message));
            }
        });
    }

    /**
     * The answer of the start or an operation of the log window's session (ADR 0151): its view, which
     * {@code answered} shows, or why it failed; nothing to say for a session that ended meanwhile.
     */
    private void logCall(
            CompletionStage<LogView> call, TuiRunner runner, BiFunction<App, LogView, Optional<Action>> answered) {
        call.whenComplete((view, error) -> {
            if (error == null) {
                reply(runner, app -> answered.apply(app, view));
                return;
            }
            RpcException rpc = rpcException(error, runner);
            if (rpc != null) {
                String message = rpc.code() == ErrorCode.SESSION_NOT_FOUND ? null : words.text(Errors.message(rpc));
                reply(runner, app -> app.logFailed(message));
            }
        });
    }

    /** The call of {@code op} on the log window's session {@code session} (ADR 0151). */
    private CompletionStage<LogView> logOp(long session, LogWindow.Op op) {
        return switch (op) {
            case LogWindow.Op.SetLevel set ->
                backend.call(AppMethods.SET_LOG_LEVEL, new LogLevelParams(session, set.level()));
            case LogWindow.Op.Scroll scroll ->
                backend.call(AppMethods.SCROLL_LOG, new LogScrollParams(session, scroll.top(), scroll.follow()));
            case LogWindow.Op.Copy _ -> backend.call(AppMethods.COPY_LOG, new SessionParams(session));
        };
    }

    /** The call of {@code op} on the runtimes window's session {@code session} (ADR 0148). */
    private CompletionStage<RuntimesView> runtimesOp(long session, RuntimeWindow.Op op) {
        return switch (op) {
            case RuntimeWindow.Op.Toggle toggle ->
                backend.call(AppMethods.TOGGLE_RUNTIMES_ROW, new RuntimesRowParams(session, toggle.row()));
            case RuntimeWindow.Op.Section section ->
                backend.call(
                        AppMethods.CHECK_RUNTIMES_SECTION,
                        new RuntimesSectionParams(session, section.row(), section.checked()));
            case RuntimeWindow.Op.UseMirror use ->
                backend.call(AppMethods.USE_RUNTIMES_MIRROR, new RuntimesMirrorParams(session, use.uri()));
            case RuntimeWindow.Op.Install _ -> backend.call(AppMethods.INSTALL_RUNTIMES, new SessionParams(session));
            case RuntimeWindow.Op.Answer answer ->
                backend.call(
                        AppMethods.ANSWER_RUNTIMES_RETRY,
                        new RuntimesRetryParams(session, answer.answer(), answer.mirror()));
            case RuntimeWindow.Op.Cancel _ ->
                backend.call(AppMethods.CANCEL_RUNTIMES_INSTALL, new SessionParams(session));
        };
    }

    /** The call of {@code op} on the convert window's session {@code session} (ADR 0147). */
    private CompletionStage<ConvertView> convertOp(long session, ConvertWindow.Op op) {
        return switch (op) {
            case ConvertWindow.Op.Choose choose ->
                backend.call(
                        AppMethods.CHOOSE_CONVERT_TARGET,
                        new ConvertTargetParams(session, choose.runtime(), choose.folder()));
            case ConvertWindow.Op.Options options ->
                backend.call(
                        AppMethods.SET_CONVERT_OPTIONS,
                        new ConvertOptionsParams(session, options.segments(), options.norms()));
            case ConvertWindow.Op.DocValues docValues ->
                backend.call(
                        AppMethods.SET_CONVERT_DOC_VALUES, new ConvertDocValuesParams(session, docValues.docValues()));
            case ConvertWindow.Op.Write write ->
                backend.call(AppMethods.WRITE_CONVERT_COPY, new ConvertWriteParams(session, write.folder()));
            case ConvertWindow.Op.Stop _ -> backend.call(AppMethods.STOP_CONVERT_COPY, new SessionParams(session));
            case ConvertWindow.Op.Back _ -> backend.call(AppMethods.BACK_CONVERT_WINDOW, new SessionParams(session));
        };
    }

    /** The call of {@code op} on the commits screen's session {@code session} (ADR 0145). */
    private CompletionStage<CommitsView> commitsOp(long session, Commits.Op op) {
        return switch (op) {
            case Commits.Op.SelectIndex select ->
                backend.call(AppMethods.SELECT_COMMITS_INDEX, new CommitsRowParams(session, select.row()));
            case Commits.Op.SelectCommit select ->
                backend.call(AppMethods.SELECT_COMMIT, new CommitsRowParams(session, select.row()));
            case Commits.Op.SelectSegment select ->
                backend.call(AppMethods.SELECT_COMMIT_SEGMENT, new CommitsRowParams(session, select.row()));
            case Commits.Op.ReadAgain _ -> backend.call(AppMethods.READ_COMMITS_AGAIN, new SessionParams(session));
            case Commits.Op.ShowSegment show ->
                backend.call(
                        AppMethods.SHOW_COMMITS_SEGMENT,
                        new CommitsSegmentParams(session, show.index(), show.segment()));
            case Commits.Op.Mark mark ->
                backend.call(AppMethods.MARK_COMMITS, new CommitsMarkParams(session, mark.mark()));
            case Commits.Op.Restore restore ->
                backend.call(AppMethods.RESTORE_COMMITS, new CommitsMarkParams(session, restore.mark()));
        };
    }

    /**
     * The answer of the start or an operation of the open window's session (ADR 0150): its view,
     * which {@code answered} shows, or why it failed; nothing to say for a session that ended
     * meanwhile.
     */
    private void openCall(
            CompletionStage<OpenView> call, TuiRunner runner, BiFunction<App, OpenView, Optional<Action>> answered) {
        call.whenComplete((view, error) -> {
            if (error == null) {
                reply(runner, app -> answered.apply(app, view));
                return;
            }
            RpcException rpc = rpcException(error, runner);
            if (rpc != null) {
                String message = rpc.code() == ErrorCode.SESSION_NOT_FOUND ? null : words.text(Errors.message(rpc));
                reply(runner, app -> app.openCallFailed(message));
            }
        });
    }

    /** The call of {@code op} on the open window's session {@code session} (ADR 0150). */
    private CompletionStage<OpenView> openOp(long session, PathPrompt.Op op) {
        return switch (op) {
            case PathPrompt.Op.Browse browse ->
                backend.call(
                        AppMethods.BROWSE_OPEN_HISTORY, new OpenBrowseParams(session, browse.older(), browse.typed()));
            case PathPrompt.Op.Options options ->
                backend.call(
                        AppMethods.SET_OPEN_OPTIONS,
                        new OpenOptionsParams(
                                session,
                                Optional.ofNullable(options.directory()),
                                Optional.ofNullable(options.mode())));
            case PathPrompt.Op.Open open ->
                backend.call(AppMethods.OPEN_INDEX_PATH, new OpenPathParams(session, open.path()));
        };
    }

    /**
     * The open window's session opened the index (ADR 0150): closes the session, and starts the
     * screen sessions that show the index, with a reader the overview's first (ADR 0140), which takes
     * its statistics. Statistics that can't be read after all close the index rather than keep it
     * open unseen.
     */
    private void startScreens(Action.StartScreens screens, TuiRunner runner) {
        // On the UI thread, before the calls.
        int topN = ui.overviewTopN();
        OpenIndexResult result = screens.result();
        perform(new Action.CloseSession(screens.session()), runner);
        if (result.mode() == OpenMode.DIRECTORY_ONLY) {
            // The commits screen's session needs no reader (ADR 0145); without one, its screen stays empty.
            backend.call(AppMethods.START_COMMITS_SCREEN, new StartCommitsParams())
                    .whenComplete((commits, commitsError) -> {
                        if (commitsError != null && rpcException(commitsError, runner) == null) {
                            return;
                        }
                        reply(runner, app -> {
                            Optional<Action> next = app.openedWithoutReader(result);
                            return commits != null ? app.commitsStarted(commits).or(() -> next) : next;
                        });
                    });
            return;
        }
        backend.call(AppMethods.START_OVERVIEW, new StartOverviewParams(topN)).whenComplete((view, statsError) -> {
            if (statsError != null) {
                closeUnseen(statsError, runner);
                return;
            }
            // The terms and documents screens' sessions start with the overview's; without one, its
            // screen stays empty.
            backend.call(AppMethods.START_TERMS_SCREEN, new StartTermsParams(Terms.WINDOW, null))
                    .whenComplete((terms, termsError) -> {
                        if (termsError != null && rpcException(termsError, runner) == null) {
                            return;
                        }
                        startDocuments(view, result, terms, runner);
                    });
        });
    }

    /**
     * Reopens the index if it changed, and fetches the view of the overview's session, which took the
     * new statistics (ADR 0019, ADR 0140). A failed reopen leaves the open index open, and only says
     * why.
     */
    private void reopen(TuiRunner runner) {
        // On the UI thread, before the calls.
        long session = ui.overviewSession().orElse(0);
        int topN = ui.overviewTopN();
        backend.call(Methods.REOPEN_INDEX, new ReopenIndexParams()).whenComplete((result, error) -> {
            if (error != null) {
                RpcException rpc = rpcException(error, runner);
                if (rpc != null) {
                    String message = words.text(Errors.message(withJarHint(words, rpc)));
                    reply(runner, app -> {
                        app.reopenFailed(message);
                        return Optional.empty();
                    });
                }
                return;
            }
            if (!result.changed()) {
                reply(runner, app -> {
                    app.reopenUnchanged(result);
                    return Optional.empty();
                });
                return;
            }
            CompletionStage<OverviewView> overview = session > 0
                    ? backend.call(AppMethods.GET_OVERVIEW, new SessionParams(session))
                    : backend.call(AppMethods.START_OVERVIEW, new StartOverviewParams(topN));
            overview.whenComplete((view, statsError) -> {
                if (statsError == null) {
                    reply(runner, app -> app.reopened(view, result.features()));
                } else {
                    closeUnseen(statsError, runner);
                }
            });
        });
    }

    /**
     * Starts the documents screen's session, then the search screen's and the commits screen's, then
     * shows the index opened, with the first views of the sessions that started.
     */
    private void startDocuments(
            OverviewView view, OpenIndexResult result, @Nullable TermsView terms, TuiRunner runner) {
        backend.call(AppMethods.START_DOCUMENTS_SCREEN, new StartDocumentsParams())
                .whenComplete((documents, documentsError) -> {
                    if (documentsError != null && rpcException(documentsError, runner) == null) {
                        return;
                    }
                    backend.call(AppMethods.START_SEARCH_SCREEN, new StartSearchScreenParams(Search.WINDOW))
                            .whenComplete((search, searchError) -> {
                                if (searchError != null && rpcException(searchError, runner) == null) {
                                    return;
                                }
                                backend.call(AppMethods.START_COMMITS_SCREEN, new StartCommitsParams())
                                        .whenComplete((commits, commitsError) -> {
                                            if (commitsError != null && rpcException(commitsError, runner) == null) {
                                                return;
                                            }
                                            reply(
                                                    runner,
                                                    app -> shown(app, view, result, terms, documents, search, commits));
                                        });
                            });
                });
    }

    /**
     * Shows the index opened, with the first views of the terms, documents, search and commits screens'
     * sessions that started; returns what the app asks for first.
     */
    private static Optional<Action> shown(
            App app,
            OverviewView view,
            OpenIndexResult result,
            @Nullable TermsView terms,
            @Nullable DocumentsView documents,
            @Nullable SearchView search,
            @Nullable CommitsView commits) {
        Optional<Action> next = app.opened(
                view, result.features(), result.luceneRuntime(), result.server().orElse(null));
        if (terms != null) {
            app.termsStarted(terms);
        }
        Optional<Action> committed = commits != null ? app.commitsStarted(commits) : Optional.empty();
        Optional<Action> searched = search != null ? app.searchStarted(search) : Optional.empty();
        Optional<Action> others = searched.or(() -> committed).or(() -> next);
        return documents != null ? app.documentsStarted(documents).or(() -> others) : others;
    }

    /** Opened, but the overview can't show it: closes it rather than keep it open unseen. */
    private void closeUnseen(Throwable statsError, TuiRunner runner) {
        RpcException rpc = rpcException(statsError, runner);
        if (rpc == null) {
            return;
        }
        String message = words.t("tui-open-stats-failed", Arg.text("error", words.text(Errors.message(rpc))));
        backend.call(Methods.CLOSE_INDEX, new CloseIndexParams()).whenComplete((closed, error) -> {
            if (error != null) {
                fail(error, runner);
            } else {
                reply(runner, app -> {
                    app.statsFailed(message);
                    return Optional.empty();
                });
            }
        });
    }

    /**
     * The {@link RpcException} that {@code error} is, an expected failure that the app shows; or
     * null after anything else, which ends leia.
     */
    private @Nullable RpcException rpcException(Throwable error, TuiRunner runner) {
        RpcException rpc = Errors.expected(error);
        if (rpc == null) {
            fail(error, runner);
        }
        return rpc;
    }

    /** Ends leia after something that shouldn't happen; {@code Main} says so once the terminal is back. */
    private void fail(Throwable error, TuiRunner runner) {
        Throwable cause = Errors.cause(error);
        LOG.log(Level.SEVERE, "Unexpected failure", cause);
        reply(runner, app -> {
            failure = cause;
            return Optional.of(new Action.Quit());
        });
    }

    private static void reply(TuiRunner runner, Function<App, Optional<Action>> apply) {
        runner.dispatch(new Reply(apply));
    }

    /** {@code error} with what the user can do about it, as {@link ErrorHints} words it. */
    static RpcException withJarHint(Words words, RpcException error) {
        String hint = ErrorHints.of(words, error.code());
        return Errors.withHint(error, hint == null ? null : "; " + hint);
    }
}
