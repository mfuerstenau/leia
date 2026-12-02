package io.github.mfuerstenau.leia.client.check;

import io.github.mfuerstenau.leia.client.check.CheckModel.State;
import io.github.mfuerstenau.leia.client.check.CheckModel.Targets;
import io.github.mfuerstenau.leia.client.session.Slice;
import io.github.mfuerstenau.leia.client.values.IndexFormat;
import io.github.mfuerstenau.leia.protocol.app.check.CheckIndexRow;
import io.github.mfuerstenau.leia.protocol.app.check.CheckLevel;
import io.github.mfuerstenau.leia.protocol.app.check.CheckListing;
import io.github.mfuerstenau.leia.protocol.app.check.CheckOutputLine;
import io.github.mfuerstenau.leia.protocol.app.check.CheckSegmentRow;
import io.github.mfuerstenau.leia.protocol.app.check.CheckState;
import io.github.mfuerstenau.leia.protocol.app.check.CheckTone;
import io.github.mfuerstenau.leia.protocol.app.check.CheckUnlisted;
import io.github.mfuerstenau.leia.protocol.app.check.CheckView;
import io.github.mfuerstenau.leia.protocol.check.CheckIndexResult;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetIndex;
import io.github.mfuerstenau.leia.protocol.check.IndexCheck;
import java.util.List;
import java.util.Optional;

/** Makes the check screen's view from its model (ADR 0146). */
final class CheckViews {

    /** Where the output's window is: following its end, or around the frontend's top line. */
    record Output(boolean follow, int top, int window) {

        /** The line the window is around, in an output of {@code count} lines. */
        int anchor(int count) {
            int last = Math.max(count - 1, 0);
            return follow ? last : Math.clamp(top, 0, last);
        }
    }

    private CheckViews() {}

    /**
     * The view of {@code model} as session {@code session}'s version {@code version}, the indexes named
     * below {@code path}, with the output's window at {@code output}.
     */
    static CheckView of(CheckModel model, long session, long version, String path, Output output) {
        int count = model.fromLine();
        int anchor = output.anchor(count);
        Slice slice = Slice.around(anchor, count, output.window());
        List<CheckOutputLine> lines = model.lines(slice.from(), slice.to()).stream()
                .map(CheckModel::outputText)
                .map(text -> new CheckOutputLine(text, CheckModel.lineTone(text)))
                .toList();
        return new CheckView(
                session,
                version,
                model.levelChoices().stream()
                        .map(level -> new CheckLevel(level, CheckModel.levelName(level)))
                        .toList(),
                model.level(),
                model.threadChoices(),
                model.threads(),
                listing(model.targets()),
                model.listing(),
                model.indexes().stream().map(index -> row(model, path, index)).toList(),
                model.anyMarked(),
                state(model.state()),
                model.statusText(),
                tone(model.state()),
                unlisted(model, path),
                count,
                model.widest(),
                output.follow(),
                anchor,
                slice.from(),
                lines);
    }

    private static CheckIndexRow row(CheckModel model, String path, CheckTargetIndex index) {
        IndexCheck outcome = model.outcome(index);
        return new CheckIndexRow(
                IndexFormat.relative(path, index.path()),
                index,
                model.mark(index),
                Optional.ofNullable(outcome),
                outcome == null ? List.of() : CheckModel.indexProblems(outcome),
                index.segments().stream()
                        .map(segment -> new CheckSegmentRow(
                                segment,
                                model.isMarked(index, segment.name()),
                                Optional.ofNullable(model.outcome(index, segment))))
                        .toList());
    }

    private static List<CheckUnlisted> unlisted(CheckModel model, String path) {
        if (!(model.state() instanceof State.Done(CheckIndexResult result))) {
            return List.of();
        }
        boolean named = result.indexes().size() > 1;
        return model.unlisted().stream()
                .map(index -> new CheckUnlisted(
                        IndexFormat.relative(path, index.path()),
                        named,
                        index,
                        CheckModel.indexSummary(index),
                        CheckModel.indexProblems(index)))
                .toList();
    }

    private static CheckListing listing(Targets targets) {
        return switch (targets) {
            case Targets.NotLoaded _ -> CheckListing.NOT_LOADED;
            case Targets.Loading _ -> CheckListing.LOADING;
            case Targets.Loaded _ -> CheckListing.LOADED;
            case Targets.Failed _ -> CheckListing.FAILED;
        };
    }

    private static CheckState state(State state) {
        return switch (state) {
            case State.Idle _ -> CheckState.IDLE;
            case State.Running _ -> CheckState.RUNNING;
            case State.Done _ -> CheckState.DONE;
            case State.Failed _ -> CheckState.FAILED;
            case State.Stopped _ -> CheckState.STOPPED;
        };
    }

    private static CheckTone tone(State state) {
        return switch (state) {
            case State.Done(CheckIndexResult result) -> CheckModel.passed(result) ? CheckTone.OK : CheckTone.BAD;
            case State.Failed _ -> CheckTone.BAD;
            case State.Idle _, State.Running _, State.Stopped _ -> CheckTone.PLAIN;
        };
    }
}
