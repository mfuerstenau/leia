package io.github.mfuerstenau.leia.server.convert;

import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.server.MethodHandler;
import io.github.mfuerstenau.leia.server.job.Jobs;
import jakarta.inject.Inject;
import java.util.Optional;

/** {@code getConvert}: where a job of {@link StartConvertHandler} is, then its outcome (ADR 0134). */
public final class GetConvertHandler implements MethodHandler<JobParams, GetConvertResult> {

    private final Jobs jobs;

    @Inject
    GetConvertHandler(Jobs jobs) {
        this.jobs = jobs;
    }

    @Override
    public RpcMethod<JobParams, GetConvertResult> method() {
        return Methods.GET_CONVERT;
    }

    @Override
    public GetConvertResult handle(JobParams params) throws RpcException {
        // Before the poll, which forgets a job that is done.
        ConvertProgress progress = jobs.attachment(params.jobId(), ConvertResult.class, ConvertProgress.class);
        Jobs.Poll<ConvertResult> poll = jobs.poll(params.jobId(), ConvertResult.class);
        return new GetConvertResult(
                progress.segment(),
                progress.segments,
                Optional.ofNullable(progress.phase()),
                progress.done(),
                poll.outcome());
    }
}
