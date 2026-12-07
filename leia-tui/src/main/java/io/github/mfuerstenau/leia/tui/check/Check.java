package io.github.mfuerstenau.leia.tui.check;

import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.DO;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.MOVE;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.panel;

import dev.tamboui.layout.Constraint;
import dev.tamboui.layout.Layout;
import dev.tamboui.layout.Rect;
import dev.tamboui.style.Style;
import dev.tamboui.terminal.Frame;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import dev.tamboui.text.Text;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.widgets.block.Block;
import dev.tamboui.widgets.paragraph.Paragraph;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.check.CheckIndexRow;
import io.github.mfuerstenau.leia.protocol.app.check.CheckLevel;
import io.github.mfuerstenau.leia.protocol.app.check.CheckLineTone;
import io.github.mfuerstenau.leia.protocol.app.check.CheckListing;
import io.github.mfuerstenau.leia.protocol.app.check.CheckMark;
import io.github.mfuerstenau.leia.protocol.app.check.CheckOutputLine;
import io.github.mfuerstenau.leia.protocol.app.check.CheckSegmentRow;
import io.github.mfuerstenau.leia.protocol.app.check.CheckState;
import io.github.mfuerstenau.leia.protocol.app.check.CheckUnlisted;
import io.github.mfuerstenau.leia.protocol.app.check.CheckView;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetIndex;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetSegment;
import io.github.mfuerstenau.leia.protocol.check.IndexCheck;
import io.github.mfuerstenau.leia.protocol.check.SegmentCheck;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.Keys;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The check screen (ADR 0022, ADR 0093): runs Lucene's {@code CheckIndex} on the indexes of the open
 * path, with or without a reader. The panel on top lists each index with the segments of its latest
 * commit, to mark what to check (everything if nothing is marked), and says what is broken once a
 * check is done; the output below shows {@code CheckIndex}'s report as it arrives and follows its
 * end.
 *
 * <p>What it lists, marks and checks is the {@link CheckView} of the check screen's session in
 * leia-client (ADR 0136, ADR 0146); its keys become the session's operations. This class keeps the
 * cursor, the focus, the scroll of both panels and the drawing. Esc stops the check at once (ADR 0034
 * §10).
 */
public final class Check {

    /** The words of the app, in its language. */
    private final Words words;

    public Check(Words words) {
        this.words = words;
    }

    /** How many lines of the output the view carries on either side of its anchor: more than a screen shows. */
    public static final int WINDOW = 200;

    /** The summary takes at most this share of the screen, in percent. */
    private static final int SUMMARY_SHARE = 50;

    private static final int PAGE = 10;

    /** How far ←/→ scroll the output sideways. */
    private static final int COLUMN_STEP = 20;

    private enum Focus {
        TARGETS,
        OUTPUT
    }

    /** What a key asks for. */
    public sealed interface Input {

        /** The key was this screen's, and asks for nothing of the session. */
        record Consumed() implements Input {}

        /** The key asks for what this Lucene's check doesn't have, such as levels (ADR 0045). */
        record Unsupported(String what) implements Input {}
    }

    /** An operation of the check screen's session (ADR 0146). */
    public sealed interface Op extends Input {

        /** Marks or clears the index at {@code index}, or its segment {@code segment} if not null. */
        record Toggle(int index, @Nullable String segment) implements Op {}

        record ToggleAll() implements Op {}

        record SetLevel(int level) implements Op {}

        record SetThreads(int threads) implements Op {}

        /** Starts a check of what is marked, or of everything. */
        record Run() implements Op {}

        record Cancel() implements Op {}

        record ListAgain() implements Op {}

        /** Moves the output's window to the top line {@code top}, or to the end, which it then follows. */
        record ScrollOutput(int top, boolean follow) implements Op {}
    }

    /** A row of the list: an index, or one of its segments ({@code segment} null for the index itself). */
    private record Row(int index, @Nullable String segment) {}

    /** A line of the list: the row it belongs to, or -1 for a line above the rows. */
    private record Entry(Line line, int row) {}

    /** The view shown; null before the session's first. */
    private @Nullable CheckView view;

    private Focus focus = Focus.TARGETS;

    /** The row the cursor is on. */
    private int cursor;

    private int summaryScroll;

    /** The first output line shown, unless the output follows its end. */
    private int outputScroll;

    /**
     * Whether the output shows its end as lines arrive. The session's view says so too, but a frame
     * drawn before a scroll's answer has come must not take the old view's word for it.
     */
    private boolean follow = true;

    /** The first column of the output shown, for lines wider than the panel. */
    private int outputColumn;

    /** How many output lines the last frame showed, for paging and following. */
    private int outputRows = 1;

    /** The check screen's session, or 0 before its first view. */
    public long session() {
        return view == null ? 0 : view.session();
    }

    /** The view shown; null before the session's first. */
    public @Nullable CheckView view() {
        return view;
    }

    /** Shows {@code next}, unless a newer view of the same session is shown. */
    public void show(CheckView next) {
        CheckView before = view;
        if (before != null && before.session() == next.session() && before.version() >= next.version()) {
            return;
        }
        view = next;
        if (before == null || before.session() != next.session()) {
            focus = Focus.TARGETS;
            cursor = 0;
            summaryScroll = 0;
            outputScroll = 0;
            outputColumn = 0;
            follow = next.follow();
        }
        List<Row> rows = rows(next);
        if (!rows.isEmpty()) {
            // While the targets are listed again, the cursor stays where it was.
            cursor = Math.clamp(cursor, 0, rows.size() - 1);
        }
    }

    /** Whether a check runs. */
    public boolean running() {
        return view != null && view.check() == CheckState.RUNNING;
    }

    public Optional<Input> handleKey(KeyEvent key) {
        CheckView shown = view;
        if (shown == null) {
            return Optional.empty();
        }
        KeyCode code = key.code();
        if (code == KeyCode.ENTER) {
            if (running()) {
                return consumed();
            }
            summaryScroll = 0;
            outputScroll = 0;
            outputColumn = 0;
            // A new check's output follows its end, as its session's does.
            follow = true;
            // The arrow keys scroll the report from now on.
            focus = Focus.OUTPUT;
            return Optional.of(new Op.Run());
        }
        if (key.isChar('l')) {
            return nextLevel(shown);
        }
        if (key.isChar('t')) {
            return nextThreads(shown);
        }
        if (key.isChar('r')) {
            return Optional.of(new Op.ListAgain());
        }
        if (code == KeyCode.TAB) {
            focus = focus == Focus.TARGETS ? Focus.OUTPUT : Focus.TARGETS;
            return consumed();
        }
        if (focus == Focus.OUTPUT) {
            return scrollOutput(key, shown);
        }
        List<Row> rows = rows(shown);
        if (rows.isEmpty()) {
            scrollSummary(key);
            return consumed();
        }
        return targetsKey(key, rows);
    }

    private static Optional<Input> consumed() {
        return Optional.of(new Input.Consumed());
    }

    /** {@code l}: the next level, from the slowest back to the first; nothing while a check runs. */
    private Optional<Input> nextLevel(CheckView shown) {
        List<CheckLevel> levels = shown.levels();
        if (levels.isEmpty()) {
            return Optional.of(new Input.Unsupported(words.t("common-check-level")));
        }
        if (running()) {
            return consumed();
        }
        int at = 0;
        for (int i = 0; i < levels.size(); i++) {
            if (levels.get(i).level() == shown.level()) {
                at = i;
            }
        }
        return Optional.of(new Op.SetLevel(levels.get((at + 1) % levels.size()).level()));
    }

    /** {@code t}: the next of the thread choices, after the last the first; nothing while a check runs. */
    private Optional<Input> nextThreads(CheckView shown) {
        List<Integer> choices = shown.threadChoices();
        if (choices.isEmpty()) {
            return Optional.of(new Input.Unsupported(words.t("common-check-threads")));
        }
        if (running()) {
            return consumed();
        }
        int next = choices.stream()
                .filter(threads -> threads > shown.threads())
                .findFirst()
                .orElse(choices.getFirst());
        return Optional.of(new Op.SetThreads(next));
    }

    /** Moves the cursor, and marks with Space and {@code a}, unless a check runs. */
    private Optional<Input> targetsKey(KeyEvent key, List<Row> rows) {
        switch (key.code()) {
            case DOWN -> moveCursor(1, rows);
            case UP -> moveCursor(-1, rows);
            case PAGE_DOWN -> moveCursor(PAGE, rows);
            case PAGE_UP -> moveCursor(-PAGE, rows);
            case HOME -> cursorTo(0, rows);
            case END -> cursorTo(Integer.MAX_VALUE, rows);
            case CHAR -> {
                return charKey(key.codePoint(), rows);
            }
            default -> {
                // Not a key of the list.
            }
        }
        return consumed();
    }

    /** The character keys of the list; Space is one too. */
    private Optional<Input> charKey(int codePoint, List<Row> rows) {
        switch (codePoint) {
            case 'j' -> moveCursor(1, rows);
            case 'k' -> moveCursor(-1, rows);
            case 'g' -> cursorTo(0, rows);
            case 'G' -> cursorTo(Integer.MAX_VALUE, rows);
            case ' ' -> {
                if (running()) {
                    return consumed();
                }
                Row row = rows.get(cursor);
                return Optional.of(new Op.Toggle(row.index(), row.segment()));
            }
            case 'a' -> {
                return running() ? consumed() : Optional.of(new Op.ToggleAll());
            }
            default -> {
                // Not a key of the list.
            }
        }
        return consumed();
    }

    private void moveCursor(int by, List<Row> rows) {
        cursorTo(cursor + by, rows);
    }

    private void cursorTo(int row, List<Row> rows) {
        cursor = Math.clamp(row, 0, Math.max(rows.size() - 1, 0));
    }

    /** The rows of the list: each index, then its segments. */
    private static List<Row> rows(CheckView shown) {
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < shown.indexes().size(); i++) {
            rows.add(new Row(i, null));
            for (CheckSegmentRow segment : shown.indexes().get(i).segments()) {
                rows.add(new Row(i, segment.target().name()));
            }
        }
        return rows;
    }

    private void scrollSummary(KeyEvent key) {
        summaryScroll = switch (key.code()) {
            case DOWN -> summaryScroll + 1;
            case UP -> summaryScroll - 1;
            case PAGE_DOWN -> summaryScroll + PAGE;
            case PAGE_UP -> summaryScroll - PAGE;
            case HOME -> 0;
            case END -> Integer.MAX_VALUE;
            case CHAR ->
                switch (key.codePoint()) {
                    case 'j' -> summaryScroll + 1;
                    case 'k' -> summaryScroll - 1;
                    case 'g' -> 0;
                    case 'G' -> Integer.MAX_VALUE;
                    default -> summaryScroll;
                };
            default -> summaryScroll;
        };
        summaryScroll = Math.max(summaryScroll, 0);
    }

    /**
     * Scrolls the output: sideways here, up and down through the session, which moves the window of
     * lines the view carries; at the end, the output follows it.
     */
    private Optional<Input> scrollOutput(KeyEvent key, CheckView shown) {
        int page = Math.max(outputRows, 1);
        int last = lastOutputScroll(shown);
        int from = follow ? last : Math.min(outputScroll, last);
        int scroll;
        switch (key.code()) {
            case DOWN -> scroll = from + 1;
            case UP -> scroll = from - 1;
            case PAGE_DOWN -> scroll = from + page;
            case PAGE_UP -> scroll = from - page;
            case HOME -> scroll = 0;
            case END -> scroll = last;
            case RIGHT -> {
                outputColumn += COLUMN_STEP;
                return consumed();
            }
            case LEFT -> {
                outputColumn = Math.max(outputColumn - COLUMN_STEP, 0);
                return consumed();
            }
            case CHAR -> {
                switch (key.codePoint()) {
                    case 'j' -> scroll = from + 1;
                    case 'k' -> scroll = from - 1;
                    case 'g' -> scroll = 0;
                    case 'G' -> scroll = last;
                    default -> {
                        return consumed();
                    }
                }
            }
            default -> {
                return consumed();
            }
        }
        outputScroll = Math.clamp(scroll, 0, last);
        boolean following = outputScroll >= last;
        if (outputScroll == from && following == follow) {
            return consumed();
        }
        follow = following;
        return Optional.of(new Op.ScrollOutput(outputScroll, following));
    }

    /** The scroll that shows the last line at the bottom. */
    private int lastOutputScroll(CheckView shown) {
        return Math.max(shown.lineCount() - outputRows, 0);
    }

    /** The keys of the screen (ADR 0120); while it runs, the app's Esc cancels it. */
    public Keys keys() {
        CheckView shown = view;
        if (shown == null || running()) {
            return Keys.builder(words)
                    .more(MOVE, "←→", "tui-key-scroll-the-output")
                    .build();
        }
        // The title says the level and the threads.
        return Keys.builder(words)
                .more(MOVE, "←→", "tui-key-scroll-the-output")
                .key(DO, "⏎", shown.marked() ? "tui-key-check-marked" : "tui-key-check-all")
                .key(DO, "Space", "tui-key-mark")
                .key(DO, "a", "tui-key-mark-all")
                .moreIf(!shown.levels().isEmpty(), DO, "l", "tui-key-level")
                .moreIf(!shown.threadChoices().isEmpty(), DO, "t", "tui-key-threads")
                .key(DO, "r", "tui-key-list-again")
                .build();
    }

    public void render(Frame frame, Rect area) {
        CheckView shown = view;
        if (shown == null) {
            frame.renderWidget(
                    Paragraph.builder()
                            .text(Text.from(Line.from(words.t("common-check-listing"))))
                            .block(panel(" " + words.t("common-place-check") + " ", true))
                            .build(),
                    area);
            return;
        }
        List<Entry> summary = summaryEntries(shown);
        int maxSummary = Math.max(area.height() * SUMMARY_SHARE / 100, 3);
        // Wrapped, plus the borders.
        int innerWidth = Math.max(area.width() - 2, 1);
        List<Line> wrapped = new ArrayList<>();
        int cursorLine = -1;
        int cursorEntry = rows(shown).isEmpty() ? -1 : cursor;
        for (Entry entry : summary) {
            if (entry.row() == cursorEntry && cursorLine < 0) {
                cursorLine = wrapped.size();
            }
            Line line = entry.row() == cursorEntry && focus == Focus.TARGETS
                    ? entry.line().patchStyle(Panels.highlight(true))
                    : entry.line();
            wrapped.addAll(Panels.wrap(List.of(line), innerWidth));
        }
        int summaryRows = wrapped.size();
        int summaryHeight = Math.min(summaryRows + 2, maxSummary);
        List<Rect> parts = Layout.vertical()
                .constraints(Constraint.length(summaryHeight), Constraint.fill())
                .split(area);
        Rect summaryArea = parts.get(0);
        Rect outputArea = parts.get(1);

        int visible = summaryHeight - 2;
        if (cursorLine >= 0 && focus == Focus.TARGETS) {
            // The cursor stays in view.
            summaryScroll = Math.clamp(summaryScroll, cursorLine - visible + 1, cursorLine);
        }
        // TamboUI scrolls no further than to show the last line at the bottom, so the scroll stops
        // there too (ADR 0034 §10).
        summaryScroll = Math.clamp(summaryScroll, 0, Math.max(summaryRows - visible, 0));
        frame.renderWidget(
                Paragraph.builder()
                        .text(Text.from(wrapped))
                        .scroll(summaryScroll)
                        .block(panel(" " + words.t("common-place-check") + title(shown) + " ", focus == Focus.TARGETS))
                        .build(),
                summaryArea);

        outputRows = Math.max(outputArea.height() - 2, 1);
        if (follow) {
            outputScroll = lastOutputScroll(shown);
        }
        outputScroll = Math.min(outputScroll, lastOutputScroll(shown));
        int count = shown.lineCount();
        String title = " "
                + words.t(
                        "tui-check-output",
                        Arg.number("from", outputScroll + 1L),
                        Arg.number("to", Math.min(outputScroll + outputRows, count)),
                        Arg.number("lines", count))
                + " ";
        Block block = panel(title, focus == Focus.OUTPUT);
        int inner = block.inner(outputArea).width();
        // TamboUI's Paragraph doesn't scroll sideways, so the lines are cut here.
        outputColumn = Math.clamp(outputColumn, 0, Math.max(shown.widest() - inner, 0));
        List<Line> lines = new ArrayList<>();
        for (int line = outputScroll; line < Math.min(outputScroll + outputRows, count); line++) {
            // The window covers what is shown once the scroll's answer is in.
            int at = line - shown.offset();
            lines.add(
                    at >= 0 && at < shown.lines().size()
                            ? outputLine(shown.lines().get(at))
                            : Line.from(""));
        }
        frame.renderWidget(
                Paragraph.builder().text(Text.from(lines)).block(block).build(), outputArea);
    }

    private Line outputLine(CheckOutputLine line) {
        return Line.styled(fromColumn(line.text(), outputColumn), outputStyle(line.tone()));
    }

    /** The level and threads of the next check, in the panel's title: {@code (level 2, integrity · 4 threads)}. */
    private String title(CheckView shown) {
        List<String> parts = new ArrayList<>();
        shown.levels().stream()
                .filter(level -> level.level() == shown.level())
                .findFirst()
                .ifPresent(level -> parts.add(words.t(
                        "tui-check-level",
                        Arg.text("level", Integer.toString(level.level())),
                        Arg.text("name", words.text(level.name())))));
        if (!shown.threadChoices().isEmpty()) {
            parts.add(words.counted("common-count-threads", shown.threads()));
        }
        return parts.isEmpty() ? "" : " (" + String.join(" · ", parts) + ")";
    }

    private List<Entry> summaryEntries(CheckView shown) {
        List<Entry> entries = new ArrayList<>();
        for (Line line : headlines(shown)) {
            entries.add(new Entry(line, -1));
        }
        int r = 0;
        for (CheckIndexRow index : shown.indexes()) {
            entries.add(new Entry(indexRow(index), r));
            for (Message problem : index.problems()) {
                entries.add(new Entry(
                        Line.styled(
                                "    " + words.text(problem), Palette.current().error()),
                        r));
            }
            r++;
            for (CheckSegmentRow segment : index.segments()) {
                entries.add(new Entry(segmentRow(segment), r));
                Optional<String> error = segment.outcome().flatMap(SegmentCheck::error);
                if (error.isPresent()) {
                    entries.add(new Entry(
                            Line.styled(
                                    "        " + error.get(), Palette.current().error()),
                            r));
                }
                r++;
            }
        }
        // What was checked but isn't listed, such as an index that came after the list was fetched.
        for (CheckUnlisted index : shown.unlisted()) {
            indexLines(index).forEach(line -> entries.add(new Entry(line, -1)));
        }
        return entries;
    }

    private static String box(CheckMark mark) {
        return switch (mark) {
            case NONE -> "[ ]";
            case SOME -> "[-]";
            case ALL -> "[x]";
        };
    }

    /** The row of an index, with its marks and, once checked, whether it passed. */
    private Line indexRow(CheckIndexRow row) {
        CheckTargetIndex index = row.target();
        List<Span> spans = new ArrayList<>();
        spans.add(Span.raw(box(row.mark()) + " "));
        row.outcome()
                .ifPresent(outcome -> spans.add(
                        outcome.clean()
                                ? Span.styled("✓ ", Palette.current().success())
                                : Span.styled("✗ ", Palette.current().error())));
        spans.add(Span.styled(row.name(), Palette.current().heading()));
        if (index.skipped()) {
            spans.add(Span.raw(" " + words.t("tui-check-skipped")));
        }
        spans.add(Span.raw(index.error()
                .map(error -> ": " + error)
                .orElseGet(() -> index.segmentsFile()
                        .map(file -> "  " + file + ", "
                                + words.counted(
                                        "common-count-segments",
                                        index.segments().size()))
                        .orElse(""))));
        return Line.from(spans);
    }

    private Line segmentRow(CheckSegmentRow row) {
        CheckTargetSegment segment = row.target();
        List<Span> spans = new ArrayList<>();
        spans.add(Span.raw("    " + box(row.marked() ? CheckMark.ALL : CheckMark.NONE) + " "));
        row.outcome()
                .ifPresent(outcome -> spans.add(
                        outcome.error().isEmpty()
                                ? Span.styled("✓ ", Palette.current().success())
                                : Span.styled("✗ ", Palette.current().error())));
        spans.add(Span.styled(segment.name(), Palette.current().heading()));
        spans.add(Span.raw("  " + words.counted("common-count-docs", segment.maxDoc())
                + segment.sizeBytes().stream()
                        .mapToObj(size -> ", " + words.size(size))
                        .findFirst()
                        .orElse("")));
        return Line.from(spans);
    }

    /** The lines above the list: what the screen does, or how the check went. */
    private List<Line> headlines(CheckView view) {
        List<Line> shown = new ArrayList<>();
        // The client words the status; the key that cancels a running check is this screen's.
        String status = words.text(view.status())
                + (view.check() == CheckState.RUNNING
                        ? " " + words.t("tui-check-cancels", Arg.text("key", words.keys("Esc")))
                        : "");
        if (view.check() == CheckState.FAILED) {
            shown.add(Line.styled(status, Palette.current().error()));
        } else {
            shown.add(
                    switch (view.tone()) {
                        case BAD ->
                            Line.styled(
                                    status,
                                    Palette.current()
                                            .heading()
                                            .patch(Palette.current().error()));
                        case OK ->
                            Line.styled(
                                    status,
                                    Palette.current()
                                            .heading()
                                            .patch(Palette.current().success()));
                        case PLAIN -> Line.from(status);
                    });
        }
        // The view's words are a frontend's own; the key that tries again is this screen's.
        words.text(view.listingText())
                .ifPresent(listing -> shown.add(Line.from(
                        view.listing() == CheckListing.FAILED
                                ? listing + " " + words.t("tui-check-list-again", Arg.text("key", words.keys("r")))
                                : listing)));
        return shown;
    }

    private List<Line> indexLines(CheckUnlisted unlisted) {
        IndexCheck index = unlisted.check();
        List<Span> head = new ArrayList<>();
        head.add(
                index.clean()
                        ? Span.styled("✓ ", Palette.current().success())
                        : Span.styled("✗ ", Palette.current().error()));
        if (unlisted.named()) {
            head.add(Span.styled(unlisted.name(), Palette.current().heading()));
            if (index.skipped()) {
                head.add(Span.raw(" " + words.t("tui-check-skipped")));
            }
            head.add(Span.raw(": "));
        }
        head.add(Span.raw(words.text(unlisted.summary())));
        List<Line> shown = new ArrayList<>();
        shown.add(Line.from(head));
        for (Message problem : unlisted.problems()) {
            shown.add(
                    Line.styled("    " + words.text(problem), Palette.current().error()));
        }
        for (SegmentCheck segment : index.segments()) {
            segment.error()
                    .ifPresent(error -> shown.add(Line.styled(
                            "    " + segment.name() + " (" + words.counted("common-count-docs", segment.maxDoc()) + ", "
                                    + words.size(segment.sizeBytes()) + "): " + error,
                            Palette.current().error())));
        }
        return shown;
    }

    /** Errors in red, warnings in yellow. */
    static Style outputStyle(CheckLineTone tone) {
        return switch (tone) {
            case ERROR -> Palette.current().error();
            case WARNING -> Palette.current().warning();
            case PLAIN -> Style.EMPTY;
        };
    }

    /** {@code text} from its code point {@code column} on. */
    private static String fromColumn(String text, int column) {
        int length = text.codePointCount(0, text.length());
        return column >= length ? "" : text.substring(text.offsetByCodePoints(0, column));
    }
}
