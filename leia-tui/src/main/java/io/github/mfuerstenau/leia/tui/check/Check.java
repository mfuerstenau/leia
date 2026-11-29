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
import io.github.mfuerstenau.leia.client.check.CheckModel;
import io.github.mfuerstenau.leia.client.check.CheckModel.Mark;
import io.github.mfuerstenau.leia.client.check.CheckModel.Request;
import io.github.mfuerstenau.leia.client.check.CheckModel.Row;
import io.github.mfuerstenau.leia.client.check.CheckModel.State;
import io.github.mfuerstenau.leia.client.values.IndexFormat;
import io.github.mfuerstenau.leia.protocol.check.CheckIndexResult;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetIndex;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetSegment;
import io.github.mfuerstenau.leia.protocol.check.GetCheckIndexResult;
import io.github.mfuerstenau.leia.protocol.check.GetCheckTargetsResult;
import io.github.mfuerstenau.leia.protocol.check.IndexCheck;
import io.github.mfuerstenau.leia.protocol.check.SegmentCheck;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.Keys;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/**
 * The check screen (ADR 0022, ADR 0093): runs Lucene's {@code CheckIndex} on the indexes of the open
 * path, with or without a reader. The panel on top lists each index with the segments of its latest
 * commit, to mark what to check (everything if nothing is marked), and says what is broken once a
 * check is done; the output below shows {@code CheckIndex}'s report as it arrives and follows its
 * end.
 *
 * <p>What it lists, marks and checks is leia-client's {@link CheckModel} (ADR 0136); this class
 * keeps the focus, the scroll of both panels and the drawing. Esc stops the check at once (ADR 0034
 * §10).
 */
public final class Check {

    /** The summary takes at most this share of the screen, in percent. */
    private static final int SUMMARY_SHARE = 50;

    private static final int PAGE = 10;

    /** How far ←/→ scroll the output sideways. */
    private static final int COLUMN_STEP = 20;

    private enum Focus {
        TARGETS,
        OUTPUT
    }

    /** A line of the list: the row it belongs to, or -1 for a line above the rows. */
    private record Entry(Line line, int row) {}

    private final CheckModel model;

    /** The opened path, which the index directories are shown relative to. */
    private final String path;

    private Focus focus = Focus.TARGETS;
    private int summaryScroll;

    /** The first output line shown. */
    private int outputScroll;

    /** Whether the output shows its end as lines arrive. */
    private boolean follow = true;

    /** The first column of the output shown, for lines wider than the panel. */
    private int outputColumn;

    /** How many output lines the last frame showed, for paging and following. */
    private int outputRows = 1;

    /**
     * The check screen of the path opened as {@code path}, with {@code l} and levels if {@code levels},
     * and {@code t} and threads if {@code threads}.
     */
    public Check(String path, boolean levels, boolean threads) {
        this(path, levels, threads, Runtime.getRuntime().availableProcessors());
    }

    /** As {@link #Check(String, boolean, boolean)}, for a JVM with {@code processors}. */
    Check(String path, boolean levels, boolean threads, int processors) {
        this.path = path;
        this.model = new CheckModel(levels, threads, processors);
    }

    /** Fetches the indexes with their segments, the first time the screen is shown. */
    public Optional<Request> initialRequest() {
        return model.initialRequest();
    }

    /** Shows the indexes and segments, keeping the marks of those that are still there. */
    public void targetsLoaded(GetCheckTargetsResult result) {
        model.targetsLoaded(result);
    }

    public void targetsFailed(String error) {
        model.targetsFailed(error);
    }

    public boolean running() {
        return model.running();
    }

    /** The job to poll, once the backend has started it: its check id and job id. */
    public Optional<long[]> job() {
        return model.job();
    }

    /** The first line the next poll asks for: the lines there are. */
    public int fromLine() {
        return model.fromLine();
    }

    /**
     * The job of check {@code checkId} has started. If that check was stopped meanwhile, returns the
     * job to cancel.
     */
    public OptionalLong started(long checkId, long jobId) {
        return model.started(checkId, jobId);
    }

    /** Adds the new lines of check {@code checkId}, and shows the outcome once it is there. */
    public void progress(long checkId, GetCheckIndexResult result) {
        model.progress(checkId, result);
    }

    public void failed(long checkId, String error) {
        model.failed(checkId, error);
    }

    /**
     * Esc: stops the running check at once. Returns its job to cancel, if it has started; a job that
     * starts later is cancelled then.
     */
    public OptionalLong cancel() {
        return model.cancel();
    }

    /** A reopen stopped the backend's jobs, the running check among them. */
    public void stoppedByReopen() {
        model.stoppedByReopen();
    }

    public Optional<Request> handleKey(KeyEvent key) {
        KeyCode code = key.code();
        if (code == KeyCode.ENTER) {
            Optional<Request> start = model.start();
            if (start.isPresent()) {
                summaryScroll = 0;
                outputScroll = 0;
                outputColumn = 0;
                follow = true;
                // The arrow keys scroll the report from now on.
                focus = Focus.OUTPUT;
            }
            return start;
        }
        if (key.isChar('l')) {
            return model.nextLevel();
        }
        if (key.isChar('t')) {
            return model.nextThreads();
        }
        if (key.isChar('r')) {
            return model.listAgain();
        }
        if (code == KeyCode.TAB) {
            focus = focus == Focus.TARGETS ? Focus.OUTPUT : Focus.TARGETS;
            return Optional.empty();
        }
        if (focus == Focus.TARGETS) {
            if (model.rows().isEmpty()) {
                scrollSummary(key);
            } else {
                targetsKey(key);
            }
        } else {
            scrollOutput(key);
        }
        return Optional.empty();
    }

    /** Moves the cursor, and marks with Space and {@code a}, unless a check runs. */
    private void targetsKey(KeyEvent key) {
        switch (key.code()) {
            case DOWN -> model.moveCursor(1);
            case UP -> model.moveCursor(-1);
            case PAGE_DOWN -> model.moveCursor(PAGE);
            case PAGE_UP -> model.moveCursor(-PAGE);
            case HOME -> model.cursorTo(0);
            case END -> model.cursorTo(Integer.MAX_VALUE);
            case CHAR -> charKey(key.codePoint());
            default -> {
                // Not a key of the list.
            }
        }
    }

    /** The character keys of the list; Space is one too. */
    private void charKey(int codePoint) {
        switch (codePoint) {
            case 'j' -> model.moveCursor(1);
            case 'k' -> model.moveCursor(-1);
            case 'g' -> model.cursorTo(0);
            case 'G' -> model.cursorTo(Integer.MAX_VALUE);
            case ' ' -> model.toggle();
            case 'a' -> model.toggleAll();
            default -> {
                // Not a key of the list.
            }
        }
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

    private void scrollOutput(KeyEvent key) {
        int page = Math.max(outputRows, 1);
        int last = lastOutputScroll();
        int scroll;
        switch (key.code()) {
            case DOWN -> scroll = outputScroll + 1;
            case UP -> scroll = outputScroll - 1;
            case PAGE_DOWN -> scroll = outputScroll + page;
            case PAGE_UP -> scroll = outputScroll - page;
            case HOME -> scroll = 0;
            case END -> scroll = last;
            case RIGHT -> {
                outputColumn += COLUMN_STEP;
                return;
            }
            case LEFT -> {
                outputColumn = Math.max(outputColumn - COLUMN_STEP, 0);
                return;
            }
            case CHAR -> {
                switch (key.codePoint()) {
                    case 'j' -> scroll = outputScroll + 1;
                    case 'k' -> scroll = outputScroll - 1;
                    case 'g' -> scroll = 0;
                    case 'G' -> scroll = last;
                    default -> {
                        return;
                    }
                }
            }
            default -> {
                return;
            }
        }
        outputScroll = Math.clamp(scroll, 0, last);
        follow = outputScroll >= last;
    }

    /** The scroll that shows the last line at the bottom. */
    private int lastOutputScroll() {
        return Math.max(model.fromLine() - outputRows, 0);
    }

    /** The keys of the screen (ADR 0120); while it runs, the app's Esc cancels it. */
    public Keys keys() {
        if (model.running()) {
            return Keys.builder().more(MOVE, "←→", "scroll the output").build();
        }
        // The title says the level and the threads.
        return Keys.builder()
                .more(MOVE, "←→", "scroll the output")
                .key(DO, "⏎", "check " + (model.anyMarked() ? "marked" : "all"))
                .key(DO, "Space", "mark")
                .key(DO, "a", "mark all")
                .moreIf(model.levels(), DO, "l", "level")
                .moreIf(model.threadsSupported(), DO, "t", "threads")
                .key(DO, "r", "list again")
                .build();
    }

    public void render(Frame frame, Rect area) {
        List<Entry> summary = summaryEntries();
        int maxSummary = Math.max(area.height() * SUMMARY_SHARE / 100, 3);
        // Wrapped, plus the borders.
        int innerWidth = Math.max(area.width() - 2, 1);
        List<Line> wrapped = new ArrayList<>();
        int cursorLine = -1;
        int cursorEntry = model.rows().isEmpty() ? -1 : model.cursor();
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
                        .block(panel(" Check" + title() + " ", focus == Focus.TARGETS))
                        .build(),
                summaryArea);

        outputRows = Math.max(outputArea.height() - 2, 1);
        if (follow) {
            outputScroll = lastOutputScroll();
        }
        outputScroll = Math.min(outputScroll, lastOutputScroll());
        List<String> lines = model.lines();
        String title = lines.isEmpty()
                ? " Output "
                : " Output: lines " + (outputScroll + 1) + "–" + Math.min(outputScroll + outputRows, lines.size())
                        + " of " + lines.size() + " ";
        Block block = panel(title, focus == Focus.OUTPUT);
        int inner = block.inner(outputArea).width();
        List<String> texts = lines.stream().map(CheckModel::outputText).toList();
        int widest = texts.stream()
                .mapToInt(text -> text.codePointCount(0, text.length()))
                .max()
                .orElse(0);
        // TamboUI's Paragraph doesn't scroll sideways, so the lines are cut here.
        outputColumn = Math.clamp(outputColumn, 0, Math.max(widest - inner, 0));
        List<Line> shown = texts.subList(outputScroll, Math.min(outputScroll + outputRows, texts.size())).stream()
                .map(text -> Line.styled(fromColumn(text, outputColumn), outputStyle(text)))
                .toList();
        frame.renderWidget(
                Paragraph.builder().text(Text.from(shown)).block(block).build(), outputArea);
    }

    /** The level and threads of the next check, in the panel's title: {@code (level 2, integrity · 4 threads)}. */
    private String title() {
        List<String> parts = new ArrayList<>();
        if (model.levels()) {
            parts.add("level " + model.level() + ", " + CheckModel.levelName(model.level()));
        }
        if (model.threadsSupported()) {
            parts.add(TextFormat.count(model.threads(), "thread"));
        }
        return parts.isEmpty() ? "" : " (" + String.join(" · ", parts) + ")";
    }

    private List<Entry> summaryEntries() {
        List<Entry> entries = new ArrayList<>();
        for (Line line : headlines()) {
            entries.add(new Entry(line, -1));
        }
        List<Row> rows = model.rows();
        List<CheckTargetIndex> indexes = model.indexes();
        for (int r = 0; r < rows.size(); r++) {
            Row row = rows.get(r);
            CheckTargetIndex index = indexes.get(row.index());
            if (row.isIndex()) {
                IndexCheck outcome = model.outcome(index);
                entries.add(new Entry(indexRow(index, outcome), r));
                if (outcome != null) {
                    addProblems(entries, outcome, r);
                }
            } else {
                CheckTargetSegment segment = index.segments().get(row.segment());
                SegmentCheck result = model.outcome(index, segment);
                entries.add(new Entry(segmentRow(index, segment, result), r));
                if (result != null && result.error().isPresent()) {
                    entries.add(new Entry(
                            Line.styled(
                                    "        " + result.error().get(),
                                    Palette.current().error()),
                            r));
                }
            }
        }
        // What was checked but isn't listed, such as an index that came after the list was fetched.
        if (model.state() instanceof State.Done(CheckIndexResult result)) {
            boolean several = result.indexes().size() > 1;
            for (IndexCheck index : model.unlisted()) {
                indexLines(index, several).forEach(line -> entries.add(new Entry(line, -1)));
            }
        }
        return entries;
    }

    private static String box(Mark mark) {
        return switch (mark) {
            case NONE -> "[ ]";
            case SOME -> "[-]";
            case ALL -> "[x]";
        };
    }

    /** The row of an index, with its marks and, once checked, whether it passed. */
    private Line indexRow(CheckTargetIndex index, @Nullable IndexCheck outcome) {
        List<Span> spans = new ArrayList<>();
        spans.add(Span.raw(box(model.mark(index)) + " "));
        if (outcome != null) {
            spans.add(
                    outcome.clean()
                            ? Span.styled("✓ ", Palette.current().success())
                            : Span.styled("✗ ", Palette.current().error()));
        }
        spans.add(Span.styled(
                IndexFormat.relative(path, index.path()), Palette.current().heading()));
        if (index.skipped()) {
            spans.add(Span.raw(" (skipped when opened)"));
        }
        spans.add(Span.raw(index.error()
                .map(error -> ": " + error)
                .orElseGet(() -> index.segmentsFile()
                        .map(file -> "  " + file + ", "
                                + TextFormat.count(index.segments().size(), "segment"))
                        .orElse(""))));
        return Line.from(spans);
    }

    private Line segmentRow(CheckTargetIndex index, CheckTargetSegment segment, @Nullable SegmentCheck outcome) {
        List<Span> spans = new ArrayList<>();
        spans.add(Span.raw("    " + box(model.isMarked(index, segment.name()) ? Mark.ALL : Mark.NONE) + " "));
        if (outcome != null) {
            spans.add(
                    outcome.error().isEmpty()
                            ? Span.styled("✓ ", Palette.current().success())
                            : Span.styled("✗ ", Palette.current().error()));
        }
        spans.add(Span.styled(segment.name(), Palette.current().heading()));
        spans.add(Span.raw("  " + TextFormat.count(segment.maxDoc(), "doc")
                + segment.sizeBytes().stream()
                        .mapToObj(size -> ", " + TextFormat.size(size))
                        .findFirst()
                        .orElse("")));
        return Line.from(spans);
    }

    /** What is wrong with a checked index besides its broken segments, under its row. */
    private static void addProblems(List<Entry> entries, IndexCheck outcome, int row) {
        for (String problem : CheckModel.indexProblems(outcome)) {
            entries.add(
                    new Entry(Line.styled("    " + problem, Palette.current().error()), row));
        }
    }

    /** The lines above the list: what the screen does, or how the check went. */
    private List<Line> headlines() {
        List<Line> shown = new ArrayList<>();
        String status = model.statusText();
        shown.add(
                switch (model.state()) {
                    case State.Failed _ -> Line.styled(status, Palette.current().error());
                    case State.Done(CheckIndexResult result) ->
                        Line.styled(
                                status,
                                Palette.current()
                                        .heading()
                                        .patch(
                                                CheckModel.passed(result)
                                                        ? Palette.current().success()
                                                        : Palette.current().error()));
                    case State.Idle _, State.Running _, State.Stopped _ -> Line.from(status);
                });
        model.listing().ifPresent(listing -> shown.add(Line.from(listing)));
        return shown;
    }

    private List<Line> indexLines(IndexCheck index, boolean named) {
        List<Span> head = new ArrayList<>();
        head.add(
                index.clean()
                        ? Span.styled("✓ ", Palette.current().success())
                        : Span.styled("✗ ", Palette.current().error()));
        if (named) {
            head.add(Span.styled(
                    IndexFormat.relative(path, index.path()), Palette.current().heading()));
            if (index.skipped()) {
                head.add(Span.raw(" (skipped when opened)"));
            }
            head.add(Span.raw(": "));
        }
        head.add(Span.raw(CheckModel.indexSummary(index)));
        List<Line> shown = new ArrayList<>();
        shown.add(Line.from(head));
        for (String problem : CheckModel.indexProblems(index)) {
            shown.add(Line.styled("    " + problem, Palette.current().error()));
        }
        for (SegmentCheck segment : index.segments()) {
            segment.error()
                    .ifPresent(error -> shown.add(Line.styled(
                            "    " + segment.name() + " (" + TextFormat.count(segment.maxDoc(), "doc") + ", "
                                    + TextFormat.size(segment.sizeBytes()) + "): " + error,
                            Palette.current().error())));
        }
        return shown;
    }

    /** Errors in red, warnings in yellow. */
    static Style outputStyle(String text) {
        String trimmed = text.stripLeading();
        if (trimmed.startsWith("ERROR") || text.contains("FAILED")) {
            return Palette.current().error();
        }
        return trimmed.startsWith("WARNING") ? Palette.current().warning() : Style.EMPTY;
    }

    /** {@code text} from its code point {@code column} on. */
    private static String fromColumn(String text, int column) {
        int length = text.codePointCount(0, text.length());
        return column >= length ? "" : text.substring(text.offsetByCodePoints(0, column));
    }
}
