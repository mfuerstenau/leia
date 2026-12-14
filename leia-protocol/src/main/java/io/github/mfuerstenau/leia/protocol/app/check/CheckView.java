package io.github.mfuerstenau.leia.protocol.app.check;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionView;
import java.util.List;
import java.util.Optional;

/**
 * What the check screen shows (ADR 0022, ADR 0093, ADR 0140, ADR 0146): the result of {@code
 * startCheckScreen}, {@code getCheckScreen} and each of the check screen's operations. Its indexes
 * come whole, its output as a window around an anchor.
 *
 * @param session the check screen's session
 * @param version the version of this view, which goes up exactly when what it shows changes
 * @param levels the levels a check can run at; none for a Lucene without levels (ADR 0045)
 * @param level the level the next check runs at
 * @param threadChoices the threads a check can run on, 1, 2, 4, … up to the processors; none for a
 *     Lucene that checks on one thread
 * @param threads the threads the next check runs on
 * @param listing where the listing of the indexes is
 * @param listingText what the screen says while the indexes aren't listed: being listed, or why they
 *     can't be
 * @param indexes the indexes of the open path, each with the segments of its latest commit, the
 *     marks and the outcome of the last check
 * @param marked whether anything is marked; the next check checks what is marked, or everything
 * @param check where the check is
 * @param status what the screen says of the check: what it does, how far it is, or how it went
 * @param tone how the status reads
 * @param unlisted what the last check found of indexes that aren't listed
 * @param lineCount the lines of the check's output so far
 * @param widest the widest of those lines, in code points
 * @param follow whether the output's window follows its end
 * @param anchor the line the window is around: the last one while following, else the frontend's
 *     top line
 * @param offset the position of the window's first line in the output
 * @param lines the output from {@code window} lines before the anchor to as many after it
 */
public record CheckView(
        long session,
        long version,
        List<CheckLevel> levels,
        int level,
        List<Integer> threadChoices,
        int threads,
        CheckListing listing,
        Optional<Message> listingText,
        List<CheckIndexRow> indexes,
        boolean marked,
        CheckState check,
        Message status,
        CheckTone tone,
        List<CheckUnlisted> unlisted,
        int lineCount,
        int widest,
        boolean follow,
        int anchor,
        int offset,
        List<CheckOutputLine> lines)
        implements SessionView {}
