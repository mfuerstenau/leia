package io.github.mfuerstenau.leia.server.convert;

import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertParams;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertResult;
import io.github.mfuerstenau.leia.server.MethodHandler;
import io.github.mfuerstenau.leia.server.index.CurrentIndex;
import io.github.mfuerstenau.leia.server.runtime.Runtimes;
import jakarta.inject.Inject;
import java.util.Optional;

/** {@code planConvert}: the runtimes that can write a copy of the open index, and the plan of one (ADR 0134). */
public final class PlanConvertHandler implements MethodHandler<PlanConvertParams, PlanConvertResult> {

    private final CurrentIndex currentIndex;
    private final Runtimes runtimes;

    @Inject
    PlanConvertHandler(CurrentIndex currentIndex, Runtimes runtimes) {
        this.currentIndex = currentIndex;
        this.runtimes = runtimes;
    }

    @Override
    public RpcMethod<PlanConvertParams, PlanConvertResult> method() {
        return Methods.PLAN_CONVERT;
    }

    @Override
    public PlanConvertResult handle(PlanConvertParams params) throws RpcException {
        Conversion.Source source = Conversion.source(currentIndex.runtime());
        Optional<ConvertPlan> plan = Optional.empty();
        if (params.runtime().isPresent()) {
            plan = Optional.of(Conversion.plan(
                    source, Conversion.target(runtimes, source, params.runtime().get()), params.docValues()));
        }
        return new PlanConvertResult(
                Conversion.targets(runtimes, source).stream()
                        .map(Conversion.Target::describe)
                        .toList(),
                plan);
    }
}
