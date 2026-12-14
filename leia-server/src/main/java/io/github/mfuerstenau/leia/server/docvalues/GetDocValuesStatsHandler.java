package io.github.mfuerstenau.leia.server.docvalues;

import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesStats;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesStatsResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.server.MethodHandler;
import io.github.mfuerstenau.leia.server.job.Jobs;
import jakarta.inject.Inject;

/** {@code getDocValuesStats}: a count's progress, and its outcome once done (ADR 0167). */
public final class GetDocValuesStatsHandler implements MethodHandler<JobParams, GetDocValuesStatsResult> {

    private final Jobs jobs;

    @Inject
    GetDocValuesStatsHandler(Jobs jobs) {
        this.jobs = jobs;
    }

    @Override
    public RpcMethod<JobParams, GetDocValuesStatsResult> method() {
        return Methods.GET_DOC_VALUES_STATS;
    }

    @Override
    public GetDocValuesStatsResult handle(JobParams params) throws RpcException {
        Jobs.Poll<DocValuesStats> poll = jobs.poll(params.jobId(), DocValuesStats.class);
        return new GetDocValuesStatsResult(poll.progress(), poll.outcome());
    }
}
