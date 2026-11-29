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
import dev.tamboui.text.Text;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.widgets.block.Block;
import dev.tamboui.widgets.paragraph.Paragraph;
import dev.tamboui.widgets.table.Cell;
import dev.tamboui.widgets.table.Row;
import dev.tamboui.widgets.table.Table;
import dev.tamboui.widgets.table.TableState;
import io.github.mfuerstenau.leia.client.overview.FieldScan;
import io.github.mfuerstenau.leia.client.overview.OverviewModel;
import io.github.mfuerstenau.leia.client.overview.OverviewModel.SortKey;
import io.github.mfuerstenau.leia.client.overview.StoredFieldsState;
import io.github.mfuerstenau.leia.client.values.IndexFormat;
import io.github.mfuerstenau.leia.protocol.document.StoredField;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexCommitStats;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.SkippedIndex;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.terms.TopTerm;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The overview screen: what {@code getIndexStats} reports about the open index, with a scrollable
 * table of its fields, and the term counts and top terms of the fields that were scanned.
 */
public final class Overview {

    /** Rows that PageUp and PageDown move. */
    static final int PAGE = 10;

    /** How many top terms a scan asks for at first, as in Luke. */
    public static final int DEFAULT_TOP_TERMS = OverviewModel.DEFAULT_TOP_TERMS;

    /** From this width on, the terms panel is next to the fields instead of below them. */
    static final int SIDE_BY_SIDE_WIDTH = 130;

    /** The width of the terms panel next to the fields. */
    static final int TERMS_PANEL_WIDTH = 46;

    /** The index panel shows at most this many index directories, and as many skipped ones. */
    static final int SUMMARY_INDEXES = 8;

    /** Why an index directory was skipped takes at most this many lines. */
    static final int SKIPPED_LINES = 3;

    /**
     * A skipped index directory's reason wraps under its start if this many columns are left there,
     * and at the panel's left edge otherwise.
     */
    static final int SKIPPED_MIN_WIDTH = 30;

    private record Column(String title, boolean rightAligned) {}

    private static final List<Column> COLUMNS = List.of(
            new Column("#", true),
            new Column("Name", false),
            new Column("Postings", false),
            new Column("Flags", false),
            new Column("Doc values", false),
            new Column("Points", false),
            new Column("Vector", false),
            new Column("Terms", true),
            new Column("%", true),
            new Column("Docs", true),
            new Column("Σ doc freq", true),
            new Column("Σ term freq", true),
            // Live documents with a stored value in the field, once the stored fields are scanned (ADR 0113).
            new Column("Stored", true));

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

    private final OverviewModel model;

    /** The text of every row's cells in table order, formatted again when the model changes. */
    private List<String[]> fieldRows = List.of();

    /** The widest cell of each column, header included. */
    private int[] columnWidths = new int[COLUMNS.size()];

    /** The model's changes that the rows were formatted at. */
    private long formattedAt = -1;

    private final TableState fields = new TableState();
    private final TableState topTerms = new TableState();
    private Focus focus = Focus.FIELDS;

    /** The overview that {@code model} holds the state of. */
    public Overview(OverviewModel model) {
        this.model = model;
    }

    /** The overview of an index with these statistics and no skipped index directories, with scan ids of its own. */
    public Overview(GetIndexStatsResult stats, int topN) {
        this(new OverviewModel(stats, List.of(), topN, new AtomicLong(1)::getAndIncrement));
    }

    /** The state of the overview, its scans among it. */
    public OverviewModel model() {
        return model;
    }

    /** The statistics shown. */
    public GetIndexStatsResult stats() {
        return model.stats();
    }

    /**
     * The overview of the reopened index (ADR 0019): sorted as before, with the same field selected
     * if it is still there. The scans are not kept; their counts are stale.
     */
    public Overview reopened(GetIndexStatsResult stats) {
        return new Overview(model.reopened(stats));
    }

    /** The column whose header shows the sort. */
    private static int column(SortKey key) {
        return switch (key) {
            case NUMBER -> NUMBER_COLUMN;
            case NAME -> NAME_COLUMN;
            case TERMS -> TERMS_COLUMN;
            case STORED -> STORED_COLUMN;
        };
    }

    /** Formats the rows' cells again if the model changed. */
    private void formatRows() {
        if (formattedAt == model.changes()) {
            return;
        }
        formattedAt = model.changes();
        Long total = model.totalTerms();
        fieldRows = model.order().stream()
                .map(index -> {
                    IndexField field = model.fields().get(index);
                    return fieldCells(field, model.scan(field.name()).orElse(null), total, storedCell(field));
                })
                .toList();
        columnWidths = new int[COLUMNS.size()];
        for (int column = 0; column < COLUMNS.size(); column++) {
            // Room for the sort marker, so that the columns don't move when the sort changes.
            int finalColumn = column;
            boolean sortable = List.of(SortKey.values()).stream().anyMatch(key -> column(key) == finalColumn);
            int width = CharWidth.of(COLUMNS.get(column).title()) + (sortable ? SORT_MARKER_WIDTH : 0);
            for (String[] row : fieldRows) {
                width = Math.max(width, CharWidth.of(row[column]));
            }
            columnWidths[column] = width;
        }
    }

    /** The Stored cell of {@code field}: {@code ?} before the scan, {@code -} if it stores no value. */
    private String storedCell(IndexField field) {
        return switch (model.storedFields()) {
            case null -> "?";
            case StoredFieldsState.Running _ -> "…";
            case StoredFieldsState.Failed _ -> "failed";
            case StoredFieldsState.Done _ -> {
                StoredField found = model.stored(field.name());
                yield found == null ? "-" : Integer.toString(found.liveDocs());
            }
        };
    }

    /** Whether the stored fields are being scanned. */
    public boolean scanningStoredFields() {
        return model.storedFields() instanceof StoredFieldsState.Running;
    }

    /** The fields of the index, by field number. */
    public List<IndexField> fields() {
        return model.fields();
    }

    /** The field under the selection. */
    public Optional<IndexField> selectedField() {
        return model.selectedField();
    }

    /** The field and the top term under the selection, while the top terms have the focus. */
    public Optional<OverviewModel.FieldTerm> selectedTopTerm() {
        return focus == Focus.TERMS ? model.selectedTopTerm() : Optional.empty();
    }

    /** The fields that {@linkplain OverviewModel#needsScan need a scan}, in field order. */
    public List<String> fieldsToScan() {
        return model.fieldsToScan();
    }

    /**
     * Moves the selection in the focused table, switches the focus with Tab or Shift+Tab, cycles the sort column
     * with {@code s} and flips its direction with {@code S}. Returns whether the key was used.
     */
    public boolean handleKey(KeyEvent key) {
        // Two panels: Tab and Shift+Tab both switch.
        if (key.code() == KeyCode.TAB) {
            focus = focus == Focus.FIELDS ? Focus.TERMS : Focus.FIELDS;
            return true;
        }
        if (key.isChar('s')) {
            model.nextSort();
            return true;
        }
        if (key.isChar('S')) {
            model.flipSort();
            return true;
        }
        boolean terms = focus == Focus.TERMS && model.topTermRows() > 0;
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
                        return false;
                    }
                }
            }
            default -> {
                return false;
            }
        }
        if (terms) {
            int current =
                    model.scan(model.selectedField().orElseThrow().name()).orElse(null) instanceof FieldScan.Done done
                            ? done.selected()
                            : 0;
            model.selectTopTerm(moved(current, moved));
        } else {
            model.selectRow(moved(Math.max(model.selectedRow(), 0), moved));
        }
        return true;
    }

    /** {@code current} moved by {@code by}, without overflowing; the model keeps it within the rows. */
    private static int moved(int current, int by) {
        return Math.clamp((long) current + by, Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    public void render(Frame frame, Rect area) {
        // Inside the block's left and right border.
        int innerWidth = Math.max(area.width() - 2, 0);
        formatRows();
        List<Line> summary = summaryLines(model.stats(), model.skipped(), innerWidth);
        int rows = summary.size();
        List<Rect> parts = Layout.vertical()
                // The lines plus the block's top and bottom border.
                .constraints(Constraint.length(rows + 2), Constraint.fill())
                .split(area);
        Rect top = parts.get(0);
        Rect bottom = parts.get(1);
        Block block = panel(" Index ", false);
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
            if (i == column(model.sort())) {
                Line title = Panels.sortedTitle(column.title(), model.descending());
                header.add(column.rightAligned() ? right(title, columnWidths[i]) : Cell.from(title));
            } else {
                header.add(cell(column, column.title(), columnWidths[i]));
            }
        }
        List<Row> rows = fieldRows.stream()
                .map(texts -> {
                    List<Cell> cells = new ArrayList<>();
                    for (int i = 0; i < shown; i++) {
                        cells.add(cell(COLUMNS.get(i), texts[i], columnWidths[i]));
                    }
                    return Row.from(cells);
                })
                .toList();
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
        if (model.selectedRow() < 0) {
            fields.clearSelection();
        } else {
            fields.select(model.selectedRow());
        }
        frame.renderStatefulWidget(table, area, fields);
    }

    /** The number of fields, and the total number of terms once every field with postings has been scanned. */
    private String fieldsTitle() {
        int count = model.fields().size();
        Long total = model.totalTerms();
        String counts = total != null ? count + ", " + total + " terms" : Integer.toString(count);
        String scanned = switch (model.storedFields()) {
            case null -> "";
            case StoredFieldsState.Running running ->
                ", stored fields " + running.docsScanned() + "/" + model.stats().maxDoc() + " docs…";
            case StoredFieldsState.Done done -> ", " + done.fields().fields().size() + " stored";
            case StoredFieldsState.Failed _ -> ", stored fields failed";
        };
        return " Fields (" + counts + scanned + ") ";
    }

    private void renderTerms(Frame frame, Rect area) {
        boolean focused = focus == Focus.TERMS;
        Optional<IndexField> field = model.selectedField();
        int topN = model.topN();
        if (field.isEmpty()) {
            frame.renderWidget(panel(" Terms ", focused), area);
            return;
        }
        String name = field.get().name();
        boolean hasPostings = IndexFormat.hasPostings(field.get());
        String title = " Terms: " + name + " ";
        List<Line> message;
        switch (model.scan(name).orElse(null)) {
            case FieldScan.Done done -> {
                List<TopTerm> all = done.terms().topTerms();
                List<TopTerm> topTerms = all.subList(0, Math.min(all.size(), topN));
                title = " " + name + ": " + done.terms().uniqueTerms() + " terms, top " + topTerms.size() + " ";
                if (!FieldScan.hasTopTerms(done.terms(), done.topN(), topN)) {
                    title += "(⏎ top " + topN + ") ";
                }
                if (!topTerms.isEmpty()) {
                    Table table = topTermsTable(topTerms)
                            .highlightStyle(highlight(focused))
                            .block(panel(title, focused))
                            .build();
                    this.topTerms.select(Math.min(done.selected(), topTerms.size() - 1));
                    frame.renderStatefulWidget(table, area, this.topTerms);
                    return;
                }
                message = List.of(Line.from("The field has no terms."));
            }
            case FieldScan.Running running ->
                message = List.of(
                        Line.from("Scanning… " + running.termsScanned() + " terms so far."), Line.from("Esc cancels."));
            case FieldScan.Queued _ ->
                message = List.of(Line.from("Queued after the running scan."), Line.from("Esc cancels."));
            case FieldScan.Failed failed ->
                message = List.of(Line.from("The scan failed: " + failed.error()), Line.from("Enter tries again."));
            case null ->
                message = hasPostings
                        ? List.of(
                                Line.from("Enter counts the terms and finds the top " + topN + "."),
                                Line.from("a does so for every field."))
                        : List.of(Line.from("No postings: the field is not indexed."));
        }
        frame.renderWidget(Panels.wrapped(message, panel(title, focused), area), area);
    }

    private static Table.Builder topTermsTable(List<TopTerm> topTerms) {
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
        String[] titles = {"#", "Docs", "Freq", "Term"};
        int[] widths = new int[3];
        for (int column = 0; column < 3; column++) {
            widths[column] = titles[column].length();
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
    static List<Line> summaryLines(GetIndexStatsResult stats, List<SkippedIndex> skipped, int width) {
        int deleted = stats.maxDoc() - stats.numDocs();
        String merged = stats.segmentCount() == 1 ? " (fully merged)" : "";
        String documents = stats.numDocs() + " live, " + deleted + " deleted, " + stats.maxDoc() + " max";
        List<Line> lines = new ArrayList<>();
        lines.add(labelLine("Path", stats.path()));
        lines.add(labelLine("Directory", stats.directoryImpl()));
        List<IndexCommitStats> indexes = stats.indexes();
        if (indexes.size() == 1 && skipped.isEmpty()) {
            IndexCommitStats index = indexes.getFirst();
            lines.add(labelLine(
                    "Commit",
                    index.segmentsFile() + " (generation " + index.generation() + ", version " + index.version()
                            + ")"));
            lines.add(labelLine("Segments", stats.segmentCount() + merged));
            lines.add(labelLine("Documents", documents));
            lines.add(labelLine("Lucene", lucene(index)));
            lines.add(labelLine("User data", userData(index.userData())));
        } else {
            String count = skipped.isEmpty()
                    ? Integer.toString(indexes.size())
                    : indexes.size() + " (" + skipped.size() + " skipped)";
            lines.add(labelLine("Indexes", count));
            lines.add(labelLine("Segments", stats.segmentCount() + merged));
            lines.add(labelLine("Documents", documents));
        }
        if (indexes.size() > 1 || !skipped.isEmpty()) {
            lines.addAll(indexLines(stats, skipped, width));
        }
        return lines;
    }

    /**
     * One line per index directory, below the opened path, then each skipped one with why, wrapped to
     * {@code panelWidth}.
     */
    private static List<Line> indexLines(GetIndexStatsResult stats, List<SkippedIndex> skipped, int panelWidth) {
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
            lines.add(Line.from("  " + pad(names.get(i), width) + "  " + index.segmentsFile() + "  " + index.numDocs()
                    + " live, " + index.maxDoc() + " max  " + lucene(index)));
        }
        if (indexes.size() > SUMMARY_INDEXES) {
            lines.add(Line.from("  … and " + (indexes.size() - SUMMARY_INDEXES) + " more"));
        }
        Style error = Palette.current().error();
        for (int i = 0; i < Math.min(skipped.size(), SUMMARY_INDEXES); i++) {
            String prefix = "  " + pad(names.get(indexes.size() + i), width) + "  skipped: ";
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
            lines.add(Line.styled("  … and " + (skipped.size() - SUMMARY_INDEXES) + " more skipped", error));
        }
        return lines;
    }

    /** {@code text} padded with spaces to {@code width} characters. */
    private static String pad(String text, int width) {
        return text + " ".repeat(Math.max(width - text.codePointCount(0, text.length()), 0));
    }

    private static String lucene(IndexCommitStats index) {
        String lucene =
                "created by " + index.createdVersionMajor() + ", commit written by " + index.commitLuceneVersion();
        return index.minSegmentLuceneVersion()
                .map(oldest -> lucene + ", oldest segment by " + oldest)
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

    private static Cell cell(Column column, String text, int width) {
        return column.rightAligned() ? right(text, width) : Cell.from(text);
    }

    /** The cells of a field's row. {@code totalTerms} is the number of terms of all fields, once known. */
    private static String[] fieldCells(
            IndexField field, @Nullable FieldScan scan, @Nullable Long totalTerms, String stored) {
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
            terms = switch (scan) {
                case null -> "?";
                case FieldScan.Queued _ -> "queued";
                case FieldScan.Running running -> running.termsScanned() + "…";
                case FieldScan.Done done -> Long.toString(done.terms().uniqueTerms());
                case FieldScan.Failed _ -> "failed";
            };
            // The share of all terms, as Luke shows it.
            if (totalTerms == null) {
                share = "?";
            } else if (scan instanceof FieldScan.Done done && totalTerms > 0) {
                share = String.format(Locale.ROOT, "%.2f", (double) done.terms().uniqueTerms() / totalTerms * 100.0);
            } else {
                share = "0.00";
            }
        }
        return new String[] {
            Integer.toString(field.number()),
            field.name(),
            IndexFormat.postings(field.indexOptions()),
            IndexFormat.flags(field),
            IndexFormat.docValues(field.docValuesType()),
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
