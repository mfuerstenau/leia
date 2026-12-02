package io.github.mfuerstenau.leia.client.convert;

import io.github.mfuerstenau.leia.protocol.app.convert.ConvertView;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertWindowState;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import java.util.List;
import java.util.Optional;

/** Makes the convert window's view from its model (ADR 0147), with the words of {@link ConvertText}. */
final class ConvertViews {

    private ConvertViews() {}

    /** The view of {@code model} as session {@code session}'s version {@code version}. */
    static ConvertView of(ConvertModel model, long session, long version) {
        ConvertPlan plan = model.plan();
        GetConvertResult at = model.progressAt();
        ConvertResult result = model.result();
        ConvertModel.State state = model.state();
        return new ConvertView(
                session,
                version,
                model.index(),
                state(state),
                model.targets(),
                Optional.ofNullable(model.target()),
                model.folder(),
                model.segments(),
                model.norms(),
                model.normsChoosable(),
                ConvertText.norms(model.norms()),
                Optional.ofNullable(plan),
                Optional.ofNullable(plan).map(ConvertText::planSummary),
                plan == null
                        ? List.of()
                        : plan.changes().stream().map(ConvertText::change).toList(),
                Optional.ofNullable(model.error()),
                Optional.ofNullable(model.startError()),
                model.busy(),
                model.startable(),
                Optional.ofNullable(at),
                state == ConvertModel.State.RUNNING
                        ? Optional.of(at == null ? ConvertText.STARTING : ConvertText.progress(at))
                        : Optional.empty(),
                Optional.ofNullable(result),
                Optional.ofNullable(result).map(ConvertText::written),
                state == ConvertModel.State.STOPPED ? Optional.ofNullable(model.stopped()) : Optional.empty());
    }

    private static ConvertWindowState state(ConvertModel.State state) {
        return switch (state) {
            case LOADING -> ConvertWindowState.LOADING;
            case FORM -> ConvertWindowState.FORM;
            case STARTING -> ConvertWindowState.STARTING;
            case RUNNING -> ConvertWindowState.RUNNING;
            case STOPPED -> ConvertWindowState.STOPPED;
            case DONE -> ConvertWindowState.DONE;
            case FAILED -> ConvertWindowState.FAILED;
        };
    }
}
