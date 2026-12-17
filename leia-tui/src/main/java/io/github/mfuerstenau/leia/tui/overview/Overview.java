package io.github.mfuerstenau.leia.tui.overview;

import static io.github.mfuerstenau.leia.tui.widgets.Panels.highlight;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.labelLine;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.panel;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.right;

import dev.tamboui.layout.Constraint;
import dev.tamboui.layout.Layout;
import dev.tamboui.layout.Rect;
import dev.tamboui.style.Style;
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
import io.github.mfuerstenau.leia.client.overview.FieldTerm;
import io.github.mfuerstenau.leia.client.overview.OverviewViews;
import io.github.mfuerstenau.leia.client.values.IndexFormat;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewRow;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewSchema;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewSort;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewStoredFields;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewTopTerms;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.overview.StartOverviewParams;
import io.github.mfuerstenau.leia.protocol.app.overview.StoredFieldsScanState;
import io.github.mfuerstenau.leia.protocol.app.overview.TermScanState;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexCommitStats;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.SkippedIndex;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.terms.TopTerm;
import io.github.mfuerstenau.leia.tui.text.Structures;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The overview screen: what {@code getIndexStats} reports about the open index, with a scrollable
 * table of its fields, and the term counts and top terms of the fields that were scanned. It draws
 * the view of the overview's screen session (ADR 0140), and turns the keys that move the selection
 * or sort the table into {@link Input}s, the session's operations; the focus is its own.
 */
public final class Overview {

    /** What a key asks of the overview's session. */
    public sealed interface Input {

        /** Select this row of the fields. */
        record SelectField(int row) implements Input {}

        /** Select this row of the selected field's top terms. */
        record SelectTerm(int row) implements Input {}

        /** Sort by {@code sort}, the other way if {@code descending}, or in its own direction if null. */
        record Sort(OverviewSort sort, @Nullable Boolean descending) implements Input {}

        /** The key was used, such as Tab, which moves the focus, and asks for nothing. */
        record Consumed() implements Input {}
    }

    /** Rows that PageUp and PageDown move. */
    static final int PAGE = 10;

    /** How many top terms a scan asks for at first, as in Luke. */
    public static final int DEFAULT_TOP_TERMS = StartOverviewParams.DEFAULT_TOP_N;

    /** From this width on, the terms panel is next to the fields instead of below them. */
    static final int SIDE_BY_SIDE_WIDTH = 130;

    /** The width of the terms panel next to the fields. */
    static final int TERMS_PANEL_WIDTH = 46;

    /** The index panel shows at most this many index directories, and as many skipped ones. */
    static final int SUMMARY_INDEXES = 8;

    /** The most findings of the index's own that the index panel lists (ADR 0160). */
    static final int SUMMARY_SCHEMA = 3;

    /** The mark after the name of a field whose schema differs across segments (ADR 0160). */
    static final String SCHEMA_MARK = " ≠";

    /** Why an index directory was skipped takes at most this many lines. */
    static final int SKIPPED_LINES = 3;

    /**
     * A skipped index directory's reason wraps under its start if this many columns are left there,
     * and at the panel's left edge otherwise.
     */
    static final int SKIPPED_MIN_WIDTH = 30;

    /** A column: the key of its title, or the title itself where it is a symbol. */
    private record Column(String title, boolean rightAligned) {}

    private static final List<Column> COLUMNS = List.of(
            new Column("#", true),
            new Column("common-column-name", false),
            new Column("common-column-postings", false),
            new Column("common-column-flags", false),
            new Column("common-column-doc-values", false),
            new Column("common-column-points", false),
            new Column("common-column-vector", false),
            new Column("common-column-terms", true),
            new Column("%", true),
            new Column("common-column-docs", true),
            new Column("common-sum-doc-freq", true),
            new Column("common-sum-term-freq", true),
            // Live documents with a stored value in the field, once the stored fields are scanned (ADR 0113).
            new Column("common-column-stored", true));

    private static final int NUMBER_COLUMN = 0;
    private static final int NAME_COLUMN = 1;
    private static final int TERMS_COLUMN = 7;
    private static final int STORED_COLUMN = 12;

    /** A space and {@code ▲} or {@code ▼} after the title of the sorted column. */
    private static final int SORT_MARKER_WIDTH = 2;

    static final int NAME_MIN_WIDTH = 16;
    static final int COLUMN_SPACING = 2;

    /** The table that the navigation keys move. */
    private enum Focus {
        FIELDS,
        TERMS
    }

    private OverviewView view;

    /** The text of every row's cells in table order, formatted again when the view changes. */
    private List<String[]> fieldRows = List.of();

    /** The widest cell of each column, header included. */
    private int[] columnWidths = new int[COLUMNS.size()];

    /** The view that the rows were formatted for. */
    private @Nullable OverviewView formattedFor;

    /** The words of the app, in its language. */
    private final Words words;

    private final TableState fields = new TableState();
    private final TableState topTerms = new TableState();
    private Focus focus = Focus.FIELDS;

    /** The overview that shows {@code view}. */
    public Overview(Words words, OverviewView view) {
        this.words = words;
        this.view = view;
    }

    /** The view shown. */
    public OverviewView view() {
        return view;
    }

    /** Shows {@code view}, a newer one of the same session; the focus stays. */
    public void show(OverviewView view) {
        this.view = view;
    }

    /** The overview's screen session. */
    public long session() {
        return view.session();
    }

    /** The statistics shown. */
    public GetIndexStatsResult stats() {
        return view.stats();
    }

    /**
     * The overview of the reopened index (ADR 0019), whose session kept the sort and the selected
     * field, and dropped the scans: the focus starts on the fields again.
     */
    public Overview reopened(OverviewView view) {
        return new Overview(words, view);
    }

    /** Whether a scan runs, of terms or of the stored fields. */
    public boolean busy() {
        return view.busy();
    }

    /** Whether a term scan runs or waits. */
    public boolean scanning() {
        return view.scanning();
    }

    /** The column whose header shows the sort; none for a sort the GUI's columns ask for (ADR 0169). */
    private static int column(OverviewSort key) {
        return switch (key) {
            case NUMBER -> NUMBER_COLUMN;
            case NAME -> NAME_COLUMN;
            case TERMS -> TERMS_COLUMN;
            case STORED -> STORED_COLUMN;
            case POSTINGS, DOC_VALUES, POINTS_VECTOR -> -1;
        };
    }

    /** Formats the rows' cells again if the view changed. */
    private void formatRows() {
        if (view.equals(formattedFor)) {
            return;
        }
        formattedFor = view;
        Long total = view.totalTerms().isPresent() ? view.totalTerms().getAsLong() : null;
        fieldRows = view.rows().stream()
                .map(row -> fieldCells(OverviewViews.field(view, row), row, total, storedCell(row)))
                .toList();
        columnWidths = new int[COLUMNS.size()];
        for (int column = 0; column < COLUMNS.size(); column++) {
            // Room for the sort marker, so that the columns don't move when the sort changes.
            int finalColumn = column;
            boolean sortable = List.of(OverviewSort.values()).stream().anyMatch(key -> column(key) == finalColumn);
            int width = CharWidth.of(title(COLUMNS.get(column))) + (sortable ? SORT_MARKER_WIDTH : 0);
            for (String[] row : fieldRows) {
                width = Math.max(width, CharWidth.of(row[column]));
            }
            columnWidths[column] = width;
        }
    }

    /** The Stored cell of {@code row}: {@code ?} before the scan, {@code -} if it stores no value. */
    private String storedCell(OverviewRow row) {
        return switch (view.storedFields().map(OverviewStoredFields::state).orElse(null)) {
            case null -> "?";
            case RUNNING -> "…";
            case FAILED -> words.t("common-failed");
            case DONE ->
                row.storedDocs().isPresent() ? Integer.toString(row.storedDocs().getAsInt()) : "-";
        };
    }

    /** Whether the stored fields are being scanned. */
    public boolean scanningStoredFields() {
        return view.storedFields()
                .filter(scan -> scan.state() == StoredFieldsScanState.RUNNING)
                .isPresent();
    }

    /** The fields of the index, by field number. */
    public List<IndexField> fields() {
        return view.stats().fields();
    }

    /** The field under the selection. */
    public Optional<IndexField> selectedField() {
        return OverviewViews.selectedField(view);
    }

    /** The selected row, if it needs a scan. */
    public boolean selectedNeedsScan() {
        return OverviewViews.selectedRow(view).filter(OverviewRow::needsScan).isPresent();
    }

    /** The field and the top term under the selection, while the top terms have the focus. */
    public Optional<FieldTerm> selectedTopTerm() {
        return focus == Focus.TERMS ? OverviewViews.selectedTopTerm(view) : Optional.empty();
    }

    /** The fields that need a scan, in field order. */
    public List<String> fieldsToScan() {
        return OverviewViews.fieldsToScan(view);
    }

    /**
     * Moves the selection in the focused table, switches the focus with Tab or Shift+Tab, cycles the
     * sort column with {@code s} and flips its direction with {@code S}: what the session is to do,
     * if the key was used.
     */
    public Optional<Input> handleKey(KeyEvent key) {
        // Two panels: Tab and Shift+Tab both switch.
        if (key.code() == KeyCode.TAB) {
            focus = focus == Focus.FIELDS ? Focus.TERMS : Focus.FIELDS;
            return Optional.of(new Input.Consumed());
        }
        if (key.isChar('s')) {
            return Optional.of(new Input.Sort(OverviewViews.nextSort(view.sort()), null));
        }
        if (key.isChar('S')) {
            return Optional.of(new Input.Sort(view.sort(), !view.descending()));
        }
        Optional<OverviewTopTerms> shownTerms =
                view.topTerms().filter(top -> !top.terms().isEmpty());
        boolean terms = focus == Focus.TERMS && shownTerms.isPresent();
        int moved;
        switch (key.code()) {
            case DOWN -> moved = 1;
            case UP -> moved = -1;
            case PAGE_DOWN -> moved = PAGE;
            case PAGE_UP -> moved = -PAGE;
            case HOME -> moved = Integer.MIN_VALUE;
            case END -> moved = Integer.MAX_VALUE;
            case CHAR -> {
                switch (key.codePoint()) {
                    case 'j' -> moved = 1;
                    case 'k' -> moved = -1;
                    case 'g' -> moved = Integer.MIN_VALUE;
                    case 'G' -> moved = Integer.MAX_VALUE;
                    default -> {
                        return Optional.empty();
                    }
                }
            }
            default -> {
                return Optional.empty();
            }
        }
        if (terms) {
            return Optional.of(
                    new Input.SelectTerm(moved(shownTerms.orElseThrow().selected(), moved)));
        }
        return Optional.of(new Input.SelectField(moved(view.selectedRow().orElse(0), moved)));
    }

    /** {@code current} moved by {@code by}, without overflowing; the session keeps it within the rows. */
    private static int moved(int current, int by) {
        return Math.clamp((long) current + by, Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    public void render(Frame frame, Rect area) {
        // Inside the block's left and right border.
        int innerWidth = Math.max(area.width() - 2, 0);
        formatRows();
        List<Line> summary = summaryLines(words, view.stats(), view.skipped(), view.schema(), innerWidth);
        int rows = summary.size();
        List<Rect> parts = Layout.vertical()
                // The lines plus the block's top and bottom border.
                .constraints(Constraint.length(rows + 2), Constraint.fill())
                .split(area);
        Rect top = parts.get(0);
        Rect bottom = parts.get(1);
        Block block = panel(" " + words.t("common-column-index") + " ", false);
        Rect inner = block.inner(top);
        frame.renderWidget(block, top);
        frame.renderWidget(Paragraph.from(Text.from(summary)), inner);

        List<Rect> panels = bottom.width() >= SIDE_BY_SIDE_WIDTH
                ? Layout.horizontal()
                        .constraints(Constraint.fill(), Constraint.length(TERMS_PANEL_WIDTH))
                        .split(bottom)
                : Layout.vertical()
                        .constraints(Constraint.fill(), Constraint.percentage(45))
                        .split(bottom);
        renderFields(frame, panels.get(0));
        renderTerms(frame, panels.get(1));
    }

    private void renderFields(Frame frame, Rect area) {
        // Inside the block's left and right border.
        int shown = shownColumns(columnWidths, Math.max(area.width() - 2, 0));
        List<Cell> header = new ArrayList<>();
        for (int i = 0; i < shown; i++) {
            Column column = COLUMNS.get(i);
            if (i == column(view.sort())) {
                Line title = Panels.sortedTitle(title(column), view.descending());
                header.add(column.rightAligned() ? right(title, columnWidths[i]) : Cell.from(title));
            } else {
                header.add(cell(column, title(column), columnWidths[i]));
            }
        }
        List<Row> rows = new ArrayList<>(fieldRows.size());
        for (int row = 0; row < fieldRows.size(); row++) {
            String[] texts = fieldRows.get(row);
            boolean differs = !view.rows().get(row).schema().isEmpty();
            List<Cell> cells = new ArrayList<>();
            for (int i = 0; i < shown; i++) {
                cells.add(
                        i == NAME_COLUMN && differs
                                ? Cell.from(Line.from(
                                        Span.raw(texts[i].substring(0, texts[i].length() - SCHEMA_MARK.length())),
                                        Span.styled(
                                                SCHEMA_MARK, Palette.current().warning())))
                                : cell(COLUMNS.get(i), texts[i], columnWidths[i]));
            }
            rows.add(Row.from(cells));
        }
        // Every column gets the width of its widest cell, and the name the rest of the line.
        List<Constraint> widths = new ArrayList<>();
        for (int i = 0; i < shown; i++) {
            widths.add(
                    i == NAME_COLUMN
                            ? Constraint.min(Math.min(columnWidths[i], NAME_MIN_WIDTH))
                            : Constraint.length(columnWidths[i]));
        }
        Table table = Table.builder()
                .rows(rows)
                .widths(widths)
                .header(Row.from(header).style(Palette.current().heading()))
                .columnSpacing(COLUMN_SPACING)
                .highlightStyle(highlight(focus == Focus.FIELDS))
                .highlightSymbol("")
                .highlightSpacing(Table.HighlightSpacing.NEVER)
                .block(panel(fieldsTitle(), focus == Focus.FIELDS))
                .build();
        if (view.selectedRow().isEmpty()) {
            fields.clearSelection();
        } else {
            fields.select(view.selectedRow().getAsInt());
        }
        frame.renderStatefulWidget(table, area, fields);
    }

    /** The number of fields, and the total number of terms once every field with postings has been scanned. */
    private String fieldsTitle() {
        int count = view.stats().fields().size();
        String counts = view.totalTerms().isPresent()
                ? words.count(count) + ", "
                        + words.counted("common-count-terms", view.totalTerms().getAsLong())
                : words.count(count);
        String scanned = view.storedFields()
                .map(stored -> switch (stored.state()) {
                    case RUNNING ->
                        ", "
                                + words.t(
                                        "tui-overview-stored-scanning",
                                        Arg.number(
                                                "scanned", stored.docsScanned().orElse(0)),
                                        Arg.number("docs", view.stats().maxDoc()));
                    case DONE ->
                        ", "
                                + words.t(
                                        "tui-overview-stored-done",
                                        Arg.number(
                                                "count",
                                                stored.fields()
                                                        .map(found ->
                                                                found.fields().size())
                                                        .orElse(0)));
                    case FAILED -> ", " + words.t("tui-overview-stored-failed");
                })
                .orElse("");
        return " " + words.t("tui-overview-fields", Arg.text("counts", counts + scanned)) + " ";
    }

    private void renderTerms(Frame frame, Rect area) {
        boolean focused = focus == Focus.TERMS;
        Optional<OverviewRow> row = OverviewViews.selectedRow(view);
        int topN = view.topN();
        if (row.isEmpty()) {
            frame.renderWidget(panel(" " + words.t("common-place-terms") + " ", focused), area);
            return;
        }
        IndexField field = OverviewViews.field(view, row.get());
        String name = field.name();
        boolean hasPostings = IndexFormat.hasPostings(field);
        String title = " " + words.t("tui-overview-terms-of", Arg.text("field", name)) + " ";
        OverviewRow selected = row.get();
        if (selected.scan() == TermScanState.DONE) {
            List<TopTerm> topTerms =
                    view.topTerms().map(OverviewTopTerms::terms).orElse(List.of());
            title = " "
                    + words.t(
                            "tui-overview-top-terms",
                            Arg.text("field", name),
                            Arg.text(
                                    "terms",
                                    words.counted(
                                            "common-count-terms",
                                            selected.uniqueTerms().orElse(0))),
                            Arg.number("top", topTerms.size()))
                    + " ";
            if (selected.needsScan()) {
                title += words.t("tui-overview-top-again", Arg.text("key", "⏎"), Arg.number("top", topN)) + " ";
            }
            if (!topTerms.isEmpty()) {
                Block block = panel(title, focused);
                Table.Builder table = topTermsTable(topTerms).highlightStyle(highlight(focused));
                this.topTerms.select(view.topTerms().orElseThrow().selected());
                if (selected.schema().isEmpty()) {
                    frame.renderStatefulWidget(table.block(block).build(), area, this.topTerms);
                    return;
                }
                // The field's findings above its top terms, at most half the panel.
                Rect inner = block.inner(area);
                frame.renderWidget(block, area);
                List<Line> findings = Panels.wrap(schemaLines(selected), inner.width());
                List<Rect> parts = Layout.vertical()
                        .constraints(
                                Constraint.length(Math.min(findings.size(), inner.height() / 2)), Constraint.fill())
                        .split(inner);
                frame.renderWidget(Paragraph.from(Text.from(findings)), parts.get(0));
                frame.renderStatefulWidget(table.build(), parts.get(1), this.topTerms);
                return;
            }
        }
        List<Line> message = switch (selected.scan()) {
            case DONE -> List.of(Line.from(words.t("tui-overview-no-terms")));
            case RUNNING ->
                List.of(
                        Line.from(words.t(
                                "tui-overview-scanning",
                                Arg.number("count", selected.termsScanned().orElse(0)))),
                        Line.from(words.t("tui-overview-esc-cancels", Arg.text("key", words.keys("Esc")))));
            case QUEUED ->
                List.of(
                        Line.from(words.t("tui-overview-queued")),
                        Line.from(words.t("tui-overview-esc-cancels", Arg.text("key", words.keys("Esc")))));
            case FAILED ->
                List.of(
                        Line.from(words.t(
                                "tui-overview-scan-failed",
                                Arg.text("error", words.text(selected.error()).orElse("")))),
                        Line.from(words.t("tui-overview-enter-again", Arg.text("key", words.keys("Enter")))));
            case NOT_SCANNED ->
                hasPostings
                        ? List.of(
                                Line.from(words.t(
                                        "tui-overview-enter-counts",
                                        Arg.text("key", words.keys("Enter")),
                                        Arg.number("top", topN))),
                                Line.from(words.t("tui-overview-a-counts-all", Arg.text("key", words.keys("a")))))
                        : List.of(Line.from(words.t("tui-overview-no-postings")));
        };
        List<Line> lines = new ArrayList<>(schemaLines(selected));
        lines.addAll(message);
        frame.renderWidget(Panels.wrapped(lines, panel(title, focused), area), area);
    }

    /** Where the schema of {@code row}'s field differs across segments, a line each (ADR 0160). */
    private List<Line> schemaLines(OverviewRow row) {
        Style warning = Palette.current().warning();
        return row.schema().stream()
                .map(finding -> Line.styled(words.text(finding), warning))
                .toList();
    }

    private Table.Builder topTermsTable(List<TopTerm> topTerms) {
        List<String[]> rows = new ArrayList<>();
        for (int rank = 0; rank < topTerms.size(); rank++) {
            TopTerm term = topTerms.get(rank);
            rows.add(new String[] {
                Integer.toString(rank + 1),
                Integer.toString(term.docFreq()),
                Long.toString(term.totalTermFreq()),
                TextFormat.bytesText(term.term(), term.binary())
            });
        }
        String[] titles = {
            "#", words.t("common-column-docs"), words.t("common-column-freq"), words.t("common-column-term")
        };
        int[] widths = new int[3];
        for (int column = 0; column < 3; column++) {
            widths[column] = CharWidth.of(titles[column]);
            for (String[] row : rows) {
                widths[column] = Math.max(widths[column], row[column].length());
            }
        }
        Row header = Row.from(
                        right(titles[0], widths[0]),
                        right(titles[1], widths[1]),
                        right(titles[2], widths[2]),
                        Cell.from(titles[3]))
                .style(Palette.current().heading());
        return Table.builder()
                .rows(rows.stream()
                        .map(row -> Row.from(
                                right(row[0], widths[0]),
                                right(row[1], widths[1]),
                                right(row[2], widths[2]),
                                Cell.from(row[3])))
                        .toList())
                .widths(
                        Constraint.length(widths[0]),
                        Constraint.length(widths[1]),
                        Constraint.length(widths[2]),
                        Constraint.fill())
                .header(header)
                .columnSpacing(COLUMN_SPACING)
                .highlightSymbol("")
                .highlightSpacing(Table.HighlightSpacing.NEVER);
    }

    /** The lines of the index panel, {@code width} columns wide inside its border. */
    static List<Line> summaryLines(
            Words words,
            GetIndexStatsResult stats,
            List<SkippedIndex> skipped,
            Optional<OverviewSchema> schema,
            int width) {
        int deleted = stats.maxDoc() - stats.numDocs();
        String segments = words.t(
                "tui-overview-segments",
                Arg.number("count", stats.segmentCount()),
                Arg.text("merged", stats.segmentCount() == 1 ? "yes" : "no")); // not words: variants
        String documents = words.t(
                "tui-overview-documents",
                Arg.number("live", stats.numDocs()),
                Arg.number("deleted", deleted),
                Arg.number("max", stats.maxDoc()));
        List<Line> lines = new ArrayList<>();
        lines.add(labelLine(words.t("common-path"), stats.path()));
        lines.add(labelLine(words.t("common-directory"), stats.directoryImpl()));
        List<IndexCommitStats> indexes = stats.indexes();
        if (indexes.size() == 1 && skipped.isEmpty()) {
            IndexCommitStats index = indexes.getFirst();
            lines.add(labelLine(
                    words.t("tui-overview-commit"),
                    words.t(
                            "tui-overview-commit-file",
                            Arg.text("file", index.segmentsFile()),
                            Arg.text("generation", Long.toString(index.generation())),
                            Arg.text("version", Long.toString(index.version())))));
            lines.add(labelLine(words.t("common-column-segments"), segments));
            lines.add(labelLine(words.t("tui-overview-documents-label"), documents));
            lines.add(labelLine(words.t("common-column-lucene"), lucene(words, index), width));
            lines.add(labelLine(words.t("common-column-user-data"), userData(index.userData()), width));
        } else {
            String count = skipped.isEmpty()
                    ? words.count(indexes.size())
                    : words.t(
                            "tui-overview-indexes-skipped",
                            Arg.number("count", indexes.size()),
                            Arg.number("skipped", skipped.size()));
            lines.add(labelLine(words.t("tui-opened-indexes"), count));
            lines.add(labelLine(words.t("common-column-segments"), segments));
            lines.add(labelLine(words.t("tui-overview-documents-label"), documents));
        }
        schema.ifPresent(found -> lines.addAll(schemaLines(words, found, width)));
        if (indexes.size() > 1 || !skipped.isEmpty()) {
            lines.addAll(indexLines(words, stats, skipped, width));
        }
        return lines;
    }

    /**
     * The line of the schema across segments (ADR 0160): how many fields differ, or why the check
     * failed, then the index's own findings; none if the segments agree.
     */
    private static List<Line> schemaLines(Words words, OverviewSchema schema, int width) {
        if (schema.fields() == 0 && schema.index().isEmpty() && schema.error().isEmpty()) {
            return List.of();
        }
        Style warning = Palette.current().warning();
        String label = words.t("tui-overview-schema");
        int labelWidth = Math.max(CharWidth.of(label), 10) + 1;
        String value = schema.error()
                .map(error -> words.t("tui-overview-schema-failed", Arg.text("error", words.text(error))))
                .orElseGet(() -> words.t("tui-overview-schema-differs", Arg.number("count", schema.fields())));
        List<Line> lines = new ArrayList<>();
        lines.add(Line.from(
                Span.styled(
                        String.format(Locale.ROOT, "%-10s ", label),
                        Palette.current().label()),
                Span.styled(Panels.ellipsized(value, width - labelWidth), warning)));
        String indent = " ".repeat(labelWidth);
        List<Message> index = schema.index();
        for (int i = 0; i < Math.min(index.size(), SUMMARY_SCHEMA); i++) {
            lines.add(Line.styled(indent + Panels.ellipsized(words.text(index.get(i)), width - labelWidth), warning));
        }
        if (index.size() > SUMMARY_SCHEMA) {
            lines.add(Line.styled(
                    indent + words.t("tui-overview-more", Arg.number("count", index.size() - SUMMARY_SCHEMA)),
                    warning));
        }
        return List.copyOf(lines);
    }

    /**
     * One line per index directory, below the opened path, then each skipped one with why, wrapped to
     * {@code panelWidth}.
     */
    private static List<Line> indexLines(
            Words words, GetIndexStatsResult stats, List<SkippedIndex> skipped, int panelWidth) {
        List<String> names = new ArrayList<>();
        stats.indexes().forEach(index -> names.add(IndexFormat.relative(stats.path(), index.path())));
        skipped.forEach(index -> names.add(IndexFormat.relative(stats.path(), index.path())));
        int width = names.stream()
                .mapToInt(name -> name.codePointCount(0, name.length()))
                .max()
                .orElse(0);
        List<Line> lines = new ArrayList<>();
        List<IndexCommitStats> indexes = stats.indexes();
        for (int i = 0; i < Math.min(indexes.size(), SUMMARY_INDEXES); i++) {
            IndexCommitStats index = indexes.get(i);
            lines.add(Line.from("  " + pad(names.get(i), width) + "  " + index.segmentsFile() + "  "
                    + words.t(
                            "tui-overview-index-docs",
                            Arg.number("live", index.numDocs()),
                            Arg.number("max", index.maxDoc()))
                    + "  " + lucene(words, index)));
        }
        if (indexes.size() > SUMMARY_INDEXES) {
            lines.add(Line.from(
                    "  " + words.t("tui-overview-more", Arg.number("count", indexes.size() - SUMMARY_INDEXES))));
        }
        Style error = Palette.current().error();
        for (int i = 0; i < Math.min(skipped.size(), SUMMARY_INDEXES); i++) {
            String prefix =
                    "  " + pad(names.get(indexes.size() + i), width) + "  " + words.t("tui-overview-skipped") + " ";
            int prefixWidth = CharWidth.of(prefix);
            int indent = panelWidth - prefixWidth >= SKIPPED_MIN_WIDTH ? prefixWidth : 4;
            List<String> message = TextFormat.wrapHanging(
                    TextFormat.escapeControl(skipped.get(i).message()),
                    Math.max(panelWidth - prefixWidth, 0),
                    Math.max(panelWidth - indent, 0),
                    SKIPPED_LINES);
            for (int line = 0; line < message.size(); line++) {
                String text = line == 0 ? prefix + message.get(line) : " ".repeat(indent) + message.get(line);
                lines.add(Line.styled(text, error));
            }
        }
        if (skipped.size() > SUMMARY_INDEXES) {
            lines.add(Line.styled(
                    "  " + words.t("tui-overview-more-skipped", Arg.number("count", skipped.size() - SUMMARY_INDEXES)),
                    error));
        }
        return lines;
    }

    /** {@code text} padded with spaces to {@code width} characters. */
    private static String pad(String text, int width) {
        return text + " ".repeat(Math.max(width - text.codePointCount(0, text.length()), 0));
    }

    private static String lucene(Words words, IndexCommitStats index) {
        String lucene = words.t(
                "tui-overview-lucene-versions",
                Arg.text("created", Integer.toString(index.createdVersionMajor())),
                Arg.text("commit", index.commitLuceneVersion()));
        return index.minSegmentLuceneVersion()
                .map(oldest -> lucene + ", " + words.t("tui-overview-lucene-oldest", Arg.text("oldest", oldest)))
                .orElse(lucene);
    }

    private static String userData(Map<String, String> userData) {
        if (userData.isEmpty()) {
            return "-";
        }
        return new TreeMap<>(userData)
                .entrySet().stream()
                        .map(entry -> entry.getKey() + "=" + entry.getValue())
                        .collect(Collectors.joining(", "));
    }

    /**
     * How many columns, from the left, fit into {@code available} cells. A column is shown whole or
     * not at all, so on a narrow terminal the columns on the right go first. The number and the name
     * are always shown; the name counts with at most {@link #NAME_MIN_WIDTH}.
     */
    static int shownColumns(int[] widths, int available) {
        int[] counted = widths.clone();
        counted[NAME_COLUMN] = Math.min(counted[NAME_COLUMN], NAME_MIN_WIDTH);
        return Panels.shownColumns(counted, COLUMN_SPACING, available, NAME_COLUMN + 1);
    }

    /** The title of {@code column} in the language. */
    private String title(Column column) {
        return column.title().length() > 1 ? words.t(column.title()) : column.title();
    }

    private static Cell cell(Column column, String text, int width) {
        return column.rightAligned() ? right(text, width) : Cell.from(text);
    }

    /** The cells of a field's row. {@code totalTerms} is the number of terms of all fields, once known. */
    private String[] fieldCells(IndexField field, OverviewRow row, @Nullable Long totalTerms, String stored) {
        String points = field.pointDimensionCount() == 0
                ? "-"
                : field.pointDimensionCount() + "×" + field.pointNumBytes() + "B";
        String vector = IndexFormat.vector(field);
        Optional<TermStats> stats = field.terms();
        String docs = stats.map(s -> Integer.toString(s.docCount())).orElse("-");
        String sumDocFreq = stats.map(s -> Long.toString(s.sumDocFreq())).orElse("-");
        String sumTotalTermFreq =
                stats.map(s -> Long.toString(s.sumTotalTermFreq())).orElse("-");
        String terms;
        String share;
        if (!IndexFormat.hasPostings(field)) {
            terms = "-";
            share = "-";
        } else {
            terms = switch (row.scan()) {
                case NOT_SCANNED -> "?";
                case QUEUED -> words.t("common-queued");
                case RUNNING -> row.termsScanned().orElse(0) + "…";
                case DONE -> Long.toString(row.uniqueTerms().orElse(0));
                case FAILED -> words.t("common-failed");
            };
            // The share of all terms, as Luke shows it.
            if (totalTerms == null) {
                share = "?";
            } else if (row.uniqueTerms().isPresent() && totalTerms > 0) {
                share = String.format(
                        Locale.ROOT, "%.2f", (double) row.uniqueTerms().getAsLong() / totalTerms * 100.0);
            } else {
                share = "0.00";
            }
        }
        return new String[] {
            Integer.toString(field.number()),
            row.schema().isEmpty() ? field.name() : field.name() + SCHEMA_MARK,
            Structures.postings(words, field.indexOptions()),
            IndexFormat.flags(field),
            Structures.docValues(words, field.docValuesType()),
            points,
            vector,
            terms,
            share,
            docs,
            sumDocFreq,
            sumTotalTermFreq,
            stored
        };
    }
}
