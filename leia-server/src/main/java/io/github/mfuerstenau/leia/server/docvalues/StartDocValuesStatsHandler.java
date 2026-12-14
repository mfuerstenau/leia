package io.github.mfuerstenau.leia.server.docvalues;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesStats;
import io.github.mfuerstenau.leia.protocol.docvalues.StartDocValuesStatsParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse;
import io.github.mfuerstenau.leia.server.MethodHandler;
import io.github.mfuerstenau.leia.server.index.CurrentIndex;
import io.github.mfuerstenau.leia.server.job.Jobs;
import io.github.mfuerstenau.leia.server.runtime.OpenRuntime;
import jakarta.inject.Inject;

/** {@code startDocValuesStats}: a field's doc values counted, as a job (ADR 0005, ADR 0167). */
public final class StartDocValuesStatsHandler implements MethodHandler<StartDocValuesStatsParams, JobStarted> {

    private final CurrentIndex currentIndex;
    private final Jobs jobs;

    @Inject
    StartDocValuesStatsHandler(CurrentIndex currentIndex, Jobs jobs) {
        this.currentIndex = currentIndex;
        this.jobs = jobs;
    }

    @Override
    public RpcMethod<StartDocValuesStatsParams, JobStarted> method() {
        return Methods.START_DOC_VALUES_STATS;
    }

    @Override
    public JobStarted handle(StartDocValuesStatsParams params) throws RpcException {
        int topN = params.topN();
        if (topN < 0 || topN > StartDocValuesStatsParams.MAX_TOP_N) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "Invalid params: topN must be between 0 and " + StartDocValuesStatsParams.MAX_TOP_N + ", not "
                            + topN);
        }
        OpenRuntime open = currentIndex.runtime();
        DocValuesBrowse browse = DocValuesReads.browse(open);
        DocValuesReads.type(open, params.field(), false);
        String field = params.field();
        long jobId = jobs.start(
                "doc values count of field " + field + ", top " + topN + " with Lucene "
                        + open.runtime().luceneVersion(),
                DocValuesStats.class,
                progress -> DocValuesReads.stats(browse, field, topN, progress));
        return new JobStarted(jobId);
    }
}
