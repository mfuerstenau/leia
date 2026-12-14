package io.github.mfuerstenau.leia.server.convert;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesOutcome;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertSegments;
import io.github.mfuerstenau.leia.protocol.convert.StartConvertParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.server.MethodHandler;
import io.github.mfuerstenau.leia.server.index.CurrentIndex;
import io.github.mfuerstenau.leia.server.index.IndexDirectories;
import io.github.mfuerstenau.leia.server.job.Jobs;
import io.github.mfuerstenau.leia.server.job.ScanProgress;
import io.github.mfuerstenau.leia.server.runtime.Runtimes;
import jakarta.inject.Inject;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * {@code startConvert}: checks the target runtime, the plan and the folder at once, then writes a copy
 * of the open index in a job ({@link GetConvertHandler}, ADR 0134). A conversion that fails or is
 * cancelled removes what it wrote; it commits once, at the end, so there is never half a copy.
 */
public final class StartConvertHandler implements MethodHandler<StartConvertParams, JobStarted> {

    private final CurrentIndex currentIndex;
    private final IndexDirectories indexDirectories;
    private final Runtimes runtimes;
    private final Jobs jobs;

    @Inject
    StartConvertHandler(CurrentIndex currentIndex, IndexDirectories indexDirectories, Runtimes runtimes, Jobs jobs) {
        this.currentIndex = currentIndex;
        this.indexDirectories = indexDirectories;
        this.runtimes = runtimes;
        this.jobs = jobs;
    }

    @Override
    public RpcMethod<StartConvertParams, JobStarted> method() {
        return Methods.START_CONVERT;
    }

    @Override
    public JobStarted handle(StartConvertParams params) throws RpcException {
        Conversion.Source source = Conversion.source(currentIndex.runtime());
        Conversion.Target target = Conversion.target(runtimes, source, params.runtime());
        ConvertPlan plan = Conversion.plan(source, target, params.docValues());
        if (!plan.errors().isEmpty()) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "Invalid params: Lucene " + target.writer().luceneVersion() + " can't write this index: "
                            + plan.errors().stream()
                                    .map(error -> error.kind()
                                            + error.field()
                                                    .map(field -> " (" + field + ")")
                                                    .orElse(""))
                                    .collect(Collectors.joining("; "))
                            + "; planConvert says more");
        }
        List<Path> directories = indexDirectories.all().stream()
                .map(IndexDirectories.IndexDirectory::path)
                .toList();
        ConvertFolder folder = ConvertFolder.check(directories, params.path());
        Writer.Options options = new Writer.Options(
                params.segments().orElse(ConvertSegments.KEEP) == ConvertSegments.ONE
                        ? Writer.Segments.ONE
                        : Writer.Segments.KEEP,
                params.norms()
                        .map(norms -> Writer.Norms.valueOf(norms.name()))
                        .orElse(Conversion.defaultNorms(source, target)),
                source.userData());
        ConvertProgress progress = new ConvertProgress(source.segments().size());
        long jobId = jobs.start(
                "copy of " + source.open().path() + " to " + folder.path() + " with Lucene "
                        + target.writer().luceneVersion(),
                ConvertResult.class,
                progress,
                scan -> convert(source, target, folder, options, plan, progress, scan));
        return new JobStarted(jobId);
    }

    private static ConvertResult convert(
            Conversion.Source source,
            Conversion.Target target,
            ConvertFolder folder,
            Writer.Options options,
            ConvertPlan plan,
            ConvertProgress progress,
            ScanProgress scan)
            throws RpcException {
        AtomicLong steps = new AtomicLong();
        Writer.Progress report = (segment, phase, done) -> {
            progress.report(segment, phase, done);
            scan.scanned(steps.incrementAndGet());
        };
        DerivingSegment.Tally tally = new DerivingSegment.Tally();
        List<SegmentSource> segments = DocValuesDerivation.derive(
                source.segments(), plan.docValues(), tally, _ -> scan.scanned(steps.incrementAndGet()));
        try {
            Writer.Result result = target.writer().write(folder.path(), segments, options, report);
            return new ConvertResult(
                    folder.path().toString(),
                    target.writer().luceneVersion(),
                    result.segments(),
                    result.docs(),
                    plan.warnings(),
                    plan.docValues().stream()
                            .map(request -> outcome(request, tally.counts(request.written())))
                            .toList());
        } catch (IOException | RuntimeException | LinkageError e) {
            folder.clean();
            CancellationException cancelled = cancellation(e);
            if (cancelled != null) {
                throw cancelled;
            }
            throw failure(source, folder, e);
        }
    }

    private static ConvertDocValuesOutcome outcome(ConvertDocValues request, TermValues.Counts counts) {
        return new ConvertDocValuesOutcome(
                request.written(), request.kind(), counts.documents(), counts.several(), counts.skipped());
    }

    /** The cancellation that {@code e} is, or that caused it inside the writer. */
    private static @org.jspecify.annotations.Nullable CancellationException cancellation(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof CancellationException cancelled) {
                return cancelled;
            }
        }
        return null;
    }

    private static RpcException failure(Conversion.Source source, ConvertFolder folder, Throwable e) {
        return switch (e) {
            case LinkageError linkage -> Conversion.notSupported(source.open(), linkage);
            case IllegalArgumentException refused ->
                new RpcException(ErrorCode.OUTPUT_NOT_WRITABLE, String.valueOf(refused.getMessage()), refused);
            case IOException io ->
                new RpcException(
                        ErrorCode.OUTPUT_NOT_WRITABLE,
                        "Cannot write the copy to " + folder.path() + ": " + io.getMessage(),
                        io);
            default -> new RpcException(ErrorCode.INTERNAL_ERROR, "The copy to " + folder.path() + " failed: " + e, e);
        };
    }
}
