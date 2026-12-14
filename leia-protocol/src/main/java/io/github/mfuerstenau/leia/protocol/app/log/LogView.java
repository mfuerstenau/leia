package io.github.mfuerstenau.leia.protocol.app.log;

import io.github.mfuerstenau.leia.protocol.app.session.SessionView;
import java.util.List;
import java.util.Optional;

/**
 * What the log window shows (ADR 0087, ADR 0140, ADR 0151): the result of {@code startLogWindow},
 * {@code getLogWindow} and each of the log window's operations. Its lines come as a window around an
 * anchor, as the check's output does (ADR 0146).
 *
 * @param session the log window's session
 * @param version the version of this view, which goes up exactly when what it shows changes
 * @param level the level shown: the records at it and above
 * @param logged the level logged at now, which is the level shown unless {@code leia.log.level} asked
 *     for a more verbose one, or another window chose another
 * @param dropped how many of the oldest records leia let go of, since it keeps only the last
 * @param lineCount the lines of the records shown
 * @param widest the widest of those lines, in code points
 * @param follow whether the window follows the end, the newest record
 * @param anchor the line the window is around: the last one while following, else the frontend's top
 *     line
 * @param offset the position of the window's first line among the lines
 * @param lines the lines from {@code window} lines before the anchor to as many after it
 * @param copy the records shown, for the clipboard, in the view that {@code copyLog} answers and in
 *     none after
 */
public record LogView(
        long session,
        long version,
        LogLevel level,
        LogLevel logged,
        long dropped,
        int lineCount,
        int widest,
        boolean follow,
        int anchor,
        int offset,
        List<LogLine> lines,
        Optional<LogCopy> copy)
        implements SessionView {}
