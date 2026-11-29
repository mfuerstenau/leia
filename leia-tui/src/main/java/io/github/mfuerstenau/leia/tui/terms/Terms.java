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
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.widgets.table.Cell;
import dev.tamboui.widgets.table.Row;
import dev.tamboui.widgets.table.Table;
import dev.tamboui.widgets.table.TableState;
import io.github.mfuerstenau.leia.client.terms.KnnGraphTree;
import io.github.mfuerstenau.leia.client.terms.PointTree;
import io.github.mfuerstenau.leia.client.terms.TermsModel;
import io.github.mfuerstenau.leia.client.terms.TermsModel.Column;
import io.github.mfuerstenau.leia.client.terms.TermsModel.FieldRow;
import io.github.mfuerstenau.leia.client.terms.TermsModel.PostingList;
import io.github.mfuerstenau.leia.client.terms.TermsModel.Request;
import io.github.mfuerstenau.leia.client.terms.TermsModel.RowKind;
import io.github.mfuerstenau.leia.client.terms.TermsModel.TermList;
import io.github.mfuerstenau.leia.client.values.PointFormat;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphNodeResult;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphNodesResult;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphResult;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphLevel;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphNeighbour;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphNode;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphSegment;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphShape;
import io.github.mfuerstenau.leia.protocol.points.GetPointCellResult;
import io.github.mfuerstenau.leia.protocol.points.GetPointTreeResult;
import io.github.mfuerstenau.leia.protocol.points.LeafPoint;
import io.github.mfuerstenau.leia.protocol.terms.GetPostingsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.Posting;
import io.github.mfuerstenau.leia.protocol.terms.PostingsFilter;
import io.github.mfuerstenau.leia.protocol.terms.TermEntry;
import io.github.mfuerstenau.leia.tui.points.PointFormats;
import io.github.mfuerstenau.leia.tui.prompt.LineInput;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.GoMenu;
import io.github.mfuerstenau.leia.tui.widgets.Jump;
import io.github.mfuerstenau.leia.tui.widgets.Keys;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import io.github.mfuerstenau.leia.tui.widgets.Selection;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.WeakHashMap;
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
 * <p>What it shows and what it fetches is leia-client's {@link TermsModel} (ADR 0136); this class
 * turns the keys into the model's operations and draws it. Keys pressed past the fields column
 * before a point tree or HNSW graphs are in are held and replayed once they are, so that a quick ↓,
 * → and Enter still opens the first segment.
 */
public final class Terms {

    private static final String POSTINGS_TITLE = " Postings (";

    /** How many terms one {@code getTerms} call fetches. */
    public static final int TERMS_PAGE = TermsModel.TERMS_PAGE;

    /** How many postings one {@code getPostings} call fetches. */
    public static final int POSTINGS_PAGE = TermsModel.POSTINGS_PAGE;

    /** The fields column is at most this wide, borders included. */
    private static final int FIELDS_MAX_WIDTH = 32;

    /** Wide enough for the title of the postings in a filter (ADR 0032). */
    private static final int POSTINGS_WIDTH = 34;

    /** Wide enough for a neighbour of a graph of any size (ADR 0085). */
    private static final int NEIGHBOURS_WIDTH = 42;

    /** The neighbours' columns but the ordinal and the document, with their spacing and the borders. */
    private static final int NEIGHBOURS_FIXED_WIDTH = 23;

    private static final int COLUMN_SPACING = 2;

    private final TermsModel model;

    private final TableState fieldTable = new TableState();

    /**
     * The scroll of each list the model shows, by the list: a list the model replaces starts at the
     * top, and one a mark brings back is where it was.
     */
    private final Map<Object, TableState> tables = new WeakHashMap<>();

    /** The scroll of each tree's points of a leaf, by the tree. */
    private final Map<PointTree, TableState> pointTables = new WeakHashMap<>();

    /** The text typed into the seek prompt while it is open; null otherwise. */
    private @Nullable LineInput seek;

    /**
     * The keys pressed in the tree or neighbours/points column while the selected row's tree or graphs
     * were being fetched, replayed in order once they are in.
     */
    private final Deque<KeyEvent> heldKeys = new ArrayDeque<>();

    /** The format each point field is shown in, shared with the documents screen. */
    private PointFormats pointFormats = new PointFormats();

    public Terms(List<IndexField> fields) {
        this(new TermsModel(fields));
    }

    private Terms(TermsModel model) {
        this.model = model;
    }

    /** Shows points in {@code formats}, which the documents screen shares. */
    public Terms withPointFormats(PointFormats formats) {
        this.pointFormats = formats;
        return this;
    }

    /** Offers only the keys that {@code features} allow (ADR 0044). */
    public Terms withFeatures(Set<Feature> features) {
        model.withFeatures(features);
        return this;
    }

    /**
     * The screen for the reopened index (ADR 0019): the same field, if it still has postings, and the
     * same column. Its terms are fetched again from the first one.
     */
    public Terms reopened(List<IndexField> fields) {
        Terms reopened = new Terms(model.reopened(fields));
        reopened.pointFormats = pointFormats;
        return reopened;
    }

    /**
     * Takes the filter of the documents screen: the one built, or null. The postings are fetched
     * again through a new filter; without one, all of them are shown.
     */
    public void setFilter(@Nullable Long filter) {
        model.setFilter(filter);
    }

    /** Whether {@code b} has a filter to show only the postings of. */
    public boolean filtered() {
        return model.filtered();
    }

    /** Whether only the postings in the filter are shown. */
    public boolean onlyFiltered() {
        return model.onlyFiltered();
    }

    /** What to fetch when the screen is shown. */
    public Optional<Request> initialRequest() {
        return model.initialRequest();
    }

    /** Whether a fetch is under way. */
    public boolean loading() {
        return model.loading();
    }

    /** Shows a page of terms. Returns what the screen needs next. */
    public Optional<Request> termsLoaded(Request.LoadTerms request, GetTermsResult result) {
        return model.termsLoaded(request, result);
    }

    /** Shows why a page of terms could not be fetched. Returns what the screen needs next. */
    public Optional<Request> termsFailed(Request.LoadTerms request, String error) {
        return model.termsFailed(request, error);
    }

    /**
     * Shows a page of postings. Returns what the screen needs next, or the document of the next
     * posting if a step waited for the page.
     */
    public Optional<Request> postingsLoaded(Request.LoadPostings request, GetPostingsResult result) {
        return model.postingsLoaded(request, result);
    }

    /** Shows why a page of postings could not be fetched. */
    public void postingsFailed(Request.LoadPostings request, String error) {
        model.postingsFailed(request, error);
    }

    /** Shows the BKD tree of a point field, if it is still the one wanted; then the held keys. */
    public Optional<Request> pointTreeLoaded(Request.LoadPointTree request, GetPointTreeResult result) {
        return model.pointTreeLoaded(request, result) ? replayHeldKeys() : Optional.empty();
    }

    /** Shows why the BKD tree of a point field could not be fetched, if it is still the one wanted. */
    public Optional<Request> pointTreeFailed(Request.LoadPointTree request, String error) {
        return model.pointTreeFailed(request, error) ? replayHeldKeys() : Optional.empty();
    }

    /**
     * Shows the children of a cell, or the points of a leaf, if its tree is still shown. A leaf that
     * is selected shows its points, and the focus moves to them.
     */
    public void pointCellLoaded(Request.LoadPointCell request, GetPointCellResult result) {
        model.pointCellLoaded(request, result);
    }

    /** Shows why a cell could not be fetched, if its tree is still shown. */
    public void pointCellFailed(Request.LoadPointCell request, String error) {
        model.pointCellFailed(request, error);
    }

    /**
     * Shows the HNSW graphs of a vector field, if they are still the ones wanted; then the node of
     * the document asked for, if one was, or else the held keys.
     */
    public Optional<Request> knnGraphLoaded(Request.LoadKnnGraph request, GetKnnGraphResult result) {
        Optional<Optional<Request>> shown = model.knnGraphLoaded(request, result);
        if (shown.isEmpty()) {
            return Optional.empty();
        }
        return shown.get().isPresent() ? shown.get() : replayHeldKeys();
    }

    /** Shows why the graphs of a vector field could not be fetched, if they are still the ones wanted. */
    public Optional<Request> knnGraphFailed(Request.LoadKnnGraph request, String error) {
        return model.knnGraphFailed(request, error) ? replayHeldKeys() : Optional.empty();
    }

    /** Shows a page of a level's nodes, if its graphs are still shown. */
    public void knnNodesLoaded(Request.LoadKnnNodes request, GetKnnGraphNodesResult result) {
        model.knnNodesLoaded(request, result);
    }

    /** Shows why a page of a level's nodes could not be fetched, if its graphs are still shown. */
    public void knnNodesFailed(Request.LoadKnnNodes request, String error) {
        model.knnNodesFailed(request, error);
    }

    /**
     * Shows a node's neighbours, if it is the node asked for last: on the walk shown, or as the start
     * of a new one. The focus moves to them.
     */
    public void knnNodeLoaded(Request.LoadKnnNode request, GetKnnGraphNodeResult result) {
        model.knnNodeLoaded(request, result);
    }

    /** Shows why a node could not be fetched, if it is the node asked for last. */
    public void knnNodeFailed(Request.LoadKnnNode request, String error) {
        model.knnNodeFailed(request, error);
    }

    /**
     * Handles the held keys in order, now that the tree they waited for is in. The first that fetches
     * something ends the replay, and the keys after it are dropped, as only one fetch can be returned.
     */
    private Optional<Request> replayHeldKeys() {
        while (!heldKeys.isEmpty()) {
            Optional<Request> request = handleKey(heldKeys.poll());
            if (request.isPresent()) {
                heldKeys.clear();
                return request;
            }
        }
        return Optional.empty();
    }

    /**
     * Moves to the previous ({@code forward} false) or next posting of the selected term, and shows
     * its document; fetches the next page first if the next posting is not in yet.
     */
    public Optional<Request> step(boolean forward) {
        return model.step(forward);
    }

    /**
     * Shows the HNSW graphs of {@code field} with the neighbours of document {@code docId}'s node
     * (ADR 0085), as the documents screen asks for. Nothing changes if the screen has no such row.
     */
    public Optional<Request> showNode(String field, int docId) {
        return shown(model.showNode(field, docId));
    }

    /** Shows the terms of {@code field} from {@code term} on, with the focus on the term's postings. */
    public Optional<Request> browse(String field, BytesValue term) {
        return show(field, term, false);
    }

    /**
     * Shows {@code field}, as another screen asks for (ADR 0052): with {@code points} its BKD tree,
     * with a term its terms from there on with the focus on the term's postings, and otherwise its
     * terms with the focus on them. Nothing changes if the screen has no such row.
     */
    public Optional<Request> show(String field, @Nullable BytesValue term, boolean points) {
        return shown(model.show(field, term, points));
    }

    /** What showing a row returned: if it showed one, the prompt and the held keys end. */
    private Optional<Request> shown(Optional<Optional<Request>> shown) {
        if (shown.isEmpty()) {
            return Optional.empty();
        }
        seek = null;
        heldKeys.clear();
        return shown.get();
    }

    /** Where the screen is, for {@link #restore} to come back to (ADR 0053). */
    public TermsModel.Mark mark() {
        return model.mark();
    }

    /**
     * Shows the screen as {@code mark} left it (ADR 0053). It sends nothing: what is still missing,
     * such as a page that was loading when the screen was left, comes from {@link #initialRequest}.
     */
    public void restore(TermsModel.Mark mark) {
        model.restore(mark);
        seek = null;
        heldKeys.clear();
    }

    /** The screen is left: its note and the keys it held end with it. */
    public void leave() {
        model.setNote(null);
        heldKeys.clear();
    }

    /** Whether the seek prompt takes the keys, Esc included. */
    public boolean prompting() {
        return seek != null;
    }

    /** Whether the selected field's HNSW graphs are shown rather than its terms (ADR 0085). */
    public boolean showsGraph() {
        return model.showsGraph();
    }

    /** Whether the selected field's BKD tree is shown rather than its terms. */
    public boolean showsPoints() {
        return model.showsPoints();
    }

    /**
     * Moves the selection in the focused column, switches columns with ←/→ and Tab, seeks with
     * {@code /}, with Enter goes one column to the right or shows the selected posting's document,
     * with {@code E} exports the selected field's terms, and with {@code b} switches between all postings and
     * those in the filter, if there is one. On a point field's tree, Enter expands or
     * collapses a cell, or shows a leaf's points, and on a point shows its document; {@code t}
     * cycles the format the points are shown in. On a vector field's graphs, Enter expands or
     * collapses a segment or level, shows a node's neighbours, and on a neighbour walks on to it;
     * {@code <} walks back (ADR 0085). The jumps to other screens are {@link #jump}'s (ADR 0120). Past
     * the fields column, a key pressed before the selected row's tree or graphs are in waits for them.
     */
    public Optional<Request> handleKey(KeyEvent key) {
        if (seek != null) {
            return seekKey(key);
        }
        if (model.awaitingTree()) {
            heldKeys.add(key);
            return Optional.empty();
        }
        model.setNote(null);
        Optional<String> unsupported = unsupported(key);
        if (unsupported.isPresent()) {
            return unsupported.map(Request.Unsupported::new);
        }
        if (model.showsGraph()) {
            Optional<Optional<Request>> handled = vectorKey(key);
            if (handled.isPresent()) {
                return handled.get();
            }
        }
        Optional<IndexField> pointField = model.selectedPointField();
        if (pointField.isPresent()) {
            Optional<Optional<Request>> handled = pointKey(key, pointField.get());
            if (handled.isPresent()) {
                return handled.get();
            }
        }
        return termsKey(key);
    }

    /** A key on a vector field; empty for one that works as on any field. */
    private Optional<Optional<Request>> vectorKey(KeyEvent key) {
        if (key.isChar('/') || key.isChar('E')) {
            model.setNote(termsOnly(key));
            return Optional.of(Optional.empty());
        }
        if (model.graphShown()) {
            Optional<Optional<Request>> handled = graphKey(key);
            if (handled.isPresent()) {
                return handled;
            }
        }
        if (key.code() == KeyCode.ENTER && model.focus() != Column.FIELDS) {
            return Optional.of(Optional.empty());
        }
        return Optional.empty();
    }

    /** A key on the HNSW graph; empty for one it doesn't take. */
    private Optional<Optional<Request>> graphKey(KeyEvent key) {
        if (key.code() == KeyCode.ENTER && model.focus() == Column.TERMS) {
            return Optional.of(model.openGraphRow());
        }
        if (key.code() == KeyCode.ENTER && model.focus() == Column.POSTINGS) {
            return Optional.of(model.walkOn());
        }
        if (key.isChar('<')) {
            model.walkBack();
            return Optional.of(Optional.empty());
        }
        return Optional.empty();
    }

    /** A key on a point field; empty for one that works as on any field. */
    private Optional<Optional<Request>> pointKey(KeyEvent key, IndexField field) {
        if (key.isChar('t')) {
            pointFormats.cycle(field);
            return Optional.of(Optional.empty());
        }
        if (key.isChar('/') || key.isChar('E')) {
            model.setNote(termsOnly(key));
            return Optional.of(Optional.empty());
        }
        if (key.code() != KeyCode.ENTER || model.pointTree() == null) {
            return Optional.empty();
        }
        if (model.focus() == Column.TERMS) {
            return Optional.of(model.openCell());
        }
        if (model.focus() == Column.POSTINGS) {
            return Optional.of(model.pointDocument());
        }
        return Optional.empty();
    }

    private Optional<Request> termsKey(KeyEvent key) {
        if (key.isChar('E')) {
            return model.exportTerms();
        }
        if (key.isChar('b') && model.filtered()) {
            return model.toggleOnlyFiltered();
        }
        if (key.isChar('/') && model.canSeek()) {
            seek = new LineInput("");
            model.setFocus(Column.TERMS);
            return Optional.empty();
        }
        if (key.code() == KeyCode.ENTER && model.focus() == Column.POSTINGS) {
            return model.openPosting();
        }
        if (moveFocus(key)) {
            return Optional.empty();
        }
        return moveSelection(key);
    }

    /** Moves the focus to the column right or left of it, if {@code key} does; Tab wraps around. */
    private boolean moveFocus(KeyEvent key) {
        KeyCode code = key.code();
        boolean tab = code == KeyCode.TAB && !key.hasShift();
        boolean backTab = code == KeyCode.TAB && key.hasShift();
        if (code == KeyCode.ENTER || code == KeyCode.RIGHT || key.isChar('l') || tab) {
            model.focusRight(tab);
            return true;
        }
        if (code == KeyCode.LEFT || key.isChar('h') || backTab) {
            model.focusLeft(backTab);
            return true;
        }
        return false;
    }

    /** What {@code key} is called if the index lacks a feature it needs (ADR 0044); empty otherwise. */
    private Optional<String> unsupported(KeyEvent key) {
        boolean points = model.showsPoints();
        boolean graph = model.showsGraph();
        return need(key, points, graph)
                .filter(need -> !model.features().contains(need.feature()))
                .map(Need::what);
    }

    /** A feature that a key needs, and what the key is called. */
    private record Need(Feature feature, String what) {}

    private Optional<Need> need(KeyEvent key, boolean points, boolean graph) {
        Column focus = model.focus();
        if (graph && ((key.code() == KeyCode.ENTER && focus != Column.FIELDS) || key.isChar('<'))) {
            return Optional.of(new Need(Feature.KNN_GRAPH, "HNSW graph"));
        }
        if (key.code() == KeyCode.ENTER && focus == Column.POSTINGS) {
            return Optional.of(new Need(Feature.DOCUMENTS, "Open doc"));
        }
        if (key.isChar('t') && points) {
            return Optional.of(new Need(Feature.POINTS, "Points"));
        }
        if (key.isChar('E') && !points && !graph) {
            return Optional.of(new Need(Feature.EXPORT_TERMS, "Export"));
        }
        if (key.isChar('b') && model.filtered()) {
            return Optional.of(new Need(Feature.FILTER, "Filter"));
        }
        return Optional.empty();
    }

    /** Whether the index can search a term (ADR 0058). */
    private boolean searchesTerms() {
        return model.features().contains(Feature.TERM_SEARCH);
    }

    /** The screen's keys while the seek prompt is closed (ADR 0120): those the index has the features for (ADR 0044). */
    public Keys keys() {
        Set<Feature> features = model.features();
        Keys.Builder keys = Keys.builder().key(MOVE, "←→", "column");
        if (model.showsGraph()) {
            if (features.contains(Feature.KNN_GRAPH)) {
                keys.key(SHOW, "⏎", "expand / neighbours / walk on").key(MOVE, "<", "walk back");
            }
            return keys.build();
        }
        if (model.showsPoints()) {
            return keys.key(SHOW, "⏎", "expand / points / open doc")
                    .keyIf(features.contains(Feature.POINTS), SHOW, "t", "point format")
                    .build();
        }
        return keys.key(FIND, "/", "seek")
                .keyIf(features.contains(Feature.DOCUMENTS), SHOW, "⏎", "open doc")
                .keyIf(model.filtered(), SHOW, "b", model.onlyFiltered() ? "all postings" : "filter only")
                .keyIf(features.contains(Feature.EXPORT_TERMS), DO, "E", "export")
                .build();
    }

    /**
     * The jumps of the {@code g} menu that the index and the selection allow (ADR 0120): the term to
     * the search screen, and a posting's or a graph node's document to the documents screen.
     */
    public List<GoMenu.Target> jumps() {
        Set<Feature> features = model.features();
        List<GoMenu.Target> jumps = new ArrayList<>();
        if (model.showsGraph()) {
            if (features.contains(Feature.DOCUMENTS)
                    && features.contains(Feature.KNN_GRAPH)
                    && model.graphShown()
                    && model.graphDocument().isPresent()) {
                jumps.add(new GoMenu.Target(Jump.DOCUMENT, "document of the node"));
            }
            return jumps;
        }
        if (model.showsPoints()) {
            return jumps;
        }
        if (searchesTerms()) {
            model.searchedTerm()
                    .ifPresent(term -> jumps.add(new GoMenu.Target(
                            Jump.SEARCH, "search " + TextFormat.escapeControl(term.field()) + " for the term")));
        }
        PostingList postings = model.postings();
        if (features.contains(Feature.DOCUMENTS)
                && model.focus() == Column.POSTINGS
                && postings != null
                && postings.hit().isPresent()) {
            jumps.add(new GoMenu.Target(Jump.DOCUMENT, "document of the posting"));
        }
        return jumps;
    }

    /** Where {@code g} and {@code jump} go from the selection (ADR 0052, ADR 0120). */
    public Optional<Request> jump(Jump jump) {
        if (model.awaitingTree()) {
            return Optional.empty();
        }
        model.setNote(null);
        Set<Feature> features = model.features();
        boolean points = model.showsPoints();
        boolean graph = model.showsGraph();
        return switch (jump) {
            case SEARCH -> {
                if (points || graph) {
                    model.setNote("g s searches terms only");
                    yield Optional.empty();
                }
                // A runtime has term queries without the rest of search (ADR 0058).
                if (!searchesTerms()) {
                    yield Optional.of(new Request.Unsupported("Search term"));
                }
                yield model.searchedTerm().map(Request.class::cast);
            }
            case DOCUMENT -> {
                if (!features.contains(Feature.DOCUMENTS)) {
                    yield Optional.of(new Request.Unsupported("Open doc"));
                }
                if (graph) {
                    if (!features.contains(Feature.KNN_GRAPH)) {
                        yield Optional.of(new Request.Unsupported("HNSW graph"));
                    }
                    yield model.graphShown() ? model.graphDocument() : Optional.empty();
                }
                if (points || model.focus() != Column.POSTINGS || model.postings() == null) {
                    yield Optional.empty();
                }
                yield model.openPosting();
            }
            default -> Optional.empty();
        };
    }

    private Optional<Request> seekKey(KeyEvent key) {
        LineInput input = Objects.requireNonNull(seek);
        if (key.code() == KeyCode.ENTER || key.code() == KeyCode.ESCAPE) {
            seek = null;
            return Optional.empty();
        }
        // Backspace or Ctrl+U on an empty text starts from the first term again.
        boolean clearsEmpty = input.text().isEmpty()
                && (key.code() == KeyCode.BACKSPACE
                        || (key.hasCtrl() && key.code() == KeyCode.CHAR && key.codePoint() == 'u'));
        if (input.handleKey(key, LineInput::wordStart) != LineInput.Edit.CHANGED && !clearsEmpty) {
            return Optional.empty();
        }
        return model.seek(input.text());
    }

    private Optional<Request> moveSelection(KeyEvent key) {
        return switch (model.focus()) {
            case FIELDS -> moveField(key);
            case TERMS -> moveTerm(key);
            case POSTINGS -> movePosting(key);
        };
    }

    private Optional<Request> moveField(KeyEvent key) {
        OptionalInt row = Selection.moved(model.fieldRow(), model.fields().size(), key);
        return row.isEmpty() ? Optional.empty() : model.selectField(row.getAsInt());
    }

    /** Moves in the middle column: the graph's rows, the tree's cells or the terms. */
    private Optional<Request> moveTerm(KeyEvent key) {
        if (model.showsGraph()) {
            KnnGraphTree knnTree = model.knnTree();
            if (knnTree != null) {
                Selection.moved(knnTree.selected(), knnTree.visible().size(), key)
                        .ifPresent(model::selectGraphRow);
            }
            return Optional.empty();
        }
        if (model.showsPoints()) {
            PointTree pointTree = model.pointTree();
            if (pointTree != null) {
                Selection.moved(pointTree.selected(), pointTree.visible().size(), key)
                        .ifPresent(model::selectCell);
            }
            return Optional.empty();
        }
        TermList terms = model.terms();
        if (terms == null) {
            return Optional.empty();
        }
        OptionalInt row = Selection.moved(terms.selected(), terms.entries().size(), key);
        return row.isEmpty() ? Optional.empty() : model.selectTerm(row.getAsInt());
    }

    /** Moves in the right column: a node's neighbours, a leaf's points or the postings. */
    private Optional<Request> movePosting(KeyEvent key) {
        if (model.showsGraph()) {
            KnnGraphTree knnTree = model.knnTree();
            if (knnTree != null) {
                knnTree.shown()
                        .ifPresent(shown -> Selection.moved(
                                        shown.selected(), shown.neighbours().size(), key)
                                .ifPresent(model::selectNeighbour));
            }
            return Optional.empty();
        }
        if (model.showsPoints()) {
            PointTree pointTree = model.pointTree();
            PointTree.Node leaf = pointTree == null ? null : pointTree.leaf();
            if (pointTree != null && leaf != null) {
                Selection.moved(
                                pointTree.pointSelected(),
                                Objects.requireNonNull(leaf.points()).size(),
                                key)
                        .ifPresent(model::selectPoint);
            }
            return Optional.empty();
        }
        PostingList postings = model.postings();
        if (postings == null) {
            return Optional.empty();
        }
        OptionalInt row =
                Selection.moved(postings.selected(), postings.postings().size(), key);
        return row.isEmpty() ? Optional.empty() : model.selectPosting(row.getAsInt());
    }

    /** The scroll of {@code list}, one of the model's lists or trees. */
    private TableState table(Object list) {
        return tables.computeIfAbsent(list, _ -> new TableState());
    }

    /** The scroll of the points of {@code tree}'s leaf. */
    private TableState pointTable(PointTree tree) {
        return pointTables.computeIfAbsent(tree, _ -> new TableState());
    }

    /** The term {@code terms} start from, as the title shows it. */
    private static String fromText(BytesValue from) {
        return TextFormat.bytesText(from.value(), from.binary());
    }

    public void render(Frame frame, Rect area) {
        if (model.fields().isEmpty()) {
            message(frame, area, " Fields ", true, "No field has postings, points or vectors.");
            return;
        }
        int nameWidth = model.fields().stream()
                .map(Terms::fieldLabel)
                .mapToInt(label -> label.codePointCount(0, label.length()))
                .max()
                .orElse(0);
        List<Rect> columns = Layout.horizontal()
                .constraints(
                        Constraint.length(Math.clamp((long) nameWidth + 4, 12, FIELDS_MAX_WIDTH)),
                        Constraint.fill(),
                        Constraint.length(model.showsGraph() ? neighboursWidth() : POSTINGS_WIDTH))
                .split(area);
        renderFields(frame, columns.get(0));
        if (model.showsGraph()) {
            renderGraph(frame, columns.get(1));
            renderNeighbours(frame, columns.get(2));
            return;
        }
        if (model.showsPoints()) {
            renderPointTree(frame, columns.get(1));
            renderLeaf(frame, columns.get(2));
            return;
        }
        renderTerms(frame, columns.get(1));
        renderPostings(frame, columns.get(2));
    }

    /**
     * A field's name, for its points row with their dimensions and bytes, such as {@code pt 1×8}, and
     * for its graph row with its vectors' dimension, such as {@code hnsw 8d}.
     */
    private static String fieldLabel(FieldRow row) {
        String name = TextFormat.escapeControl(row.field().name());
        return switch (row.kind()) {
            case TERMS -> name;
            case POINTS ->
                name + " pt " + row.field().pointDimensionCount() + "×"
                        + row.field().pointNumBytes();
            case GRAPH -> name + " hnsw " + row.field().vectorDimension() + "d";
        };
    }

    private void renderFields(Frame frame, Rect area) {
        boolean focused = model.focus() == Column.FIELDS;
        List<Row> rows = model.fields().stream()
                .map(row -> {
                    if (row.kind() == RowKind.TERMS) {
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
        fieldTable.select(model.fieldRow());
        Table table = table(rows, focused)
                .widths(Constraint.fill())
                .block(panel(" Fields ", focused))
                .build();
        frame.renderStatefulWidget(table, area, fieldTable);
    }

    private void renderTerms(Frame frame, Rect area) {
        boolean focused = model.focus() == Column.TERMS;
        TermList terms = model.terms();
        if (terms == null) {
            frame.renderWidget(panel(" Terms ", focused), area);
            return;
        }
        String field = TextFormat.firstChars(TextFormat.escapeControl(terms.field()), 30);
        BytesValue from = terms.from();
        String error = terms.error();
        String title;
        if (seek != null) {
            title = " " + field + " from " + TextFormat.escapeControl(seek.before()) + "▏"
                    + TextFormat.escapeControl(seek.after()) + " ";
        } else if (from != null) {
            title = " " + field + " from " + fromText(from) + " (/ seeks) ";
        } else {
            title = " " + field + " (/ seeks) ";
        }
        if (terms.entries().isEmpty()) {
            String text;
            if (error != null) {
                text = "Cannot read the terms: " + error;
            } else if (from != null) {
                text = "No term from there on.";
            } else {
                text = "The field has no terms.";
            }
            message(frame, area, title, focused, text);
            return;
        }
        int docsWidth = Selection.numberWidth(terms.entries().stream().mapToLong(TermEntry::docFreq));
        int freqWidth = Selection.numberWidth(terms.entries().stream().mapToLong(TermEntry::totalTermFreq));
        Row header = Row.from(Cell.from("Term"), right("Docs", docsWidth), right("Freq", freqWidth))
                .style(Palette.current().heading());
        List<Row> rows = new ArrayList<>();
        for (TermEntry entry : terms.entries()) {
            rows.add(Row.from(
                    Cell.from(TextFormat.bytesText(entry.term(), entry.binary())),
                    right(Integer.toString(entry.docFreq()), docsWidth),
                    right(Long.toString(entry.totalTermFreq()), freqWidth)));
        }
        tailRow(terms.next() != null, error).ifPresent(rows::add);
        TableState termsTable = table(terms);
        termsTable.select(terms.selected());
        Table table = table(rows, focused)
                .widths(Constraint.fill(), Constraint.length(docsWidth), Constraint.length(freqWidth))
                .header(header)
                .block(panel(title, focused))
                .build();
        frame.renderStatefulWidget(table, area, termsTable);
    }

    private void renderPostings(Frame frame, Rect area) {
        boolean focused = model.focus() == Column.POSTINGS;
        PostingList postings = model.postings();
        if (postings == null) {
            frame.renderWidget(panel(" Postings ", focused), area);
            return;
        }
        PostingsFilter filter = postings.filter();
        boolean onlyMatches = filter != null && filter.onlyMatches();
        String title = postingsTitle(postings, onlyMatches);
        if (postings.postings().isEmpty()) {
            message(frame, area, title, focused, noPostingsText(postings, onlyMatches));
            return;
        }
        boolean marked = filter != null && !onlyMatches;
        int docWidth = Selection.numberWidth(postings.postings().stream().mapToLong(Posting::docId)) + (marked ? 2 : 0);
        Row header = Row.from(right("Doc", docWidth), right("Freq", 4), Cell.from(""))
                .style(Palette.current().heading());
        List<Row> rows = new ArrayList<>();
        for (Posting posting : postings.postings()) {
            rows.add(postingRow(posting, marked, docWidth));
        }
        tailRow(postings.nextDoc() != null, postings.error()).ifPresent(rows::add);
        TableState postingsTable = table(postings);
        postingsTable.select(postings.selected());
        Table table = table(rows, focused)
                .widths(Constraint.length(docWidth), Constraint.length(4), Constraint.fill())
                .header(header)
                .block(panel(title, focused))
                .build();
        frame.renderStatefulWidget(table, area, postingsTable);
    }

    private static String postingsTitle(PostingList postings, boolean onlyMatches) {
        if (postings.filter() == null) {
            return POSTINGS_TITLE + postings.docFreq() + ") ";
        }
        return POSTINGS_TITLE + postings.docFreq() + (onlyMatches ? ") · filter only " : ") · • filter ");
    }

    private static String noPostingsText(PostingList postings, boolean onlyMatches) {
        String error = postings.error();
        if (error != null) {
            return "Cannot read the postings: " + error;
        }
        return onlyMatches ? "No postings in the filter." : "No postings.";
    }

    /** A posting; {@code marked}, it is marked in the filter, or dimmed outside it. */
    private static Row postingRow(Posting posting, boolean marked, int docWidth) {
        boolean in = posting.inFilter().orElse(false);
        boolean out = !posting.inFilter().orElse(true);
        String mark = marked && in ? "• " : "";
        Row row = Row.from(
                right(mark + posting.docId(), docWidth),
                right(
                        posting.freq().isPresent()
                                ? Integer.toString(posting.freq().getAsInt())
                                : "-",
                        4),
                posting.deleted() ? Cell.from("deleted").style(Palette.current().error()) : Cell.from(""));
        return marked && out ? row.style(Palette.current().muted()) : row;
    }

    private void renderPointTree(Frame frame, Rect area) {
        boolean focused = model.focus() == Column.TERMS;
        IndexField field = model.selectedPointField().orElseThrow();
        PointTree pointTree = model.pointTree();
        String name = TextFormat.firstChars(TextFormat.escapeControl(field.name()), 30);
        int width = area.width() - 2;
        if (pointTree == null) {
            frame.renderWidget(panel(fitTitle(name, "", List.of(), width), focused), area);
            return;
        }
        PointFormat format = pointFormats.of(field);
        GetPointTreeResult tree = pointTree.tree();
        if (tree == null) {
            message(
                    frame,
                    area,
                    fitTitle(name, "", List.of(), width),
                    focused,
                    "Cannot read the points: " + Objects.requireNonNullElse(pointTree.error(), ""));
            return;
        }
        // A note goes first, where a narrow title doesn't cut it.
        String points = TextFormat.count(tree.size(), "point");
        String as = " · as " + format.label();
        String title = fitTitle(
                name,
                note() != null ? " · " + note() : "",
                List.of(
                        " · " + TextFormat.count(tree.segments().size(), "segment") + " · " + points + " in "
                                + TextFormat.count(tree.docCount(), "doc") + as,
                        " · " + points + " in " + TextFormat.count(tree.docCount(), "doc") + as,
                        as),
                width);
        if (pointTree.segments().isEmpty()) {
            message(frame, area, title, focused, "The field has no points.");
            return;
        }
        List<PointTree.Node> visible = pointTree.visible();
        pointTree.clampSelection();
        List<Row> rows = new ArrayList<>();
        Style dim = Palette.current().muted();
        for (PointTree.Node node : visible) {
            String marker;
            if (Boolean.TRUE.equals(node.leaf())) {
                marker = "•";
            } else if (node.expanded()) {
                marker = "▾";
            } else {
                marker = "▸";
            }
            List<Span> spans = new ArrayList<>();
            spans.add(Span.raw("  ".repeat(node.depth()) + marker + " "));
            if (node.name() != null || node.depth() == 0) {
                spans.add(Span.styled(
                        Objects.requireNonNullElse(node.name(), "#" + node.segment()) + "  ",
                        Palette.current().heading()));
            }
            spans.add(Span.raw(node.size() + " pts  "));
            spans.add(Span.styled(format.format(node.min()) + " … " + format.format(node.max()), dim));
            if (node.loading()) {
                spans.add(Span.styled("  …", dim));
            }
            Optional.ofNullable(node.error())
                    .ifPresent(error -> spans.add(Span.styled(
                            "  cannot read it: " + error, Palette.current().error())));
            rows.add(Row.from(Cell.from(Line.from(spans))));
        }
        TableState treeTable = table(pointTree);
        treeTable.select(pointTree.selected());
        Table table = table(rows, focused)
                .widths(Constraint.fill())
                .block(panel(title, focused))
                .build();
        frame.renderStatefulWidget(table, area, treeTable);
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

    private void renderLeaf(Frame frame, Rect area) {
        boolean focused = model.focus() == Column.POSTINGS;
        PointTree pointTree = model.pointTree();
        PointTree.Node leaf = pointTree == null ? null : pointTree.leaf();
        if (pointTree == null || leaf == null) {
            message(frame, area, " Points ", focused, "⏎ on a leaf (•) shows its points.");
            return;
        }
        PointFormat format = pointFormats.of(model.selectedPointField().orElseThrow());
        List<LeafPoint> points = Objects.requireNonNull(leaf.points());
        String title = leaf.pointsCut()
                ? " Points (" + points.size() + " of " + leaf.size() + ") "
                : " Points (" + points.size() + ") ";
        int docWidth = Selection.numberWidth(points.stream().mapToLong(LeafPoint::docId));
        Row header = Row.from(right("Doc", docWidth), Cell.from("Value"))
                .style(Palette.current().heading());
        List<Row> rows = new ArrayList<>();
        for (LeafPoint point : points) {
            Row row =
                    Row.from(right(Integer.toString(point.docId()), docWidth), Cell.from(format.format(point.value())));
            rows.add(point.deleted() ? row.style(Palette.current().error()) : row);
        }
        TableState leafTable = pointTable(pointTree);
        leafTable.select(pointTree.pointSelected());
        Table table = table(rows, focused)
                .widths(Constraint.length(docWidth), Constraint.fill())
                .header(header)
                .block(panel(title, focused))
                .build();
        frame.renderStatefulWidget(table, area, leafTable);
    }

    private void renderGraph(Frame frame, Rect area) {
        boolean focused = model.focus() == Column.TERMS;
        IndexField field = model.selectedVectorField().orElseThrow();
        KnnGraphTree knnTree = model.knnTree();
        String name = TextFormat.firstChars(TextFormat.escapeControl(field.name()), 30);
        int width = area.width() - 2;
        if (!model.features().contains(Feature.KNN_GRAPH)) {
            message(
                    frame,
                    area,
                    fitTitle(name, "", List.of(), width),
                    focused,
                    "The runtime that reads this index doesn't read HNSW graphs.");
            return;
        }
        if (knnTree == null) {
            frame.renderWidget(panel(fitTitle(name, "", List.of(), width), focused), area);
            return;
        }
        GetKnnGraphResult graph = knnTree.graph();
        if (graph == null) {
            message(
                    frame,
                    area,
                    fitTitle(name, "", List.of(), width),
                    focused,
                    "Cannot read the graphs: " + Objects.requireNonNullElse(knnTree.error(), ""));
            return;
        }
        String vectors = TextFormat.count(
                graph.segments().stream().mapToLong(KnnGraphSegment::vectors).sum(), "vector");
        String similarity = " · " + graph.similarity().name().toLowerCase(java.util.Locale.ROOT);
        String title = fitTitle(
                name,
                note() != null ? " · " + note() : "",
                List.of(
                        " · " + TextFormat.count(graph.segments().size(), "segment") + " · " + vectors + similarity,
                        " · " + vectors + similarity,
                        similarity),
                width);
        if (knnTree.segments().isEmpty()) {
            message(frame, area, title, focused, "No segment has vectors in the field.");
            return;
        }
        List<KnnGraphTree.Item> visible = knnTree.visible();
        knnTree.clampSelection();
        List<Row> rows = new ArrayList<>();
        Style dim = Palette.current().muted();
        for (KnnGraphTree.Item item : visible) {
            Row row = Row.from(Cell.from(Line.from(itemSpans(item, dim))));
            rows.add(deleted(item) ? row.style(Palette.current().error()) : row);
        }
        TableState graphTable = table(knnTree);
        graphTable.select(knnTree.selected());
        Table table = table(rows, focused)
                .widths(Constraint.fill())
                .block(panel(title, focused))
                .build();
        frame.renderStatefulWidget(table, area, graphTable);
    }

    /** A row of the graph tree: a segment, its entry point, a level or a node of it. */
    private static List<Span> itemSpans(KnnGraphTree.Item item, Style dim) {
        List<Span> spans = new ArrayList<>();
        switch (item) {
            case KnnGraphTree.Item.SegmentItem segment -> {
                KnnGraphSegment info = segment.segment().info();
                String marker = segment.segment().expanded() ? "▾ " : "▸ ";
                spans.add(Span.raw(info.shape().isEmpty() ? "  " : marker));
                spans.add(Span.styled(
                        info.name().orElse("#" + info.segment()) + "  ",
                        Palette.current().heading()));
                spans.add(Span.raw(TextFormat.count(info.vectors(), "vector")));
                spans.add(Span.styled(info.shape().map(Terms::shapeText).orElse(" · no graph"), dim));
            }
            case KnnGraphTree.Item.EntryItem entry -> {
                spans.add(Span.styled("    entry  ", dim));
                spans.add(Span.raw(nodeText(entry.node())));
            }
            case KnnGraphTree.Item.LevelItem levelItem -> {
                KnnGraphTree.Level level = levelItem.level();
                spans.add(Span.raw("  " + (level.expanded() ? "▾" : "▸") + " L" + level.number() + "  "));
                spans.add(Span.raw(TextFormat.count(level.total(), "node")));
                if (level.loading()) {
                    spans.add(Span.styled("  …", dim));
                }
                Optional.ofNullable(level.error())
                        .ifPresent(error -> spans.add(Span.styled(
                                "  cannot read it: " + error, Palette.current().error())));
            }
            case KnnGraphTree.Item.NodeItem nodeItem -> {
                spans.add(Span.raw("      " + nodeText(nodeItem.node())));
                if (nodeItem.node().topLevel() > nodeItem.level().number()) {
                    spans.add(Span.styled(" · top L" + nodeItem.node().topLevel(), dim));
                }
            }
            case KnnGraphTree.Item.MoreItem more ->
                spans.add(Span.styled(
                        "      ⏎ more (" + more.level().nodes().size() + " of "
                                + more.level().total() + ")",
                        dim));
        }
        return spans;
    }

    private static boolean deleted(KnnGraphTree.Item item) {
        return switch (item) {
            case KnnGraphTree.Item.EntryItem entry -> entry.node().deleted();
            case KnnGraphTree.Item.NodeItem nodeItem -> nodeItem.node().deleted();
            default -> false;
        };
    }

    /** A graph's levels and M, such as {@code · 3 levels · M 16}. */
    private static String shapeText(KnnGraphShape shape) {
        String levels = " · " + TextFormat.count(shape.levelSizes().size(), "level");
        return shape.maxConn().isPresent() ? levels + " · M " + shape.maxConn().getAsInt() : levels;
    }

    /** A node, such as {@code ord 17 · doc 42}, and whether its document is deleted. */
    private static String nodeText(KnnGraphNode node) {
        return "ord " + node.ord() + " · doc " + node.docId() + (node.deleted() ? " · deleted" : "");
    }

    /**
     * The width of the neighbours column: as wide as the graphs' largest ordinal and document need,
     * from the postings' width to {@link #NEIGHBOURS_WIDTH}, which leaves a narrow terminal's middle
     * column the rest.
     */
    private int neighboursWidth() {
        KnnGraphTree knnTree = model.knnTree();
        GetKnnGraphResult graph = knnTree == null ? null : knnTree.graph();
        if (graph == null) {
            return POSTINGS_WIDTH;
        }
        List<KnnGraphSegment> segments = graph.segments();
        int ordWidth = Selection.numberWidth(segments.stream().mapToLong(segment -> segment.vectors() - 1L));
        int docWidth = Selection.numberWidth(
                segments.stream().mapToLong(segment -> segment.docBase() + segment.maxDoc() - 1L));
        return Math.clamp((long) NEIGHBOURS_FIXED_WIDTH + ordWidth + docWidth, POSTINGS_WIDTH, NEIGHBOURS_WIDTH);
    }

    private void renderNeighbours(Frame frame, Rect area) {
        boolean focused = model.focus() == Column.POSTINGS;
        KnnGraphTree knnTree = model.knnTree();
        Optional<KnnGraphTree.Shown> shown = knnTree == null ? Optional.empty() : knnTree.shown();
        Optional<String> error = knnTree == null ? Optional.empty() : Optional.ofNullable(knnTree.nodeError());
        if (shown.isEmpty()) {
            String text = error.map(e -> "Cannot read the node: " + e).orElse("⏎ on a node shows its neighbours.");
            message(frame, area, " Neighbours ", focused, text);
            return;
        }
        GetKnnGraphNodeResult node = shown.get().node();
        List<String> ords = Objects.requireNonNull(knnTree).path().stream()
                .map(step -> Integer.toString(step.node().node().ord()))
                .toList();
        // A step that failed says so in the title, which the walk's ordinals give otherwise.
        String title = error.map(e -> TextFormat.firstChars(" cannot read the node: " + e, area.width() - 3) + " ")
                .orElseGet(() -> walkTitle(ords, area.width() - 2));
        List<KnnGraphNeighbour> neighbours = shown.get().neighbours();
        int ordWidth = Math.max(
                3,
                Selection.numberWidth(LongStream.concat(
                        LongStream.of(node.node().ord()),
                        neighbours.stream().mapToLong(n -> n.node().ord()))));
        int docWidth = Math.max(
                3,
                Selection.numberWidth(LongStream.concat(
                        LongStream.of(node.node().docId()),
                        neighbours.stream().mapToLong(n -> n.node().docId()))));
        Row header = Row.from(
                        Cell.from("Lvl"),
                        right("Ord", ordWidth),
                        right("Doc", docWidth),
                        Cell.from("Top"),
                        right("Score", 6))
                .style(Palette.current().heading());
        List<Row> rows = new ArrayList<>();
        // The node itself first, then each level's neighbours, the level on the first of them.
        Row self = Row.from(
                        Cell.from("node"),
                        right(Integer.toString(node.node().ord()), ordWidth),
                        right(Integer.toString(node.node().docId()), docWidth),
                        Cell.from("L" + node.node().topLevel()),
                        Cell.from(""))
                .style(
                        node.node().deleted()
                                ? Palette.current()
                                        .heading()
                                        .patch(Palette.current().error())
                                : Palette.current().heading());
        rows.add(self);
        int selectedRow = addLevelRows(rows, node, shown.get().selected(), ordWidth, docWidth);
        TableState neighboursTable = table(shown.get());
        neighboursTable.select(neighbours.isEmpty() ? 0 : selectedRow);
        Table table = table(rows, focused)
                .widths(
                        Constraint.length(4),
                        Constraint.length(ordWidth),
                        Constraint.length(docWidth),
                        Constraint.length(3),
                        Constraint.length(6))
                .header(header)
                .block(panel(title, focused))
                .build();
        frame.renderStatefulWidget(table, area, neighboursTable);
    }

    /**
     * Adds each level's neighbours, the level on the first of them, and returns the row of neighbour
     * {@code selected}.
     */
    private static int addLevelRows(
            List<Row> rows, GetKnnGraphNodeResult node, int selected, int ordWidth, int docWidth) {
        Style dim = Palette.current().muted();
        int selectedRow = 0;
        int index = 0;
        for (KnnGraphLevel level : node.levels()) {
            if (level.neighbours().isEmpty()) {
                rows.add(Row.from(Cell.from("L" + level.level()), Cell.from("none"))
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
    static String walkTitle(List<String> ords, int width) {
        for (int from = 0; from < ords.size(); from++) {
            String title =
                    " ord " + (from > 0 ? "… › " : "") + String.join(" › ", ords.subList(from, ords.size())) + " ";
            if (CharWidth.of(title) <= width || from == ords.size() - 1) {
                return title;
            }
        }
        return " Neighbours ";
    }

    private @Nullable String note() {
        return model.note();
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
    private static String termsOnly(KeyEvent key) {
        if (key.isChar('/')) {
            return "/ seeks terms only";
        }
        return "E exports terms only";
    }
}
