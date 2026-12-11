package io.github.mfuerstenau.leia.tui.commits;

import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.DO;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.SHOW;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.highlight;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.panel;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.right;

import dev.tamboui.layout.Constraint;
import dev.tamboui.layout.Layout;
import dev.tamboui.layout.Rect;
import dev.tamboui.terminal.Frame;
import dev.tamboui.text.CharWidth;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import dev.tamboui.text.Text;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.widgets.block.Block;
import dev.tamboui.widgets.paragraph.Paragraph;
import dev.tamboui.widgets.table.Cell;
import dev.tamboui.widgets.table.Row;
import dev.tamboui.widgets.table.Table;
import dev.tamboui.widgets.table.TableState;
import io.github.mfuerstenau.leia.client.commits.CommitText;
import io.github.mfuerstenau.leia.client.values.Optionals;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsFetch;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsJump;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsView;
import io.github.mfuerstenau.leia.protocol.app.commits.DiskShare;
import io.github.mfuerstenau.leia.protocol.app.commits.DiskUsage;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.commits.CodecFormats;
import io.github.mfuerstenau.leia.protocol.commits.Commit;
import io.github.mfuerstenau.leia.protocol.commits.CommitFile;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import io.github.mfuerstenau.leia.protocol.commits.UnreadableCommit;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.GoMenu;
import io.github.mfuerstenau.leia.tui.widgets.Jump;
import io.github.mfuerstenau.leia.tui.widgets.Keys;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import io.github.mfuerstenau.leia.tui.widgets.Selection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/**
 * The commits screen: the commits of the index directory on top and, below, the segments of the
 * selected commit next to the details of the selected commit or segment (ADR 0009). Both come from
 * the directory, so {@code r} reads them again to show commits written since. With several index
 * directories, a panel above chooses whose commits are shown (ADR 0021).
 *
 * <p>It draws the {@link CommitsView} of the commits screen's session (ADR 0145), and turns its keys
 * into the session's operations; the focus, the details shown and their scroll are its own.
 */
public final class Commits {

    /** The words of the app, in its language. */
    private final Words words;

    public Commits(Words words) {
        this.words = words;
    }

    /** The commits panel shows at most this many rows before it scrolls. */
    private static final int COMMIT_ROWS = 6;

    /** The indexes panel shows at most this many rows before it scrolls. */
    private static final int INDEX_ROWS = 4;

    private static final int COLUMN_SPACING = 2;

    /** The segments panel's inner height from which the bar of their sizes shows: the bar, the header and a row. */
    private static final int BAR_MIN_INNER = 4;

    /** Keys in the details are padded to the longest one, up to this width. */
    private static final int KEY_WIDTH = 28;

    /** The widest bar of a group's share of the disk usage (CO-5). */
    private static final int SHARE_BAR = 20;

    /** The narrowest bar worth drawing; below it, the bar is left out. */
    private static final int SHARE_BAR_MIN = 4;

    /** What a key asks the app for. */
    public sealed interface Input {

        /** The screen took the key. */
        record Consumed() implements Input {}

        /** The selected segment's documents, where the view's {@code documents} says they are. */
        record ShowDocuments() implements Input {}
    }

    /** An operation of the commits screen's session (ADR 0145). */
    public sealed interface Op extends Input {

        record SelectIndex(int row) implements Op {}

        record SelectCommit(int row) implements Op {}

        record SelectSegment(int row) implements Op {}

        record ReadAgain() implements Op {}

        /** The documents screen's jump to a segment of the opened commit (ADR 0052). */
        record ShowSegment(int index, String segment) implements Op {}

        record Mark(long mark) implements Op {}

        record Restore(long mark) implements Op {}
    }

    private enum Focus {
        /** Only with several index directories. */
        INDEXES,
        COMMITS,
        SEGMENTS,
        DETAILS
    }

    /** What the details show, which their scroll belongs to. */
    private record Subject(int index, int commit, int segment, boolean segmentDetails) {}

    private @Nullable CommitsView view;
    private final TableState indexTable = new TableState();
    private final TableState commitTable = new TableState();
    private final TableState segmentTable = new TableState();
    private Focus focus = Focus.COMMITS;

    /**
     * Whether the details show the selected segment rather than the selected commit: the one of the
     * two that had the focus last.
     */
    private boolean segmentDetails;

    private int detailsScroll;

    /** What the details showed when they were scrolled: another selection starts at the top. */
    private @Nullable Subject scrolledFor;

    /** The session whose view is shown; 0 before the first. */
    public long session() {
        return view == null ? 0 : view.session();
    }

    /** The view shown; null before the session's first. */
    public @Nullable CommitsView view() {
        return view;
    }

    /** Whether a fetch of the session is under way. */
    public boolean loading() {
        return view != null && view.loading();
    }

    /** Shows {@code next}, unless the view shown is of the same session and as new. */
    public void show(CommitsView next) {
        CommitsView before = view;
        if (before != null && before.session() == next.session() && before.version() >= next.version()) {
            return;
        }
        view = next;
        if (before == null || before.session() != next.session()) {
            focus = Focus.COMMITS;
            segmentDetails = false;
            detailsScroll = 0;
            scrolledFor = subject();
        }
        syncScroll();
    }

    /**
     * Goes to the segments, as the documents screen's jump to a segment does (ADR 0052): the
     * operation that shows it.
     */
    public Op showSegment(int index, String segment) {
        focus(Focus.SEGMENTS);
        return new Op.ShowSegment(index, segment);
    }

    /**
     * What a jump leaves the screen at, for Backspace to show again (ADR 0054): the session's mark of
     * the selection, and the panel and the details, which are the screen's.
     */
    public static final class Mark {
        private final long id;
        private final Focus focus;
        private final boolean segmentDetails;
        private final int detailsScroll;

        private Mark(long id, Commits of) {
            this.id = id;
            this.focus = of.focus;
            this.segmentDetails = of.segmentDetails;
            this.detailsScroll = of.detailsScroll;
        }

        /** The session's mark of the selection. */
        public long id() {
            return id;
        }
    }

    /** Where the screen is, under the session's mark {@code id}, which {@link Op.Mark} keeps. */
    public Mark mark(long id) {
        return new Mark(id, this);
    }

    /** Shows the panel and details of {@code mark} again: the operation that selects what it kept. */
    public Op restore(Mark mark) {
        focus = mark.focus;
        segmentDetails = mark.segmentDetails;
        detailsScroll = mark.detailsScroll;
        scrolledFor = null;
        return new Op.Restore(mark.id);
    }

    private @Nullable Subject subject() {
        CommitsView shown = view;
        return shown == null
                ? null
                : new Subject(shown.indexRow(), shown.commitRow(), shown.segmentRow(), segmentDetails);
    }

    /** The details start at the top when they show something else; after a restore, they keep the mark's. */
    private void syncScroll() {
        Subject now = subject();
        if (scrolledFor == null) {
            scrolledFor = now;
        } else if (!scrolledFor.equals(now)) {
            detailsScroll = 0;
            scrolledFor = now;
        }
    }

    private List<String> indexes() {
        return view == null ? List.of() : view.indexes();
    }

    /** The panels that Tab goes through, in order. */
    private List<Focus> panels() {
        return indexes().size() > 1
                ? List.of(Focus.INDEXES, Focus.COMMITS, Focus.SEGMENTS, Focus.DETAILS)
                : List.of(Focus.COMMITS, Focus.SEGMENTS, Focus.DETAILS);
    }

    /**
     * Switches panels with Tab, moves the selection or scrolls the details, goes to the segments
     * with Enter, from a segment to its documents if a reader is open, and reads the commits again
     * with {@code r}. Empty for a key it doesn't take.
     */
    public Optional<Input> handleKey(KeyEvent key) {
        if (view == null) {
            return Optional.empty();
        }
        syncScroll();
        Optional<Input> input = key(key, view);
        syncScroll();
        return input;
    }

    private Optional<Input> key(KeyEvent key, CommitsView shown) {
        if (key.isChar('r')) {
            detailsScroll = 0;
            return Optional.of(new Op.ReadAgain());
        }
        if (key.code() == KeyCode.TAB) {
            List<Focus> panels = panels();
            int at = Math.max(panels.indexOf(focus), 0);
            int next = key.hasShift() ? (at + panels.size() - 1) % panels.size() : (at + 1) % panels.size();
            focus(panels.get(next));
            return Optional.of(new Input.Consumed());
        }
        if (key.code() == KeyCode.ENTER) {
            return enter(key, shown);
        }
        return move(key, shown);
    }

    /** Enter goes to the next panel, and from a segment to its documents. */
    private Optional<Input> enter(KeyEvent key, CommitsView shown) {
        switch (focus) {
            case INDEXES -> focus(Focus.COMMITS);
            case COMMITS -> focus(Focus.SEGMENTS);
            case SEGMENTS -> {
                return shown.readerOpen() && shown.documents().isPresent()
                        ? Optional.of(new Input.ShowDocuments())
                        : Optional.empty();
            }
            case DETAILS -> {
                return move(key, shown);
            }
        }
        return Optional.of(new Input.Consumed());
    }

    private Optional<Input> move(KeyEvent key, CommitsView shown) {
        return switch (focus) {
            case INDEXES ->
                Selection.moved(shown.indexRow(), shown.indexes().size(), key).stream()
                        .<Input>mapToObj(Op.SelectIndex::new)
                        .findFirst();
            case COMMITS -> {
                if (shown.list() != CommitsFetch.LOADED) {
                    yield Optional.empty();
                }
                int rows = shown.commits().size() + shown.unreadable().size();
                yield Selection.moved(shown.commitRow(), rows, key).stream()
                        .<Input>mapToObj(Op.SelectCommit::new)
                        .findFirst();
            }
            case SEGMENTS ->
                shown.commit()
                        .flatMap(result -> Selection.moved(
                                        shown.segmentRow(), result.segments().size(), key)
                                .stream()
                                .<Input>mapToObj(Op.SelectSegment::new)
                                .findFirst());
            case DETAILS -> {
                scrollDetails(key);
                yield Optional.of(new Input.Consumed());
            }
        };
    }

    /** The screen's keys (ADR 0120). */
    public Keys keys() {
        String enter = "tui-key-segments";
        if (focus == Focus.SEGMENTS) {
            enter = view != null && view.readerOpen() ? "tui-key-documents" : null;
        }
        Keys.Builder keys = Keys.builder(words);
        if (enter != null) {
            keys.key(SHOW, "⏎", enter);
        }
        return keys.key(DO, "r", "tui-key-read-again").build();
    }

    /** The jumps of the {@code g} menu (ADR 0120): the selected segment's documents, if a reader is open. */
    public List<GoMenu.Target> jumps() {
        CommitsView shown = view;
        if (shown == null || !shown.readerOpen()) {
            return List.of();
        }
        return shown.documents()
                .map(jump -> List.of(new GoMenu.Target(
                        Jump.DOCUMENT, words.t("tui-commits-go-documents", Arg.text("segment", jump.segment())))))
                .orElse(List.of());
    }

    /** Where {@code g} and {@code jump} go: {@code g d} shows the selected segment's documents (ADR 0051). */
    public Optional<Input> jump(Jump jump) {
        return jump == Jump.DOCUMENT && view != null && view.documents().isPresent()
                ? Optional.of(new Input.ShowDocuments())
                : Optional.empty();
    }

    /** Where the selected segment's documents are, or why they are nowhere; empty without a selected segment. */
    public Optional<CommitsJump> documents() {
        return view == null ? Optional.empty() : view.documents();
    }

    private void focus(Focus focus) {
        segmentDetails = switch (focus) {
            case INDEXES, COMMITS -> false;
            case SEGMENTS -> true;
            case DETAILS -> segmentDetails;
        };
        this.focus = focus;
        syncScroll();
    }

    private void scrollDetails(KeyEvent key) {
        switch (key.code()) {
            case DOWN -> scrollBy(1);
            case UP -> scrollBy(-1);
            case PAGE_DOWN -> scrollBy(Selection.PAGE);
            case PAGE_UP -> scrollBy(-Selection.PAGE);
            case HOME -> detailsScroll = 0;
            case END -> detailsScroll = Integer.MAX_VALUE;
            case CHAR -> {
                switch (key.codePoint()) {
                    case 'j' -> scrollBy(1);
                    case 'k' -> scrollBy(-1);
                    case 'g' -> detailsScroll = 0;
                    case 'G' -> detailsScroll = Integer.MAX_VALUE;
                    default -> {}
                }
            }
            default -> {}
        }
    }

    private void scrollBy(int lines) {
        detailsScroll = Math.clamp((long) detailsScroll + lines, 0, Integer.MAX_VALUE);
    }

    public void render(Frame frame, Rect area) {
        CommitsView shown = view;
        if (shown == null) {
            message(frame, area, commitsTitle(), true, words.t("common-commits-reading"));
            return;
        }
        syncScroll();
        Rect rest = area;
        if (shown.indexes().size() > 1) {
            int rows = Math.min(shown.indexes().size(), INDEX_ROWS);
            // Borders.
            List<Rect> parts = Layout.vertical()
                    .constraints(Constraint.length(rows + 2), Constraint.fill())
                    .split(area);
            renderIndexes(frame, parts.get(0), shown);
            rest = parts.get(1);
        }
        int unreadableCount = shown.unreadable().size();
        int rows = shown.list() == CommitsFetch.LOADED
                ? Math.clamp((long) shown.commits().size() + unreadableCount, 1, COMMIT_ROWS)
                : 1;
        // Borders and the header.
        List<Rect> parts = Layout.vertical()
                .constraints(Constraint.length(rows + 3), Constraint.fill())
                .split(rest);
        List<Rect> below = Layout.horizontal()
                .constraints(Constraint.fill(3), Constraint.fill(2))
                .split(parts.get(1));
        renderCommits(frame, parts.get(0), shown);
        renderSegments(frame, below.get(0), shown);
        renderDetails(frame, below.get(1), shown);
    }

    private void renderIndexes(Frame frame, Rect area, CommitsView shown) {
        boolean focused = focus == Focus.INDEXES;
        String title = " "
                + words.t(
                        "tui-commits-indexes",
                        Arg.number("count", shown.indexes().size())) + " ";
        indexTable.select(shown.indexRow());
        Table table = table(
                        shown.indexes().stream()
                                .map(index -> Row.from(Cell.from(index)))
                                .toList(),
                        focused)
                .widths(Constraint.fill())
                .block(panel(title, focused))
                .build();
        frame.renderStatefulWidget(table, area, indexTable);
    }

    private void renderCommits(Frame frame, Rect area, CommitsView shown) {
        boolean focused = focus == Focus.COMMITS;
        switch (shown.list()) {
            case NOT_LOADED -> {
                message(frame, area, commitsTitle(), focused, words.t("common-commits-reading"));
                return;
            }
            case FAILED -> {
                message(
                        frame,
                        area,
                        commitsTitle(),
                        focused,
                        words.t(
                                "tui-commits-cannot-list",
                                Arg.text("error", words.text(shown.listError()).orElse(""))));
                return;
            }
            case LOADED -> {
                // Drawn below.
            }
        }
        List<Commit> commits = shown.commits();
        List<UnreadableCommit> unreadableCommits = shown.unreadable();
        String title = " "
                + words.t(
                        "tui-commits-title",
                        Arg.number("count", commits.size()),
                        Arg.number("unreadable", unreadableCommits.size()),
                        Arg.text("opened", shown.readerOpen() ? "yes" : "no"), // not words: variants
                        Arg.text("key", words.keys("r")))
                + " ";
        if (commits.isEmpty() && unreadableCommits.isEmpty()) {
            message(frame, area, title, focused, words.t("tui-commits-none-readable"));
            return;
        }
        String gen = words.t("common-column-generation");
        String segs = words.t("tui-commits-column-segs");
        String deleted = words.t("common-column-deleted");
        String lucene = words.t("common-column-lucene");
        int genWidth = Math.max(
                commits.stream()
                        .mapToInt(c -> Long.toString(c.generation()).length())
                        .max()
                        .orElse(0),
                CharWidth.of(gen));
        int fileWidth = IntStream.concat(
                        commits.stream().mapToInt(c -> c.segmentsFile().length()),
                        unreadableCommits.stream()
                                .mapToInt(c -> c.segmentsFile().length()))
                .max()
                .orElse(0);
        String docs = words.t("common-column-docs");
        int docsWidth = Math.max(Selection.numberWidth(commits.stream().mapToLong(Commit::maxDoc)), CharWidth.of(docs));
        int segsWidth = Math.max(4, CharWidth.of(segs));
        int deletedWidth = Math.max(7, CharWidth.of(deleted));
        int luceneWidth = Math.max(
                commits.stream().mapToInt(c -> c.luceneVersion().length()).max().orElse(0), CharWidth.of(lucene));
        Row header = Row.from(
                        Cell.from(""),
                        right(gen, genWidth),
                        Cell.from(words.t("common-column-file")),
                        right(segs, segsWidth),
                        right(docs, docsWidth),
                        right(deleted, deletedWidth),
                        Cell.from(lucene),
                        Cell.from(words.t("common-column-user-data")))
                .style(Palette.current().heading());
        List<Row> rows = new ArrayList<>();
        for (Commit commit : commits) {
            rows.add(Row.from(
                    Cell.from(commit.current() ? "●" : ""),
                    right(Long.toString(commit.generation()), genWidth),
                    Cell.from(commit.segmentsFile()),
                    right(Integer.toString(commit.segmentCount()), segsWidth),
                    right(Integer.toString(commit.maxDoc()), docsWidth),
                    right(Integer.toString(commit.delCount()), deletedWidth),
                    Cell.from(commit.luceneVersion()),
                    Cell.from(CommitText.userData(commit.userData()))));
        }
        // Below the commits.
        for (UnreadableCommit commit : unreadableCommits) {
            rows.add(Row.from(
                            Cell.from("✗"),
                            Cell.from(""),
                            Cell.from(commit.segmentsFile()),
                            Cell.from(""),
                            Cell.from(""),
                            Cell.from(""),
                            Cell.from(""),
                            Cell.from(words.t(
                                    "tui-commits-unreadable",
                                    Arg.text("error", TextFormat.escapeControl(commit.message())))))
                    .style(Palette.current().error()));
        }
        commitTable.select(shown.commitRow());
        Table table = table(rows, focused)
                .widths(
                        Constraint.length(1),
                        Constraint.length(genWidth),
                        Constraint.length(fileWidth),
                        Constraint.length(segsWidth),
                        Constraint.length(docsWidth),
                        Constraint.length(deletedWidth),
                        Constraint.length(luceneWidth),
                        Constraint.fill())
                .header(header)
                .block(panel(title, focused))
                .build();
        frame.renderStatefulWidget(table, area, commitTable);
    }

    /** The selected unreadable commit, if the selection is below the commits. */
    private static Optional<UnreadableCommit> selectedUnreadable(CommitsView shown) {
        if (shown.list() != CommitsFetch.LOADED
                || shown.commitRow() < shown.commits().size()) {
            return Optional.empty();
        }
        int row = shown.commitRow() - shown.commits().size();
        return row < shown.unreadable().size() ? Optional.of(shown.unreadable().get(row)) : Optional.empty();
    }

    /** The selected segment of the selected commit, if it is in. */
    private static Optional<Segment> selectedSegment(CommitsView shown) {
        return shown.commit()
                .filter(result -> shown.segmentRow() < result.segments().size())
                .map(result -> result.segments().get(shown.segmentRow()));
    }

    private void renderSegments(Frame frame, Rect area, CommitsView shown) {
        boolean focused = focus == Focus.SEGMENTS;
        Optional<UnreadableCommit> unreadableCommit = selectedUnreadable(shown);
        if (unreadableCommit.isPresent()) {
            message(
                    frame,
                    area,
                    segmentsTitle(),
                    focused,
                    words.t(
                            "tui-commits-could-not-read",
                            Arg.text("file", unreadableCommit.get().segmentsFile())));
            return;
        }
        if (shown.details() == CommitsFetch.NOT_LOADED) {
            if (shown.list() == CommitsFetch.LOADED
                    && shown.commitRow() < shown.commits().size()) {
                message(frame, area, segmentsTitle(), focused, words.t("common-commits-reading-commit"));
            } else {
                frame.renderWidget(panel(segmentsTitle(), focused), area);
            }
            return;
        }
        if (shown.details() == CommitsFetch.FAILED) {
            message(
                    frame,
                    area,
                    segmentsTitle(),
                    focused,
                    words.t(
                            "tui-commits-cannot-read",
                            Arg.text("error", words.text(shown.commitError()).orElse(""))));
            return;
        }
        GetCommitResult result = shown.commit().orElseThrow();
        List<Segment> segments = result.segments();
        String title = " "
                + words.t(
                        "tui-commits-segments-of",
                        Arg.text("file", result.commit().segmentsFile()),
                        Arg.number("count", segments.size()))
                + " ";
        if (segments.isEmpty()) {
            message(frame, area, title, focused, words.t("tui-commits-no-segments"));
            return;
        }
        String[] titles = {
            words.t("common-column-name"),
            words.t("common-column-docs"),
            words.t("common-column-base"),
            words.t("common-column-deleted"),
            words.t("common-column-size"),
            words.t("common-column-lucene"),
            words.t("common-column-codec"),
            "CFS" // not words: the compound file format's name
        };
        int[] widths = {
            textWidth(segments, Segment::name, CharWidth.of(titles[0])),
            Math.max(Selection.numberWidth(segments.stream().mapToLong(Segment::maxDoc)), CharWidth.of(titles[1])),
            Math.max(Selection.numberWidth(segments.stream().mapToLong(Segment::docBase)), CharWidth.of(titles[2])),
            Math.max(7, CharWidth.of(titles[3])),
            textWidth(
                    segments,
                    segment -> sizeOr(words, Optionals.orNull(segment.sizeInBytes()), "?"),
                    CharWidth.of(titles[4])),
            textWidth(segments, Segment::luceneVersion, CharWidth.of(titles[5])),
            textWidth(segments, segment -> segment.codec().orElse(CommitText.NONE), CharWidth.of(titles[6])),
            Math.max(3, Math.max(CharWidth.of(words.t("common-yes")), CharWidth.of(words.t("common-no"))))
        };
        // The columns on the right are also in the details, so they go first when the table is too wide.
        Block block = panel(Objects.requireNonNull(title), focused);
        int shownColumns =
                Panels.shownColumns(widths, COLUMN_SPACING, block.inner(area).width(), 1);
        Row header = segmentCells(titles, widths, shownColumns)
                .style(Palette.current().heading());
        List<Row> rows = segments.stream()
                .map(segment -> segmentCells(
                        new String[] {
                            segment.name(),
                            Integer.toString(segment.maxDoc()),
                            Integer.toString(segment.docBase()),
                            Integer.toString(segment.delCount()),
                            sizeOr(words, Optionals.orNull(segment.sizeInBytes()), "?"),
                            segment.luceneVersion(),
                            segment.codec().orElse(CommitText.NONE),
                            yesNo(words, segment.compound())
                        },
                        widths,
                        shownColumns))
                .toList();
        segmentTable.select(shown.segmentRow());
        Table.Builder table = table(rows, focused)
                .widths(Arrays.stream(widths, 0, shownColumns)
                        .mapToObj(Constraint::length)
                        .toList())
                .header(header);
        // The bar by size above the table, where the table keeps its header and a row (CO-2).
        Rect inner = block.inner(area);
        Line bar = inner.height() >= BAR_MIN_INNER
                ? SegmentBar.line(segments, shown.segmentRow(), focused, inner.width())
                : null;
        if (bar == null) {
            frame.renderStatefulWidget(table.block(block).build(), area, segmentTable);
            return;
        }
        frame.renderWidget(block, area);
        List<Rect> parts = Layout.vertical()
                .constraints(Constraint.length(1), Constraint.fill())
                .split(inner);
        frame.renderWidget(Paragraph.builder().text(Text.from(bar)).build(), parts.get(0));
        frame.renderStatefulWidget(table.build(), parts.get(1), segmentTable);
    }

    private void renderDetails(Frame frame, Rect area, CommitsView shown) {
        boolean focused = focus == Focus.DETAILS;
        String title = null;
        List<Line> lines = null;
        // The borders don't depend on the title, so the inner width is known before it.
        String details = " " + words.t("tui-commits-details") + " ";
        int width = panel(details, focused).inner(area).width();
        Optional<GetCommitResult> result = shown.commit();
        if (result.isPresent() && segmentDetails) {
            Optional<Segment> segment = selectedSegment(shown);
            if (segment.isPresent()) {
                title = " "
                        + words.t(
                                "tui-commits-segment",
                                Arg.text("segment", segment.get().name())) + " ";
                lines = segmentLines(
                        words,
                        segment.get(),
                        result.get(),
                        shown.segmentMergeHints(),
                        shown.segmentDiskUsage().orElse(null),
                        width);
            }
        } else if (result.isPresent()) {
            title = " " + result.get().commit().segmentsFile() + " ";
            lines = commitLines(
                    words, result.get(), shown.mergeHints(), shown.diskUsage().orElse(null), shown.readerOpen(), width);
        } else {
            Optional<UnreadableCommit> commit = selectedUnreadable(shown);
            if (commit.isPresent()) {
                title = " " + commit.get().segmentsFile() + " ";
                lines = unreadableLines(words, commit.get());
            }
        }
        if (lines == null) {
            frame.renderWidget(panel(details, focused), area);
            return;
        }
        // TamboUI scrolls no further than to show the last line at the bottom (ratatui scrolled on
        // until it was at the top), so the scroll stops there too: the next key after End moves.
        Block block = panel(Objects.requireNonNull(title), focused);
        Rect inner = block.inner(area);
        List<Line> wrapped = Panels.wrap(lines, inner.width());
        detailsScroll = Math.clamp(detailsScroll, 0, Math.max(wrapped.size() - inner.height(), 0));
        frame.renderWidget(
                Paragraph.builder()
                        .text(Text.from(wrapped))
                        .scroll(detailsScroll)
                        .block(block)
                        .build(),
                area);
    }

    /** A table of {@code rows}, with the selected row highlighted as in the other screens. */
    private static Table.Builder table(List<Row> rows, boolean focused) {
        return Table.builder()
                .rows(rows)
                .columnSpacing(COLUMN_SPACING)
                .highlightStyle(highlight(focused))
                .highlightSymbol("")
                .highlightSpacing(Table.HighlightSpacing.NEVER);
    }

    /** The first {@code shown} cells of a segment row; the numbers, from Docs to Size, right-aligned. */
    private static Row segmentCells(String[] texts, int[] widths, int shown) {
        List<Cell> cells = new ArrayList<>();
        for (int i = 0; i < shown; i++) {
            cells.add(i >= 1 && i <= 4 ? right(texts[i], widths[i]) : Cell.from(texts[i]));
        }
        return Row.from(cells);
    }

    private static void message(Frame frame, Rect area, String title, boolean focused, String text) {
        frame.renderWidget(Panels.wrapped(text, panel(title, focused), area), area);
    }

    private static int textWidth(List<Segment> segments, Function<Segment, String> text, int min) {
        return Math.max(
                segments.stream()
                        .mapToInt(segment -> {
                            String value = text.apply(segment);
                            return value.codePointCount(0, value.length());
                        })
                        .max()
                        .orElse(0),
                min);
    }

    private static String sizeOr(Words words, @Nullable Long bytes, String unknown) {
        return bytes != null ? words.size(bytes) : unknown;
    }

    private String commitsTitle() {
        return " " + words.t("common-place-commits") + " ";
    }

    private String segmentsTitle() {
        return " " + words.t("common-column-segments") + " ";
    }

    /**
     * The details of a commit: what it is, where it stands to the opened one if {@code readerOpen},
     * what its segments suggest ({@code mergeHints}, CO-4), its user data, its bytes by what its files
     * hold ({@code diskUsage}, CO-5) and all of its files, laid out within {@code width}, the panel's
     * inner width.
     */
    static List<Line> commitLines(
            Words words,
            GetCommitResult details,
            List<Message> mergeHints,
            @Nullable DiskUsage diskUsage,
            boolean readerOpen,
            int width) {
        Commit commit = details.commit();
        List<Line> lines = new ArrayList<>();
        lines.add(Line.from(words.t(
                "common-commits-generation",
                Arg.text("generation", Long.toString(commit.generation())),
                Arg.text("version", Long.toString(commit.version())),
                Arg.text("lucene", commit.luceneVersion()))));
        lines.add(Line.from(words.counted("common-count-segments", commit.segmentCount()) + " · "
                + words.counted("common-count-docs", commit.maxDoc()) + " · "
                + words.t("common-commits-deleted", Arg.number("count", commit.delCount()))));
        if (readerOpen) {
            lines.add(Line.from(words.t(commit.current() ? "tui-commits-opened" : "tui-commits-not-opened")));
        }
        if (!mergeHints.isEmpty()) {
            lines.add(Line.empty());
            lines.add(Line.styled(
                    words.t("common-commits-merge-hints"), Palette.current().heading()));
            mergeHints.forEach(hint ->
                    lines.add(Line.styled(words.text(hint), Palette.current().warning())));
        }
        section(words, lines, words.t("common-column-user-data"), new TreeMap<>(commit.userData()));
        diskSection(words, lines, diskUsage, width);
        fileSection(words, lines, details.files(), true, width);
        return lines;
    }

    /** The details of an unreadable commit: why it could not be read, its line breaks kept. */
    static List<Line> unreadableLines(Words words, UnreadableCommit commit) {
        List<Line> lines = new ArrayList<>();
        lines.add(Line.styled(
                words.t("common-commits-could-not-read"), Palette.current().error()));
        lines.add(Line.empty());
        commit.message()
                .lines()
                .map(line -> Line.from(TextFormat.escapeControl(line)))
                .forEach(lines::add);
        return lines;
    }

    /** The documents of a segment that starts at {@code docBase}: {@code Documents 400–499}. */
    private static String documents(Words words, int docBase, int maxDoc) {
        return words.t(
                "common-commits-documents",
                Arg.number("count", maxDoc),
                Arg.text("first", Integer.toString(docBase)),
                Arg.text("last", Integer.toString(docBase + maxDoc - 1)));
    }

    /** The doc values overlays of a segment (ADR 0132), such as {@code 2 fields, 4 layers}; a dash without. */
    private static String overlays(Words words, int fields, int layers) {
        if (fields == 0) {
            return CommitText.NONE;
        }
        return words.t("common-commits-overlays", Arg.number("fields", fields), Arg.number("layers", layers));
    }

    /** A diagnostic's value; Lucene's {@code timestamp} in milliseconds also as a time in UTC. */
    private static String diagnostic(Words words, String key, String value) {
        if (!key.equals("timestamp")) { // not words: Lucene's diagnostic
            return value;
        }
        try {
            return words.t(
                    "common-commits-timestamp", Arg.text("value", value), Arg.date("time", Long.parseLong(value)));
        } catch (NumberFormatException _) {
            return value;
        }
    }

    private static String yesNo(Words words, boolean yes) {
        return words.t(yes ? "common-yes" : "common-no");
    }

    /**
     * The details of a segment: its documents and versions, then its diagnostics, attributes, codec
     * formats, the formats its fields use (ADR 0037), its bytes by what its files hold ({@code
     * diskUsage}, CO-5) and its files, with what it suggests ({@code mergeHints}, CO-4) under its
     * deletions. {@code width} is the panel's inner width, which the fields of a format wrap to.
     */
    static List<Line> segmentLines(
            Words words,
            Segment segment,
            GetCommitResult details,
            List<Message> mergeHints,
            @Nullable DiskUsage diskUsage,
            int width) {
        String docs = documents(words, segment.docBase(), segment.maxDoc());
        String minVersion = segment.minLuceneVersion()
                .filter(min -> !min.equals(segment.luceneVersion()))
                .map(min -> " " + words.t("tui-commits-parts-from", Arg.text("version", min)))
                .orElse("");
        String version = segment.luceneVersion();
        List<Line> lines = new ArrayList<>();
        // Soft deletes came with Lucene 7.4, index sorting with 6.2, and blocks with 9.10 (9.0–9.9 wrote none).
        lines.add(Line.from(docs + " · " + words.t("common-commits-deleted", Arg.number("count", segment.delCount()))
                + (CommitText.atLeast(version, 7, 4)
                        ? " · " + words.t("common-commits-soft-deleted", Arg.number("count", segment.softDelCount()))
                        : "")));
        mergeHints.forEach(hint ->
                lines.add(Line.styled(words.text(hint), Palette.current().warning())));
        lines.add(Line.from(words.t(
                "common-commits-lucene-codec",
                Arg.text("version", version + minVersion),
                Arg.text("codec", segment.codec().orElse(CommitText.NONE)))));
        String blocks = yesNo(words, segment.hasBlocks());
        lines.add(Line.from(words.t("tui-commits-compound", Arg.text("value", yesNo(words, segment.compound())))
                + (CommitText.atLeast(version, 9, 10)
                        ? " · " + words.t("tui-commits-blocks", Arg.text("value", blocks))
                        : "")
                + " · "
                + words.t(
                        "tui-commits-size",
                        Arg.text(
                                "size",
                                sizeOr(words, Optionals.orNull(segment.sizeInBytes()), words.t("common-unknown"))))));
        if (CommitText.atLeast(version, 6, 2)) {
            lines.add(Line.from(words.t(
                    "tui-commits-sorted-by",
                    Arg.text("sort", segment.indexSort().orElse(words.t("common-commits-no-index-sort"))))));
        }
        lines.add(Line.from(words.t(
                        "tui-commits-generations",
                        Arg.text("deletes", generation(Optionals.orNull(segment.delGen()))),
                        Arg.text("field-infos", generation(Optionals.orNull(segment.fieldInfosGen()))),
                        Arg.text("doc-values", generation(Optionals.orNull(segment.docValuesGen()))))
                // Lucene 10.6 writes doc values overlays if its writer is set to (ADR 0132).
                + (CommitText.atLeast(version, 10, 6)
                        ? " · "
                                + words.t(
                                        "tui-commits-overlays",
                                        Arg.text(
                                                "overlays",
                                                overlays(words, segment.overlayFields(), segment.overlayLayers())))
                        : "")));
        lines.add(Line.from(
                words.t("tui-commits-id", Arg.text("id", segment.id().orElse(CommitText.NONE)))));
        Map<String, String> diagnostics = new TreeMap<>();
        segment.diagnostics().forEach((key, value) -> diagnostics.put(key, diagnostic(words, key, value)));
        section(words, lines, words.t("common-commits-diagnostics"), diagnostics);
        section(words, lines, words.t("common-commits-attributes"), new TreeMap<>(segment.attributes()));
        // An index before Lucene 4 has no codec, and its segments' doc store is in the attributes (ADR 0045).
        segment.formats().ifPresent(formats -> formatSection(words, lines, formats));
        fieldFormatSection(words, lines, segment, width);
        List<CommitFile> files = details.files().stream()
                .filter(file -> file.segment().filter(segment.name()::equals).isPresent())
                .toList();
        diskSection(words, lines, diskUsage, width);
        fileSection(words, lines, files, false, width);
        return lines;
    }

    private static void formatSection(Words words, List<Line> lines, CodecFormats formats) {
        Map<String, String> formatPairs = new LinkedHashMap<>();
        formatPairs.put(words.t("common-commits-format-postings"), formats.postings());
        formatPairs.put(words.t("common-commits-format-doc-values"), formats.docValues());
        formatPairs.put(words.t("common-commits-format-stored-fields"), formats.storedFields());
        formatPairs.put(words.t("common-commits-format-term-vectors"), formats.termVectors());
        formatPairs.put(words.t("common-commits-format-norms"), formats.norms());
        // Absent before the Lucene that brought them (ADR 0046).
        formatPairs.put(
                words.t("common-commits-format-points"), formats.points().orElse("–"));
        formatPairs.put(
                words.t("common-commits-format-knn-vectors"),
                formats.knnVectors().orElse("–"));
        formatPairs.put(words.t("common-commits-format-field-infos"), formats.fieldInfos());
        formatPairs.put(words.t("common-commits-format-segment-info"), formats.segmentInfo());
        formatPairs.put(words.t("common-commits-format-live-docs"), formats.liveDocs());
        formatPairs.put(words.t("common-commits-format-compound"), formats.compound());
        section(words, lines, words.t("common-commits-codec-formats"), formatPairs);
    }

    private static String generation(@Nullable Long generation) {
        return generation != null ? Long.toString(generation) : "–";
    }

    /**
     * A blank line, the bold heading, and the pairs with their keys aligned; "none" if there are
     * none. The pairs are shown in the map's order.
     */
    private static void section(Words words, List<Line> lines, String heading, Map<String, String> pairs) {
        lines.add(Line.empty());
        lines.add(Line.styled(heading, Palette.current().heading()));
        if (pairs.isEmpty()) {
            lines.add(Line.styled(words.t("common-none"), Palette.current().muted()));
            return;
        }
        int width = Math.min(
                pairs.keySet().stream()
                        .mapToInt(key -> {
                            String escaped = TextFormat.escapeControl(key);
                            return escaped.codePointCount(0, escaped.length());
                        })
                        .max()
                        .orElse(0),
                KEY_WIDTH);
        pairs.forEach((key, value) -> {
            String escaped = TextFormat.escapeControl(key);
            int padding = Math.max(width - escaped.codePointCount(0, escaped.length()), 0);
            lines.add(Line.from(escaped + " ".repeat(padding) + "  " + TextFormat.escapeControl(value)));
        });
    }

    /**
     * A blank line, the bold heading "Field formats", and for postings, doc values and KNN vectors a
     * line per format with its kind in bold and the format in cyan, then the fields that use it,
     * indented by 2 and wrapped to {@code width} under that indent; "none" if no field uses one, and
     * why in red if the field infos can't be read.
     */
    private static void fieldFormatSection(Words words, List<Line> lines, Segment segment, int width) {
        lines.add(Line.empty());
        lines.add(Line.styled(
                words.t("common-commits-field-formats"), Palette.current().heading()));
        Optional<String> fieldInfosError = segment.fieldInfosError();
        if (fieldInfosError.isPresent()) {
            lines.add(Line.styled(
                    words.t(
                            "common-commits-unreadable",
                            Arg.text("error", TextFormat.escapeControl(fieldInfosError.get()))),
                    Palette.current().error()));
            return;
        }
        Map<String, Map<String, List<String>>> formatsOfKind = CommitText.fieldFormats(segment.fieldFormats());
        if (formatsOfKind.isEmpty()) {
            lines.add(Line.styled(words.t("common-none"), Palette.current().muted()));
            return;
        }
        Map<String, String> kindNames = new HashMap<>();
        formatsOfKind.keySet().forEach(kind -> kindNames.put(kind, words.t("common-commits-format-" + kind)));
        int kindWidth =
                kindNames.values().stream().mapToInt(CharWidth::of).max().orElse(0);
        formatsOfKind.forEach((kind, fieldsOfFormat) -> fieldsOfFormat.forEach((format, fields) -> {
            String name = kindNames.get(kind);
            lines.add(Line.from(
                    Span.styled(name, Palette.current().heading()),
                    Span.raw(" ".repeat(kindWidth - CharWidth.of(name)) + "  "),
                    Span.styled(
                            TextFormat.escapeControl(format), Palette.current().accent())));
            String names = fields.stream().map(TextFormat::escapeControl).collect(Collectors.joining(", "));
            for (String part : TextFormat.wrap(names, width - 2, Integer.MAX_VALUE)) {
                lines.add(Line.from("  " + part));
            }
        }));
    }

    /**
     * A blank line, the bold heading "Disk usage", and a row per group of {@code usage} with its size,
     * its share and a bar of it, then what the groups can't say; nothing without a usage. The bar goes
     * first when a row doesn't fit {@code width}, and then the name is cut.
     */
    private static void diskSection(Words words, List<Line> lines, @Nullable DiskUsage usage, int width) {
        if (usage == null) {
            return;
        }
        lines.add(Line.empty());
        lines.add(Line.styled(
                words.t("common-commits-disk-usage"), Palette.current().heading()));
        List<DiskShare> groups = usage.groups();
        if (groups.isEmpty()) {
            lines.add(Line.styled(words.t("common-none"), Palette.current().muted()));
        }
        List<String> names =
                groups.stream().map(group -> words.text(group.name())).toList();
        List<String> sizes =
                groups.stream().map(group -> words.size(group.bytes())).toList();
        List<String> shares =
                groups.stream().map(group -> words.text(group.share())).toList();
        int nameWidth = names.stream().mapToInt(CharWidth::of).max().orElse(0);
        int sizeWidth = sizes.stream().mapToInt(CharWidth::of).max().orElse(0);
        int shareWidth = shares.stream().mapToInt(CharWidth::of).max().orElse(0);
        int numbers = 2 + sizeWidth + 2 + shareWidth;
        int column = Math.clamp(nameWidth, 1, Math.max(width - numbers, 1));
        int bar = Math.min(SHARE_BAR, width - column - numbers - 2);
        for (int i = 0; i < groups.size(); i++) {
            String name = names.get(i);
            if (CharWidth.of(name) > column) {
                name = TextFormat.firstChars(name, Math.max(column - 1, 0));
            }
            List<Span> row = new ArrayList<>();
            row.add(Span.raw(name + " ".repeat(Math.max(column - CharWidth.of(name), 0))));
            row.add(Span.raw(" ".repeat(2 + sizeWidth - CharWidth.of(sizes.get(i))) + sizes.get(i)));
            row.add(Span.raw(" ".repeat(2 + shareWidth - CharWidth.of(shares.get(i))) + shares.get(i)));
            if (bar >= SHARE_BAR_MIN) {
                row.add(Span.raw("  "));
                row.add(Span.styled(
                        "█".repeat(barCells(groups.get(i).bytes(), usage.bytes(), bar)), // not words: a bar
                        Palette.current().accent()));
            }
            lines.add(Line.from(row));
        }
        for (Message note : usage.notes()) {
            for (String part : TextFormat.wrap(words.text(note), Math.max(width, 1), Integer.MAX_VALUE)) {
                lines.add(Line.styled(part, Palette.current().muted()));
            }
        }
    }

    /** The cells of {@code bytes}' share of {@code total} in a bar of {@code width}: one at least for any bytes. */
    static int barCells(long bytes, long total, int width) {
        if (bytes <= 0 || total <= 0) {
            return 0;
        }
        return (int) Math.max(1, Math.round((double) bytes * width / total));
    }

    /**
     * A blank line, the bold heading, and a row per file with its size, and with {@code withSegment}
     * the segment it belongs to; all within {@code width}. The segment column goes first when a row
     * doesn't fit, and then a name too long for its column wraps inside it.
     */
    private static void fileSection(
            Words words, List<Line> lines, List<CommitFile> files, boolean withSegment, int width) {
        Long total = CommitText.totalSize(files);
        lines.add(Line.empty());
        lines.add(Line.styled(
                words.t(
                        "tui-commits-files",
                        Arg.number("count", files.size()),
                        Arg.text("size", sizeOr(words, total, words.t("tui-commits-files-size-unknown")))),
                Palette.current().heading()));
        if (files.isEmpty()) {
            lines.add(Line.styled(words.t("common-none"), Palette.current().muted()));
            return;
        }
        List<String> names = files.stream()
                .map(file -> TextFormat.escapeControl(file.name()))
                .toList();
        List<String> sizes = files.stream()
                .map(file -> sizeOr(words, Optionals.orNull(file.size()), words.t("common-commits-file-missing")))
                .toList();
        int nameWidth = names.stream().mapToInt(CharWidth::of).max().orElse(0);
        int sizeWidth = sizes.stream().mapToInt(CharWidth::of).max().orElse(0);
        int segmentWidth = files.stream()
                .mapToInt(file -> file.segment().map(CharWidth::of).orElse(0))
                .max()
                .orElse(0);
        boolean segments = withSegment && segmentWidth > 0 && nameWidth + sizeWidth + segmentWidth + 4 <= width;
        int column = Math.clamp(nameWidth, 1, Math.max(width - 2 - sizeWidth, 1));
        for (int i = 0; i < files.size(); i++) {
            List<String> parts = TextFormat.wrap(names.get(i), column, Integer.MAX_VALUE);
            String size = sizes.get(i);
            StringBuilder row = new StringBuilder(parts.getFirst())
                    .append(" ".repeat(column - CharWidth.of(parts.getFirst()) + 2 + sizeWidth - CharWidth.of(size)))
                    .append(size);
            if (segments) {
                files.get(i).segment().ifPresent(segment -> row.append("  ").append(segment));
            }
            lines.add(Line.from(row.toString()));
            parts.stream().skip(1).map(Line::from).forEach(lines::add);
        }
    }
}
