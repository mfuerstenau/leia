package io.github.mfuerstenau.leia.protocol.app;

import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.app.export.GetDocumentExportResult;
import io.github.mfuerstenau.leia.protocol.app.export.StartDocumentExportParams;
import io.github.mfuerstenau.leia.protocol.app.history.AddHistoryParams;
import io.github.mfuerstenau.leia.protocol.app.history.GetHistoryParams;
import io.github.mfuerstenau.leia.protocol.app.history.GetHistoryResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.AnswerInstallParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.AnswerInstallResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.GetInstallResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.PlanRuntimesParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.PlanRuntimesResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.StartInstallParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.UseMirrorParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.UseMirrorResult;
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
            USE_MIRROR);

    private AppMethods() {}

    public static Optional<RpcMethod<?, ?>> byName(String name) {
        return ALL.stream().filter(method -> method.name().equals(name)).findFirst();
    }
}
