package io.github.mfuerstenau.leia.server.docvalues;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesComparison;
import io.github.mfuerstenau.leia.protocol.docvalues.StartDocValuesComparisonParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse;
import io.github.mfuerstenau.leia.runtime.Terms;
import io.github.mfuerstenau.leia.server.MethodHandler;
import io.github.mfuerstenau.leia.server.index.CurrentIndex;
import io.github.mfuerstenau.leia.server.job.Jobs;
import io.github.mfuerstenau.leia.server.runtime.OpenRuntime;
import jakarta.inject.Inject;

/**
 * {@code startDocValuesComparison}: a sorted field's doc values compared with its terms, as a job
 * (ADR 0005, ADR 0167).
 */
public final class StartDocValuesComparisonHandler
        implements MethodHandler<StartDocValuesComparisonParams, JobStarted> {

    private final CurrentIndex currentIndex;
    private final Jobs jobs;

    @Inject
    StartDocValuesComparisonHandler(CurrentIndex currentIndex, Jobs jobs) {
        this.currentIndex = currentIndex;
        this.jobs = jobs;
    }

    @Override
    public RpcMethod<StartDocValuesComparisonParams, JobStarted> method() {
        return Methods.START_DOC_VALUES_COMPARISON;
    }

    @Override
    public JobStarted handle(StartDocValuesComparisonParams params) throws RpcException {
        int sample = params.sample();
        if (sample < 0 || sample > StartDocValuesComparisonParams.MAX_SAMPLE) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "Invalid params: sample must be between 0 and " + StartDocValuesComparisonParams.MAX_SAMPLE
                            + ", not " + sample);
        }
        OpenRuntime open = currentIndex.runtime();
        DocValuesBrowse browse = DocValuesReads.browse(open);
        Terms terms = open.index().terms().orElseThrow(open::notSupported);
        DocValuesReads.type(open, params.field(), true);
        String field = params.field();
        long jobId = jobs.start(
                "doc values against terms of field " + field + " with Lucene "
                        + open.runtime().luceneVersion(),
                DocValuesComparison.class,
                progress -> DocValuesReads.compare(browse, terms, field, sample, progress));
        return new JobStarted(jobId);
    }
}
