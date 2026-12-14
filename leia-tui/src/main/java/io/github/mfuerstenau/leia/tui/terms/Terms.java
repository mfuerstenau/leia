package io.github.mfuerstenau.leia.tui.terms;

import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.DO;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.FIND;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.MOVE;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.SHOW;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.highlight;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.panel;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.right;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.tailRow;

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
import io.github.mfuerstenau.leia.client.documents.NumberFormat;
import io.github.mfuerstenau.leia.client.terms.TermHit;
import io.github.mfuerstenau.leia.client.terms.TermsViews;
import io.github.mfuerstenau.leia.client.values.PointFormat;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.terms.KnnGraphRow;
import io.github.mfuerstenau.leia.protocol.app.terms.PointTreeRow;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsColumn;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocValueList;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocValueNumber;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocValueSearch;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocValues;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocValuesComparison;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocValuesStats;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocument;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsFieldRow;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsKnnGraph;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsPointLeaf;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsPointTree;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsPostingList;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsTermList;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueCount;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueEntry;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesComparison;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesStats;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphNodeResult;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphResult;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphLevel;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphNeighbour;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphNode;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphSegment;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphShape;
import io.github.mfuerstenau.leia.protocol.points.GetPointTreeResult;
import io.github.mfuerstenau.leia.protocol.points.LeafPoint;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.terms.Posting;
import io.github.mfuerstenau.leia.protocol.terms.PostingsFilter;
import io.github.mfuerstenau.leia.protocol.terms.TermEntry;
import io.github.mfuerstenau.leia.tui.points.PointFormats;
import io.github.mfuerstenau.leia.tui.prompt.LineInput;
import io.github.mfuerstenau.leia.tui.text.Structures;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.GoMenu;
import io.github.mfuerstenau.leia.tui.widgets.Jump;
import io.github.mfuerstenau.leia.tui.widgets.Keys;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import io.github.mfuerstenau.leia.tui.widgets.Selection;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.LongStream;
import org.jspecify.annotations.Nullable;

/**
 * The terms screen: the fields with postings, the terms of the selected field and the postings of
 * the selected term, side by side (ADR 0007). Terms and postings come in pages, and the next page is
 * fetched once the selection reaches the last row. Enter on a posting shows its document on the
 * documents screen. With a filter on the documents screen, the postings in it are marked, or {@code
 * b} shows only those (ADR 0032). A field with points has a row of its own, which shows its BKD
 * tree instead: a row per segment and, below an expanded one, its cells, fetched a level at a time,
 * with the points of a leaf on the right (ADR 0041). So has a field with KNN vectors, for its HNSW
 * graphs: a row per segment, its entry node and levels, each level's nodes, and on the right the
 * neighbours of a node, from which Enter walks on and {@code <} goes back (ADR 0085).
 *
 * <p>What it shows is the {@link TermsView} of the terms screen's session in leia-client (ADR 0140,
 * ADR 0141), each long list a window around its selection; this class draws it and turns the keys
 * into {@link Input}s, the session's operations and the jumps to other screens. The app holds the
 * keys while an operation waits for its answer, or while the selected row's tree or graphs are being
 * fetched past the fields column, so that a quick ↓, → and Enter still opens the first segment.
 */
public final class Terms {

    /** The words of the app, in its language. */
    private final Words words;

    /** How many rows of a list the session's views carry on either side of its selection: more than a terminal shows. */
    public static final int WINDOW = 200;

    /** The fields column is at most this wide, borders included. */
    private static final int FIELDS_MAX_WIDTH = 32;

    /** Wide enough for the title of the postings in a filter (ADR 0032). */
    private static final int POSTINGS_WIDTH = 34;

    /** Wide enough for the count of doc values and their comparison with the terms (ADR 0167). */
    private static final int DOC_VALUES_WIDTH = 38;

    /** The lines of the comparison's summary and of each side's first values. */
    private static final int WRAPPED_LINES = 3;

    /** Wide enough for a neighbour of a graph of any size (ADR 0085). */
    private static final int NEIGHBOURS_WIDTH = 42;

    /** The neighbours' columns but the ordinal and the document, with their spacing and the borders. */
    private static final int NEIGHBOURS_FIXED_WIDTH = 23;

    private static final int COLUMN_SPACING = 2;

    /** How many lists' scrolls are kept. */
    private static final int SCROLLS = 256;

    /** What a key asks of the terms screen's session or of the app. */
    public sealed interface Input {

        /** Selects row {@code row} of {@code column}, among all of its rows. */
        record SelectRow(TermsColumn column, int row) implements Input {}

        /** Moves the focus to {@code column}. */
        record Focus(TermsColumn column) implements Input {}

        /** Enter: moves right, or opens the selected row of the focused column. */
        record Open() implements Input {}

        /** Walks back on the graphs. */
        record WalkBack() implements Input {}

        /** Shows the selected field's terms from {@code text} on, as the seek prompt changes. */
        record Seek(String text) implements Input {}

        /** Shows only the postings in the filter, or all of them. */
        record Filter(boolean onlyFiltered) implements Input {}

        /** Asks where to export the terms of {@code field} to (ADR 0022). */
        record Export(String field) implements Input {}

        /** Shows {@code document} on the documents screen; {@code hit} is the posting that points at it, if one does. */
        record Document(TermsDocument document, @Nullable TermHit hit) implements Input {}

        /** Searches the documents with the term (ADR 0052). */
        record Search(String field, BytesValue term) implements Input {}

        /** Searches the documents with the doc value (ADR 0167). */
        record SearchDocValue(TermsDocValueSearch search) implements Input {}

        /** Counts the selected row's doc values (ADR 0167). */
        record CountDocValues() implements Input {}

        /** Compares the selected row's sorted doc values with its terms (ADR 0167). */
        record CompareDocValues() implements Input {}

        /** Shows the doc values rows' numbers in {@code number}'s format. */
        record DocValuesNumberFormat(DocValuesNumber number) implements Input {}

        /** A key that the index lacks a feature for (ADR 0044); {@code what} names it. */
        record Unsupported(String what) implements Input {}

        /** A key that changed only what the screen draws itself. */
        record Consumed() implements Input {}
    }

    /** What the index can do (ADR 0044). */
    private Set<Feature> features;

    /** The session's view shown; null before the session started. */
    private @Nullable TermsView view;

    private final TableState fieldTable = new TableState();

    /**
     * The scroll of each list the views showed, as the first row shown among all of the list's rows,
     * by the list's kind and id (ADR 0141): a list the session replaces starts at the top, and one a
     * mark brings back is where it was.
     */
    private final Map<String, Integer> scrolls = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Integer> eldest) {
            return size() > SCROLLS;
        }
    };

    /** The text typed into the seek prompt while it is open; null otherwise. */
    private @Nullable LineInput seek;

    /** What a key that doesn't work on the shown field said; until the next key. */
    private @Nullable String note;

    /** The session's note that was shown when the screen was left, which isn't shown again. */
    private @Nullable String hiddenNote;

    /** The format each point field is shown in, shared with the documents screen. */
    private PointFormats pointFormats = new PointFormats();

    /** Offers only the keys that {@code features} allow (ADR 0044). */
    public Terms(Words words, Set<Feature> features) {
        this.words = words;
        this.features = Set.copyOf(features);
    }

    /** Offers only the keys that {@code features} allow from now on, as after a reopen (ADR 0060). */
    public Terms withFeatures(Set<Feature> features) {
        this.features = Set.copyOf(features);
        return this;
    }

    /** Shows points in {@code formats}, which the documents screen shares. */
    public Terms withPointFormats(PointFormats formats) {
        this.pointFormats = formats;
        return this;
    }

    /** The session's view shown; null before the session started. */
    public @Nullable TermsView view() {
        return view;
    }

    /** The session's id; 0 before it started. */
    public long session() {
        return view == null ? 0 : view.session();
    }

    /**
     * Shows {@code shown}, unless it is of another session or not newer than the one shown.
     *
     * @return whether it is shown
     */
    public boolean show(TermsView shown) {
        if (view != null && (shown.session() != view.session() || shown.version() <= view.version())) {
            return false;
        }
        view = shown;
        if (shown.note().isEmpty()) {
            hiddenNote = null;
        }
        if (!canSeek()) {
            // A row without terms has nothing to seek in.
            seek = null;
        }
        return true;
    }

    /** Whether keys past the fields column wait: for the session to start, or the selected row's tree or graphs. */
    public boolean waiting() {
        return view == null || view.waiting();
    }

    /** Whether a fetch is under way. */
    public boolean loading() {
        return view != null && view.loading();
    }

    /** Whether the selected field's HNSW graphs are shown rather than its terms (ADR 0085). */
    public boolean showsGraph() {
        return selectedKind() == TermsRowKind.GRAPH;
    }

    /** Whether the selected field's BKD tree is shown rather than its terms. */
    public boolean showsPoints() {
        return selectedKind() == TermsRowKind.POINTS;
    }

    /** Whether the selected field's doc values are shown rather than its terms (ADR 0167). */
    public boolean showsDocValues() {
        return selectedKind() == TermsRowKind.DOC_VALUES;
    }

    /** Whether a count of doc values or their comparison with the terms runs for the selected row, which Esc stops. */
    public boolean docValuesRunning() {
        return view != null
                && view.docValues()
                        .filter(values -> values.stats()
                                        .filter(TermsDocValuesStats::running)
                                        .isPresent()
                                || values.comparison()
                                        .filter(TermsDocValuesComparison::running)
                                        .isPresent())
                        .isPresent();
    }

    private @Nullable TermsRowKind selectedKind() {
        return view == null
                ? null
                : TermsViews.selectedRow(view).map(TermsFieldRow::kind).orElse(null);
    }

    private Optional<IndexField> selectedField() {
        return view == null ? Optional.empty() : TermsViews.selectedRow(view).map(TermsFieldRow::field);
    }

    private TermsColumn focus() {
        return view == null ? TermsColumn.FIELDS : view.focus();
    }

    private boolean canSeek() {
        return view != null && view.canSeek();
    }

    private boolean filtered() {
        return view != null && view.filter().isPresent();
    }

    /** The screen is left: its notes end with it. */
    public void leave() {
        note = null;
        hiddenNote = view == null ? null : words.text(view.note()).orElse(null);
    }

    /** Whether the seek prompt takes the keys, Esc included. */
    public boolean prompting() {
        return seek != null;
    }

    /** Closes the seek prompt, as a jump onto the screen does. */
    public void closePrompt() {
        seek = null;
    }

    /**
     * Moves the selection in the focused column, switches columns with ←/→ and Tab, seeks with
     * {@code /}, with Enter goes one column to the right or shows the selected posting's document,
     * with {@code E} exports the selected field's terms, and with {@code b} switches between all postings and
     * those in the filter, if there is one. On a point field's tree, Enter expands or
     * collapses a cell, or shows a leaf's points, and on a point shows its document; {@code t}
     * cycles the format the points are shown in. On a vector field's graphs, Enter expands or
     * collapses a segment or level, shows a node's neighbours, and on a neighbour walks on to it;
     * {@code <} walks back (ADR 0085). The jumps to other screens are {@link #jump}'s (ADR 0120).
     */
    public Optional<Input> handleKey(KeyEvent key) {
        if (seek != null) {
            return seekKey(key);
        }
        note = null;
        if (view == null) {
            return Optional.empty();
        }
        Optional<String> unsupported = unsupported(key);
        if (unsupported.isPresent()) {
            return unsupported.map(Input.Unsupported::new);
        }
        Optional<IndexField> field = selectedField();
        if (showsDocValues()) {
            Optional<Input> input = docValuesKey(key);
            if (input.isPresent()) {
                return input;
            }
        } else if (showsGraph() || showsPoints()) {
            if (key.isChar('t') && showsPoints()) {
                pointFormats.cycle(field.orElseThrow());
                return Optional.of(new Input.Consumed());
            }
            if (key.isChar('/') || key.isChar('E')) {
                note = termsOnly(key);
                return Optional.of(new Input.Consumed());
            }
            if (key.isChar('<') && showsGraph()) {
                return Optional.of(new Input.WalkBack());
            }
        } else {
            if (key.isChar('E')) {
                return view.exportField().map(Input.Export::new);
            }
            if (key.isChar('b') && filtered()) {
                return Optional.of(new Input.Filter(!view.onlyFiltered()));
            }
            if (key.isChar('/') && canSeek()) {
                seek = new LineInput("");
                return Optional.of(new Input.Focus(TermsColumn.TERMS));
            }
        }
        if (key.code() == KeyCode.ENTER) {
            return enter();
        }
        Optional<Input> focus = moveFocus(key);
        if (focus.isPresent()) {
            return focus;
        }
        return moveSelection(key);
    }

    /**
     * What a key does on a doc values row (ADR 0167): {@code s} counts, {@code =} compares with the
     * terms, {@code t} cycles the numbers' format, {@code /} seeks a sorted field's values, and Enter
     * on a value searches its documents.
     */
    private Optional<Input> docValuesKey(KeyEvent key) {
        TermsView shown = Objects.requireNonNull(view);
        TermsDocValues values = shown.docValues().orElse(null);
        DocValuesType type = selectedField().map(IndexField::docValuesType).orElse(DocValuesType.NONE);
        if (key.isChar('s')) {
            return Optional.of(new Input.CountDocValues());
        }
        if (key.isChar('=')) {
            if (values == null || !values.canCompare()) {
                note = words.t("tui-terms-dv-only-sorted", Arg.text("key", "="));
                return Optional.of(new Input.Consumed());
            }
            return Optional.of(new Input.CompareDocValues());
        }
        if (key.isChar('t')) {
            if (type != DocValuesType.NUMERIC && type != DocValuesType.SORTED_NUMERIC) {
                note = words.t("tui-terms-dv-only-numbers", Arg.text("key", "t"));
                return Optional.of(new Input.Consumed());
            }
            DocValuesNumber number = values == null ? DocValuesNumber.LONG : values.number();
            return Optional.of(new Input.DocValuesNumberFormat(
                    NumberFormat.of(number).next().docValuesNumber()));
        }
        if (key.isChar('/')) {
            if (!canSeek()) {
                note = words.t("tui-terms-dv-only-sorted", Arg.text("key", "/"));
                return Optional.of(new Input.Consumed());
            }
            seek = new LineInput("");
            return Optional.of(new Input.Focus(TermsColumn.TERMS));
        }
        if (key.isChar('E')) {
            note = termsOnly(key);
            return Optional.of(new Input.Consumed());
        }
        if (key.code() == KeyCode.ENTER && shown.focus() == TermsColumn.TERMS) {
            return searchDocValue();
        }
        return Optional.empty();
    }

    /** The selected doc value's search, if the index searches doc values. */
    private Optional<Input> searchDocValue() {
        if (!features.contains(Feature.DOC_VALUES_SEARCH)) {
            return Optional.of(new Input.Unsupported(words.t("tui-feature-search-doc-values")));
        }
        return Objects.requireNonNull(view)
                .docValues()
                .flatMap(TermsDocValues::search)
                .<Input>map(Input.SearchDocValue::new)
                .or(() -> Optional.of(new Input.Consumed()));
    }

    /** Enter, as the view says it works on the focused column. */
    private Optional<Input> enter() {
        TermsView shown = Objects.requireNonNull(view);
        return switch (shown.open()) {
            case NONE -> Optional.of(new Input.Consumed());
            case FOCUS_RIGHT, OPEN -> Optional.of(new Input.Open());
            case DOCUMENT -> document();
        };
    }

    /** The document the focused selection points at, to show on the documents screen. */
    private Optional<Input> document() {
        TermsView shown = Objects.requireNonNull(view);
        return shown.document()
                .map(document ->
                        new Input.Document(document, TermsViews.hit(shown).orElse(null)));
    }

    /** Moves the focus to the column right or left of it, if {@code key} does; Tab wraps around. */
    private Optional<Input> moveFocus(KeyEvent key) {
        KeyCode code = key.code();
        boolean tab = code == KeyCode.TAB && !key.hasShift();
        boolean backTab = code == KeyCode.TAB && key.hasShift();
        TermsColumn focus = focus();
        if (code == KeyCode.RIGHT || key.isChar('l') || tab) {
            TermsColumn right = switch (focus) {
                case FIELDS -> TermsColumn.TERMS;
                case TERMS -> TermsColumn.POSTINGS;
                case POSTINGS -> tab ? TermsColumn.FIELDS : TermsColumn.POSTINGS;
            };
            return Optional.of(right == focus ? new Input.Consumed() : new Input.Focus(right));
        }
        if (code == KeyCode.LEFT || key.isChar('h') || backTab) {
            TermsColumn left = switch (focus) {
                case FIELDS -> backTab ? TermsColumn.POSTINGS : TermsColumn.FIELDS;
                case TERMS -> TermsColumn.FIELDS;
                case POSTINGS -> TermsColumn.TERMS;
            };
            return Optional.of(left == focus ? new Input.Consumed() : new Input.Focus(left));
        }
        return Optional.empty();
    }

    /** What {@code key} is called if the index lacks a feature it needs (ADR 0044); empty otherwise. */
    private Optional<String> unsupported(KeyEvent key) {
        return need(key, showsPoints(), showsGraph())
                .filter(need -> !features.contains(need.feature()))
                .map(Need::what);
    }

    /** A feature that a key needs, and what the key is called. */
    private record Need(Feature feature, String what) {}

    private Optional<Need> need(KeyEvent key, boolean points, boolean graph) {
        TermsColumn focus = focus();
        if (graph && ((key.code() == KeyCode.ENTER && focus != TermsColumn.FIELDS) || key.isChar('<'))) {
            return Optional.of(new Need(Feature.KNN_GRAPH, words.t("common-hnsw-graph")));
        }
        if (key.code() == KeyCode.ENTER && focus == TermsColumn.POSTINGS) {
            return Optional.of(new Need(Feature.DOCUMENTS, words.t("tui-feature-open-doc")));
        }
        if (key.isChar('t') && points) {
            return Optional.of(new Need(Feature.POINTS, words.t("common-column-points")));
        }
        if (key.isChar('E') && !points && !graph) {
            return Optional.of(new Need(Feature.EXPORT_TERMS, words.t("tui-feature-export")));
        }
        if (key.isChar('b') && filtered()) {
            return Optional.of(new Need(Feature.FILTER, words.t("common-feature-filter")));
        }
        return Optional.empty();
    }

    /** Whether the index can search a term (ADR 0058). */
    private boolean searchesTerms() {
        return features.contains(Feature.TERM_SEARCH);
    }

    /** The screen's keys while the seek prompt is closed (ADR 0120): those the index has the features for (ADR 0044). */
    public Keys keys() {
        Keys.Builder keys = Keys.builder(words).key(MOVE, "←→", "tui-key-column");
        if (showsDocValues()) {
            boolean sorted = view != null
                    && view.docValues().filter(TermsDocValues::canCompare).isPresent();
            DocValuesType type = selectedField().map(IndexField::docValuesType).orElse(DocValuesType.NONE);
            return keys.keyIf(sorted, FIND, "/", "tui-key-seek")
                    .keyIf(sorted && features.contains(Feature.DOC_VALUES_SEARCH), SHOW, "⏎", "tui-key-search-value")
                    .key(DO, "s", "tui-key-count")
                    .keyIf(sorted, DO, "=", "tui-key-compare-terms")
                    .keyIf(
                            type == DocValuesType.NUMERIC || type == DocValuesType.SORTED_NUMERIC,
                            SHOW,
                            "t",
                            "tui-key-number-format")
                    .build();
        }
        if (showsGraph()) {
            if (features.contains(Feature.KNN_GRAPH)) {
                keys.key(SHOW, "⏎", "tui-key-expand-neighbours-walk-on").key(MOVE, "<", "tui-key-walk-back");
            }
            return keys.build();
        }
        if (showsPoints()) {
            return keys.key(SHOW, "⏎", "tui-key-expand-points-open-doc")
                    .keyIf(features.contains(Feature.POINTS), SHOW, "t", "tui-key-point-format")
                    .build();
        }
        return keys.key(FIND, "/", "tui-key-seek")
                .keyIf(features.contains(Feature.DOCUMENTS), SHOW, "⏎", "tui-key-open-doc")
                .keyIf(
                        filtered(),
                        SHOW,
                        "b",
                        view != null && view.onlyFiltered() ? "tui-key-all-postings" : "tui-key-filter-only")
                .keyIf(features.contains(Feature.EXPORT_TERMS), DO, "E", "tui-key-export")
                .build();
    }

    /**
     * The jumps of the {@code g} menu that the index and the selection allow (ADR 0120): the term to
     * the search screen, and a posting's or a graph node's document to the documents screen.
     */
    public List<GoMenu.Target> jumps() {
        List<GoMenu.Target> jumps = new ArrayList<>();
        if (view == null) {
            return jumps;
        }
        if (showsGraph()) {
            if (features.contains(Feature.DOCUMENTS)
                    && features.contains(Feature.KNN_GRAPH)
                    && view.document().isPresent()) {
                jumps.add(new GoMenu.Target(Jump.DOCUMENT, words.t("tui-terms-go-node-document")));
            }
            return jumps;
        }
        if (showsPoints()) {
            return jumps;
        }
        if (showsDocValues()) {
            if (features.contains(Feature.DOC_VALUES_SEARCH)) {
                view.docValues()
                        .flatMap(TermsDocValues::search)
                        .ifPresent(search -> jumps.add(new GoMenu.Target(
                                Jump.SEARCH,
                                words.t(
                                        "tui-terms-go-search-value",
                                        Arg.text("field", TextFormat.escapeControl(search.field()))))));
            }
            return jumps;
        }
        if (searchesTerms()) {
            view.search()
                    .ifPresent(term -> jumps.add(new GoMenu.Target(
                            Jump.SEARCH,
                            words.t(
                                    "tui-terms-go-search",
                                    Arg.text("field", TextFormat.escapeControl(term.field()))))));
        }
        if (features.contains(Feature.DOCUMENTS) && view.document().isPresent()) {
            jumps.add(new GoMenu.Target(Jump.DOCUMENT, words.t("tui-terms-go-posting-document")));
        }
        return jumps;
    }

    /** Where {@code g} and {@code jump} go from the selection (ADR 0052, ADR 0120). */
    public Optional<Input> jump(Jump jump) {
        if (view == null) {
            return Optional.empty();
        }
        note = null;
        boolean points = showsPoints();
        boolean graph = showsGraph();
        return switch (jump) {
            case SEARCH -> {
                if (showsDocValues()) {
                    yield searchDocValue();
                }
                if (points || graph) {
                    note = words.t("tui-terms-only-search", Arg.text("key", "g s"));
                    yield Optional.of(new Input.Consumed());
                }
                // A runtime has term queries without the rest of search (ADR 0058).
                if (!searchesTerms()) {
                    yield Optional.of(new Input.Unsupported(words.t("tui-feature-search-term")));
                }
                yield view.search().map(term -> new Input.Search(term.field(), term.term()));
            }
            case DOCUMENT -> {
                if (!features.contains(Feature.DOCUMENTS)) {
                    yield Optional.of(new Input.Unsupported(words.t("tui-feature-open-doc")));
                }
                if (graph && !features.contains(Feature.KNN_GRAPH)) {
                    yield Optional.of(new Input.Unsupported(words.t("common-hnsw-graph")));
                }
                if (points) {
                    yield Optional.empty();
                }
                yield document();
            }
            default -> Optional.empty();
        };
    }

    private Optional<Input> seekKey(KeyEvent key) {
        LineInput input = Objects.requireNonNull(seek);
        if (key.code() == KeyCode.ENTER || key.code() == KeyCode.ESCAPE) {
            seek = null;
            return Optional.of(new Input.Consumed());
        }
        // Backspace or Ctrl+U on an empty text starts from the first term again.
        boolean clearsEmpty = input.text().isEmpty()
                && (key.code() == KeyCode.BACKSPACE
                        || (key.hasCtrl() && key.code() == KeyCode.CHAR && key.codePoint() == 'u'));
        if (input.handleKey(key, LineInput::wordStart) != LineInput.Edit.CHANGED && !clearsEmpty) {
            return Optional.of(new Input.Consumed());
        }
        return Optional.of(new Input.Seek(input.text()));
    }

    /** Where the selection of a column is, among how many rows. */
    private record Position(int selected, int size) {}

    private Optional<Input> moveSelection(KeyEvent key) {
        TermsView shown = Objects.requireNonNull(view);
        TermsColumn focus = shown.focus();
        Position position = switch (focus) {
            case FIELDS ->
                new Position(shown.selectedRow().orElse(0), shown.rows().size());
            case TERMS -> middlePosition(shown);
            case POSTINGS -> rightPosition(shown);
        };
        OptionalInt row = Selection.moved(position.selected(), position.size(), key);
        if (row.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(
                row.getAsInt() == position.selected()
                        ? new Input.Consumed()
                        : new Input.SelectRow(focus, row.getAsInt()));
    }

    /** The middle column's selection: the graph's rows, the tree's cells or the terms. */
    private Position middlePosition(TermsView shown) {
        if (showsDocValues()) {
            return shown.docValues()
                    .flatMap(TermsDocValues::values)
                    .map(values -> new Position(values.selected(), values.size()))
                    .orElse(new Position(0, 0));
        }
        if (showsGraph()) {
            return shown.graph()
                    .map(graph -> new Position(graph.selected(), graph.size()))
                    .orElse(new Position(0, 0));
        }
        if (showsPoints()) {
            return shown.pointTree()
                    .map(tree -> new Position(tree.selected(), tree.size()))
                    .orElse(new Position(0, 0));
        }
        return shown.terms()
                .map(terms -> new Position(terms.selected(), terms.size()))
                .orElse(new Position(0, 0));
    }

    /** The right column's selection: a node's neighbours, a leaf's points or the postings. */
    private Position rightPosition(TermsView shown) {
        if (showsDocValues()) {
            return new Position(0, 0);
        }
        if (showsGraph()) {
            return shown.graph()
                    .flatMap(graph -> graph.shown()
                            .map(node -> new Position(
                                    graph.neighbour(), neighbours(node).size())))
                    .orElse(new Position(0, 0));
        }
        if (showsPoints()) {
            return shown.pointTree()
                    .flatMap(TermsPointTree::leaf)
                    .map(leaf -> new Position(leaf.selected(), leaf.size()))
                    .orElse(new Position(0, 0));
        }
        return shown.postings()
                .map(postings -> new Position(postings.selected(), postings.size()))
                .orElse(new Position(0, 0));
    }

    /** The neighbours of every level of {@code node}, top level first, as the right column lists them. */
    private static List<KnnGraphNeighbour> neighbours(GetKnnGraphNodeResult node) {
        List<KnnGraphNeighbour> all = new ArrayList<>();
        for (KnnGraphLevel level : node.levels()) {
            all.addAll(level.neighbours());
        }
        return all;
    }

    /** The term {@code terms} start from, as the title shows it. */
    private static String fromText(BytesValue from) {
        return TextFormat.bytesText(from.value(), from.binary());
    }

    public void render(Frame frame, Rect area) {
        TermsView shown = view;
        if (shown == null) {
            frame.renderWidget(panel(fieldsTitle(), true), area);
            return;
        }
        if (shown.rows().isEmpty()) {
            message(frame, area, fieldsTitle(), true, words.t("tui-terms-no-fields"));
            return;
        }
        int nameWidth = shown.rows().stream()
                .map(this::fieldLabel)
                .mapToInt(label -> label.codePointCount(0, label.length()))
                .max()
                .orElse(0);
        List<Rect> columns = Layout.horizontal()
                .constraints(
                        Constraint.length(Math.clamp((long) nameWidth + 4, 12, FIELDS_MAX_WIDTH)),
                        Constraint.fill(),
                        Constraint.length(
                                showsGraph()
                                        ? neighboursWidth(shown)
                                        : showsDocValues() ? DOC_VALUES_WIDTH : POSTINGS_WIDTH))
                .split(area);
        renderFields(frame, columns.get(0), shown);
        if (showsDocValues()) {
            renderDocValues(frame, columns.get(1), shown);
            renderDocValuesStats(frame, columns.get(2), shown);
            return;
        }
        if (showsGraph()) {
            renderGraph(frame, columns.get(1), shown);
            renderNeighbours(frame, columns.get(2), shown);
            return;
        }
        if (showsPoints()) {
            renderPointTree(frame, columns.get(1), shown);
            renderLeaf(frame, columns.get(2), shown);
            return;
        }
        renderTerms(frame, columns.get(1), shown);
        renderPostings(frame, columns.get(2), shown);
    }

    /**
     * A field's name, for its points row with their dimensions and bytes, such as {@code pt 1×8}, for
     * its graph row with its vectors' dimension, such as {@code hnsw 8d}, and for its doc values row
     * {@code dv}, whose type the count's panel shows (ADR 0167).
     */
    private String fieldLabel(TermsFieldRow row) {
        String name = TextFormat.escapeControl(row.field().name());
        return switch (row.kind()) {
            case TERMS -> name;
            case POINTS ->
                name + " "
                        + words.t(
                                "tui-terms-field-points",
                                Arg.text(
                                        "dimensions",
                                        Integer.toString(row.field().pointDimensionCount())),
                                Arg.text("bytes", Integer.toString(row.field().pointNumBytes())));
            case GRAPH ->
                name + " "
                        + words.t(
                                "tui-terms-field-graph",
                                Arg.text(
                                        "dimension",
                                        Integer.toString(row.field().vectorDimension())));
            case DOC_VALUES -> name + " " + words.t("tui-terms-field-doc-values");
        };
    }

    private String fieldsTitle() {
        return " " + words.t("common-column-fields") + " ";
    }

    private void renderFields(Frame frame, Rect area, TermsView shown) {
        boolean focused = shown.focus() == TermsColumn.FIELDS;
        List<Row> rows = shown.rows().stream()
                .map(row -> {
                    if (row.kind() == TermsRowKind.TERMS) {
                        return Row.from(Cell.from(fieldLabel(row)));
                    }
                    String name = TextFormat.escapeControl(row.field().name());
                    return Row.from(Cell.from(Line.from(
                            Span.raw(name),
                            Span.styled(
                                    fieldLabel(row).substring(name.length()),
                                    Palette.current().muted()))));
                })
                .toList();
        fieldTable.select(shown.selectedRow().orElse(0));
        Table table = table(rows, focused)
                .widths(Constraint.fill())
                .block(panel(fieldsTitle(), focused))
                .build();
        frame.renderStatefulWidget(table, area, fieldTable);
    }

    /**
     * Draws {@code table}, a window of a list's rows from {@code offset} on, with row {@code selected}
     * of the window selected, where the list {@code key} was scrolled to last.
     */
    private void renderWindow(Frame frame, Rect area, Table table, String key, int offset, int selected) {
        TableState state = new TableState();
        state.setOffset(Math.max(0, scrolls.getOrDefault(key, 0) - offset));
        state.select(selected);
        frame.renderStatefulWidget(table, area, state);
        scrolls.put(key, state.offset() + offset);
    }

    private void renderTerms(Frame frame, Rect area, TermsView shown) {
        boolean focused = shown.focus() == TermsColumn.TERMS;
        Optional<TermsTermList> list = shown.terms();
        if (list.isEmpty()) {
            frame.renderWidget(panel(" " + words.t("common-place-terms") + " ", focused), area);
            return;
        }
        TermsTermList terms = list.get();
        String field = TextFormat.firstChars(TextFormat.escapeControl(terms.field()), 30);
        BytesValue from = terms.from().orElse(null);
        String error = words.text(terms.error()).orElse(null);
        String title;
        String seeks = words.t("tui-terms-seeks", Arg.text("key", "/"));
        if (seek != null) {
            title = " "
                    + words.t(
                            "tui-terms-from",
                            Arg.text("field", field),
                            Arg.text(
                                    "from",
                                    TextFormat.escapeControl(seek.before()) + "▏"
                                            + TextFormat.escapeControl(seek.after())))
                    + " ";
        } else if (from != null) {
            title = " "
                    + words.t("tui-terms-from", Arg.text("field", field), Arg.text("from", fromText(from)))
                    + " " + seeks + " ";
        } else {
            title = " " + field + " " + seeks + " ";
        }
        if (terms.size() == 0) {
            String text;
            if (error != null) {
                text = words.t("tui-terms-cannot-read", Arg.text("error", error));
            } else if (from != null) {
                text = words.t("tui-terms-none-from");
            } else {
                text = words.t("tui-terms-none");
            }
            message(frame, area, title, focused, text);
            return;
        }
        String docs = words.t("common-column-docs");
        String freq = words.t("common-column-freq");
        int docsWidth = Math.max(
                Selection.numberWidth(terms.entries().stream().mapToLong(TermEntry::docFreq)), CharWidth.of(docs));
        int freqWidth = Math.max(
                Selection.numberWidth(terms.entries().stream().mapToLong(TermEntry::totalTermFreq)),
                CharWidth.of(freq));
        Row header = Row.from(Cell.from(words.t("common-column-term")), right(docs, docsWidth), right(freq, freqWidth))
                .style(Palette.current().heading());
        List<Row> rows = new ArrayList<>();
        for (TermEntry entry : terms.entries()) {
            rows.add(Row.from(
                    Cell.from(TextFormat.bytesText(entry.term(), entry.binary())),
                    right(Integer.toString(entry.docFreq()), docsWidth),
                    right(Long.toString(entry.totalTermFreq()), freqWidth)));
        }
        if (terms.offset() + terms.entries().size() == terms.size()) {
            tailRow(words, terms.more(), error).ifPresent(rows::add);
        }
        // The session's note, such as that another screen's term is in no document (ADR 0164), on the bottom border.
        String note = note();
        Table table = table(rows, focused)
                .widths(Constraint.fill(), Constraint.length(docsWidth), Constraint.length(freqWidth))
                .header(header)
                .block(
                        note == null
                                ? panel(title, focused)
                                : panel(
                                        title,
                                        Line.styled(
                                                " " + Panels.ellipsized(note, Math.max(area.width() - 4, 1)) + " ",
                                                Palette.current().muted()),
                                        focused))
                .build();
        renderWindow(
                frame,
                area,
                table,
                "terms:" + terms.list(), // not words: the scroll's key
                terms.offset(),
                terms.selected() - terms.offset());
    }

    /** A sorted field's values with their segments, or what the row lists instead (ADR 0167). */
    private void renderDocValues(Frame frame, Rect area, TermsView shown) {
        boolean focused = shown.focus() == TermsColumn.TERMS;
        TermsDocValues docValues = shown.docValues().orElse(null);
        String name = TextFormat.firstChars(
                TextFormat.escapeControl(selectedField().map(IndexField::name).orElse("")), 30);
        if (docValues == null || !docValues.canCompare()) {
            docValuesMessage(
                    frame, area, " " + name + " ", focused, words.t("tui-terms-dv-not-sorted", Arg.text("key", "s")));
            return;
        }
        Optional<TermsDocValueList> list = docValues.values();
        if (list.isEmpty()) {
            frame.renderWidget(panel(" " + name + " ", focused), area);
            return;
        }
        TermsDocValueList values = list.get();
        BytesValue from = values.from().orElse(null);
        String error = words.text(values.error()).orElse(null);
        String seeks = words.t("tui-terms-seeks", Arg.text("key", "/"));
        String title;
        if (seek != null) {
            title = " "
                    + words.t(
                            "tui-terms-from",
                            Arg.text("field", name),
                            Arg.text(
                                    "from",
                                    TextFormat.escapeControl(seek.before()) + "▏"
                                            + TextFormat.escapeControl(seek.after())))
                    + " ";
        } else if (from != null) {
            title = " " + words.t("tui-terms-from", Arg.text("field", name), Arg.text("from", fromText(from))) + " "
                    + seeks + " ";
        } else {
            title = " " + name + " " + seeks + " ";
        }
        if (values.size() == 0) {
            String text;
            if (error != null) {
                text = words.t("tui-terms-dv-cannot-read", Arg.text("error", error));
            } else if (from != null) {
                text = words.t("tui-terms-dv-none-from");
            } else {
                text = words.t("tui-terms-dv-none");
            }
            docValuesMessage(frame, area, title, focused, text);
            return;
        }
        String segments = words.t("tui-terms-dv-column-segments");
        int segmentsWidth = Math.max(
                Selection.numberWidth(values.entries().stream().mapToLong(DocValueEntry::segments)),
                CharWidth.of(segments));
        Row header = Row.from(Cell.from(words.t("common-column-value")), right(segments, segmentsWidth))
                .style(Palette.current().heading());
        List<Row> rows = new ArrayList<>();
        for (DocValueEntry entry : values.entries()) {
            rows.add(Row.from(
                    Cell.from(TextFormat.bytesText(
                            entry.value().value(), entry.value().binary())),
                    right(Integer.toString(entry.segments()), segmentsWidth)));
        }
        if (values.offset() + values.entries().size() == values.size()) {
            tailRow(words, values.more(), error).ifPresent(rows::add);
        }
        Table table = table(rows, focused)
                .widths(Constraint.fill(), Constraint.length(segmentsWidth))
                .header(header)
                .block(docValuesPanel(title, area, focused))
                .build();
        renderWindow(
                frame,
                area,
                table,
                "doc-values:" + values.list(), // not words: the scroll's key
                values.offset(),
                values.selected() - values.offset());
    }

    /** The middle column's panel on a doc values row, with a note on its bottom border. */
    private Block docValuesPanel(String title, Rect area, boolean focused) {
        String shown = note();
        return shown == null
                ? panel(title, focused)
                : panel(
                        title,
                        Line.styled(
                                " " + Panels.ellipsized(shown, Math.max(area.width() - 4, 1)) + " ",
                                Palette.current().muted()),
                        focused);
    }

    private void docValuesMessage(Frame frame, Rect area, String title, boolean focused, String text) {
        frame.renderWidget(Panels.wrapped(text, docValuesPanel(title, area, focused), area), area);
    }

    /** The count of the selected row's doc values and their comparison with the terms, once asked for. */
    private void renderDocValuesStats(Frame frame, Rect area, TermsView shown) {
        boolean focused = shown.focus() == TermsColumn.POSTINGS;
        TermsDocValues docValues = shown.docValues().orElse(null);
        String title = " " + words.t("tui-terms-dv-title") + " ";
        int width = Math.max(area.width() - 2, 1);
        if (docValues == null) {
            frame.renderWidget(panel(title, focused), area);
            return;
        }
        List<Line> lines = new ArrayList<>();
        Style heading = Palette.current().heading();
        Style muted = Palette.current().muted();
        String type = Structures.docValues(words, docValues.type());
        boolean numbers = docValues.type() == DocValuesType.NUMERIC || docValues.type() == DocValuesType.SORTED_NUMERIC;
        lines.add(Line.styled(
                fit(
                        numbers
                                ? words.t(
                                        "tui-terms-dv-type",
                                        Arg.text("type", type),
                                        Arg.text(
                                                "number",
                                                words.t("common-number-" + Structures.name(docValues.number()))))
                                : type,
                        width),
                muted));
        Optional<TermsDocValuesStats> stats = docValues.stats();
        if (stats.isEmpty()) {
            lines.add(Line.from(fit(words.t("tui-terms-dv-count-hint", Arg.text("key", "s")), width)));
        } else {
            statsLines(lines, stats.get(), docValues.type(), width, heading);
        }
        if (docValues.canCompare()) {
            Optional<TermsDocValuesComparison> comparison = docValues.comparison();
            if (comparison.isEmpty()) {
                lines.add(Line.from(fit(words.t("tui-terms-dv-compare-hint", Arg.text("key", "=")), width)));
            } else {
                comparisonLines(lines, comparison.get(), width, heading);
            }
        }
        frame.renderWidget(
                Paragraph.builder()
                        .text(Text.from(lines))
                        .block(panel(title, focused))
                        .build(),
                area);
    }

    private void statsLines(List<Line> lines, TermsDocValuesStats stats, DocValuesType type, int width, Style heading) {
        lines.add(Line.styled(words.t("tui-terms-dv-count"), heading));
        Optional<String> error = words.text(stats.error());
        if (error.isPresent()) {
            lines.add(Line.from(fit(words.t("tui-terms-dv-failed", Arg.text("error", error.get())), width)));
            return;
        }
        DocValuesStats outcome = stats.stats().orElse(null);
        if (outcome == null) {
            lines.add(Line.from(fit(
                    words.t("tui-terms-dv-counting", Arg.text("read", words.count(stats.documentsRead()))), width)));
            return;
        }
        lines.add(pair("tui-terms-dv-documents", words.count(outcome.documents()), width));
        if (type == DocValuesType.SORTED_SET || type == DocValuesType.SORTED_NUMERIC) {
            lines.add(pair("tui-terms-dv-several", words.count(outcome.several()), width));
            lines.add(pair("tui-terms-dv-values", words.count(outcome.values()), width));
        }
        lines.add(pair(
                "tui-terms-dv-distinct", words.count(outcome.distinct()) + (outcome.distinctCut() ? "+" : ""), width));
        if (stats.min().isPresent() && stats.max().isPresent()) {
            lines.add(pair("tui-terms-dv-min", stats.min().get(), width));
            lines.add(pair("tui-terms-dv-max", stats.max().get(), width));
        }
        if (outcome.shortest().isPresent() && outcome.longest().isPresent()) {
            lines.add(pair(
                    "tui-terms-dv-lengths",
                    words.t(
                            "tui-terms-dv-length-range",
                            Arg.number("shortest", outcome.shortest().getAsInt()),
                            Arg.number("longest", outcome.longest().getAsInt())),
                    width));
        }
        if (!outcome.top().isEmpty() || !stats.numbers().isEmpty()) {
            lines.add(Line.styled(words.t("tui-terms-dv-top"), heading));
        }
        for (DocValueCount top : outcome.top()) {
            lines.add(
                    value(TextFormat.bytesText(top.value().value(), top.value().binary()), top.documents(), width));
        }
        for (TermsDocValueNumber top : stats.numbers()) {
            lines.add(value(top.text(), top.documents(), width));
        }
    }

    private void comparisonLines(List<Line> lines, TermsDocValuesComparison comparison, int width, Style heading) {
        lines.add(Line.styled(words.t("tui-terms-dv-comparison"), heading));
        Optional<String> error = words.text(comparison.error());
        if (error.isPresent()) {
            lines.add(Line.from(fit(words.t("tui-terms-dv-failed", Arg.text("error", error.get())), width)));
            return;
        }
        DocValuesComparison outcome = comparison.comparison().orElse(null);
        if (outcome == null) {
            lines.add(Line.from(fit(
                    words.t("tui-terms-dv-comparing", Arg.text("read", words.count(comparison.read()))), width)));
            return;
        }
        lines.add(pair("tui-terms-dv-both", words.count(outcome.both()), width));
        lines.add(pair("tui-terms-dv-only-doc-values", words.count(outcome.onlyDocValues()), width));
        lines.add(pair("tui-terms-dv-only-terms", words.count(outcome.onlyTerms()), width));
        words.text(comparison.summary()).ifPresent(summary -> wrapped(lines, summary, width));
        if (!outcome.firstOnlyDocValues().isEmpty()) {
            wrapped(
                    lines,
                    words.t("tui-terms-dv-first-doc-values", Arg.text("values", joined(outcome.firstOnlyDocValues()))),
                    width);
        }
        if (!outcome.firstOnlyTerms().isEmpty()) {
            wrapped(
                    lines,
                    words.t("tui-terms-dv-first-terms", Arg.text("values", joined(outcome.firstOnlyTerms()))),
                    width);
        }
    }

    /** {@code text} in at most {@link #WRAPPED_LINES} lines, the last one ending in … if cut. */
    private static void wrapped(List<Line> lines, String text, int width) {
        for (String line : TextFormat.wrap(text, width, WRAPPED_LINES)) {
            lines.add(Line.from(line));
        }
    }

    private static String joined(List<BytesValue> values) {
        return String.join(
                ", ",
                values.stream()
                        .map(value -> TextFormat.bytesText(value.value(), value.binary()))
                        .toList());
    }

    /** A label and its value at the right edge, the label cut to make room. */
    private Line pair(String key, String value, int width) {
        String label = Panels.ellipsized(words.t(key), Math.max(width - CharWidth.of(value) - 1, 1));
        int gap = Math.max(width - CharWidth.of(label) - CharWidth.of(value), 1);
        return Line.from(label + " ".repeat(gap) + value);
    }

    /** A value and its documents, the value cut to make room. */
    private Line value(String text, long documents, int width) {
        String count = words.count(documents);
        String shown = Panels.ellipsized(" " + text, Math.max(width - CharWidth.of(count) - 1, 1));
        int gap = Math.max(width - CharWidth.of(shown) - CharWidth.of(count), 1);
        return Line.from(shown + " ".repeat(gap) + count);
    }

    private static String fit(String text, int width) {
        return Panels.ellipsized(text, width);
    }

    private void renderPostings(Frame frame, Rect area, TermsView shown) {
        boolean focused = shown.focus() == TermsColumn.POSTINGS;
        Optional<TermsPostingList> list = shown.postings();
        if (list.isEmpty()) {
            frame.renderWidget(panel(" " + words.t("common-column-postings") + " ", focused), area);
            return;
        }
        TermsPostingList postings = list.get();
        PostingsFilter filter = postings.filter().orElse(null);
        boolean onlyMatches = filter != null && filter.onlyMatches();
        String title = postingsTitle(postings, onlyMatches);
        if (postings.size() == 0) {
            message(frame, area, title, focused, noPostingsText(postings, onlyMatches));
            return;
        }
        boolean marked = filter != null && !onlyMatches;
        String doc = words.t("common-column-doc");
        String freq = words.t("common-column-freq");
        int docWidth = Math.max(
                Selection.numberWidth(postings.postings().stream().mapToLong(Posting::docId)) + (marked ? 2 : 0),
                CharWidth.of(doc));
        int freqWidth = Math.max(4, CharWidth.of(freq));
        Row header = Row.from(right(doc, docWidth), right(freq, freqWidth), Cell.from(""))
                .style(Palette.current().heading());
        List<Row> rows = new ArrayList<>();
        for (Posting posting : postings.postings()) {
            rows.add(postingRow(posting, marked, docWidth, freqWidth));
        }
        if (postings.offset() + postings.postings().size() == postings.size()) {
            tailRow(words, postings.more(), words.text(postings.error()).orElse(null))
                    .ifPresent(rows::add);
        }
        Table table = table(rows, focused)
                .widths(Constraint.length(docWidth), Constraint.length(freqWidth), Constraint.fill())
                .header(header)
                .block(panel(title, focused))
                .build();
        renderWindow(
                frame,
                area,
                table,
                "postings:" + postings.list(), // not words: the scroll's key
                postings.offset(),
                postings.selected() - postings.offset());
    }

    private String postingsTitle(TermsPostingList postings, boolean onlyMatches) {
        return " "
                + words.t(
                        "tui-terms-postings-title",
                        Arg.number("count", postings.docFreq()),
                        Arg.text(
                                "filter",
                                postings.filter().isEmpty() ? "none" : onlyMatches ? "only" : "marked")) // not words
                + " ";
    }

    private String noPostingsText(TermsPostingList postings, boolean onlyMatches) {
        Optional<String> error = words.text(postings.error());
        if (error.isPresent()) {
            return words.t("tui-terms-cannot-read-postings", Arg.text("error", error.get()));
        }
        return words.t(onlyMatches ? "tui-terms-no-postings-in-filter" : "tui-terms-no-postings");
    }

    /** A posting; {@code marked}, it is marked in the filter, or dimmed outside it. */
    private Row postingRow(Posting posting, boolean marked, int docWidth, int freqWidth) {
        boolean in = posting.inFilter().orElse(false);
        boolean out = !posting.inFilter().orElse(true);
        String mark = marked && in ? "• " : "";
        Row row = Row.from(
                right(mark + posting.docId(), docWidth),
                right(
                        posting.freq().isPresent()
                                ? Integer.toString(posting.freq().getAsInt())
                                : "-",
                        freqWidth),
                posting.deleted()
                        ? Cell.from(words.t("common-deleted"))
                                .style(Palette.current().error())
                        : Cell.from(""));
        return marked && out ? row.style(Palette.current().muted()) : row;
    }

    private void renderPointTree(Frame frame, Rect area, TermsView shown) {
        boolean focused = shown.focus() == TermsColumn.TERMS;
        IndexField field = selectedField().orElseThrow();
        TermsPointTree pointTree = shown.pointTree().orElse(null);
        String name = TextFormat.firstChars(TextFormat.escapeControl(field.name()), 30);
        int width = area.width() - 2;
        if (pointTree == null) {
            frame.renderWidget(panel(fitTitle(name, "", List.of(), width), focused), area);
            return;
        }
        PointFormat format = pointFormats.of(field);
        GetPointTreeResult tree = pointTree.tree().orElse(null);
        if (tree == null) {
            message(
                    frame,
                    area,
                    fitTitle(name, "", List.of(), width),
                    focused,
                    words.t(
                            "tui-terms-cannot-read-points",
                            Arg.text("error", words.text(pointTree.error()).orElse(""))));
            return;
        }
        // A note goes first, where a narrow title doesn't cut it.
        String points = words.counted("common-count-points", tree.size());
        String as = " · " + words.t("common-as", Arg.text("format", Structures.point(words, format)));
        String inDocs = words.t(
                "tui-terms-in-docs",
                Arg.text("what", points),
                Arg.text("docs", words.counted("common-count-docs", tree.docCount())));
        String note = note();
        String title = fitTitle(
                name,
                note != null ? " · " + note : "",
                List.of(
                        " · "
                                + words.counted(
                                        "common-count-segments", tree.segments().size()) + " · " + inDocs + as,
                        " · " + inDocs + as,
                        as),
                width);
        if (pointTree.size() == 0) {
            message(frame, area, title, focused, words.t("tui-terms-no-points"));
            return;
        }
        List<Row> rows = new ArrayList<>();
        Style dim = Palette.current().muted();
        for (PointTreeRow node : pointTree.rows()) {
            String marker;
            if (node.leaf().orElse(false)) {
                marker = "•";
            } else if (node.expanded()) {
                marker = "▾";
            } else {
                marker = "▸";
            }
            int depth = node.path().size();
            List<Span> spans = new ArrayList<>();
            spans.add(Span.raw("  ".repeat(depth) + marker + " "));
            if (node.name().isPresent() || depth == 0) {
                spans.add(Span.styled(
                        node.name().orElse("#" + node.segment()) + "  ",
                        Palette.current().heading()));
            }
            spans.add(Span.raw(words.t("tui-terms-node-points", Arg.number("count", node.size())) + "  "));
            spans.add(Span.styled(format.format(node.min()) + " … " + format.format(node.max()), dim));
            if (node.loading()) {
                spans.add(Span.styled("  …", dim));
            }
            node.error()
                    .ifPresent(error -> spans.add(Span.styled(
                            "  " + words.t("tui-terms-cannot-read-it", Arg.text("error", words.text(error))),
                            Palette.current().error())));
            rows.add(Row.from(Cell.from(Line.from(spans))));
        }
        Table table = table(rows, focused)
                .widths(Constraint.fill())
                .block(panel(title, focused))
                .build();
        renderWindow(
                frame,
                area,
                table,
                "tree:" + pointTree.list(), // not words: the scroll's key
                pointTree.offset(),
                pointTree.selected() - pointTree.offset());
    }

    /**
     * The title {@code name}, {@code note} and the first of {@code tails}, fullest first, that fits
     * {@code width} cells; with none of them if none fits, and the name cut if even that doesn't.
     */
    private static String fitTitle(String name, String note, List<String> tails, int width) {
        for (String tail : tails) {
            String title = " " + name + note + tail + " ";
            if (CharWidth.of(title) <= width) {
                return title;
            }
        }
        String bare = " " + name + note + " ";
        int chars = name.codePointCount(0, name.length());
        while (CharWidth.of(bare) > width && chars > 1) {
            chars--;
            bare = " " + TextFormat.firstChars(name, chars) + note + " ";
        }
        // A panel narrower than the note cuts it too.
        chars = bare.codePointCount(0, bare.length());
        String cut = bare;
        while (CharWidth.of(cut) > width && chars > 1) {
            chars--;
            cut = TextFormat.firstChars(bare, chars);
        }
        return cut;
    }

    private void renderLeaf(Frame frame, Rect area, TermsView shown) {
        boolean focused = shown.focus() == TermsColumn.POSTINGS;
        TermsPointLeaf leaf = shown.pointTree().flatMap(TermsPointTree::leaf).orElse(null);
        if (leaf == null) {
            message(
                    frame,
                    area,
                    " " + words.t("common-column-points") + " ",
                    focused,
                    words.t("tui-terms-leaf-hint", Arg.text("key", "⏎")));
            return;
        }
        PointFormat format = pointFormats.of(selectedField().orElseThrow());
        String title = " "
                + (leaf.pointsCut()
                        ? words.t(
                                "tui-terms-points-cut",
                                Arg.number("count", leaf.size()),
                                Arg.number("cell", leaf.cellSize()))
                        : words.t("tui-terms-points-count", Arg.number("count", leaf.size())))
                + " ";
        String doc = words.t("common-column-doc");
        int docWidth =
                Math.max(Selection.numberWidth(leaf.points().stream().mapToLong(LeafPoint::docId)), CharWidth.of(doc));
        Row header = Row.from(right(doc, docWidth), Cell.from(words.t("common-column-value")))
                .style(Palette.current().heading());
        List<Row> rows = new ArrayList<>();
        for (LeafPoint point : leaf.points()) {
            Row row =
                    Row.from(right(Integer.toString(point.docId()), docWidth), Cell.from(format.format(point.value())));
            rows.add(point.deleted() ? row.style(Palette.current().error()) : row);
        }
        Table table = table(rows, focused)
                .widths(Constraint.length(docWidth), Constraint.fill())
                .header(header)
                .block(panel(title, focused))
                .build();
        renderWindow(
                frame,
                area,
                table,
                "leaf:" + leaf.list(), // not words: the scroll's key
                leaf.offset(),
                leaf.selected() - leaf.offset());
    }

    private void renderGraph(Frame frame, Rect area, TermsView shown) {
        boolean focused = shown.focus() == TermsColumn.TERMS;
        IndexField field = selectedField().orElseThrow();
        TermsKnnGraph knnTree = shown.graph().orElse(null);
        String name = TextFormat.firstChars(TextFormat.escapeControl(field.name()), 30);
        int width = area.width() - 2;
        if (!features.contains(Feature.KNN_GRAPH)) {
            message(frame, area, fitTitle(name, "", List.of(), width), focused, words.t("tui-terms-no-graphs"));
            return;
        }
        if (knnTree == null) {
            frame.renderWidget(panel(fitTitle(name, "", List.of(), width), focused), area);
            return;
        }
        GetKnnGraphResult graph = knnTree.graph().orElse(null);
        if (graph == null) {
            message(
                    frame,
                    area,
                    fitTitle(name, "", List.of(), width),
                    focused,
                    words.t(
                            "tui-terms-cannot-read-graphs",
                            Arg.text("error", words.text(knnTree.error()).orElse(""))));
            return;
        }
        String vectors = words.counted(
                "common-count-vectors",
                graph.segments().stream().mapToLong(KnnGraphSegment::vectors).sum());
        String similarity = " · " + graph.similarity().name().toLowerCase(java.util.Locale.ROOT);
        String note = note();
        String title = fitTitle(
                name,
                note != null ? " · " + note : "",
                List.of(
                        " · "
                                + words.counted(
                                        "common-count-segments",
                                        graph.segments().size()) + " · " + vectors + similarity,
                        " · " + vectors + similarity,
                        similarity),
                width);
        if (knnTree.size() == 0) {
            message(frame, area, title, focused, words.t("tui-terms-no-vectors"));
            return;
        }
        List<Row> rows = new ArrayList<>();
        Style dim = Palette.current().muted();
        for (KnnGraphRow item : knnTree.rows()) {
            Row row = Row.from(Cell.from(Line.from(itemSpans(item, dim))));
            boolean deleted = item.node().map(KnnGraphNode::deleted).orElse(false);
            rows.add(deleted ? row.style(Palette.current().error()) : row);
        }
        Table table = table(rows, focused)
                .widths(Constraint.fill())
                .block(panel(title, focused))
                .build();
        renderWindow(
                frame,
                area,
                table,
                "graph:" + knnTree.list(), // not words: the scroll's key
                knnTree.offset(),
                knnTree.selected() - knnTree.offset());
    }

    /** A row of the graph tree: a segment, its entry point, a level or a node of it. */
    private List<Span> itemSpans(KnnGraphRow item, Style dim) {
        List<Span> spans = new ArrayList<>();
        switch (item.kind()) {
            case SEGMENT -> {
                KnnGraphSegment info = item.info().orElseThrow();
                String marker = item.expanded() ? "▾ " : "▸ ";
                spans.add(Span.raw(info.shape().isEmpty() ? "  " : marker));
                spans.add(Span.styled(
                        info.name().orElse("#" + info.segment()) + "  ",
                        Palette.current().heading()));
                spans.add(Span.raw(words.counted("common-count-vectors", info.vectors())));
                spans.add(Span.styled(
                        info.shape().map(this::shapeText).orElse(" · " + words.t("tui-terms-no-graph")), dim));
            }
            case ENTRY -> {
                spans.add(Span.styled("    " + words.t("common-terms-entry") + "  ", dim));
                spans.add(Span.raw(nodeText(item.node().orElseThrow())));
            }
            case LEVEL -> {
                spans.add(Span.raw("  " + (item.expanded() ? "▾" : "▸") + " L"
                        + item.level().orElse(0) + "  "));
                spans.add(Span.raw(words.counted("common-count-nodes", item.total())));
                if (item.loading()) {
                    spans.add(Span.styled("  …", dim));
                }
                item.error()
                        .ifPresent(error -> spans.add(Span.styled(
                                "  " + words.t("tui-terms-cannot-read-it", Arg.text("error", words.text(error))),
                                Palette.current().error())));
            }
            case NODE -> {
                KnnGraphNode node = item.node().orElseThrow();
                spans.add(Span.raw("      " + nodeText(node)));
                if (node.topLevel() > item.level().orElse(0)) {
                    spans.add(Span.styled(
                            " · "
                                    + words.t(
                                            "common-terms-top-level",
                                            Arg.text("level", Integer.toString(node.topLevel()))),
                            dim));
                }
            }
            case MORE ->
                spans.add(Span.styled(
                        "      "
                                + words.t(
                                        "tui-terms-more",
                                        Arg.text("key", "⏎"),
                                        Arg.number("fetched", item.fetched()),
                                        Arg.number("total", item.total())),
                        dim));
        }
        return spans;
    }

    /** A graph's levels and M, such as {@code · 3 levels · M 16}. */
    private String shapeText(KnnGraphShape shape) {
        String levels =
                " · " + words.counted("tui-count-levels", shape.levelSizes().size());
        return shape.maxConn().isPresent() ? levels + " · M " + shape.maxConn().getAsInt() : levels;
    }

    /** A node, such as {@code ord 17 · doc 42}, and whether its document is deleted. */
    private String nodeText(KnnGraphNode node) {
        return words.t(
                "tui-terms-node",
                Arg.text("ord", Integer.toString(node.ord())),
                Arg.text("doc", Integer.toString(node.docId())),
                Arg.text("deleted", node.deleted() ? "yes" : "no")); // not words: variants
    }

    /**
     * The width of the neighbours column: as wide as the graphs' largest ordinal and document need,
     * from the postings' width to {@link #NEIGHBOURS_WIDTH}, which leaves a narrow terminal's middle
     * column the rest.
     */
    private static int neighboursWidth(TermsView shown) {
        GetKnnGraphResult graph = shown.graph().flatMap(TermsKnnGraph::graph).orElse(null);
        if (graph == null) {
            return POSTINGS_WIDTH;
        }
        List<KnnGraphSegment> segments = graph.segments();
        int ordWidth = Selection.numberWidth(segments.stream().mapToLong(segment -> segment.vectors() - 1L));
        int docWidth = Selection.numberWidth(
                segments.stream().mapToLong(segment -> segment.docBase() + segment.maxDoc() - 1L));
        return Math.clamp((long) NEIGHBOURS_FIXED_WIDTH + ordWidth + docWidth, POSTINGS_WIDTH, NEIGHBOURS_WIDTH);
    }

    private void renderNeighbours(Frame frame, Rect area, TermsView shown) {
        boolean focused = shown.focus() == TermsColumn.POSTINGS;
        TermsKnnGraph knnTree = shown.graph().orElse(null);
        Optional<GetKnnGraphNodeResult> node = knnTree == null ? Optional.empty() : knnTree.shown();
        Optional<String> error = knnTree == null ? Optional.empty() : words.text(knnTree.nodeError());
        if (node.isEmpty()) {
            String text = error.map(e -> words.t("tui-terms-cannot-read-node", Arg.text("error", e)))
                    .orElse(words.t("tui-terms-node-hint", Arg.text("key", "⏎")));
            message(frame, area, " " + words.t("common-terms-neighbours") + " ", focused, text);
            return;
        }
        GetKnnGraphNodeResult shownNode = node.get();
        List<String> ords = Objects.requireNonNull(knnTree).walk().stream()
                .map(ord -> Integer.toString(ord))
                .toList();
        // A step that failed says so in the title, which the walk's ordinals give otherwise.
        String title = error.map(e -> TextFormat.firstChars(
                                " " + words.t("tui-terms-cannot-read-node-title", Arg.text("error", e)),
                                area.width() - 3)
                        + " ")
                .orElseGet(() -> walkTitle(words, ords, area.width() - 2));
        List<KnnGraphNeighbour> neighbours = neighbours(shownNode);
        String lvl = words.t("common-column-level");
        String ord = words.t("common-column-ord");
        String doc = words.t("common-column-doc");
        String top = words.t("common-column-top");
        String score = words.t("common-column-score");
        String nodeCell = words.t("tui-terms-self");
        int ordWidth = Math.max(
                CharWidth.of(ord),
                Selection.numberWidth(LongStream.concat(
                        LongStream.of(shownNode.node().ord()),
                        neighbours.stream().mapToLong(n -> n.node().ord()))));
        int docWidth = Math.max(
                CharWidth.of(doc),
                Selection.numberWidth(LongStream.concat(
                        LongStream.of(shownNode.node().docId()),
                        neighbours.stream().mapToLong(n -> n.node().docId()))));
        int levelWidth = Math.max(4, Math.max(CharWidth.of(lvl), CharWidth.of(nodeCell)));
        int topWidth = Math.max(3, CharWidth.of(top));
        int scoreWidth = Math.max(6, CharWidth.of(score));
        Row header = Row.from(
                        Cell.from(lvl),
                        right(ord, ordWidth),
                        right(doc, docWidth),
                        Cell.from(top),
                        right(score, scoreWidth))
                .style(Palette.current().heading());
        List<Row> rows = new ArrayList<>();
        // The node itself first, then each level's neighbours, the level on the first of them.
        Row self = Row.from(
                        Cell.from(nodeCell),
                        right(Integer.toString(shownNode.node().ord()), ordWidth),
                        right(Integer.toString(shownNode.node().docId()), docWidth),
                        Cell.from("L" + shownNode.node().topLevel()),
                        Cell.from(""))
                .style(
                        shownNode.node().deleted()
                                ? Palette.current()
                                        .heading()
                                        .patch(Palette.current().error())
                                : Palette.current().heading());
        rows.add(self);
        int selectedRow = addLevelRows(rows, shownNode, knnTree.neighbour(), ordWidth, docWidth);
        Table table = table(rows, focused)
                .widths(
                        Constraint.length(levelWidth),
                        Constraint.length(ordWidth),
                        Constraint.length(docWidth),
                        Constraint.length(topWidth),
                        Constraint.length(scoreWidth))
                .header(header)
                .block(panel(title, focused))
                .build();
        renderWindow(
                frame,
                area,
                table,
                "node:" + knnTree.shownList(), // not words: the scroll's key
                0,
                neighbours.isEmpty() ? 0 : selectedRow);
    }

    /**
     * Adds each level's neighbours, the level on the first of them, and returns the row of neighbour
     * {@code selected}.
     */
    private int addLevelRows(List<Row> rows, GetKnnGraphNodeResult node, int selected, int ordWidth, int docWidth) {
        Style dim = Palette.current().muted();
        int selectedRow = 0;
        int index = 0;
        for (KnnGraphLevel level : node.levels()) {
            if (level.neighbours().isEmpty()) {
                rows.add(Row.from(Cell.from("L" + level.level()), Cell.from(words.t("tui-terms-none-neighbours")))
                        .style(dim));
                continue;
            }
            boolean first = true;
            for (KnnGraphNeighbour neighbour : level.neighbours()) {
                if (index == selected) {
                    selectedRow = rows.size();
                }
                Row row = Row.from(
                        Cell.from(first ? "L" + level.level() : ""),
                        right(Integer.toString(neighbour.node().ord()), ordWidth),
                        right(Integer.toString(neighbour.node().docId()), docWidth),
                        Cell.from("L" + neighbour.node().topLevel()),
                        right(TextFormat.score(neighbour.score(), 6), 6));
                rows.add(
                        neighbour.node().deleted() ? row.style(Palette.current().error()) : row);
                first = false;
                index++;
            }
        }
        return selectedRow;
    }

    /**
     * The title of a walk: the ordinals it went through, such as {@code ord 17 › 3 › 9}, its start
     * left out as far as {@code width} needs.
     */
    static String walkTitle(Words words, List<String> ords, int width) {
        for (int from = 0; from < ords.size(); from++) {
            String title = " "
                    + words.t(
                            "tui-terms-walk",
                            Arg.text(
                                    "ords",
                                    (from > 0 ? "… › " : "") + String.join(" › ", ords.subList(from, ords.size()))))
                    + " ";
            if (CharWidth.of(title) <= width || from == ords.size() - 1) {
                return title;
            }
        }
        return " " + words.t("common-terms-neighbours") + " ";
    }

    /** The note shown: a key's own, or else the session's, unless it was shown when the screen was left. */
    private @Nullable String note() {
        if (note != null) {
            return note;
        }
        String sessions = view == null ? null : words.text(view.note()).orElse(null);
        return sessions == null || sessions.equals(hiddenNote) ? null : sessions;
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

    private static void message(Frame frame, Rect area, String title, boolean focused, String text) {
        frame.renderWidget(Panels.wrapped(text, panel(title, focused), area), area);
    }

    /** What a key that works on terms only says on a points or graph field. */
    private String termsOnly(KeyEvent key) {
        if (key.isChar('/')) {
            return words.t("tui-terms-only-seek", Arg.text("key", "/"));
        }
        return words.t("tui-terms-only-export", Arg.text("key", "E"));
    }
}
