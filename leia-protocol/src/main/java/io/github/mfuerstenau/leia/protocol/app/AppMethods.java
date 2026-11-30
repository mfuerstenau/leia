package io.github.mfuerstenau.leia.protocol.app;

import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.app.export.GetDocumentExportResult;
import io.github.mfuerstenau.leia.protocol.app.export.StartDocumentExportParams;
import io.github.mfuerstenau.leia.protocol.app.history.AddHistoryParams;
import io.github.mfuerstenau.leia.protocol.app.history.GetHistoryParams;
import io.github.mfuerstenau.leia.protocol.app.history.GetHistoryResult;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewRowParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewScanParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewSortParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewTopNParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.overview.StartOverviewParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.AnswerInstallParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.AnswerInstallResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.GetInstallResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.PlanRuntimesParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.PlanRuntimesResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.StartInstallParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.UseMirrorParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.UseMirrorResult;
import io.github.mfuerstenau.leia.protocol.app.session.CloseSessionResult;
import io.github.mfuerstenau.leia.protocol.app.session.SessionParams;
import io.github.mfuerstenau.leia.protocol.app.values.FormatValuesParams;
import io.github.mfuerstenau.leia.protocol.app.values.FormatValuesResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import java.util.List;
import java.util.Optional;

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
     * Closes a screen session of any screen, and stops its jobs (ADR 0140). Answers whether there was
     * one: a session that ended already is no error.
     */
    public static final RpcMethod<SessionParams, CloseSessionResult> CLOSE_SESSION =
            new RpcMethod<>("closeSession", SessionParams.class, CloseSessionResult.class);

    public static final List<RpcMethod<?, ?>> ALL = List.of(
            GET_HISTORY,
            ADD_HISTORY,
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
            CLOSE_SESSION);

    private AppMethods() {}

    public static Optional<RpcMethod<?, ?>> byName(String name) {
        return ALL.stream().filter(method -> method.name().equals(name)).findFirst();
    }
}
