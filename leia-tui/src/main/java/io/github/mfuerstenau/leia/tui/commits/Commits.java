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
import io.github.mfuerstenau.leia.client.commits.CommitsModel;
import io.github.mfuerstenau.leia.client.commits.CommitsModel.Request;
import io.github.mfuerstenau.leia.client.values.Optionals;
import io.github.mfuerstenau.leia.protocol.commits.CodecFormats;
import io.github.mfuerstenau.leia.protocol.commits.Commit;
import io.github.mfuerstenau.leia.protocol.commits.CommitFile;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsResult;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import io.github.mfuerstenau.leia.protocol.commits.UnreadableCommit;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.GoMenu;
import io.github.mfuerstenau.leia.tui.widgets.Jump;
import io.github.mfuerstenau.leia.tui.widgets.Keys;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import io.github.mfuerstenau.leia.tui.widgets.Selection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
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
 * <p>The Rust TUI got each reply before the next key; here a reply can come after the user moved
 * on. So a fetch that is under way is not asked for again. A reply can't be stale, though: the
 * backend answers its calls one by one and in order, and a new {@code Commits} is only made after
 * an open, reopen or close, which come after every earlier call.
 */
public final class Commits {

    private static final String SEGMENTS_TITLE = " Segments ";

    /** The commits panel shows at most this many rows before it scrolls. */
    private static final int COMMIT_ROWS = 6;

    /** The indexes panel shows at most this many rows before it scrolls. */
    private static final int INDEX_ROWS = 4;

    private static final int COLUMN_SPACING = 2;

    /** Keys in the details are padded to the longest one, up to this width. */
    private static final int KEY_WIDTH = 28;

    private enum Focus {
        /** Only with several index directories. */
        INDEXES,
        COMMITS,
        SEGMENTS,
        DETAILS
    }

    /** What the details show, which their scroll belongs to. */
    private record Subject(CommitsModel.Selection selection, boolean segmentDetails) {}

    private final CommitsModel model;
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
    private Subject scrolledFor;

    /**
     * The commits screen of these index directories, as shown; at least one. {@code readerOpen} says
     * whether a reader is open on one of the commits.
     */
    public Commits(List<String> indexes, boolean readerOpen) {
        this.model = new CommitsModel(indexes, readerOpen);
        this.scrolledFor = subject();
    }

    /** What to fetch when the screen is shown. */
    public Optional<Request> initialRequest() {
        return model.initialRequest();
    }

    /** Whether a fetch is under way. */
    public boolean loading() {
        return model.loading();
    }

    /**
     * Shows the commits of the index directory at {@code index}, and those that could not be read;
     * the selection stays on its commit, or else goes to the opened one.
     */
    public Optional<Request> commitsLoaded(int index, GetCommitsResult result) {
        return model.commitsLoaded(index, result);
    }

    public void commitsFailed(int index, String error) {
        model.commitsFailed(index, error);
    }

    public void commitLoaded(int index, long generation, GetCommitResult result) {
        model.commitLoaded(index, generation, result);
    }

    public void commitFailed(int index, long generation, String error) {
        model.commitFailed(index, generation, error);
    }

    /**
     * Shows the segment {@code segment} of the opened commit of the index directory at {@code
     * index}, with its details, as the documents screen asks for (ADR 0052). Returns what that
     * needs fetched first; the segment is selected once it is in.
     */
    public Optional<Request> showSegment(int index, String segment) {
        syncScroll();
        Optional<Request> request = model.showSegment(index, segment);
        focus(Focus.SEGMENTS);
        return request;
    }

    /**
     * What a jump leaves the screen at, for Backspace to show again (ADR 0054): the selection, the
     * panel and the details. The fetched commits are not marked; a jump doesn't replace them.
     */
    public static final class Mark {
        private final CommitsModel.Mark model;
        private final Focus focus;
        private final boolean segmentDetails;
        private final int detailsScroll;

        private Mark(Commits of) {
            this.model = of.model.mark();
            this.focus = of.focus;
            this.segmentDetails = of.segmentDetails;
            this.detailsScroll = of.detailsScroll;
        }
    }

    /** Where the screen is, for {@link #restore} to come back to (ADR 0054). */
    public Mark mark() {
        return new Mark(this);
    }

    /**
     * Selects what {@code mark} left selected (ADR 0054), and forgets the segment a jump asked for.
     * What is missing comes with {@link #initialRequest}.
     */
    public void restore(Mark mark) {
        model.restore(mark.model);
        focus = mark.focus;
        segmentDetails = mark.segmentDetails;
        detailsScroll = mark.detailsScroll;
        scrolledFor = subject();
    }

    private Subject subject() {
        return new Subject(model.selection(), segmentDetails);
    }

    /** The details start at the top when they show something else. */
    private void syncScroll() {
        Subject now = subject();
        if (!now.equals(scrolledFor)) {
            detailsScroll = 0;
            scrolledFor = now;
        }
    }

    /** The panels that Tab goes through, in order. */
    private List<Focus> panels() {
        return model.indexes().size() > 1
                ? List.of(Focus.INDEXES, Focus.COMMITS, Focus.SEGMENTS, Focus.DETAILS)
                : List.of(Focus.COMMITS, Focus.SEGMENTS, Focus.DETAILS);
    }

    /**
     * Switches panels with Tab, moves the selection or scrolls the details, goes to the segments
     * with Enter, from a segment to its documents if a reader is open, and reads the commits again
     * with {@code r}.
     */
    public Optional<Request> handleKey(KeyEvent key) {
        syncScroll();
        Optional<Request> request = key(key);
        syncScroll();
        return request;
    }

    private Optional<Request> key(KeyEvent key) {
        // A key moves on from the segment that was asked for.
        model.movedOn();
        if (key.isChar('r')) {
            detailsScroll = 0;
            return Optional.of(model.readAgain());
        }
        if (key.code() == KeyCode.TAB) {
            List<Focus> panels = panels();
            int at = Math.max(panels.indexOf(focus), 0);
            int next = key.hasShift() ? (at + panels.size() - 1) % panels.size() : (at + 1) % panels.size();
            focus(panels.get(next));
            return Optional.empty();
        }
        if (key.code() == KeyCode.ENTER) {
            return enter(key);
        }
        return move(key);
    }

    /** Enter goes to the next panel, and from a segment to its documents. */
    private Optional<Request> enter(KeyEvent key) {
        switch (focus) {
            case INDEXES -> focus(Focus.COMMITS);
            case COMMITS -> focus(Focus.SEGMENTS);
            case SEGMENTS -> {
                return model.showDocuments();
            }
            case DETAILS -> {
                return move(key);
            }
        }
        return Optional.empty();
    }

    private Optional<Request> move(KeyEvent key) {
        return switch (focus) {
            case INDEXES -> {
                OptionalInt row =
                        Selection.moved(model.indexRow(), model.indexes().size(), key);
                yield row.isEmpty() ? Optional.empty() : model.selectIndex(row.getAsInt());
            }
            case COMMITS -> {
                if (model.commits().isEmpty()) {
                    yield Optional.empty();
                }
                OptionalInt row = Selection.moved(model.commitRow(), model.commitRows(), key);
                yield row.isEmpty() ? Optional.empty() : model.selectCommit(row.getAsInt());
            }
            case SEGMENTS -> {
                model.selectedResult()
                        .ifPresent(result -> Selection.moved(
                                        model.segmentRow(), result.segments().size(), key)
                                .ifPresent(model::selectSegment));
                yield Optional.empty();
            }
            case DETAILS -> {
                scrollDetails(key);
                yield Optional.empty();
            }
        };
    }

    /** The screen's keys (ADR 0120). */
    public Keys keys() {
        String enter = "segments";
        if (focus == Focus.SEGMENTS) {
            enter = model.readerOpen() ? "documents" : null;
        }
        Keys.Builder keys = Keys.builder();
        if (enter != null) {
            keys.key(SHOW, "⏎", enter);
        }
        return keys.key(DO, "r", "read again").build();
    }

    /** The jumps of the {@code g} menu (ADR 0120): the selected segment's documents, if a reader is open. */
    public List<GoMenu.Target> jumps() {
        return model.readerOpen()
                ? model.selectedSegment()
                        .map(segment -> List.of(new GoMenu.Target(Jump.DOCUMENT, "documents of " + segment.name())))
                        .orElse(List.of())
                : List.of();
    }

    /** Where {@code g} and {@code jump} go: {@code g d} shows the selected segment's documents (ADR 0051). */
    public Optional<Request> jump(Jump jump) {
        return jump == Jump.DOCUMENT ? model.showDocuments() : Optional.empty();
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
        Rect rest = area;
        if (model.indexes().size() > 1) {
            int rows = Math.min(model.indexes().size(), INDEX_ROWS);
            // Borders.
            List<Rect> parts = Layout.vertical()
                    .constraints(Constraint.length(rows + 2), Constraint.fill())
                    .split(area);
            renderIndexes(frame, parts.get(0));
            rest = parts.get(1);
        }
        int unreadableCount = model.unreadable().size();
        int rows = model.commits()
                .map(commits -> Math.clamp((long) commits.size() + unreadableCount, 1, COMMIT_ROWS))
                .orElse(1);
        // Borders and the header.
        List<Rect> parts = Layout.vertical()
                .constraints(Constraint.length(rows + 3), Constraint.fill())
                .split(rest);
        List<Rect> below = Layout.horizontal()
                .constraints(Constraint.fill(3), Constraint.fill(2))
                .split(parts.get(1));
        renderCommits(frame, parts.get(0));
        renderSegments(frame, below.get(0));
        renderDetails(frame, below.get(1));
    }

    private void renderIndexes(Frame frame, Rect area) {
        boolean focused = focus == Focus.INDEXES;
        String title = " Indexes (" + model.indexes().size() + ") ";
        indexTable.select(model.indexRow());
        Table table = table(
                        model.indexes().stream()
                                .map(index -> Row.from(Cell.from(index)))
                                .toList(),
                        focused)
                .widths(Constraint.fill())
                .block(panel(title, focused))
                .build();
        frame.renderStatefulWidget(table, area, indexTable);
    }

    private void renderCommits(Frame frame, Rect area) {
        boolean focused = focus == Focus.COMMITS;
        List<Commit> commits;
        switch (model.list()) {
            case null -> {
                message(frame, area, " Commits ", focused, "Reading the commits…");
                return;
            }
            case CommitsModel.Fetched.Failed<List<Commit>> failed -> {
                message(frame, area, " Commits ", focused, "Cannot list the commits: " + failed.error());
                return;
            }
            case CommitsModel.Fetched.Done<List<Commit>> done -> commits = done.value();
        }
        List<UnreadableCommit> unreadableCommits = model.unreadable();
        String legend = model.readerOpen() ? "● opened, r reads again" : "r reads again";
        String title = unreadableCommits.isEmpty()
                ? " Commits (" + commits.size() + "; " + legend + ") "
                : " Commits (" + commits.size() + ", " + unreadableCommits.size() + " unreadable; " + legend + ") ";
        if (commits.isEmpty() && unreadableCommits.isEmpty()) {
            message(frame, area, title, focused, "No readable commit.");
            return;
        }
        int genWidth = Math.max(
                commits.stream()
                        .mapToInt(c -> Long.toString(c.generation()).length())
                        .max()
                        .orElse(0),
                3);
        int fileWidth = IntStream.concat(
                        commits.stream().mapToInt(c -> c.segmentsFile().length()),
                        unreadableCommits.stream()
                                .mapToInt(c -> c.segmentsFile().length()))
                .max()
                .orElse(0);
        int docsWidth = Selection.numberWidth(commits.stream().mapToLong(Commit::maxDoc));
        int luceneWidth = Math.max(
                commits.stream().mapToInt(c -> c.luceneVersion().length()).max().orElse(0), 6);
        Row header = Row.from(
                        Cell.from(""),
                        right("Gen", genWidth),
                        Cell.from("File"),
                        right("Segs", 4),
                        right("Docs", docsWidth),
                        right("Deleted", 7),
                        Cell.from("Lucene"),
                        Cell.from("User data"))
                .style(Palette.current().heading());
        List<Row> rows = new ArrayList<>();
        for (Commit commit : commits) {
            rows.add(Row.from(
                    Cell.from(commit.current() ? "●" : ""),
                    right(Long.toString(commit.generation()), genWidth),
                    Cell.from(commit.segmentsFile()),
                    right(Integer.toString(commit.segmentCount()), 4),
                    right(Integer.toString(commit.maxDoc()), docsWidth),
                    right(Integer.toString(commit.delCount()), 7),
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
                            Cell.from("unreadable: " + TextFormat.escapeControl(commit.message())))
                    .style(Palette.current().error()));
        }
        commitTable.select(model.commitRow());
        Table table = table(rows, focused)
                .widths(
                        Constraint.length(1),
                        Constraint.length(genWidth),
                        Constraint.length(fileWidth),
                        Constraint.length(4),
                        Constraint.length(docsWidth),
                        Constraint.length(7),
                        Constraint.length(luceneWidth),
                        Constraint.fill())
                .header(header)
                .block(panel(title, focused))
                .build();
        frame.renderStatefulWidget(table, area, commitTable);
    }

    private void renderSegments(Frame frame, Rect area) {
        boolean focused = focus == Focus.SEGMENTS;
        Optional<UnreadableCommit> unreadableCommit = model.selectedUnreadable();
        if (unreadableCommit.isPresent()) {
            message(
                    frame,
                    area,
                    SEGMENTS_TITLE,
                    focused,
                    unreadableCommit.get().segmentsFile() + " could not be read.");
            return;
        }
        GetCommitResult result;
        switch (model.selectedDetails()) {
            case null -> {
                if (model.selectedCommit().isPresent()) {
                    message(frame, area, SEGMENTS_TITLE, focused, "Reading the commit…");
                } else {
                    frame.renderWidget(panel(SEGMENTS_TITLE, focused), area);
                }
                return;
            }
            case CommitsModel.Fetched.Failed<GetCommitResult> failed -> {
                message(frame, area, SEGMENTS_TITLE, focused, "Cannot read the commit: " + failed.error());
                return;
            }
            case CommitsModel.Fetched.Done<GetCommitResult> done -> result = done.value();
        }
        List<Segment> segments = result.segments();
        String title = " Segments of " + result.commit().segmentsFile() + " (" + segments.size() + ") ";
        if (segments.isEmpty()) {
            message(frame, area, title, focused, "No segments.");
            return;
        }
        int[] widths = {
            textWidth(segments, Segment::name, 4),
            Selection.numberWidth(segments.stream().mapToLong(Segment::maxDoc)),
            Selection.numberWidth(segments.stream().mapToLong(Segment::docBase)),
            7,
            textWidth(segments, segment -> sizeOr(Optionals.orNull(segment.sizeInBytes()), "?"), 4),
            textWidth(segments, Segment::luceneVersion, 6),
            textWidth(segments, segment -> segment.codec().orElse(CommitText.NONE), 5),
            3
        };
        // The columns on the right are also in the details, so they go first when the table is too wide.
        Block block = panel(Objects.requireNonNull(title), focused);
        int shown =
                Panels.shownColumns(widths, COLUMN_SPACING, block.inner(area).width(), 1);
        Row header = segmentCells(
                        new String[] {"Name", "Docs", "Base", "Deleted", "Size", "Lucene", "Codec", "CFS"},
                        widths,
                        shown)
                .style(Palette.current().heading());
        List<Row> rows = segments.stream()
                .map(segment -> segmentCells(
                        new String[] {
                            segment.name(),
                            Integer.toString(segment.maxDoc()),
                            Integer.toString(segment.docBase()),
                            Integer.toString(segment.delCount()),
                            sizeOr(Optionals.orNull(segment.sizeInBytes()), "?"),
                            segment.luceneVersion(),
                            segment.codec().orElse(CommitText.NONE),
                            segment.compound() ? "yes" : "no"
                        },
                        widths,
                        shown))
                .toList();
        segmentTable.select(model.segmentRow());
        Table table = table(rows, focused)
                .widths(Arrays.stream(widths, 0, shown)
                        .mapToObj(Constraint::length)
                        .toList())
                .header(header)
                .block(block)
                .build();
        frame.renderStatefulWidget(table, area, segmentTable);
    }

    private void renderDetails(Frame frame, Rect area) {
        boolean focused = focus == Focus.DETAILS;
        String title = null;
        List<Line> lines = null;
        // The borders don't depend on the title, so the inner width is known before it.
        int width = panel(" Details ", focused).inner(area).width();
        syncScroll();
        Optional<GetCommitResult> result = model.selectedResult();
        if (result.isPresent() && segmentDetails) {
            Optional<Segment> segment = model.selectedSegment();
            if (segment.isPresent()) {
                title = " Segment " + segment.get().name() + " ";
                lines = segmentLines(segment.get(), result.get(), width);
            }
        } else if (result.isPresent()) {
            title = " " + result.get().commit().segmentsFile() + " ";
            lines = commitLines(result.get(), model.readerOpen(), width);
        } else {
            Optional<UnreadableCommit> commit = model.selectedUnreadable();
            if (commit.isPresent()) {
                title = " " + commit.get().segmentsFile() + " ";
                lines = unreadableLines(commit.get());
            }
        }
        if (lines == null) {
            frame.renderWidget(panel(" Details ", focused), area);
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

    private static String sizeOr(@Nullable Long bytes, String unknown) {
        return bytes != null ? TextFormat.size(bytes) : unknown;
    }

    /**
     * The details of a commit: what it is, where it stands to the opened one if {@code readerOpen},
     * its user data and all of its files, laid out within {@code width}, the panel's inner width.
     */
    static List<Line> commitLines(GetCommitResult details, boolean readerOpen, int width) {
        Commit commit = details.commit();
        List<Line> lines = new ArrayList<>();
        lines.add(Line.from("Generation " + commit.generation() + " · version " + commit.version() + " · Lucene "
                + commit.luceneVersion()));
        lines.add(Line.from(TextFormat.count(commit.segmentCount(), "segment") + " · "
                + TextFormat.count(commit.maxDoc(), "doc") + " · " + commit.delCount() + " deleted"));
        if (readerOpen) {
            lines.add(Line.from(
                    commit.current()
                            ? "The opened commit."
                            : "Not the opened commit: its documents are not shown on the other screens."));
        }
        section(lines, "User data", new TreeMap<>(commit.userData()));
        fileSection(lines, details.files(), true, width);
        return lines;
    }

    /** The details of an unreadable commit: why it could not be read, its line breaks kept. */
    static List<Line> unreadableLines(UnreadableCommit commit) {
        List<Line> lines = new ArrayList<>();
        lines.add(Line.styled("Could not be read:", Palette.current().error()));
        lines.add(Line.empty());
        commit.message()
                .lines()
                .map(line -> Line.from(TextFormat.escapeControl(line)))
                .forEach(lines::add);
        return lines;
    }

    /**
     * The details of a segment: its documents and versions, then its diagnostics, attributes, codec
     * formats, the formats its fields use (ADR 0037) and its files. {@code width} is the panel's
     * inner width, which the fields of a format wrap to.
     */
    static List<Line> segmentLines(Segment segment, GetCommitResult details, int width) {
        String docs = CommitText.documents(segment.docBase(), segment.maxDoc());
        String minVersion = segment.minLuceneVersion()
                .filter(min -> !min.equals(segment.luceneVersion()))
                .map(min -> " (parts from " + min + ")")
                .orElse("");
        String version = segment.luceneVersion();
        List<Line> lines = new ArrayList<>();
        // Soft deletes came with Lucene 7.4, index sorting with 6.2, and blocks with 9.10 (9.0–9.9 wrote none).
        lines.add(Line.from(docs + " · " + segment.delCount() + " deleted"
                + (CommitText.atLeast(version, 7, 4) ? " · " + segment.softDelCount() + " soft-deleted" : "")));
        lines.add(Line.from(
                "Lucene " + version + minVersion + " · codec " + segment.codec().orElse(CommitText.NONE)));
        String blocks = segment.hasBlocks() ? "yes" : "no";
        lines.add(Line.from("Compound file " + (segment.compound() ? "yes" : "no")
                + (CommitText.atLeast(version, 9, 10) ? " · blocks " + blocks : "")
                + " · size " + sizeOr(Optionals.orNull(segment.sizeInBytes()), "unknown")));
        if (CommitText.atLeast(version, 6, 2)) {
            lines.add(Line.from("Sorted by " + segment.indexSort().orElse("document id (no index sort)")));
        }
        lines.add(Line.from("Generations: deletes " + generation(Optionals.orNull(segment.delGen())) + " · field infos "
                + generation(Optionals.orNull(segment.fieldInfosGen())) + " · doc values "
                + generation(Optionals.orNull(segment.docValuesGen()))
                // Lucene 10.6 writes doc values overlays if its writer is set to (ADR 0132).
                + (CommitText.atLeast(version, 10, 6)
                        ? " · overlays " + CommitText.overlays(segment.overlayFields(), segment.overlayLayers())
                        : "")));
        lines.add(Line.from("Id " + segment.id().orElse(CommitText.NONE)));
        Map<String, String> diagnostics = new TreeMap<>();
        segment.diagnostics().forEach((key, value) -> diagnostics.put(key, CommitText.diagnostic(key, value)));
        section(lines, "Diagnostics", diagnostics);
        section(lines, "Attributes", new TreeMap<>(segment.attributes()));
        // An index before Lucene 4 has no codec, and its segments' doc store is in the attributes (ADR 0045).
        segment.formats().ifPresent(formats -> formatSection(lines, formats));
        fieldFormatSection(lines, segment, width);
        List<CommitFile> files = details.files().stream()
                .filter(file -> file.segment().filter(segment.name()::equals).isPresent())
                .toList();
        fileSection(lines, files, false, width);
        return lines;
    }

    private static void formatSection(List<Line> lines, CodecFormats formats) {
        Map<String, String> formatPairs = new LinkedHashMap<>();
        formatPairs.put("postings", formats.postings());
        formatPairs.put("doc values", formats.docValues());
        formatPairs.put("stored fields", formats.storedFields());
        formatPairs.put("term vectors", formats.termVectors());
        formatPairs.put("norms", formats.norms());
        // Absent before the Lucene that brought them (ADR 0046).
        formatPairs.put("points", formats.points().orElse("–"));
        formatPairs.put("KNN vectors", formats.knnVectors().orElse("–"));
        formatPairs.put("field infos", formats.fieldInfos());
        formatPairs.put("segment info", formats.segmentInfo());
        formatPairs.put("live docs", formats.liveDocs());
        formatPairs.put("compound", formats.compound());
        section(lines, "Codec formats", formatPairs);
    }

    private static String generation(@Nullable Long generation) {
        return generation != null ? Long.toString(generation) : "–";
    }

    /**
     * A blank line, the bold heading, and the pairs with their keys aligned; "none" if there are
     * none. The pairs are shown in the map's order.
     */
    private static void section(List<Line> lines, String heading, Map<String, String> pairs) {
        lines.add(Line.empty());
        lines.add(Line.styled(heading, Palette.current().heading()));
        if (pairs.isEmpty()) {
            lines.add(Line.styled("none", Palette.current().muted()));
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
    private static void fieldFormatSection(List<Line> lines, Segment segment, int width) {
        lines.add(Line.empty());
        lines.add(Line.styled("Field formats", Palette.current().heading()));
        Optional<String> fieldInfosError = segment.fieldInfosError();
        if (fieldInfosError.isPresent()) {
            lines.add(Line.styled(
                    "Could not be read: " + TextFormat.escapeControl(fieldInfosError.get()),
                    Palette.current().error()));
            return;
        }
        Map<String, Map<String, List<String>>> formatsOfKind = CommitText.fieldFormats(segment.fieldFormats());
        if (formatsOfKind.isEmpty()) {
            lines.add(Line.styled("none", Palette.current().muted()));
            return;
        }
        int kindWidth =
                formatsOfKind.keySet().stream().mapToInt(String::length).max().orElse(0);
        formatsOfKind.forEach((kind, fieldsOfFormat) -> fieldsOfFormat.forEach((format, fields) -> {
            lines.add(Line.from(
                    Span.styled(kind, Palette.current().heading()),
                    Span.raw(" ".repeat(kindWidth - kind.length()) + "  "),
                    Span.styled(
                            TextFormat.escapeControl(format), Palette.current().accent())));
            String names = fields.stream().map(TextFormat::escapeControl).collect(Collectors.joining(", "));
            for (String part : TextFormat.wrap(names, width - 2, Integer.MAX_VALUE)) {
                lines.add(Line.from("  " + part));
            }
        }));
    }

    /**
     * A blank line, the bold heading, and a row per file with its size, and with {@code withSegment}
     * the segment it belongs to; all within {@code width}. The segment column goes first when a row
     * doesn't fit, and then a name too long for its column wraps inside it.
     */
    private static void fileSection(List<Line> lines, List<CommitFile> files, boolean withSegment, int width) {
        Long total = CommitText.totalSize(files);
        lines.add(Line.empty());
        lines.add(Line.styled(
                "Files (" + files.size() + ", " + sizeOr(total, "size unknown") + ")",
                Palette.current().heading()));
        if (files.isEmpty()) {
            lines.add(Line.styled("none", Palette.current().muted()));
            return;
        }
        List<String> names = files.stream()
                .map(file -> TextFormat.escapeControl(file.name()))
                .toList();
        List<String> sizes = files.stream()
                .map(file -> sizeOr(Optionals.orNull(file.size()), "missing"))
                .toList();
        int nameWidth = names.stream().mapToInt(CharWidth::of).max().orElse(0);
        int sizeWidth = sizes.stream().mapToInt(String::length).max().orElse(0);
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
                    .append(" ".repeat(column - CharWidth.of(parts.getFirst()) + 2 + sizeWidth - size.length()))
                    .append(size);
            if (segments) {
                files.get(i).segment().ifPresent(segment -> row.append("  ").append(segment));
            }
            lines.add(Line.from(row.toString()));
            parts.stream().skip(1).map(Line::from).forEach(lines::add);
        }
    }
}
