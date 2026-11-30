package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.client.errors.Errors;
import io.github.mfuerstenau.leia.client.export.DocumentExport;
import io.github.mfuerstenau.leia.client.export.DocumentExporter;
import io.github.mfuerstenau.leia.client.export.ExportJob;
import io.github.mfuerstenau.leia.client.values.IndexFormat;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.export.DocumentExportState;
import io.github.mfuerstenau.leia.protocol.app.export.GetDocumentExportResult;
import io.github.mfuerstenau.leia.protocol.app.export.StartDocumentExportParams;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexCommitStats;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.ExecutionException;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * {@code startDocumentExport} and {@code getDocumentExport} (ADR 0137): a {@link DocumentExporter}
 * export as a client's job, with the request that the TUI's {@code App.exportRequest} puts together
 * taken from the server and the open index.
 */
final class ExportHandler {

    /** An export as a client's job: {@code cancelJob} stops it unless it is writing already. */
    private record Job(ExportJob export) implements ClientJob {

        @Override
        public boolean cancel() {
            ExportJob.Snapshot now = export.snapshot();
            boolean running = !now.ended() && now.state() != ExportJob.State.WRITING;
            export.cancel();
            return running;
        }
    }

    private final Backend server;
    private final OpenedIndex opened;
    private final ClientJobs jobs;
    private final DocumentExporter exporter;

    ExportHandler(Backend server, OpenedIndex opened, ClientJobs jobs) {
        this.server = server;
        this.opened = opened;
        this.jobs = jobs;
        this.exporter = new DocumentExporter(DocumentExporter.Calls.of(server));
    }

    JobStarted start(StartDocumentExportParams params) throws RpcException {
        OpenedIndex.State index =
                opened.current().orElseThrow(() -> new RpcException(ErrorCode.NO_INDEX_OPEN, "No index is open"));
        if (index.mode() == OpenMode.DIRECTORY_ONLY) {
            throw new RpcException(
                    ErrorCode.NO_READER, index.path() + " was opened without a reader: only its commits can be read");
        }
        if (params.indexedTerms() && !index.features().contains(Feature.RECONSTRUCT)) {
            throw new RpcException(
                    ErrorCode.NOT_SUPPORTED, "The runtime of " + index.path() + " can't rebuild the indexed terms");
        }
        DocumentExporter.Target target = target(params, index);
        GetIndexStatsResult stats = stats();
        if (params.docId() < 0 || params.docId() >= stats.maxDoc()) {
            throw new RpcException(
                    ErrorCode.DOC_NOT_FOUND,
                    "No document " + params.docId() + ": the index has documents 0 to " + (stats.maxDoc() - 1));
        }
        Map<String, IndexField> fields =
                stats.fields().stream().collect(Collectors.toMap(IndexField::name, Function.identity(), (a, _) -> a));
        ExportJob export = exporter.start(new DocumentExporter.Request(
                params.docId(),
                index.features().contains(Feature.TERM_VECTORS),
                params.indexedTerms(),
                name -> Optional.ofNullable(fields.get(name)),
                index.path(),
                indexDirectory(stats, params.docId()),
                target));
        return new JobStarted(jobs.add(new Job(export)));
    }

    /**
     * How far export {@code params} is; once it has ended, its outcome, handed out once.
     *
     * @throws RpcException {@code JOB_NOT_FOUND} for an unknown, cancelled or fetched export; the
     *     error of one that failed
     */
    GetDocumentExportResult get(JobParams params) throws RpcException {
        ExportJob.Snapshot now = jobs.get(params.jobId(), Job.class).export().snapshot();
        OptionalLong total = now.total() != null ? OptionalLong.of(now.total()) : OptionalLong.empty();
        return switch (now.state()) {
            case LOADING -> progress(DocumentExportState.LOADING, now, total);
            case REBUILDING -> progress(DocumentExportState.REBUILDING, now, total);
            case WRITING -> progress(DocumentExportState.WRITING, now, total);
            case DONE -> {
                jobs.remove(params.jobId());
                Path file = now.path();
                yield new GetDocumentExportResult(
                        DocumentExportState.DONE,
                        now.scanned(),
                        total,
                        Optional.ofNullable(now.text()),
                        file != null ? Optional.of(file.toString()) : Optional.empty());
            }
            case FAILED -> {
                jobs.remove(params.jobId());
                throw failure(now);
            }
            // Cancelled by cancelJob, which forgot the job already; not reached.
            case CANCELLED -> {
                jobs.remove(params.jobId());
                throw new RpcException(ErrorCode.JOB_NOT_FOUND, "No such job: " + params.jobId());
            }
        };
    }

    private static GetDocumentExportResult progress(
            DocumentExportState state, ExportJob.Snapshot now, OptionalLong total) {
        return new GetDocumentExportResult(state, now.scanned(), total, Optional.empty(), Optional.empty());
    }

    /** The error of a failed export: that of the call that failed it, or the refused file's. */
    private static RpcException failure(ExportJob.Snapshot failed) {
        Throwable cause = failed.cause();
        RpcException expected = cause != null ? Errors.expected(cause) : null;
        if (expected != null) {
            return expected;
        }
        String error = failed.error() != null ? failed.error() : "The export failed";
        return cause == null
                ? new RpcException(ErrorCode.OUTPUT_NOT_WRITABLE, error)
                : new RpcException(ErrorCode.INTERNAL_ERROR, "Internal error: " + error, cause);
    }

    /** Where {@code params} goes: checked as the export checks it again before it writes. */
    private static DocumentExporter.Target target(StartDocumentExportParams params, OpenedIndex.State index)
            throws RpcException {
        if (params.file().isEmpty()) {
            return new DocumentExporter.Target.Text();
        }
        Path file = Path.of(params.file().get());
        if (!file.isAbsolute()) {
            throw new RpcException(ErrorCode.INVALID_PARAMS, "Not an absolute path: " + file);
        }
        Optional<String> refused = DocumentExport.checkTarget(file, params.overwrite(), index.indexDirs());
        if (refused.isPresent()) {
            throw new RpcException(ErrorCode.OUTPUT_NOT_WRITABLE, refused.get());
        }
        return new DocumentExporter.Target.File(file, params.overwrite(), index.indexDirs());
    }

    /** The index directory {@code docId} is in, as the screens name it; null with only one. */
    private static @Nullable String indexDirectory(GetIndexStatsResult stats, int docId) {
        List<IndexCommitStats> indexes = stats.indexes();
        if (indexes.size() < 2) {
            return null;
        }
        IndexCommitStats in = indexes.getFirst();
        for (IndexCommitStats index : indexes) {
            if (index.docBase() <= docId) {
                in = index;
            }
        }
        return IndexFormat.relative(stats.path(), in.path());
    }

    /** The server's {@code getIndexStats}, waited for on the client's thread, which the server never waits for. */
    private GetIndexStatsResult stats() throws RpcException {
        try {
            return server.call(Methods.GET_INDEX_STATS, new GetIndexStatsParams())
                    .get();
        } catch (ExecutionException e) {
            RpcException expected = Errors.expected(e);
            if (expected != null) {
                throw expected;
            }
            throw new IllegalStateException("getIndexStats failed", Errors.cause(e));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RpcException(ErrorCode.INTERNAL_ERROR, "Interrupted", e);
        }
    }
}
