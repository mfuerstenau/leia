package io.github.mfuerstenau.leia.client.log;

import io.github.mfuerstenau.leia.client.session.Slice;
import io.github.mfuerstenau.leia.protocol.app.log.LogCopy;
import io.github.mfuerstenau.leia.protocol.app.log.LogLevel;
import io.github.mfuerstenau.leia.protocol.app.log.LogLine;
import io.github.mfuerstenau.leia.protocol.app.log.LogView;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;
import org.jspecify.annotations.Nullable;

/** The {@link LogView} of a {@link LogModel} (ADR 0151), and its levels as the protocol's. */
final class LogViews {

    /** Where the window of lines is: following the end, or around the frontend's top line. */
    record Output(boolean follow, int top, int window) {

        /** The line the window is around, among {@code count} lines. */
        int anchor(int count) {
            int last = Math.max(count - 1, 0);
            return follow ? last : Math.clamp(top, 0, last);
        }
    }

    private LogViews() {}

    /** The view of {@code model} for session {@code session}, with its window at {@code output}. */
    static LogView of(LogModel model, long session, long version, Output output, @Nullable LogCopy copy) {
        List<LogModel.Line> all = model.lines();
        int count = all.size();
        int anchor = output.anchor(count);
        Slice slice = Slice.around(anchor, count, output.window());
        List<LogLine> lines = slice.of(all).stream()
                .map(line -> new LogLine(line.text(), level(line.level())))
                .toList();
        return new LogView(
                session,
                version,
                level(model.filter()),
                level(model.buffer().logged()),
                model.buffer().dropped(),
                count,
                model.widest(),
                output.follow(),
                anchor,
                slice.from(),
                lines,
                Optional.ofNullable(copy));
    }

    /** {@code level} as the step that shows it; the steps are named as the protocol's levels. */
    static LogLevel level(Level level) {
        return LogLevel.valueOf(LogModel.nearest(level).getName());
    }

    /** The {@code java.util.logging} level of {@code level}. */
    static Level javaLevel(LogLevel level) {
        return Level.parse(level.name());
    }
}
