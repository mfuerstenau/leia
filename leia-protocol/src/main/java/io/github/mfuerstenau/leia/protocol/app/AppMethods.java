package io.github.mfuerstenau.leia.protocol.app;

import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisAnalyzerParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisFieldParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisOrderParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisRowParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisScrollParams;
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
import io.github.mfuerstenau.leia.protocol.app.export.ExportReadParams;
import io.github.mfuerstenau.leia.protocol.app.export.ExportReadResult;
import io.github.mfuerstenau.leia.protocol.app.export.ExportView;
import io.github.mfuerstenau.leia.protocol.app.export.ExportWriteParams;
import io.github.mfuerstenau.leia.protocol.app.export.GetDocumentExportResult;
import io.github.mfuerstenau.leia.protocol.app.export.StartDocumentExportParams;
import io.github.mfuerstenau.leia.protocol.app.export.StartExportWindowParams;
import io.github.mfuerstenau.leia.protocol.app.history.AddHistoryParams;
import io.github.mfuerstenau.leia.protocol.app.history.GetHistoryParams;
import io.github.mfuerstenau.leia.protocol.app.history.GetHistoryResult;
import io.github.mfuerstenau.leia.protocol.app.i18n.GetLanguagesParams;
import io.github.mfuerstenau.leia.protocol.app.i18n.GetLanguagesResult;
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
import io.github.mfuerstenau.leia.protocol.app.paths.CompletePathParams;
import io.github.mfuerstenau.leia.protocol.app.paths.CompletePathResult;
import io.github.mfuerstenau.leia.protocol.app.paths.CreateDirectoryParams;
import io.github.mfuerstenau.leia.protocol.app.paths.CreateDirectoryResult;
import io.github.mfuerstenau.leia.protocol.app.paths.ListDirectoryParams;
import io.github.mfuerstenau.leia.protocol.app.paths.ListDirectoryResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.AnswerInstallParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.AnswerInstallResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.GetInstallResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.PlanRuntimesParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.PlanRuntimesResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesMirrorParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesRetryParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesRowParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesSectionParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesView;
import io.github.mfuerstenau.leia.protocol.app.runtimes.StartInstallParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.StartRuntimesWindowParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.UseMirrorParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.UseMirrorResult;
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
import io.github.mfuerstenau.leia.protocol.app.search.SearchOrderParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchParserParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchRowParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchScoringParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchScrollParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchStepParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchStoredFieldsParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchSubmitParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchTermParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchView;
import io.github.mfuerstenau.leia.protocol.app.search.StartSearchScreenParams;
import io.github.mfuerstenau.leia.protocol.app.session.CloseSessionResult;
import io.github.mfuerstenau.leia.protocol.app.session.SessionParams;
import io.github.mfuerstenau.leia.protocol.app.terms.StartTermsParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsFilterParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsFocusParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsMarkParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsNodeParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsNumberParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsOrderParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsScrollParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsSeekParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsShowParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsStepParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
import io.github.mfuerstenau.leia.protocol.app.update.GetUpdateCheckParams;
import io.github.mfuerstenau.leia.protocol.app.update.SetUpdateCheckParams;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateCheckResult;
import io.github.mfuerstenau.leia.protocol.app.values.FormatValuesParams;
import io.github.mfuerstenau.leia.protocol.app.values.FormatValuesResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The registry of the client's methods (ADR 0137), beside the server's {@code Methods}: each one
 * needs a handler in {@code leia-client}'s {@code AppBackend} (AGENTS.md, hard rule 3). A frontend
 * calls them through {@code Backend.call} as it calls the server's. The client's jobs have negative
 * ids, and {@code cancelJob} of {@code Methods} stops them too.
 *
 * <p>The screen sessions (ADR 0140) are methods here too: {@code start<Screen>} answers a session's
 * first view, each operation the view it made, and {@code closeSession} ends it. A method of a
 * session that the client doesn't know, or of another screen's, fails with {@code SESSION_NOT_FOUND};
 * a change of the session's own is notified with {@code AppNotifications.SESSION_CHANGED}.
 */
public final class AppMethods {

    /** The recently opened paths, newest first (ADR 0020). */
    public static final RpcMethod<GetHistoryParams, GetHistoryResult> GET_HISTORY =
            new RpcMethod<>("getHistory", GetHistoryParams.class, GetHistoryResult.class);

    /**
     * Puts a path first in the history and keeps it in the state folder, if there is one that can be
     * written (ADR 0122); answers the history as it is then. A path that can't be kept is left out,
     * and a failed write is no error: the history is a convenience.
     */
    public static final RpcMethod<AddHistoryParams, GetHistoryResult> ADD_HISTORY =
            new RpcMethod<>("addHistory", AddHistoryParams.class, GetHistoryResult.class);

    /**
     * The languages leia has, bundled and the user's (ADR 0155 §8), the user's and the system's files
     * that parsed, for a frontend that doesn't read the config folders, the files left out, and the
     * language saved last (§9). The folders are read anew on each call. Needs no index.
     */
    public static final RpcMethod<GetLanguagesParams, GetLanguagesResult> GET_LANGUAGES =
            new RpcMethod<>("getLanguages", GetLanguagesParams.class, GetLanguagesResult.class);

    /**
     * Saves the language, {@code language} in the user's config folder, which the TUI and the GUI
     * start with unless {@code --lang} or {@code LEIA_LANG} say otherwise (ADR 0155 §9); or, without a
     * code, deletes the user's, so that a system folder's, if there is one, holds again. Answers the
     * languages as they are then. A code that is no language's fails with {@code INVALID_PARAMS}; a
     * failed write is no error, and {@code saved} shows what is saved.
     */
    public static final RpcMethod<SetLanguageParams, GetLanguagesResult> SET_LANGUAGE =
            new RpcMethod<>("setLanguage", SetLanguageParams.class, GetLanguagesResult.class);

    /**
     * Whether leia looks for a newer release at start, as chosen once (ADR 0171), and the newer
     * release this run's check found, if any. Needs no index.
     */
    public static final RpcMethod<GetUpdateCheckParams, UpdateCheckResult> GET_UPDATE_CHECK =
            new RpcMethod<>("getUpdateCheck", GetUpdateCheckParams.class, UpdateCheckResult.class);

    /**
     * Saves whether leia looks for a newer release at start, {@code update-check} in the user's
     * config folder (ADR 0171); turned on, it looks now, once per run, and sends {@code updateFound}
     * if it finds one. A failed write is no error. Answers the choice as it is then.
     */
    public static final RpcMethod<SetUpdateCheckParams, UpdateCheckResult> SET_UPDATE_CHECK =
            new RpcMethod<>("setUpdateCheck", SetUpdateCheckParams.class, UpdateCheckResult.class);

    /**
     * Decodes the raw numbers of doc values and the bytes of points as the TUI shows them (ADR 0033,
     * ADR 0041), and finds the encoding that a document's stored values confirm, all in one call.
     * Needs no index. Fails with {@code INVALID_PARAMS} for a point that isn't hex, or a stored
     * value that isn't the number its type says.
     */
    public static final RpcMethod<FormatValuesParams, FormatValuesResult> FORMAT_VALUES =
            new RpcMethod<>("formatValues", FormatValuesParams.class, FormatValuesResult.class);

    /**
     * Starts a client's job that exports a document of the open index as JSON (ADR 0030): every
     * stored value whole, its term vectors where the index has them, and, if asked, the terms and
     * points it was indexed with, rebuilt by a backend job. The open index is the one that {@code
     * openIndex} through the same {@code AppBackend} opened. Fails with {@code NO_INDEX_OPEN}, {@code
     * NO_READER}, {@code DOC_NOT_FOUND}, {@code NOT_SUPPORTED} for rebuilt terms that the index's runtime can't rebuild,
     * {@code INVALID_PARAMS} for a file that isn't absolute, or {@code OUTPUT_NOT_WRITABLE} for a
     * file in an index directory, in a directory that doesn't exist, or that exists without {@code
     * overwrite}.
     */
    public static final RpcMethod<StartDocumentExportParams, JobStarted> START_DOCUMENT_EXPORT =
            new RpcMethod<>("startDocumentExport", StartDocumentExportParams.class, JobStarted.class);

    /**
     * The progress of a document export, and its outcome once it is done. The outcome is handed out
     * once: an export that failed answers with its error, such as that of the call that failed it or
     * {@code OUTPUT_NOT_WRITABLE}, and afterwards the job is gone ({@code JOB_NOT_FOUND}).
     */
    public static final RpcMethod<JobParams, GetDocumentExportResult> GET_DOCUMENT_EXPORT =
            new RpcMethod<>("getDocumentExport", JobParams.class, GetDocumentExportResult.class);

    /**
     * What an install of the runtimes would do (ADR 0080, ADR 0081, ADR 0133): for each runtime, the
     * Lucene jars to download and those that are there and match, which it hashes; the unused files
     * of {@code runtimes/}; and the mirrors in order. Writes and downloads nothing, and needs no
     * index. Fails with {@code INVALID_PARAMS} for a folder that is no runtime of this leia, or {@code
     * CANNOT_INSTALL} if leia doesn't run from {@code leia.jar}, or there is no runtimes folder to
     * write.
     */
    public static final RpcMethod<PlanRuntimesParams, PlanRuntimesResult> PLAN_RUNTIMES =
            new RpcMethod<>("planRuntimes", PlanRuntimesParams.class, PlanRuntimesResult.class);

    /**
     * Starts a client's job that installs runtimes into {@code runtimes/} (ADR 0080, ADR 0124, ADR
     * 0133): leia's own jars from {@code leia.jar}, the Lucene jars from a local cache or a mirror,
     * each checked against its list. After a failed download it waits for {@code answerInstall}. It
     * never writes a runtime that is loaded; the server's {@code loadRuntimes} loads what it
     * installed. Fails as {@code planRuntimes} does, or with {@code INVALID_PARAMS} for a chosen
     * folder that isn't among {@code runtimes}.
     */
    public static final RpcMethod<StartInstallParams, JobStarted> START_INSTALL =
            new RpcMethod<>("startInstall", StartInstallParams.class, JobStarted.class);

    /**
     * The progress of an install, its question while it waits for an answer, and its outcome once it
     * is done. The outcome is handed out once; afterwards the job is gone ({@code JOB_NOT_FOUND}), as
     * it is once {@code cancelJob} stopped it: the jar that downloads stops at its next buffer, and
     * the runtimes not done are left as they were.
     */
    public static final RpcMethod<JobParams, GetInstallResult> GET_INSTALL =
            new RpcMethod<>("getInstall", JobParams.class, GetInstallResult.class);

    /**
     * Answers the question of an install that waits after a failed download (ADR 0124). A mirror
     * retried is the install's first from then on. Fails with {@code JOB_NOT_FOUND}, or {@code
     * INVALID_PARAMS} if the install doesn't wait for an answer, or for a retry without a mirror, or
     * with one that isn't an {@code https} URL.
     */
    public static final RpcMethod<AnswerInstallParams, AnswerInstallResult> ANSWER_INSTALL =
            new RpcMethod<>("answerInstall", AnswerInstallParams.class, AnswerInstallResult.class);

    /**
     * Makes a mirror the first that installs try from now on, and saves it in the config folder for
     * next time (ADR 0124). Fails with {@code INVALID_PARAMS} for a URL that isn't {@code https},
     * or {@code CANNOT_INSTALL} as {@code planRuntimes} does.
     */
    public static final RpcMethod<UseMirrorParams, UseMirrorResult> USE_MIRROR =
            new RpcMethod<>("useMirror", UseMirrorParams.class, UseMirrorResult.class);

    /**
     * Starts the overview's screen session over the open index (ADR 0019, ADR 0140), and answers its
     * first view. Fails with {@code NO_INDEX_OPEN}, {@code NO_READER}, {@code INVALID_PARAMS} for a
     * top N out of range, or as {@code getIndexStats} does.
     */
    public static final RpcMethod<StartOverviewParams, OverviewView> START_OVERVIEW =
            new RpcMethod<>("startOverview", StartOverviewParams.class, OverviewView.class);

    /** The overview's view now, which the frontend fetches after a {@code sessionChanged}. */
    public static final RpcMethod<SessionParams, OverviewView> GET_OVERVIEW =
            new RpcMethod<>("getOverview", SessionParams.class, OverviewView.class);

    /** Selects a row of the overview's fields, or the nearest there is. */
    public static final RpcMethod<OverviewRowParams, OverviewView> SELECT_OVERVIEW_FIELD =
            new RpcMethod<>("selectOverviewField", OverviewRowParams.class, OverviewView.class);

    /** Selects a top term of the selected field, or the nearest there is; nothing before its scan is done. */
    public static final RpcMethod<OverviewRowParams, OverviewView> SELECT_OVERVIEW_TERM =
            new RpcMethod<>("selectOverviewTerm", OverviewRowParams.class, OverviewView.class);

    /**
     * Scans the terms of fields, one at a time, the others queued: counts them and finds the top N.
     * A field that needs no scan is left out. Fails with {@code FIELD_NOT_FOUND}, or {@code
     * NOT_SUPPORTED} for an index whose runtime can't find top terms.
     */
    public static final RpcMethod<OverviewScanParams, OverviewView> SCAN_OVERVIEW_FIELDS =
            new RpcMethod<>("scanOverviewFields", OverviewScanParams.class, OverviewView.class);

    /**
     * Scans the stored fields of every document, unless they are being scanned (ADR 0113). Fails with
     * {@code NOT_SUPPORTED} for an index whose runtime can't.
     */
    public static final RpcMethod<SessionParams, OverviewView> SCAN_OVERVIEW_STORED_FIELDS =
            new RpcMethod<>("scanOverviewStoredFields", SessionParams.class, OverviewView.class);

    /**
     * Shows as many top terms, and scans for as many from now on. Fails with {@code INVALID_PARAMS}
     * for a top N out of range.
     */
    public static final RpcMethod<OverviewTopNParams, OverviewView> SET_OVERVIEW_TOP_N =
            new RpcMethod<>("setOverviewTopN", OverviewTopNParams.class, OverviewView.class);

    /** Sorts the overview's fields. */
    public static final RpcMethod<OverviewSortParams, OverviewView> SORT_OVERVIEW =
            new RpcMethod<>("sortOverview", OverviewSortParams.class, OverviewView.class);

    /**
     * Stops the overview's term scan that runs and forgets the queued ones, or, if none runs, stops
     * the scan of the stored fields.
     */
    public static final RpcMethod<SessionParams, OverviewView> CANCEL_OVERVIEW =
            new RpcMethod<>("cancelOverview", SessionParams.class, OverviewView.class);

    /**
     * Starts the terms screen's session over the open index (ADR 0007, ADR 0140, ADR 0141), and answers
     * its first view; the first page of the first field's terms, or its tree or graphs, is fetched
     * then. Fails with {@code NO_INDEX_OPEN}, {@code NO_READER}, {@code INVALID_PARAMS} for a window
     * out of range, or as {@code getIndexStats} does.
     */
    public static final RpcMethod<StartTermsParams, TermsView> START_TERMS_SCREEN =
            new RpcMethod<>("startTermsScreen", StartTermsParams.class, TermsView.class);

    /** The terms screen's view now, which the frontend fetches after a {@code sessionChanged}. */
    public static final RpcMethod<SessionParams, TermsView> GET_TERMS_SCREEN =
            new RpcMethod<>("getTermsScreen", SessionParams.class, TermsView.class);

    /**
     * Selects a row of a column of the terms screen, or the nearest there is, and fetches what that
     * needs: a field's terms, tree or graphs, a term's postings, or the next page once the selection
     * is on the last row.
     */
    public static final RpcMethod<TermsRowParams, TermsView> SELECT_TERMS_ROW =
            new RpcMethod<>("selectTermsRow", TermsRowParams.class, TermsView.class);

    /** Moves the terms screen's focus to a column. */
    public static final RpcMethod<TermsFocusParams, TermsView> FOCUS_TERMS =
            new RpcMethod<>("focusTerms", TermsFocusParams.class, TermsView.class);

    /**
     * Opens the selected row of the focused column, as the view's {@code open} says: expands or
     * collapses a cell, shows a leaf's points, expands or collapses a segment or level of the graphs,
     * fetches a level's next nodes, shows a node's neighbours, or walks on to the selected neighbour.
     * Fails with {@code NOT_SUPPORTED} on the graphs of an index whose runtime can't read them.
     */
    public static final RpcMethod<SessionParams, TermsView> OPEN_TERMS_ROW =
            new RpcMethod<>("openTermsRow", SessionParams.class, TermsView.class);

    /**
     * Walks back to the node the walk on the graphs came from (ADR 0085). Fails with {@code
     * NOT_SUPPORTED} for an index whose runtime can't read the graphs.
     */
    public static final RpcMethod<SessionParams, TermsView> WALK_BACK_TERMS =
            new RpcMethod<>("walkBackTerms", SessionParams.class, TermsView.class);

    /** Shows the selected field's terms from a term on, or from the first one for an empty text. */
    public static final RpcMethod<TermsSeekParams, TermsView> SEEK_TERMS =
            new RpcMethod<>("seekTerms", TermsSeekParams.class, TermsView.class);

    /**
     * Reads the postings through the filter of the documents screen, or without one (ADR 0032), and
     * shows all of them marked or only those in the filter. Fails with {@code NOT_SUPPORTED} for
     * only those in a filter, for an index whose runtime can't filter.
     */
    public static final RpcMethod<TermsFilterParams, TermsView> FILTER_TERMS =
            new RpcMethod<>("filterTerms", TermsFilterParams.class, TermsView.class);

    /**
     * Shows a field's row, as another screen asks for (ADR 0052): its terms, from a term on with the
     * focus on the term's postings, its BKD tree or its HNSW graphs. Fails with {@code
     * FIELD_NOT_FOUND} if the screen has no such row.
     */
    public static final RpcMethod<TermsShowParams, TermsView> SHOW_TERMS_FIELD =
            new RpcMethod<>("showTermsField", TermsShowParams.class, TermsView.class);

    /**
     * Shows the HNSW graphs of a vector field with the neighbours of a document's node (ADR 0085).
     * Fails with {@code FIELD_NOT_FOUND} if the screen has no graphs of the field, or {@code
     * NOT_SUPPORTED} for an index whose runtime can't read them.
     */
    public static final RpcMethod<TermsNodeParams, TermsView> SHOW_TERMS_NODE =
            new RpcMethod<>("showTermsNode", TermsNodeParams.class, TermsView.class);

    /**
     * Steps to the previous or next posting of the selected term, as the documents screen's {@code [}
     * and {@code ]} do. If the next posting isn't fetched yet, the view is {@code stepping} until its
     * page is in; its {@code hit} is then the posting stepped to.
     */
    public static final RpcMethod<TermsStepParams, TermsView> STEP_TERMS_POSTING =
            new RpcMethod<>("stepTermsPosting", TermsStepParams.class, TermsView.class);

    /**
     * Counts the doc values of the selected doc values row's field (ADR 0167), as a job that the
     * session polls; the view's {@code docValues.stats} follows it. Nothing for another row, or while
     * a count of the field runs.
     */
    public static final RpcMethod<SessionParams, TermsView> COUNT_TERMS_DOC_VALUES =
            new RpcMethod<>("countTermsDocValues", SessionParams.class, TermsView.class);

    /**
     * Compares the doc values of the selected doc values row's sorted field with its terms (ADR 0167),
     * as a job that the session polls; the view's {@code docValues.comparison} follows it. Nothing for
     * another row, a field that isn't sorted, or while a comparison of the field runs.
     */
    public static final RpcMethod<SessionParams, TermsView> COMPARE_TERMS_DOC_VALUES =
            new RpcMethod<>("compareTermsDocValues", SessionParams.class, TermsView.class);

    /** Cancels the count and the comparison that run for the selected doc values row's field (ADR 0167). */
    public static final RpcMethod<SessionParams, TermsView> CANCEL_TERMS_DOC_VALUES =
            new RpcMethod<>("cancelTermsDocValues", SessionParams.class, TermsView.class);

    /** Shows the numbers of the doc values rows in a format (ADR 0167), as DO-3 does. */
    public static final RpcMethod<TermsNumberParams, TermsView> NUMBER_TERMS_DOC_VALUES =
            new RpcMethod<>("numberTermsDocValues", TermsNumberParams.class, TermsView.class);

    /**
     * Keeps where the terms screen is under the frontend's id, for {@code restoreTerms} to come back
     * to (ADR 0053, ADR 0141); the last 64 are kept, until the index is reopened.
     */
    public static final RpcMethod<TermsMarkParams, TermsView> MARK_TERMS =
            new RpcMethod<>("markTerms", TermsMarkParams.class, TermsView.class);

    /**
     * Shows the terms screen as {@code markTerms} kept it, and fetches what is still missing; an
     * unknown mark changes nothing.
     */
    public static final RpcMethod<TermsMarkParams, TermsView> RESTORE_TERMS =
            new RpcMethod<>("restoreTerms", TermsMarkParams.class, TermsView.class);

    /**
     * The frontend scrolled a column of the terms screen to show its rows up to a row (ADR 0153): the
     * column's window is around that row until its selection moves, and the next page of terms or
     * postings comes once the last one fetched is shown. The selection stays.
     */
    public static final RpcMethod<TermsScrollParams, TermsView> SCROLL_TERMS =
            new RpcMethod<>("scrollTerms", TermsScrollParams.class, TermsView.class);

    /**
     * Sorts a column's list of the terms screen by one of its columns, or back to its own order (ADR
     * 0170): a list that isn't loaded whole loads first, a page at a time, as its {@code sort}'s {@code
     * sorting} says; past {@code ListOrders.MAX_ROWS} rows it refuses, and keeps its order. The
     * selection stays on its row, and a seek, another field or another list goes back to the own order.
     * Fails with {@code INVALID_PARAMS} for a column the list doesn't show.
     */
    public static final RpcMethod<TermsOrderParams, TermsView> ORDER_TERMS =
            new RpcMethod<>("orderTerms", TermsOrderParams.class, TermsView.class);

    /**
     * Starts the documents screen of the open index (ADR 0140, ADR 0142), and answers its first view,
     * which fetches its first document. Fails with {@code NO_INDEX_OPEN}, {@code NO_READER}, or {@code
     * INVALID_PARAMS} for a document out of range.
     */
    public static final RpcMethod<StartDocumentsParams, DocumentsView> START_DOCUMENTS_SCREEN =
            new RpcMethod<>("startDocumentsScreen", StartDocumentsParams.class, DocumentsView.class);

    /** The documents screen's view now. */
    public static final RpcMethod<SessionParams, DocumentsView> GET_DOCUMENTS_SCREEN =
            new RpcMethod<>("getDocumentsScreen", SessionParams.class, DocumentsView.class);

    /**
     * Shows a document, anywhere: one outside the pinned segment unpins it; with a filter, its
     * nearest match. Fails with {@code INVALID_PARAMS} for a document out of range.
     */
    public static final RpcMethod<DocumentsDocParams, DocumentsView> SHOW_DOCUMENT =
            new RpcMethod<>("showDocument", DocumentsDocParams.class, DocumentsView.class);

    /**
     * Shows the previous or next document: through the filter's matches if there is one (ADR 0031),
     * within the pinned segment if one is (ADR 0051), else through every document. A step asked for
     * while the one before still looks for its match goes on from that match.
     */
    public static final RpcMethod<DocumentsStepParams, DocumentsView> STEP_DOCUMENT =
            new RpcMethod<>("stepDocument", DocumentsStepParams.class, DocumentsView.class);

    /** Shows the first document, or match, of the previous or next segment; the pin moves along (ADR 0051). */
    public static final RpcMethod<DocumentsStepParams, DocumentsView> STEP_DOCUMENTS_SEGMENT =
            new RpcMethod<>("stepDocumentsSegment", DocumentsStepParams.class, DocumentsView.class);

    /** Pins the document's segment, so that {@code stepDocument} stays in it, or unpins it (ADR 0051). */
    public static final RpcMethod<DocumentsPinParams, DocumentsView> PIN_DOCUMENTS_SEGMENT =
            new RpcMethod<>("pinDocumentsSegment", DocumentsPinParams.class, DocumentsView.class);

    /**
     * Shows the first document of a segment of the open reader, pinned, as the commits screen asks
     * (ADR 0051). Fails with {@code INVALID_PARAMS} for a segment the open reader doesn't have.
     */
    public static final RpcMethod<DocumentsSegmentParams, DocumentsView> SHOW_DOCUMENTS_SEGMENT =
            new RpcMethod<>("showDocumentsSegment", DocumentsSegmentParams.class, DocumentsView.class);

    /** Selects a row of the documents screen, or the nearest there is. */
    public static final RpcMethod<DocumentsRowParams, DocumentsView> SELECT_DOCUMENTS_ROW =
            new RpcMethod<>("selectDocumentsRow", DocumentsRowParams.class, DocumentsView.class);

    /** Selects the row of a field by its name; the view's {@code seek} says what it found. */
    public static final RpcMethod<DocumentsSeekParams, DocumentsView> SEEK_DOCUMENTS_FIELD =
            new RpcMethod<>("seekDocumentsField", DocumentsSeekParams.class, DocumentsView.class);

    /** Sorts the rows, leaves out the empty ones or shows them, and chooses how doc values' numbers are read. */
    public static final RpcMethod<DocumentsArrangeParams, DocumentsView> ARRANGE_DOCUMENTS =
            new RpcMethod<>("arrangeDocuments", DocumentsArrangeParams.class, DocumentsView.class);

    /**
     * Fetches the selected field's term vector, unless it has none or it is in. Fails with {@code
     * NOT_SUPPORTED} if the index's runtime can't read term vectors.
     */
    public static final RpcMethod<SessionParams, DocumentsView> OPEN_DOCUMENTS_ROW =
            new RpcMethod<>("openDocumentsRow", SessionParams.class, DocumentsView.class);

    /**
     * Rebuilds the terms and points the selected field was indexed with, as a job of the session's
     * (ADR 0029); a rebuild of another field stops. Fails with {@code NOT_SUPPORTED} if the index's
     * runtime can't.
     */
    public static final RpcMethod<SessionParams, DocumentsView> REBUILD_DOCUMENTS_FIELD =
            new RpcMethod<>("rebuildDocumentsField", SessionParams.class, DocumentsView.class);

    /** Stops the rebuild that runs, or else the build of the filter. */
    public static final RpcMethod<SessionParams, DocumentsView> CANCEL_DOCUMENTS =
            new RpcMethod<>("cancelDocuments", SessionParams.class, DocumentsView.class);

    /**
     * Builds a filter (ADR 0031) as a job of the session's, which replaces the one before; once it is
     * built, shows its match at the start document. The view's {@code filter} carries the id that the
     * terms screen's {@code filterTerms} marks the postings with (ADR 0032). Fails with {@code
     * NOT_SUPPORTED} if the index's runtime can't filter.
     */
    public static final RpcMethod<DocumentsFilterParams, DocumentsView> FILTER_DOCUMENTS =
            new RpcMethod<>("filterDocuments", DocumentsFilterParams.class, DocumentsView.class);

    /** Forgets the filter, and releases it on the server. */
    public static final RpcMethod<SessionParams, DocumentsView> CLEAR_DOCUMENTS_FILTER =
            new RpcMethod<>("clearDocumentsFilter", SessionParams.class, DocumentsView.class);

    /**
     * Shows the document of a posting of the terms screen, with its field selected and where its
     * term occurs in it; the view's {@code walk} is then {@code TERM_DOCS}.
     */
    public static final RpcMethod<DocumentsHitParams, DocumentsView> SHOW_DOCUMENTS_HIT =
            new RpcMethod<>("showDocumentsHit", DocumentsHitParams.class, DocumentsView.class);

    /** Shows a document that a point or vector of the terms screen points at, with its field selected. */
    public static final RpcMethod<DocumentsPointParams, DocumentsView> SHOW_DOCUMENTS_POINT =
            new RpcMethod<>("showDocumentsPoint", DocumentsPointParams.class, DocumentsView.class);

    /**
     * Shows a hit of the search screen, and finds the search's matches in it as a job of the
     * session's (ADR 0043); the view's {@code walk} is then {@code SEARCH_HITS}.
     */
    public static final RpcMethod<DocumentsSearchHitParams, DocumentsView> SHOW_DOCUMENTS_SEARCH_HIT =
            new RpcMethod<>("showDocumentsSearchHit", DocumentsSearchHitParams.class, DocumentsView.class);

    /**
     * Shows a hit of the search screen, as {@code showDocumentsSearchHit} does, with a stored value
     * to view with its matches marked: the view's {@code valueToOpen} carries it once the document is
     * shown (ADR 0142).
     */
    public static final RpcMethod<DocumentsViewMatchesParams, DocumentsView> VIEW_DOCUMENTS_MATCHES =
            new RpcMethod<>("viewDocumentsMatches", DocumentsViewMatchesParams.class, DocumentsView.class);

    /** Keeps where the documents screen is under a mark that the frontend chooses (ADR 0053, ADR 0141). */
    public static final RpcMethod<DocumentsMarkParams, DocumentsView> MARK_DOCUMENTS =
            new RpcMethod<>("markDocuments", DocumentsMarkParams.class, DocumentsView.class);

    /**
     * Shows the documents screen as {@code markDocuments} kept it, and fetches its document again if
     * another is shown; an unknown mark changes nothing.
     */
    public static final RpcMethod<DocumentsMarkParams, DocumentsView> RESTORE_DOCUMENTS =
            new RpcMethod<>("restoreDocuments", DocumentsMarkParams.class, DocumentsView.class);

    /**
     * Starts the search screen of the open index (ADR 0140, ADR 0143), and answers its first view. Fails
     * with {@code NO_INDEX_OPEN}, {@code NO_READER}, or {@code INVALID_PARAMS} for a window out of range.
     */
    public static final RpcMethod<StartSearchScreenParams, SearchView> START_SEARCH_SCREEN =
            new RpcMethod<>("startSearchScreen", StartSearchScreenParams.class, SearchView.class);

    /**
     * The search screen's view now.
     */
    public static final RpcMethod<SessionParams, SearchView> GET_SEARCH_SCREEN =
            new RpcMethod<>("getSearchScreen", SessionParams.class, SearchView.class);

    /**
     * Searches for the query line, or scans the stored values for it in the regex mode, and stops what the
     * search before runs; a blank line, or one that is no query in its mode, searches nothing. A doc
     * values or KNN line that doesn't read shows why in the view's {@code lineError}.
     */
    public static final RpcMethod<SearchSubmitParams, SearchView> SUBMIT_SEARCH =
            new RpcMethod<>("submitSearch", SearchSubmitParams.class, SearchView.class);

    /**
     * Switches the mode, and searches again if the line is a query in it; into or out of the regex mode,
     * nothing runs by itself. Fails with {@code NOT_SUPPORTED} for a mode the index lacks the features for.
     */
    public static final RpcMethod<SearchModeParams, SearchView> SET_SEARCH_MODE =
            new RpcMethod<>("setSearchMode", SearchModeParams.class, SearchView.class);

    /**
     * Chooses the field of the mode shown, and searches again. Fails with {@code FIELD_NOT_FOUND} for a
     * field the mode can't search.
     */
    public static final RpcMethod<SearchFieldParams, SearchView> SET_SEARCH_FIELD =
            new RpcMethod<>("setSearchField", SearchFieldParams.class, SearchView.class);

    /**
     * Sets the toggles of the search screen, and searches again if one changed. Fails with {@code
     * NOT_SUPPORTED} for highlights if the index's runtime can't highlight.
     */
    public static final RpcMethod<SearchOptionsParams, SearchView> SET_SEARCH_OPTIONS =
            new RpcMethod<>("setSearchOptions", SearchOptionsParams.class, SearchView.class);

    /**
     * Sets the query parser's options, and searches again if they changed. Fails with {@code
     * INVALID_PARAMS} for point fields other than the view's.
     */
    public static final RpcMethod<SearchParserParams, SearchView> SET_SEARCH_PARSER =
            new RpcMethod<>("setSearchParser", SearchParserParams.class, SearchView.class);

    /**
     * Sets the similarity and the sort, and searches again if they changed. Fails with {@code
     * NOT_SUPPORTED} if the index's runtime can't score, {@code FIELD_NOT_FOUND} for a field that can't
     * sort, and {@code INVALID_PARAMS} for more than two levels.
     */
    public static final RpcMethod<SearchScoringParams, SearchView> SET_SEARCH_SCORING =
            new RpcMethod<>("setSearchScoring", SearchScoringParams.class, SearchView.class);

    /**
     * Reverses the first sort level, or without one sorts by score with the worst hits first, and searches
     * again. Fails with {@code NOT_SUPPORTED} if the index's runtime can't score.
     */
    public static final RpcMethod<SessionParams, SearchView> REVERSE_SEARCH_SORT =
            new RpcMethod<>("reverseSearchSort", SessionParams.class, SearchView.class);

    /**
     * Sets the More-Like-This settings, and searches again if they changed. Fails with {@code
     * FIELD_NOT_FOUND} for a field it can't take terms from.
     */
    public static final RpcMethod<SearchLikeParams, SearchView> SET_SEARCH_LIKE =
            new RpcMethod<>("setSearchLike", SearchLikeParams.class, SearchView.class);

    /**
     * Chooses the stored fields the hits show, and searches again if they changed. Fails with {@code
     * FIELD_NOT_FOUND} for a field the hits can't show.
     */
    public static final RpcMethod<SearchHitFieldsParams, SearchView> SET_SEARCH_HIT_FIELDS =
            new RpcMethod<>("setSearchHitFields", SearchHitFieldsParams.class, SearchView.class);

    /**
     * Offers only the fields that documents store values in as the fields per hit (ADR 0113), each shown as
     * it was.
     */
    public static final RpcMethod<SearchStoredFieldsParams, SearchView> SET_SEARCH_STORED_FIELDS =
            new RpcMethod<>("setSearchStoredFields", SearchStoredFieldsParams.class, SearchView.class);

    /**
     * Selects a row of a list, or the nearest there is; on the last hit, fetches the next page if more may
     * follow.
     */
    public static final RpcMethod<SearchRowParams, SearchView> SELECT_SEARCH_ROW =
            new RpcMethod<>("selectSearchRow", SearchRowParams.class, SearchView.class);

    /**
     * Opens the selection: hands a hit's or a missed document to the documents screen, or searches for the
     * nearest of a recall check's target. Fails with {@code NOT_SUPPORTED} if the index's runtime can't
     * read documents.
     */
    public static final RpcMethod<SessionParams, SearchView> OPEN_SEARCH_ROW =
            new RpcMethod<>("openSearchRow", SessionParams.class, SearchView.class);

    /**
     * Selects the previous or next hit, or the regex scan's hit in another document, and hands its document
     * to the documents screen, for its {@code [} and {@code ]}; past the last hit, once the next page is in.
     */
    public static final RpcMethod<SearchStepParams, SearchView> STEP_SEARCH_HIT =
            new RpcMethod<>("stepSearchHit", SearchStepParams.class, SearchView.class);

    /**
     * Explains the selected hit for the search shown, as a job of the session's, unless it is explained
     * already. Fails with {@code NOT_SUPPORTED} if the index's runtime can't explain.
     */
    public static final RpcMethod<SessionParams, SearchView> EXPLAIN_SEARCH_HIT =
            new RpcMethod<>("explainSearchHit", SessionParams.class, SearchView.class);

    /**
     * Explains any document for the search shown, a hit or not (SE-10), as a job of the session's, unless
     * it is explained already; shown while the search stands and the selection stays where it is, and
     * nothing without a search or in the regex mode. Fails with {@code NOT_SUPPORTED} if the index's
     * runtime can't explain, and {@code INVALID_PARAMS} for a document out of range.
     */
    public static final RpcMethod<SearchDocParams, SearchView> EXPLAIN_SEARCH_DOCUMENT =
            new RpcMethod<>("explainSearchDocument", SearchDocParams.class, SearchView.class);

    /**
     * Pins the shown explanation for comparison once it is in (ADR 0161), or unpins if it is the pinned
     * one or there is none to pin. The pin goes with another search and with the index.
     */
    public static final RpcMethod<SessionParams, SearchView> PIN_SEARCH_EXPLAIN =
            new RpcMethod<>("pinSearchExplain", SessionParams.class, SearchView.class);

    /** Unpins the pinned explanation (ADR 0161). */
    public static final RpcMethod<SessionParams, SearchView> UNPIN_SEARCH_EXPLAIN =
            new RpcMethod<>("unpinSearchExplain", SessionParams.class, SearchView.class);

    /**
     * Finds every match in the value of the selected hit's first passage as a job of the session's, then
     * hands the value to the documents screen (ADR 0042); in the regex mode, the scan's hit at once. Fails
     * with {@code NOT_SUPPORTED} if the index's runtime can't highlight.
     */
    public static final RpcMethod<SessionParams, SearchView> VIEW_SEARCH_HIT =
            new RpcMethod<>("viewSearchHit", SessionParams.class, SearchView.class);

    /**
     * Checks the recall of the KNN mode's approximate search as a job of the session's (ADR 0086): for the
     * line's target, or with a blank line for a sample of documents. Fails with {@code NOT_SUPPORTED}
     * outside the KNN mode.
     */
    public static final RpcMethod<SessionParams, SearchView> CHECK_SEARCH_RECALL =
            new RpcMethod<>("checkSearchRecall", SessionParams.class, SearchView.class);

    /**
     * Hands the documents that match, or whose stored values the regex is found in, to the documents
     * screen as a filter (ADR 0031, ADR 0032). Fails with {@code NOT_SUPPORTED} if the index's runtime
     * can't filter.
     */
    public static final RpcMethod<SearchFilterParams, SearchView> FILTER_SEARCH_DOCUMENTS =
            new RpcMethod<>("filterSearchDocuments", SearchFilterParams.class, SearchView.class);

    /**
     * Stops what runs: a first page not in yet shows as stopped, a regex scan keeps the hits it has.
     */
    public static final RpcMethod<SessionParams, SearchView> CANCEL_SEARCH =
            new RpcMethod<>("cancelSearch", SessionParams.class, SearchView.class);

    /**
     * Searches for exactly a term of a field, as the overview's top terms ask. Fails with {@code
     * FIELD_NOT_FOUND} for a field without postings.
     */
    public static final RpcMethod<SearchTermParams, SearchView> SEARCH_TERM =
            new RpcMethod<>("searchTerm", SearchTermParams.class, SearchView.class);

    /**
     * Searches for documents like a document, as the documents screen asks. Fails with {@code NOT_SUPPORTED}
     * if the index's runtime has no More-Like-This, and {@code INVALID_PARAMS} for a document out of range.
     */
    public static final RpcMethod<SearchDocParams, SearchView> SEARCH_LIKE =
            new RpcMethod<>("searchLike", SearchDocParams.class, SearchView.class);

    /**
     * Searches a field's doc values for values, as the documents screen asks (ADR 0033). Fails with {@code
     * NOT_SUPPORTED} if the index's runtime can't, and {@code FIELD_NOT_FOUND} for a field without doc values.
     */
    public static final RpcMethod<SearchDocValuesParams, SearchView> SEARCH_DOC_VALUES =
            new RpcMethod<>("searchDocValues", SearchDocValuesParams.class, SearchView.class);

    /**
     * Searches for the documents whose vectors are nearest to a document's (ADR 0040), as the documents
     * screen asks, with the k, exactness and filter set before. Fails with {@code NOT_SUPPORTED} if the
     * index's runtime can't, {@code FIELD_NOT_FOUND} for a field without vectors, and {@code
     * INVALID_PARAMS} for a document out of range.
     */
    public static final RpcMethod<SearchNearestParams, SearchView> SEARCH_NEAREST =
            new RpcMethod<>("searchNearest", SearchNearestParams.class, SearchView.class);

    /**
     * Keeps where the search screen is under a mark that the frontend chooses (ADR 0054, ADR 0141); the
     * last 64 are kept, until the index is reopened.
     */
    public static final RpcMethod<SearchMarkParams, SearchView> MARK_SEARCH =
            new RpcMethod<>("markSearch", SearchMarkParams.class, SearchView.class);

    /**
     * Shows the search screen as {@code markSearch} kept it, and stops the jobs of a newer search; an
     * unknown mark changes nothing.
     */
    public static final RpcMethod<SearchMarkParams, SearchView> RESTORE_SEARCH =
            new RpcMethod<>("restoreSearch", SearchMarkParams.class, SearchView.class);

    /**
     * The frontend scrolled a list of the search screen to show its rows up to a row (ADR 0153): the
     * list's window is around that row until its selection moves, and the next page of hits comes once
     * the last one fetched is shown. The selection stays.
     */
    public static final RpcMethod<SearchScrollParams, SearchView> SCROLL_SEARCH =
            new RpcMethod<>("scrollSearch", SearchScrollParams.class, SearchView.class);

    /**
     * Sorts a list of the search screen by one of its columns, or back to its own order (ADR 0170): the
     * hits load whole first, a page at a time, as far as the search fetches them, as the list's {@code
     * sort}'s {@code sorting} says; the regex scan's hits sort again as they come. The selection stays
     * on its row, and another search goes back to the own order. Apart from the search's own sort
     * (SE-3), which Lucene does. Fails with {@code INVALID_PARAMS} for a column the list doesn't show.
     */
    public static final RpcMethod<SearchOrderParams, SearchView> ORDER_SEARCH =
            new RpcMethod<>("orderSearch", SearchOrderParams.class, SearchView.class);

    /**
     * Starts the analysis screen (ADR 0140, ADR 0144), and answers its first view; it fetches the
     * components. It needs no index, and outlives the open index: another index, or none, gives it
     * other fields. Fails with {@code INVALID_PARAMS} for a window out of range.
     */
    public static final RpcMethod<StartAnalysisScreenParams, AnalysisView> START_ANALYSIS_SCREEN =
            new RpcMethod<>("startAnalysisScreen", StartAnalysisScreenParams.class, AnalysisView.class);

    /**
     * The analysis screen's view now.
     */
    public static final RpcMethod<SessionParams, AnalysisView> GET_ANALYSIS_SCREEN =
            new RpcMethod<>("getAnalysisScreen", SessionParams.class, AnalysisView.class);

    /**
     * Analyzes a text for the shown field; its analysis comes with a {@code sessionChanged}. A text longer
     * than the server takes shows why in the view's {@code error}.
     */
    public static final RpcMethod<AnalysisSubmitParams, AnalysisView> SUBMIT_ANALYSIS =
            new RpcMethod<>("submitAnalysis", AnalysisSubmitParams.class, AnalysisView.class);

    /**
     * Analyzes a value from elsewhere, such as a document's stored value, for its field if that is an
     * indexed field of the open index, which becomes the shown one, else for the shown field; a value
     * longer than the server takes is cut to its start, and the view's {@code origin} says so.
     */
    public static final RpcMethod<AnalysisValueParams, AnalysisView> ANALYZE_ANALYSIS_VALUE =
            new RpcMethod<>("analyzeAnalysisValue", AnalysisValueParams.class, AnalysisView.class);

    /**
     * Analyzes the text again, if there is an analysis or an error shown.
     */
    public static final RpcMethod<SessionParams, AnalysisView> REPEAT_ANALYSIS =
            new RpcMethod<>("repeatAnalysis", SessionParams.class, AnalysisView.class);

    /**
     * Analyzes the text for a field of the open index, with its analyzer, or with the default analyzer
     * for none; then analyzes again. Fails with {@code FIELD_NOT_FOUND} for a field that isn't indexed.
     */
    public static final RpcMethod<AnalysisFieldParams, AnalysisView> SET_ANALYSIS_FIELD =
            new RpcMethod<>("setAnalysisField", AnalysisFieldParams.class, AnalysisView.class);

    /**
     * Analyzes the text with an analyzer for the shown field, which becomes its analyzer, and the search
     * screen's, once the server took it; the view's {@code tried} says how it went (ADR 0144 §4).
     */
    public static final RpcMethod<AnalysisAnalyzerParams, AnalysisView> TRY_ANALYSIS_ANALYZER =
            new RpcMethod<>("tryAnalysisAnalyzer", AnalysisAnalyzerParams.class, AnalysisView.class);

    /**
     * Drops the shown field's own analyzer, which then has the default one, and analyzes again; nothing for
     * a field without one.
     */
    public static final RpcMethod<SessionParams, AnalysisView> DROP_ANALYSIS_FIELD_ANALYZER =
            new RpcMethod<>("dropAnalysisFieldAnalyzer", SessionParams.class, AnalysisView.class);

    /**
     * Selects a step of the analysis shown, or the nearest there is.
     */
    public static final RpcMethod<AnalysisRowParams, AnalysisView> SELECT_ANALYSIS_STEP =
            new RpcMethod<>("selectAnalysisStep", AnalysisRowParams.class, AnalysisView.class);

    /**
     * Selects a token of the selected step, or the nearest there is.
     */
    public static final RpcMethod<AnalysisRowParams, AnalysisView> SELECT_ANALYSIS_TOKEN =
            new RpcMethod<>("selectAnalysisToken", AnalysisRowParams.class, AnalysisView.class);

    /**
     * The frontend scrolled the tokens to show them up to a token (ADR 0153): their window is around that
     * token until the selection moves, or the list is another. The selection stays.
     */
    public static final RpcMethod<AnalysisScrollParams, AnalysisView> SCROLL_ANALYSIS =
            new RpcMethod<>("scrollAnalysis", AnalysisScrollParams.class, AnalysisView.class);

    /**
     * Sorts the analysis's tokens by one of their columns, or back to their own order (ADR 0170), each
     * step's alike; they come whole. The selection stays on its token. Fails with {@code
     * INVALID_PARAMS} for a column the tokens don't show.
     */
    public static final RpcMethod<AnalysisOrderParams, AnalysisView> ORDER_ANALYSIS =
            new RpcMethod<>("orderAnalysis", AnalysisOrderParams.class, AnalysisView.class);

    /**
     * Starts the search for auto stop words of the index's fields (ADR 0039), unless it runs; the words it
     * finds become the analysis's, and the text is analyzed again. Fails with {@code NOT_SUPPORTED}
     * without an index or for one that can't, {@code FIELD_NOT_FOUND} for a field that isn't indexed, and
     * {@code INVALID_PARAMS} unless exactly one threshold is given.
     */
    public static final RpcMethod<AnalysisStopWordsParams, AnalysisView> START_ANALYSIS_STOP_WORDS =
            new RpcMethod<>("startAnalysisStopWords", AnalysisStopWordsParams.class, AnalysisView.class);

    /**
     * Stops the search for auto stop words.
     */
    public static final RpcMethod<SessionParams, AnalysisView> STOP_ANALYSIS_STOP_WORDS =
            new RpcMethod<>("stopAnalysisStopWords", SessionParams.class, AnalysisView.class);

    /**
     * Drops the auto stop words, unless a search for them runs, and analyzes again.
     */
    public static final RpcMethod<SessionParams, AnalysisView> CLEAR_ANALYSIS_STOP_WORDS =
            new RpcMethod<>("clearAnalysisStopWords", SessionParams.class, AnalysisView.class);

    /**
     * Starts the commits screen of the open index (ADR 0140, ADR 0145), and answers its first view; it
     * fetches the commits of the first index directory. It needs no reader. Fails with {@code
     * NO_INDEX_OPEN} without an index.
     */
    public static final RpcMethod<StartCommitsParams, CommitsView> START_COMMITS_SCREEN =
            new RpcMethod<>("startCommitsScreen", StartCommitsParams.class, CommitsView.class);

    /**
     * The commits screen's view now.
     */
    public static final RpcMethod<SessionParams, CommitsView> GET_COMMITS_SCREEN =
            new RpcMethod<>("getCommitsScreen", SessionParams.class, CommitsView.class);

    /**
     * Shows the commits of another index directory, with its opened commit selected. Fails with {@code
     * INVALID_PARAMS} for a row out of range.
     */
    public static final RpcMethod<CommitsRowParams, CommitsView> SELECT_COMMITS_INDEX =
            new RpcMethod<>("selectCommitsIndex", CommitsRowParams.class, CommitsView.class);

    /**
     * Selects a row of the commits, or the nearest there is, and fetches its commit whole if it is a
     * commit.
     */
    public static final RpcMethod<CommitsRowParams, CommitsView> SELECT_COMMIT =
            new RpcMethod<>("selectCommit", CommitsRowParams.class, CommitsView.class);

    /**
     * Selects a segment of the selected commit, or the nearest there is.
     */
    public static final RpcMethod<CommitsRowParams, CommitsView> SELECT_COMMIT_SEGMENT =
            new RpcMethod<>("selectCommitSegment", CommitsRowParams.class, CommitsView.class);

    /**
     * Reads the commits of the shown index directory again, to show those written since; the selection
     * stays on its commit.
     */
    public static final RpcMethod<SessionParams, CommitsView> READ_COMMITS_AGAIN =
            new RpcMethod<>("readCommitsAgain", SessionParams.class, CommitsView.class);

    /**
     * Shows a segment of the opened commit of an index directory, as the documents screen's jump asks for
     * (ADR 0052); the segment is selected once its commit is in. Fails with {@code INVALID_PARAMS} for an
     * index directory out of range.
     */
    public static final RpcMethod<CommitsSegmentParams, CommitsView> SHOW_COMMITS_SEGMENT =
            new RpcMethod<>("showCommitsSegment", CommitsSegmentParams.class, CommitsView.class);

    /**
     * Keeps the selection under the frontend's id (ADR 0054); a session keeps its last 64 marks, and a
     * reopen drops them.
     */
    public static final RpcMethod<CommitsMarkParams, CommitsView> MARK_COMMITS =
            new RpcMethod<>("markCommits", CommitsMarkParams.class, CommitsView.class);

    /**
     * Selects what a mark kept, and fetches what is missing; nothing for an unknown mark.
     */
    public static final RpcMethod<CommitsMarkParams, CommitsView> RESTORE_COMMITS =
            new RpcMethod<>("restoreCommits", CommitsMarkParams.class, CommitsView.class);

    /**
     * Starts the check screen of the open index (ADR 0140, ADR 0146), and answers its first view; it
     * lists the indexes with the segments of their latest commits. It needs no reader. Fails with {@code
     * NO_INDEX_OPEN} without an index, and {@code INVALID_PARAMS} for a window out of range.
     */
    public static final RpcMethod<StartCheckScreenParams, CheckView> START_CHECK_SCREEN =
            new RpcMethod<>("startCheckScreen", StartCheckScreenParams.class, CheckView.class);

    /**
     * The check screen's view now.
     */
    public static final RpcMethod<SessionParams, CheckView> GET_CHECK_SCREEN =
            new RpcMethod<>("getCheckScreen", SessionParams.class, CheckView.class);

    /**
     * Marks or clears an index with all its segments, or one of its segments; not while a check runs.
     * Fails with {@code INVALID_PARAMS} for an index out of range; a segment it doesn't list toggles
     * nothing.
     */
    public static final RpcMethod<CheckToggleParams, CheckView> TOGGLE_CHECK =
            new RpcMethod<>("toggleCheck", CheckToggleParams.class, CheckView.class);

    /**
     * Marks everything, or clears the marks if everything is marked; not while a check runs.
     */
    public static final RpcMethod<SessionParams, CheckView> TOGGLE_CHECK_ALL =
            new RpcMethod<>("toggleCheckAll", SessionParams.class, CheckView.class);

    /**
     * Sets the level of the next check; not while a check runs. Fails with {@code NOT_SUPPORTED} for a
     * Lucene without levels, and {@code INVALID_PARAMS} for a level out of range.
     */
    public static final RpcMethod<CheckLevelParams, CheckView> SET_CHECK_LEVEL =
            new RpcMethod<>("setCheckLevel", CheckLevelParams.class, CheckView.class);

    /**
     * Sets the threads of the next check; not while a check runs. Fails with {@code NOT_SUPPORTED} for a
     * Lucene that checks on one thread, and {@code INVALID_PARAMS} for threads out of range.
     */
    public static final RpcMethod<CheckThreadsParams, CheckView> SET_CHECK_THREADS =
            new RpcMethod<>("setCheckThreads", CheckThreadsParams.class, CheckView.class);

    /**
     * Starts a check of what is marked, or of everything, unless one runs; its output starts anew, and
     * follows its end. The session polls it, and notifies as its output arrives.
     */
    public static final RpcMethod<SessionParams, CheckView> RUN_CHECK =
            new RpcMethod<>("runCheck", SessionParams.class, CheckView.class);

    /**
     * Stops the running check at once; a job that starts later is cancelled then.
     */
    public static final RpcMethod<SessionParams, CheckView> CANCEL_CHECK =
            new RpcMethod<>("cancelCheck", SessionParams.class, CheckView.class);

    /**
     * Lists the indexes and segments again, keeping the marks of those still there; not while a check
     * runs or they are being listed.
     */
    public static final RpcMethod<SessionParams, CheckView> LIST_CHECK_TARGETS_AGAIN =
            new RpcMethod<>("listCheckTargetsAgain", SessionParams.class, CheckView.class);

    /**
     * Moves the window of the output to the frontend's top line, or to the end, which it then follows
     * (ADR 0146).
     */
    public static final RpcMethod<CheckScrollParams, CheckView> SCROLL_CHECK_OUTPUT =
            new RpcMethod<>("scrollCheckOutput", CheckScrollParams.class, CheckView.class);

    /**
     * Starts the convert window of the open index (ADR 0134, ADR 0140, ADR 0147), and answers its
     * first view; it asks the server for the runtimes that can write a copy, then for the plan of the
     * newest. Fails with {@code NO_INDEX_OPEN} without an index, and {@code NO_READER} for one opened
     * without a reader.
     */
    public static final RpcMethod<StartConvertWindowParams, ConvertView> START_CONVERT_WINDOW =
            new RpcMethod<>("startConvertWindow", StartConvertWindowParams.class, ConvertView.class);

    /**
     * The convert window's view now.
     */
    public static final RpcMethod<SessionParams, ConvertView> GET_CONVERT_WINDOW =
            new RpcMethod<>("getConvertWindow", SessionParams.class, ConvertView.class);

    /**
     * Chooses the runtime that writes the copy, and asks for its plan; a default folder follows it, a
     * typed one stays. Only in the form. Fails with {@code INVALID_PARAMS} for a runtime that isn't
     * one of the targets.
     */
    public static final RpcMethod<ConvertTargetParams, ConvertView> CHOOSE_CONVERT_TARGET =
            new RpcMethod<>("chooseConvertTarget", ConvertTargetParams.class, ConvertView.class);

    /**
     * Sets how the segments and the norms become the copy's; only in the form, and the norms once
     * the plan is in.
     */
    public static final RpcMethod<ConvertOptionsParams, ConvertView> SET_CONVERT_OPTIONS =
            new RpcMethod<>("setConvertOptions", ConvertOptionsParams.class, ConvertView.class);

    /**
     * Sets the doc values the copy derives from indexed fields' terms, all of them (ADR 0166), and
     * asks for the plan anew, which checks them; only in the form. The plan's {@code derivable} lists
     * the fields they can come from.
     */
    public static final RpcMethod<ConvertDocValuesParams, ConvertView> SET_CONVERT_DOC_VALUES =
            new RpcMethod<>("setConvertDocValues", ConvertDocValuesParams.class, ConvertView.class);

    /**
     * Starts the copy into the folder, if its plan is in and has no errors. The session polls it, and
     * notifies as it goes on; a folder the server refuses is the view's {@code startError}.
     */
    public static final RpcMethod<ConvertWriteParams, ConvertView> WRITE_CONVERT_COPY =
            new RpcMethod<>("writeConvertCopy", ConvertWriteParams.class, ConvertView.class);

    /**
     * Stops the running copy, which removes what it wrote.
     */
    public static final RpcMethod<SessionParams, ConvertView> STOP_CONVERT_COPY =
            new RpcMethod<>("stopConvertCopy", SessionParams.class, ConvertView.class);

    /**
     * From a failed copy back to the form, to try again.
     */
    public static final RpcMethod<SessionParams, ConvertView> BACK_CONVERT_WINDOW =
            new RpcMethod<>("backConvertWindow", SessionParams.class, ConvertView.class);

    /**
     * Starts the export window of the terms of a field or of a document of the open index (ADR 0022,
     * ADR 0030, ADR 0140, ADR 0149), and answers its first view, with the default file. It lives
     * until the frontend closes it, past its prompt while the export runs, which {@code closeSession}
     * stops. Fails with {@code NO_INDEX_OPEN} without an index, {@code NO_READER} for one opened
     * without a reader, {@code INVALID_PARAMS} unless exactly one of the field and the document is
     * given, {@code FIELD_NOT_FOUND} for a field the index doesn't have and {@code DOC_NOT_FOUND} for
     * a document out of range.
     */
    public static final RpcMethod<StartExportWindowParams, ExportView> START_EXPORT_WINDOW =
            new RpcMethod<>("startExportWindow", StartExportWindowParams.class, ExportView.class);

    /**
     * The export window's view now.
     */
    public static final RpcMethod<SessionParams, ExportView> GET_EXPORT_WINDOW =
            new RpcMethod<>("getExportWindow", SessionParams.class, ExportView.class);

    /**
     * Sets the options of the export, each absolute; only in the form. Fails with {@code
     * INVALID_PARAMS} for an option of the other kind of export, and {@code NOT_SUPPORTED} for the
     * indexed terms of a document where the index can't rebuild them.
     */
    public static final RpcMethod<ExportOptionsParams, ExportView> SET_EXPORT_OPTIONS =
            new RpcMethod<>("setExportOptions", ExportOptionsParams.class, ExportView.class);

    /**
     * Starts the export into the file; only in the form. A file that exists is first the view's
     * question, which the same file again answers by overwriting it; a file that can't be written,
     * or in an index directory of the open path, is the view's {@code error}. The session polls the
     * export, and notifies as it goes on.
     */
    public static final RpcMethod<ExportWriteParams, ExportView> WRITE_EXPORT =
            new RpcMethod<>("writeExport", ExportWriteParams.class, ExportView.class);

    /**
     * Starts the export of the document as text for the clipboard, which the view's {@code copy}
     * hands out once it is done; only in the form, and for a document.
     */
    public static final RpcMethod<SessionParams, ExportView> COPY_EXPORT =
            new RpcMethod<>("copyExport", SessionParams.class, ExportView.class);

    /**
     * Starts the export into a file of the client's own, in the {@code exports} folder of its cache
     * folder, for a frontend on another machine to read with {@code readExport} (ADR 0158); only in
     * the form. Once done, the view's {@code streamedSize} says how many bytes there are to read. The
     * file goes with the session, with the next export of the session and with a failed or stopped
     * one. Without a cache folder that can be written, the view's {@code error} says so.
     */
    public static final RpcMethod<SessionParams, ExportView> STREAM_EXPORT =
            new RpcMethod<>("streamExport", SessionParams.class, ExportView.class);

    /**
     * Reads a part of the export that {@code streamExport} wrote, once it is done (ADR 0158). Fails
     * with {@code INVALID_PARAMS} before then, or for an offset outside the export, and with {@code
     * INTERNAL_ERROR} if the file can't be read. leia doesn't log its calls: their results are the
     * export's bytes.
     */
    public static final RpcMethod<ExportReadParams, ExportReadResult> READ_EXPORT =
            new RpcMethod<>("readExport", ExportReadParams.class, ExportReadResult.class);

    /**
     * Starts the open window (ADR 0020, ADR 0021, ADR 0140, ADR 0150), and answers its first view,
     * with the recent paths and the {@code Directory} chosen last. Needs no index, and outlives each,
     * its own open included, until the frontend closes it.
     */
    public static final RpcMethod<StartOpenWindowParams, OpenView> START_OPEN_WINDOW =
            new RpcMethod<>("startOpenWindow", StartOpenWindowParams.class, OpenView.class);

    /**
     * The open window's view now.
     */
    public static final RpcMethod<SessionParams, OpenView> GET_OPEN_WINDOW =
            new RpcMethod<>("getOpenWindow", SessionParams.class, OpenView.class);

    /**
     * Steps to an older or newer recent path, like a shell's history; only in the form.
     */
    public static final RpcMethod<OpenBrowseParams, OpenView> BROWSE_OPEN_HISTORY =
            new RpcMethod<>("browseOpenHistory", OpenBrowseParams.class, OpenView.class);

    /**
     * Forgets the recent paths, the window's and those kept between starts, in any state.
     */
    public static final RpcMethod<SessionParams, OpenView> CLEAR_OPEN_HISTORY =
            new RpcMethod<>("clearOpenHistory", SessionParams.class, OpenView.class);

    /**
     * Forgets one recent path, the window's and the one kept between starts, in any state.
     */
    public static final RpcMethod<OpenPathParams, OpenView> FORGET_OPEN_PATH =
            new RpcMethod<>("forgetOpenPath", OpenPathParams.class, OpenView.class);

    /**
     * Sets the {@code Directory} and whether a reader is opened, each absolute; only in the form.
     */
    public static final RpcMethod<OpenOptionsParams, OpenView> SET_OPEN_OPTIONS =
            new RpcMethod<>("setOpenOptions", OpenOptionsParams.class, OpenView.class);

    /**
     * Opens the path, which replaces the open index, and answers the view while it opens; only in
     * the form. With a reader, the session reads the statistics too, and closes the index again if
     * they can't be read. Once opened, the path goes into the recent paths and the view has what
     * was opened; a failure is the view's {@code error}. The session notifies either. Fails with
     * {@code INVALID_PARAMS} for a blank path.
     */
    public static final RpcMethod<OpenPathParams, OpenView> OPEN_INDEX_PATH =
            new RpcMethod<>("openIndexPath", OpenPathParams.class, OpenView.class);

    /**
     * Starts the runtimes window (ADR 0080, ADR 0133, ADR 0148), and answers its first view; it reads
     * the runtimes' states from the server, then plans them on a thread of its own, since the plan
     * hashes the jars that are there. Needs no index, and outlives each. Fails with {@code
     * CANNOT_INSTALL} if leia doesn't run from {@code leia.jar}, or has no runtimes folder to write.
     */
    public static final RpcMethod<StartRuntimesWindowParams, RuntimesView> START_RUNTIMES_WINDOW =
            new RpcMethod<>("startRuntimesWindow", StartRuntimesWindowParams.class, RuntimesView.class);

    /**
     * The runtimes window's view now.
     */
    public static final RpcMethod<SessionParams, RuntimesView> GET_RUNTIMES_WINDOW =
            new RpcMethod<>("getRuntimesWindow", SessionParams.class, RuntimesView.class);

    /**
     * Checks or unchecks a row: an offered runtime, or an unused file. A present runtime has nothing
     * to download, which the view's {@code hint} says. Only while the rows are chosen. Fails with
     * {@code INVALID_PARAMS} for a row out of the list.
     */
    public static final RpcMethod<RuntimesRowParams, RuntimesView> TOGGLE_RUNTIMES_ROW =
            new RpcMethod<>("toggleRuntimesRow", RuntimesRowParams.class, RuntimesView.class);

    /**
     * Checks, or unchecks, every row of a row's section: the runtimes to download, or the unused
     * files. Only while the rows are chosen. Fails with {@code INVALID_PARAMS} for a row out of the
     * list.
     */
    public static final RpcMethod<RuntimesSectionParams, RuntimesView> CHECK_RUNTIMES_SECTION =
            new RpcMethod<>("checkRuntimesSection", RuntimesSectionParams.class, RuntimesView.class);

    /**
     * The mirror the downloads begin with, now and next time (ADR 0124): one of the view's, or a URL
     * of the user's own. Only while the rows are chosen. Fails with {@code INVALID_PARAMS} for a URL
     * that can't be a mirror.
     */
    public static final RpcMethod<RuntimesMirrorParams, RuntimesView> USE_RUNTIMES_MIRROR =
            new RpcMethod<>("useRuntimesMirror", RuntimesMirrorParams.class, RuntimesView.class);

    /**
     * Starts the install of the checked runtimes, and of those that need no download, then removes
     * the checked unused files. With nothing to do, the view's {@code hint} says so. The session
     * polls it, asks after a failed download, and loads the new runtimes. Fails with {@code
     * CANNOT_INSTALL} while another window's install runs.
     */
    public static final RpcMethod<SessionParams, RuntimesView> INSTALL_RUNTIMES =
            new RpcMethod<>("installRuntimes", SessionParams.class, RuntimesView.class);

    /**
     * Answers the failed download the install waits for: a mirror to retry from, which is the first
     * from then on, or to skip the runtime, or to stop. Only while it waits. Fails with {@code
     * INVALID_PARAMS} for a retry without a mirror, or with a URL that can't be one.
     */
    public static final RpcMethod<RuntimesRetryParams, RuntimesView> ANSWER_RUNTIMES_RETRY =
            new RpcMethod<>("answerRuntimesRetry", RuntimesRetryParams.class, RuntimesView.class);

    /**
     * Cancels the install, which ends by itself and leaves no unfinished file.
     */
    public static final RpcMethod<SessionParams, RuntimesView> CANCEL_RUNTIMES_INSTALL =
            new RpcMethod<>("cancelRuntimesInstall", SessionParams.class, RuntimesView.class);

    /**
     * Starts the log window (ADR 0087, ADR 0140, ADR 0151), and answers its first view: the last
     * records leia logged, from the level chosen last, else from the level logged at. Needs no index,
     * and outlives each. The session looks for new records on the client's timer, never on each
     * record, and notifies once they changed its view. Fails with {@code INVALID_PARAMS} for a window
     * out of range.
     */
    public static final RpcMethod<StartLogWindowParams, LogView> START_LOG_WINDOW =
            new RpcMethod<>("startLogWindow", StartLogWindowParams.class, LogView.class);

    /**
     * The log window's view now.
     */
    public static final RpcMethod<SessionParams, LogView> GET_LOG_WINDOW =
            new RpcMethod<>("getLogWindow", SessionParams.class, LogView.class);

    /**
     * Shows the records from a level on, which leia logs at from then on, but never less verbose than
     * {@code leia.log.level} asked for; the next log window starts with it.
     */
    public static final RpcMethod<LogLevelParams, LogView> SET_LOG_LEVEL =
            new RpcMethod<>("setLogLevel", LogLevelParams.class, LogView.class);

    /**
     * Moves the window of lines to the frontend's top line, or to the end, which it then follows.
     */
    public static final RpcMethod<LogScrollParams, LogView> SCROLL_LOG =
            new RpcMethod<>("scrollLog", LogScrollParams.class, LogView.class);

    /**
     * Answers the view with the records shown in its {@code copy}, for the clipboard, as {@code
     * leia.log} has them.
     */
    public static final RpcMethod<SessionParams, LogView> COPY_LOG =
            new RpcMethod<>("copyLog", SessionParams.class, LogView.class);

    /**
     * Completes a typed path on the client's machine (ADR 0147): its last component to the
     * directories, and the files asked for, that start with it. Needs no index.
     */
    public static final RpcMethod<CompletePathParams, CompletePathResult> COMPLETE_PATH =
            new RpcMethod<>("completePath", CompletePathParams.class, CompletePathResult.class);

    /**
     * Lists a folder on the client's machine (ADR 0156), for a frontend's own path browser: its
     * folders and the files asked for, with the roots and the home. Needs no index.
     */
    public static final RpcMethod<ListDirectoryParams, ListDirectoryResult> LIST_DIRECTORY =
            new RpcMethod<>("listDirectory", ListDirectoryParams.class, ListDirectoryResult.class);

    /**
     * Creates a folder on the client's machine (ADR 0156), never in an index folder of the open
     * index. Answers the folder, or why it wasn't created.
     */
    public static final RpcMethod<CreateDirectoryParams, CreateDirectoryResult> CREATE_DIRECTORY =
            new RpcMethod<>("createDirectory", CreateDirectoryParams.class, CreateDirectoryResult.class);

    /**
     * Closes a screen session of any screen, and stops its jobs (ADR 0140). Answers whether there was
     * one: a session that ended already is no error.
     */
    public static final RpcMethod<SessionParams, CloseSessionResult> CLOSE_SESSION =
            new RpcMethod<>("closeSession", SessionParams.class, CloseSessionResult.class);

    public static final List<RpcMethod<?, ?>> ALL = List.of(
            GET_HISTORY,
            ADD_HISTORY,
            GET_LANGUAGES,
            SET_LANGUAGE,
            GET_UPDATE_CHECK,
            SET_UPDATE_CHECK,
            FORMAT_VALUES,
            START_DOCUMENT_EXPORT,
            GET_DOCUMENT_EXPORT,
            PLAN_RUNTIMES,
            START_INSTALL,
            GET_INSTALL,
            ANSWER_INSTALL,
            USE_MIRROR,
            START_OVERVIEW,
            GET_OVERVIEW,
            SELECT_OVERVIEW_FIELD,
            SELECT_OVERVIEW_TERM,
            SCAN_OVERVIEW_FIELDS,
            SCAN_OVERVIEW_STORED_FIELDS,
            SET_OVERVIEW_TOP_N,
            SORT_OVERVIEW,
            CANCEL_OVERVIEW,
            START_TERMS_SCREEN,
            GET_TERMS_SCREEN,
            SELECT_TERMS_ROW,
            FOCUS_TERMS,
            OPEN_TERMS_ROW,
            WALK_BACK_TERMS,
            SEEK_TERMS,
            FILTER_TERMS,
            SHOW_TERMS_FIELD,
            SHOW_TERMS_NODE,
            STEP_TERMS_POSTING,
            COUNT_TERMS_DOC_VALUES,
            COMPARE_TERMS_DOC_VALUES,
            CANCEL_TERMS_DOC_VALUES,
            NUMBER_TERMS_DOC_VALUES,
            MARK_TERMS,
            RESTORE_TERMS,
            SCROLL_TERMS,
            ORDER_TERMS,
            START_DOCUMENTS_SCREEN,
            GET_DOCUMENTS_SCREEN,
            SHOW_DOCUMENT,
            STEP_DOCUMENT,
            STEP_DOCUMENTS_SEGMENT,
            PIN_DOCUMENTS_SEGMENT,
            SHOW_DOCUMENTS_SEGMENT,
            SELECT_DOCUMENTS_ROW,
            SEEK_DOCUMENTS_FIELD,
            ARRANGE_DOCUMENTS,
            OPEN_DOCUMENTS_ROW,
            REBUILD_DOCUMENTS_FIELD,
            CANCEL_DOCUMENTS,
            FILTER_DOCUMENTS,
            CLEAR_DOCUMENTS_FILTER,
            SHOW_DOCUMENTS_HIT,
            SHOW_DOCUMENTS_POINT,
            SHOW_DOCUMENTS_SEARCH_HIT,
            VIEW_DOCUMENTS_MATCHES,
            MARK_DOCUMENTS,
            RESTORE_DOCUMENTS,
            START_SEARCH_SCREEN,
            GET_SEARCH_SCREEN,
            SUBMIT_SEARCH,
            SET_SEARCH_MODE,
            SET_SEARCH_FIELD,
            SET_SEARCH_OPTIONS,
            SET_SEARCH_PARSER,
            SET_SEARCH_SCORING,
            REVERSE_SEARCH_SORT,
            SET_SEARCH_LIKE,
            SET_SEARCH_HIT_FIELDS,
            SET_SEARCH_STORED_FIELDS,
            SELECT_SEARCH_ROW,
            OPEN_SEARCH_ROW,
            STEP_SEARCH_HIT,
            EXPLAIN_SEARCH_HIT,
            EXPLAIN_SEARCH_DOCUMENT,
            PIN_SEARCH_EXPLAIN,
            UNPIN_SEARCH_EXPLAIN,
            VIEW_SEARCH_HIT,
            CHECK_SEARCH_RECALL,
            FILTER_SEARCH_DOCUMENTS,
            CANCEL_SEARCH,
            SEARCH_TERM,
            SEARCH_LIKE,
            SEARCH_DOC_VALUES,
            SEARCH_NEAREST,
            MARK_SEARCH,
            RESTORE_SEARCH,
            SCROLL_SEARCH,
            ORDER_SEARCH,
            START_ANALYSIS_SCREEN,
            GET_ANALYSIS_SCREEN,
            SUBMIT_ANALYSIS,
            ANALYZE_ANALYSIS_VALUE,
            REPEAT_ANALYSIS,
            SET_ANALYSIS_FIELD,
            TRY_ANALYSIS_ANALYZER,
            DROP_ANALYSIS_FIELD_ANALYZER,
            SELECT_ANALYSIS_STEP,
            SELECT_ANALYSIS_TOKEN,
            SCROLL_ANALYSIS,
            ORDER_ANALYSIS,
            START_ANALYSIS_STOP_WORDS,
            STOP_ANALYSIS_STOP_WORDS,
            CLEAR_ANALYSIS_STOP_WORDS,
            START_COMMITS_SCREEN,
            GET_COMMITS_SCREEN,
            SELECT_COMMITS_INDEX,
            SELECT_COMMIT,
            SELECT_COMMIT_SEGMENT,
            READ_COMMITS_AGAIN,
            SHOW_COMMITS_SEGMENT,
            MARK_COMMITS,
            RESTORE_COMMITS,
            START_CHECK_SCREEN,
            GET_CHECK_SCREEN,
            TOGGLE_CHECK,
            TOGGLE_CHECK_ALL,
            SET_CHECK_LEVEL,
            SET_CHECK_THREADS,
            RUN_CHECK,
            CANCEL_CHECK,
            LIST_CHECK_TARGETS_AGAIN,
            SCROLL_CHECK_OUTPUT,
            START_CONVERT_WINDOW,
            GET_CONVERT_WINDOW,
            CHOOSE_CONVERT_TARGET,
            SET_CONVERT_OPTIONS,
            SET_CONVERT_DOC_VALUES,
            WRITE_CONVERT_COPY,
            STOP_CONVERT_COPY,
            BACK_CONVERT_WINDOW,
            START_EXPORT_WINDOW,
            GET_EXPORT_WINDOW,
            SET_EXPORT_OPTIONS,
            WRITE_EXPORT,
            COPY_EXPORT,
            STREAM_EXPORT,
            READ_EXPORT,
            START_OPEN_WINDOW,
            GET_OPEN_WINDOW,
            BROWSE_OPEN_HISTORY,
            CLEAR_OPEN_HISTORY,
            FORGET_OPEN_PATH,
            SET_OPEN_OPTIONS,
            OPEN_INDEX_PATH,
            START_RUNTIMES_WINDOW,
            GET_RUNTIMES_WINDOW,
            TOGGLE_RUNTIMES_ROW,
            CHECK_RUNTIMES_SECTION,
            USE_RUNTIMES_MIRROR,
            INSTALL_RUNTIMES,
            ANSWER_RUNTIMES_RETRY,
            CANCEL_RUNTIMES_INSTALL,
            START_LOG_WINDOW,
            GET_LOG_WINDOW,
            SET_LOG_LEVEL,
            SCROLL_LOG,
            COPY_LOG,
            COMPLETE_PATH,
            LIST_DIRECTORY,
            CREATE_DIRECTORY,
            CLOSE_SESSION);

    /**
     * The methods whose calls leia doesn't log: the log window's (ADR 0151), whose views hold the
     * log, so a call logged would change the log it read, and a view logged would hold the one
     * before; and {@code readExport}, whose results are an export's bytes (ADR 0158).
     */
    public static final Set<RpcMethod<?, ?>> UNLOGGED =
            Set.of(START_LOG_WINDOW, GET_LOG_WINDOW, SET_LOG_LEVEL, SCROLL_LOG, COPY_LOG, READ_EXPORT);

    private AppMethods() {}

    /** Whether the calls of the method named {@code name} are logged: all but those of {@link #UNLOGGED}. */
    public static boolean logged(String name) {
        return UNLOGGED.stream().noneMatch(method -> method.name().equals(name));
    }

    public static Optional<RpcMethod<?, ?>> byName(String name) {
        return ALL.stream().filter(method -> method.name().equals(name)).findFirst();
    }
}
