package io.github.mfuerstenau.leia.server.search;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.search.StartStoredScanParams;
import io.github.mfuerstenau.leia.protocol.search.StoredScanResult;
import io.github.mfuerstenau.leia.protocol.search.ValueRef;
import io.github.mfuerstenau.leia.server.MethodHandler;
import io.github.mfuerstenau.leia.server.index.CurrentIndex;
import io.github.mfuerstenau.leia.server.job.Jobs;
import io.github.mfuerstenau.leia.server.job.ScanProgress;
import io.github.mfuerstenau.leia.server.runtime.OpenRuntime;
import io.github.mfuerstenau.leia.server.runtime.RuntimeResults;
import io.github.mfuerstenau.leia.server.stored.StoredFieldsCache;
import jakarta.inject.Inject;
import java.io.IOException;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * {@code startStoredScan}: checks the params and compiles the pattern at once, then scans the stored
 * values of the {@link CurrentIndex} in a job ({@link GetStoredScanHandler}, ADR 0027), on Lucene 10
 * or a runtime (ADR 0055), passing over the documents the {@link StoredFieldsCache} says store none
 * of the scanned fields (ADR 0114).
 */
public final class StartStoredScanHandler implements MethodHandler<StartStoredScanParams, JobStarted> {

    /** How long matching one value may take before the scan skips it; a filter's too (ADR 0032). */
    public static final Duration VALUE_TIME_LIMIT = Duration.ofSeconds(1);

    private final CurrentIndex currentIndex;
    private final Jobs jobs;
    private final StoredFieldsCache cache;

    @Inject
    StartStoredScanHandler(CurrentIndex currentIndex, Jobs jobs, StoredFieldsCache cache) {
        this.currentIndex = currentIndex;
        this.jobs = jobs;
        this.cache = cache;
    }

    @Override
    public RpcMethod<StartStoredScanParams, JobStarted> method() {
        return Methods.START_STORED_SCAN;
    }

    @Override
    public JobStarted handle(StartStoredScanParams params) throws RpcException {
        Optional<Set<String>> fields = params.fields().map(Set::copyOf);
        boolean includeDeleted = params.includeDeleted();
        OpenRuntime open = currentIndex.runtime();
        StoredScan.StoredSource source = RuntimeResults.storedSource(open, cache, fields.orElse(null), includeDeleted);
        String lucene = " with Lucene " + open.runtime().luceneVersion();
        Pattern pattern = pattern(params.pattern(), params.caseInsensitive());
        StoredScanHits hits = new StoredScanHits();
        long jobId = jobs.start(
                "scan stored values" + fields.map(names -> " of " + names).orElse("") + " for /" + pattern + "/"
                        + (params.caseInsensitive() ? "i" : "") + (includeDeleted ? ", deleted documents too" : "")
                        + lucene,
                StoredScanResult.class,
                hits,
                progress -> scan(source, pattern, hits, progress));
        return new JobStarted(jobId);
    }

    /**
     * The pattern of a scan or a filter (ADR 0032), compiled.
     *
     * @throws RpcException {@code INVALID_QUERY} if the pattern doesn't compile, with where it fails
     */
    public static Pattern pattern(String pattern, boolean caseInsensitive) throws RpcException {
        try {
            return Pattern.compile(pattern, caseInsensitive ? Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE : 0);
        } catch (PatternSyntaxException e) {
            throw new RpcException(
                    ErrorCode.INVALID_QUERY,
                    "Invalid query: " + e.getDescription() + (e.getIndex() >= 0 ? " at index " + e.getIndex() : ""),
                    e);
        }
    }

    private static StoredScanResult scan(
            StoredScan.StoredSource source, Pattern pattern, StoredScanHits hits, ScanProgress progress)
            throws RpcException {
        try {
            StoredScan.Summary summary =
                    StoredScan.scan(source, pattern, StartStoredScanParams.MAX_HITS, VALUE_TIME_LIMIT, hits, progress);
            return new StoredScanResult(
                    summary.scannedDocs(),
                    summary.matchedDocs(),
                    summary.matchedValues(),
                    summary.hitsTruncated(),
                    summary.timedOutValues(),
                    summary.timedOut().stream()
                            .map(value -> new ValueRef(value.docId(), value.field(), value.valueIndex()))
                            .toList(),
                    summary.took().toMillis());
        } catch (IOException e) {
            throw new RpcException(ErrorCode.INDEX_NOT_READABLE, "Cannot read the stored values: " + e.getMessage(), e);
        }
    }
}
