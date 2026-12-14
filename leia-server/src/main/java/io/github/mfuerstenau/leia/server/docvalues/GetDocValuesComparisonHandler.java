package io.github.mfuerstenau.leia.server.docvalues;

import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesComparison;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesComparisonResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.server.MethodHandler;
import io.github.mfuerstenau.leia.server.job.Jobs;
import jakarta.inject.Inject;

/** {@code getDocValuesComparison}: a comparison's progress, and its outcome once done (ADR 0167). */
public final class GetDocValuesComparisonHandler implements MethodHandler<JobParams, GetDocValuesComparisonResult> {

    private final Jobs jobs;

    @Inject
    GetDocValuesComparisonHandler(Jobs jobs) {
        this.jobs = jobs;
    }

    @Override
    public RpcMethod<JobParams, GetDocValuesComparisonResult> method() {
        return Methods.GET_DOC_VALUES_COMPARISON;
    }

    @Override
    public GetDocValuesComparisonResult handle(JobParams params) throws RpcException {
        Jobs.Poll<DocValuesComparison> poll = jobs.poll(params.jobId(), DocValuesComparison.class);
        return new GetDocValuesComparisonResult(poll.progress(), poll.outcome());
    }
}
