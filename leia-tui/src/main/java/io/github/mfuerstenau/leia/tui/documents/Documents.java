package io.github.mfuerstenau.leia.tui.documents;

import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.DO;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.FIND;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.MOVE;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.SHOW;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.SORT;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.highlight;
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
import dev.tamboui.widgets.block.Title;
import dev.tamboui.widgets.paragraph.Paragraph;
import dev.tamboui.widgets.table.Cell;
import dev.tamboui.widgets.table.Row;
import dev.tamboui.widgets.table.Table;
import dev.tamboui.widgets.table.TableState;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel;
import io.github.mfuerstenau.leia.client.documents.DocumentsViews;
import io.github.mfuerstenau.leia.client.documents.NumberFormat;
import io.github.mfuerstenau.leia.client.values.FieldFlags;
import io.github.mfuerstenau.leia.client.values.PointFormat;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsFilter;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsJump;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsJumpKind;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsMatches;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsNormLength;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsPositions;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsRebuild;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsRebuildState;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsRow;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsSegment;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsSort;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsTermVector;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsValueOpen;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsView;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsWalk;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsHit;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.DocValues;
import io.github.mfuerstenau.leia.protocol.document.DocumentField;
import io.github.mfuerstenau.leia.protocol.document.KnnVector;
import io.github.mfuerstenau.leia.protocol.document.ReconstructedField;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.document.TermPosition;
import io.github.mfuerstenau.leia.protocol.document.TermVectorTerm;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.points.PointValue;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.search.FieldMatches;
import io.github.mfuerstenau.leia.protocol.search.HighlightOptions;
import io.github.mfuerstenau.leia.protocol.search.ValueHighlight;
import io.github.mfuerstenau.leia.tui.points.PointFormats;
import io.github.mfuerstenau.leia.tui.prompt.LineInput;
import io.github.mfuerstenau.leia.tui.search.Search;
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
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The documents screen: one document of the open index at a time, field by field, as {@code
 * getDocument} reports it (ADR 0006), with a panel for the selected field's values and its term
 * vector. A document opened from the terms screen also shows where the term occurs in it, and
 * {@code [}/{@code ]} step through the term's other documents. {@code v} opens the selected field's
 * values in the {@link Viewer}, and {@code I} rebuilds the terms the field was indexed with (ADR
 * 0029). Through a filter, ←/→ step through the documents that match a query only (ADR 0031).
 *
 * <p>What it shows is the {@link DocumentsView} of the documents screen's session in leia-client
 * (ADR 0140, ADR 0142); this class draws it and turns the keys into {@link Input}s, the session's
 * operations and the jumps to other screens. It keeps the viewer, the prompts, the focus and the
 * scroll. The app holds the keys while an operation waits for its answer.
 */
// A screen that wires its own forms and popups (ADR 0088)
@SuppressWarnings("java:S6539")
public final class Documents {

    /** The words of the app, in its language. */
    private final Words words;

    /** From this width on, the details panel is next to the fields instead of below them. */
    private static final int SIDE_BY_SIDE_WIDTH = 130;

    /** The width of the details panel next to the fields. */
    private static final int DETAILS_PANEL_WIDTH = 64;

    /** The value column shows at most this many characters of a value. */
    private static final int SUMMARY_CHARS = 200;

    /** The details show at most this many characters of a stored value, and this many lines. */
    private static final int DETAIL_VALUE_CHARS = 2000;

    private static final int DETAIL_VALUE_LINES = 20;

    /** Vector components on one line of the details. */
    static final int VECTOR_LINE = 4;

    /** The name column is at most this wide. */
    private static final int NAME_MAX_WIDTH = 32;

    private static final int COLUMN_SPACING = 2;

    /** A space and {@code ▲} or {@code ▼} after the title of the sorted column. */
    private static final int SORT_MARKER_WIDTH = 2;

    /** What a key asks of the documents screen's session or of the app. */
    public sealed interface Input {

        /** Shows document {@code docId}, as the {@code i} prompt asks. */
        record ShowDocument(int docId) implements Input {}

        /** ←/→: the previous or next document, through the filter or within the pinned segment. */
        record Step(boolean forward) implements Input {}

        /** {@code [}/{@code ]}: the previous or next document of {@code walk}, on another screen. */
        record Walk(DocumentsWalk walk, boolean forward) implements Input {}

        /** {@code <}/{@code >}: the first document of the previous or next segment. */
        record StepSegment(boolean forward) implements Input {}

        /** {@code P}: pins the document's segment, or unpins it. */
        record Pin(boolean pinned) implements Input {}

        /** Selects row {@code row}. */
        record SelectRow(int row) implements Input {}

        /** Selects the field that {@code text} finds, as the field seek changes. */
        record Seek(String text) implements Input {}

        /** Sorts the rows, hides the empty ones, or reads the doc values' numbers otherwise. */
        record Arrange(DocumentsSort sort, boolean descending, boolean hideEmpty, DocValuesNumber numbers)
                implements Input {}

        /** Enter: fetches the selected field's term vector. */
        record OpenRow() implements Input {}

        /** {@code I}: rebuilds the selected field's indexed terms and points. */
        record Rebuild() implements Input {}

        /** {@code b}: forgets the filter. */
        record ClearFilter() implements Input {}

        /** Asks where to export document {@code docId} to (ADR 0030). */
        record Export(int docId) implements Input {}

        /** Goes where {@code jump} leads (ADR 0052, ADR 0120). */
        record Jump(DocumentsJump jump) implements Input {}

        /** The viewer fetches a stored value whole, which {@code getDocument} cut. */
        record FetchValue(int docId, String field, int index) implements Input {}

        /** Puts this text on the clipboard. */
        record Copy(String text) implements Input {}

        /** Analyzes a value on the analysis screen (ADR 0014). */
        record Analyze(int docId, String field, String text) implements Input {}

        /** Opens the go-to menu with the viewer's jumps (ADR 0120). */
        record GoTo() implements Input {}

        /** Opens the key list with the viewer's keys. */
        record Help() implements Input {}

        /** A key that the index lacks a feature for (ADR 0044); {@code what} names it. */
        record Unsupported(String what) implements Input {}

        /** A key that changed only what the screen draws itself. */
        record Consumed() implements Input {}
    }

    /** What the navigation keys move. */
    private enum Focus {
        FIELDS,
        DETAILS
    }

    /** The go-to-document prompt. */
    private static final class DocIdPrompt {
        final LineInput input = new LineInput("");

        /** Or null. */
        @Nullable
        String error;
    }

    /** What the index can do (ADR 0044). */
    private Set<Feature> features;

    /** The session's view shown; null before the session started. */
    private @Nullable DocumentsView view;

    private final TableState table = new TableState();

    private Focus focus = Focus.FIELDS;

    /** The first line of the details panel that is shown. */
    private int detailsScroll;

    /** Or null. */
    private @Nullable DocIdPrompt prompt;

    /** The text typed into the field seek while it is open; null otherwise. */
    private @Nullable LineInput seek;

    /** The format of each point field, shared with the terms screen (ADR 0041). */
    private PointFormats pointFormats = new PointFormats();

    /** The values of the selected field, viewed over the whole screen; or null. */
    private @Nullable Viewer viewer;

    /** The delimiters the viewer last split values at, for the next viewer. */
    private Viewer.Delimiters delimiters = Viewer.Delimiters.DEFAULT;

    /** Whether the viewer shows the next document from its last value: it stepped back into it. */
    private boolean viewerAtLast;

    /** The serial of the value to view that the viewer opened on last (ADR 0142). */
    private long openedValue;

    /** What a jump that goes nowhere said; until the next key. */
    private @Nullable String note;

    /** Offers only the keys that {@code features} allow (ADR 0044). */
    public Documents(Words words, Set<Feature> features) {
        this.words = words;
        this.features = Set.copyOf(features);
    }

    /** Offers only the keys that {@code features} allow from now on, as after a reopen (ADR 0060). */
    public Documents withFeatures(Set<Feature> features) {
        this.features = Set.copyOf(features);
        return this;
    }

    /** Shows points in {@code formats}, which the terms screen shares. */
    public Documents withPointFormats(PointFormats formats) {
        this.pointFormats = formats;
        return this;
    }

    private boolean supports(Feature needed) {
        return features.contains(needed);
    }

    /** The session's view shown; null before the session started. */
    public @Nullable DocumentsView view() {
        return view;
    }

    /** The session's id; 0 before it started. */
    public long session() {
        return view == null ? 0 : view.session();
    }

    /** Whether keys wait: for the session to start. */
    public boolean waiting() {
        return view == null;
    }

    /** Whether a fetch of the session's is under way. */
    public boolean loading() {
        return view != null && view.loading();
    }

    /** Whether a rebuild is asked for or runs. */
    public boolean rebuilding() {
        return view != null && view.rebuilding();
    }

    /** Whether the filter is being built. */
    public boolean filterBuilding() {
        return view != null && view.filter().map(DocumentsFilter::building).orElse(false);
    }

    /** What {@code [}/{@code ]} step through, if anything. */
    public Optional<DocumentsWalk> walk() {
        return view == null ? Optional.empty() : view.walk();
    }

    /**
     * Shows {@code shown}, unless it is of another session or not newer than the one shown: another
     * document scrolls the details back up, and the viewer shows its field in it (ADR 0142). A value
     * that {@code viewDocumentsMatches} asked for opens in the viewer.
     *
     * @return the viewer's fetch of that value whole, if it is cut, or the selection of the viewer's
     *     field, which the selection left in a document that hid it
     */
    public Optional<Input> show(DocumentsView shown) {
        DocumentsView before = view;
        if (before != null && (shown.session() != before.session() || shown.version() <= before.version())) {
            return Optional.empty();
        }
        view = shown;
        boolean another = before == null || before.shown() != shown.shown();
        if (before == null || another || !before.selectedRow().equals(shown.selectedRow())) {
            detailsScroll = 0;
        }
        if (shown.rows().isEmpty()) {
            seek = null;
        }
        Optional<DocumentsValueOpen> open = shown.valueToOpen();
        if (open.isPresent() && open.get().serial() > openedValue) {
            openedValue = open.get().serial();
            return openValue(open.get());
        }
        Viewer shownViewer = viewer;
        if (shownViewer == null) {
            return Optional.empty();
        }
        shownViewer.browse(browse(shown));
        Optional<FieldMatches> matches = fieldMatches(shown, shownViewer.field());
        if (another || before == null) {
            OptionalInt row = rowOf(shown, shownViewer.field());
            shownViewer.follow(
                    shown.docId(),
                    row.isPresent()
                            ? viewerValues(shown.rows().get(row.getAsInt()).field())
                            : List.of(),
                    viewerAtLast,
                    matches.map(FieldMatches::values).orElse(List.of()));
            viewerAtLast = false;
            // The selection follows the viewer's field, so that its matches come and Esc ends on it;
            // but a term hit's field is selected on purpose.
            if (row.isPresent() && !shown.selectedRow().equals(row) && !shown.hitShown()) {
                return Optional.of(new Input.SelectRow(row.getAsInt()));
            }
        } else if (matches.isPresent() && !matches.equals(fieldMatches(before, shownViewer.field()))) {
            shownViewer.highlight(matches.get().values());
        }
        return shownViewer.fetch().flatMap(this::viewerInput);
    }

    /** The row of {@code field} in {@code shown}, if it shows it. */
    private static OptionalInt rowOf(DocumentsView shown, String field) {
        List<DocumentsRow> rows = shown.rows();
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).field().name().equals(field)) {
                return OptionalInt.of(i);
            }
        }
        return OptionalInt.empty();
    }

    /** The matches of the search hit in {@code field}, if it is the selected one and has some. */
    private static Optional<FieldMatches> fieldMatches(DocumentsView shown, String field) {
        return shown.matches()
                .flatMap(DocumentsMatches::selected)
                .filter(matches ->
                        matches.field().equals(field) && !matches.values().isEmpty());
    }

    /** How the viewer steps through the documents, as the view says: what it is in, and its walk. */
    private Viewer.Browse browse(DocumentsView shown) {
        String pinned = shown.pinned().isPresent()
                ? words.t(
                        "tui-documents-pinned-segment",
                        Arg.text(
                                "segment",
                                shown.segments().get(shown.pinned().getAsInt()).name()))
                : null;
        String where = Stream.of(
                        shown.deleted() ? words.t("common-deleted") : null,
                        pinned,
                        words.text(shown.note()).orElse(null),
                        shown.filter().map(filter -> words.text(filter.title())).orElse(null))
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" · "));
        return new Viewer.Browse(
                where,
                shown.walk().orElse(null),
                !shown.segments().isEmpty(),
                shown.pinned().isPresent());
    }

    /** Opens the viewer on the value that {@code viewDocumentsMatches} asked for, with its matches. */
    private Optional<Input> openValue(DocumentsValueOpen open) {
        Optional<DocumentField> selected =
                selectedField().filter(field -> field.name().equals(open.field()));
        if (selected.isEmpty()) {
            return Optional.empty();
        }
        closeViewer();
        Viewer opened = Viewer.withMatches(
                words,
                open.docId(),
                open.field(),
                viewerValues(selected.get()),
                delimiters,
                open.index(),
                open.spans(),
                open.matchCount());
        opened.browse(browse(Objects.requireNonNull(view)));
        viewer = opened;
        return opened.fetch().flatMap(this::viewerInput);
    }

    public void storedValueLoaded(int docId, String field, int index, StoredValue value) {
        if (viewer != null) {
            viewer.loaded(docId, field, index, value);
        }
    }

    public void storedValueFailed(int docId, String field, int index, String error) {
        if (viewer != null) {
            viewer.failed(docId, field, index, error);
        }
    }

    /** The field under the selection. */
    Optional<DocumentField> selectedField() {
        return view == null ? Optional.empty() : DocumentsViews.selectedField(view);
    }

    private Optional<DocumentsRow> selectedRow() {
        return view == null ? Optional.empty() : DocumentsViews.selectedRow(view);
    }

    private List<DocumentsRow> rows() {
        return view == null ? List.of() : view.rows();
    }

    private int maxDoc() {
        return view == null ? 0 : view.maxDoc();
    }

    private NumberFormat numbers() {
        return view == null ? NumberFormat.LONG : NumberFormat.of(view.numbers());
    }

    /** Whether the go-to-document prompt, the field seek or the viewer takes the keys, Esc included. */
    public boolean prompting() {
        return prompt != null || seek != null || viewer != null;
    }

    /**
     * Whether a line takes the keys as they are typed: the go-to-document prompt, the field seek or
     * the viewer's delimiter form. The viewer's other keys may step to another document, so they
     * wait for the operation before them, as the screen's own do.
     */
    public boolean typing() {
        return prompt != null || seek != null || (viewer != null && viewer.typing());
    }

    /** Whether the field seek takes the keys. */
    public boolean seeking() {
        return seek != null;
    }

    /** Whether the go-to-document prompt takes the keys. */
    public boolean goingTo() {
        return prompt != null;
    }

    /** The viewer, if it is open. */
    public Optional<Viewer> viewer() {
        return Optional.ofNullable(viewer);
    }

    /** Closes the viewer, keeping its delimiters for the next one. */
    private void closeViewer() {
        if (viewer != null) {
            delimiters = viewer.delimiters();
            viewer = null;
        }
    }

    /**
     * Edits the field seek, and selects the first shown field whose name starts with its text,
     * ignoring case, or else the first that contains it. Enter and Esc close it.
     */
    private Optional<Input> seekKey(KeyEvent key) {
        LineInput input = Objects.requireNonNull(seek);
        if (key.code() == KeyCode.ENTER || key.code() == KeyCode.ESCAPE) {
            seek = null;
            return Optional.of(new Input.Consumed());
        }
        if (input.handleKey(key, LineInput::wordStart) != LineInput.Edit.CHANGED) {
            return Optional.of(new Input.Consumed());
        }
        return Optional.of(new Input.Seek(input.text()));
    }

    /** Whether the field seek's text found nothing, as the session's last seek says. */
    private boolean seekFoundNothing() {
        LineInput open = seek;
        return open != null
                && !open.text().isEmpty()
                && view != null
                && view.seek()
                        .filter(sought -> sought.text().equals(open.text())
                                && sought.row().isEmpty())
                        .isPresent();
    }

    /** Opens the viewer on the selected field's stored values and doc values, if it has any. */
    private Optional<Input> openViewer() {
        Optional<DocumentField> field = selectedField();
        if (field.isEmpty() || view == null) {
            return Optional.empty();
        }
        List<Viewer.Value> values = viewerValues(field.get());
        if (values.isEmpty()) {
            return Optional.empty();
        }
        Optional<FieldMatches> found = view.matches().flatMap(DocumentsMatches::selected);
        Viewer opened = found.isPresent()
                ? Viewer.withMatches(
                        words,
                        view.docId(),
                        field.get().name(),
                        values,
                        delimiters,
                        found.get().values().getFirst().valueIndex(),
                        found.get().values())
                : new Viewer(words, view.docId(), field.get().name(), values, delimiters);
        opened.browse(browse(view));
        viewer = opened;
        return opened.fetch().flatMap(this::viewerInput);
    }

    /** A field's stored values and doc values, as the viewer shows them. */
    private List<Viewer.Value> viewerValues(DocumentField field) {
        List<Viewer.Value> values = new ArrayList<>();
        for (int i = 0; i < field.stored().size(); i++) {
            values.add(Viewer.Value.stored(i, field.stored().get(i)));
        }
        NumberFormat format = numbers();
        field.docValues().ifPresent(docValues -> {
            String kind = Structures.docValues(words, docValues.type());
            for (long number : docValues.numbers()) {
                values.add(Viewer.Value.docValueNumber(words, kind, number, format.format(number)));
            }
            for (BytesValue value : docValues.values()) {
                values.add(Viewer.Value.docValue(words, kind, value));
            }
        });
        field.vector().ifPresent(vector -> values.add(Viewer.Value.vector(words, vector)));
        return values;
    }

    /**
     * Goes to another document with ←/→, the {@code i} prompt, or {@code [}/{@code ]} through the
     * documents of the hit's term; with a filter, ←/→ and {@code i} go to its matches only, and {@code
     * b} clears it. {@code P} pins the segment and {@code <}/{@code >} step through the segments.
     * Loads the selected field's term vector with Enter, views its values with {@code v}, cycles the
     * number format with {@code n} and the point format with {@code t}, hides empty fields with
     * {@code e}, sorts the fields with {@code s}/{@code S}, rebuilds the field's indexed terms and
     * points with {@code I}, switches the focus with Tab, and moves the selection or scrolls the
     * details. The jumps to other screens are {@link #jump}'s (ADR 0120).
     */
    public Optional<Input> handleKey(KeyEvent key) {
        // The viewer's i opens the prompt over it.
        if (prompt != null) {
            return docIdPromptKey(key);
        }
        if (viewer != null) {
            return viewerKey(key);
        }
        if (seek != null) {
            return seekKey(key);
        }
        note = null;
        if (view == null) {
            return Optional.empty();
        }
        KeyCode code = key.code();
        if (code == KeyCode.LEFT || code == KeyCode.RIGHT) {
            return Optional.of(new Input.Step(code == KeyCode.RIGHT));
        }
        Optional<String> unsupported = unsupported(key);
        if (unsupported.isPresent()) {
            return unsupported.map(Input.Unsupported::new);
        }
        if (code == KeyCode.ENTER) {
            return selectedField().filter(DocumentField::hasTermVector).map(_ -> new Input.OpenRow());
        }
        if (code == KeyCode.TAB) {
            focus = focus == Focus.FIELDS ? Focus.DETAILS : Focus.FIELDS;
            return Optional.of(new Input.Consumed());
        }
        if (code == KeyCode.CHAR) {
            Optional<Optional<Input>> handled = charKey(key, view);
            if (handled.isPresent()) {
                return handled.get();
            }
        }
        return moveKey(key);
    }

    private Optional<Input> viewerKey(KeyEvent key) {
        Optional<Viewer.Event> event = Objects.requireNonNull(viewer).handleKey(key);
        if (event.isPresent() && event.get() instanceof Viewer.Event.Close) {
            closeViewer();
        }
        return event.flatMap(this::viewerInput).or(() -> Optional.of(new Input.Consumed()));
    }

    private Optional<Input> docIdPromptKey(KeyEvent key) {
        if (key.code() == KeyCode.ESCAPE) {
            prompt = null;
            return Optional.of(new Input.Consumed());
        }
        DocIdPrompt open = Objects.requireNonNull(prompt);
        OptionalInt chosen = promptKey(open, key, maxDoc());
        if (chosen.isEmpty()) {
            return Optional.of(new Input.Consumed());
        }
        prompt = null;
        return Optional.of(new Input.ShowDocument(chosen.getAsInt()));
    }

    /** A letter's command; empty for a key that moves the selection. */
    // Long cases that each end in a return read better as statements than with yield
    @SuppressWarnings("RefactorSwitch")
    private Optional<Optional<Input>> charKey(KeyEvent key, DocumentsView shown) {
        Input.Arrange arrange = new Input.Arrange(shown.sort(), shown.descending(), shown.hideEmpty(), shown.numbers());
        switch (key.codePoint()) {
            case 'i' -> {
                if (shown.maxDoc() > 0) {
                    prompt = new DocIdPrompt();
                }
                return Optional.of(Optional.of(new Input.Consumed()));
            }
            case 'P' -> {
                return Optional.of(
                        shown.segments().isEmpty()
                                ? Optional.empty()
                                : Optional.of(new Input.Pin(shown.pinned().isEmpty())));
            }
            case '<', '>' -> {
                return Optional.of(Optional.of(new Input.StepSegment(key.codePoint() == '>')));
            }
            case '/' -> {
                if (!shown.rows().isEmpty()) {
                    seek = new LineInput("");
                    focus = Focus.FIELDS;
                }
                return Optional.of(Optional.of(new Input.Consumed()));
            }
            case '[', ']' -> {
                return Optional.of(shown.walk().map(walk -> new Input.Walk(walk, key.codePoint() == ']')));
            }
            case 'v' -> {
                return Optional.of(openViewer());
            }
            case 'I' -> {
                return Optional.of(selectedField().map(_ -> new Input.Rebuild()));
            }
            case 'b' -> {
                return Optional.of(shown.filter().map(_ -> new Input.ClearFilter()));
            }
            case 'n' -> {
                return Optional.of(Optional.of(new Input.Arrange(
                        arrange.sort(),
                        arrange.descending(),
                        arrange.hideEmpty(),
                        numbers().next().docValuesNumber())));
            }
            case 't' -> {
                selectedRow()
                        .flatMap(DocumentsRow::indexed)
                        .filter(field -> field.pointDimensionCount() > 0)
                        .ifPresent(pointFormats::cycle);
                return Optional.of(Optional.of(new Input.Consumed()));
            }
            case 'E' -> {
                return Optional.of(shown.loaded() ? Optional.of(new Input.Export(shown.docId())) : Optional.empty());
            }
            case 'e' -> {
                return Optional.of(Optional.of(new Input.Arrange(
                        arrange.sort(), arrange.descending(), !arrange.hideEmpty(), arrange.numbers())));
            }
            case 's' -> {
                DocumentsSort next = shown.sort() == DocumentsSort.NUMBER ? DocumentsSort.NAME : DocumentsSort.NUMBER;
                return Optional.of(Optional.of(new Input.Arrange(next, false, arrange.hideEmpty(), arrange.numbers())));
            }
            case 'S' -> {
                return Optional.of(Optional.of(new Input.Arrange(
                        arrange.sort(), !arrange.descending(), arrange.hideEmpty(), arrange.numbers())));
            }
            default -> {
                return Optional.empty();
            }
        }
    }

    /** Moves the selected field, or scrolls the details. */
    private Optional<Input> moveKey(KeyEvent key) {
        if (focus == Focus.DETAILS) {
            scrollDetails(key);
            return Optional.of(new Input.Consumed());
        }
        List<DocumentsRow> rows = rows();
        if (rows.isEmpty() || view == null) {
            return Optional.empty();
        }
        int row = view.selectedRow().orElse(-1);
        OptionalInt moved = Selection.moved(row, rows.size(), key);
        if (moved.isPresent() && moved.getAsInt() != row) {
            return Optional.of(new Input.SelectRow(moved.getAsInt()));
        }
        return Optional.empty();
    }

    /** What {@code key} is called if the index lacks a feature it needs (ADR 0044); empty otherwise. */
    private Optional<String> unsupported(KeyEvent key) {
        if (key.code() == KeyCode.ENTER) {
            return supports(Feature.TERM_VECTORS) ? Optional.empty() : Optional.of(words.t("common-term-vector"));
        }
        if (key.code() != KeyCode.CHAR) {
            return Optional.empty();
        }
        return switch (key.codePoint()) {
            case 'v' -> supports(Feature.STORED_VALUES) ? Optional.empty() : Optional.of(words.t("common-view"));
            case 'E' -> supports(Feature.STORED_VALUES) ? Optional.empty() : Optional.of(words.t("tui-feature-export"));
            case 'I' -> supports(Feature.RECONSTRUCT) ? Optional.empty() : Optional.of(words.t("common-rebuild"));
            case 't' -> supports(Feature.POINTS) ? Optional.empty() : Optional.of(words.t("common-column-points"));
            case 'b' -> supports(Feature.FILTER) ? Optional.empty() : Optional.of(words.t("common-feature-filter"));
            default -> Optional.empty();
        };
    }

    /** The jump of the {@code g} menu's letter {@code jump}. */
    private static Optional<DocumentsJumpKind> kind(Jump jump) {
        return switch (jump) {
            case TERMS -> Optional.of(DocumentsJumpKind.TERMS);
            case SEARCH -> Optional.of(DocumentsJumpKind.SEARCH);
            case ANALYSIS -> Optional.of(DocumentsJumpKind.ANALYSIS);
            case COMMIT -> Optional.of(DocumentsJumpKind.COMMIT);
            case SIMILAR -> Optional.of(DocumentsJumpKind.SIMILAR);
            case NEAREST -> Optional.of(DocumentsJumpKind.NEAREST);
            case EXPLAIN -> Optional.of(DocumentsJumpKind.EXPLAIN);
            case DOCUMENT -> Optional.empty();
        };
    }

    private static Jump letter(DocumentsJumpKind kind) {
        return switch (kind) {
            case TERMS -> Jump.TERMS;
            case SEARCH -> Jump.SEARCH;
            case ANALYSIS -> Jump.ANALYSIS;
            case COMMIT -> Jump.COMMIT;
            case SIMILAR -> Jump.SIMILAR;
            case NEAREST -> Jump.NEAREST;
            case EXPLAIN -> Jump.EXPLAIN;
        };
    }

    /**
     * The jumps of the {@code g} menu that the index and the selected field allow (ADR 0120); the
     * viewer's while it is open.
     */
    public List<GoMenu.Target> jumps() {
        if (viewer != null) {
            return viewer.jumps();
        }
        if (view == null) {
            return List.of();
        }
        List<GoMenu.Target> jumps = new ArrayList<>();
        for (DocumentsJump jump : view.jumps()) {
            words.text(jump.does()).ifPresent(does -> jumps.add(new GoMenu.Target(letter(jump.kind()), does)));
        }
        return List.copyOf(jumps);
    }

    /**
     * Where {@code g} and {@code jump} go from the selected field or the document (ADR 0052, ADR
     * 0120), as the view says; the viewer's jump while it is open.
     */
    public Optional<Input> jump(Jump jump) {
        if (viewer != null) {
            return viewer.jump(jump).flatMap(this::viewerInput);
        }
        note = null;
        Optional<DocumentsJump> found = view == null
                ? Optional.empty()
                : kind(jump).flatMap(kind -> DocumentsViews.jump(Objects.requireNonNull(view), kind));
        if (found.isEmpty()) {
            return Optional.empty();
        }
        DocumentsJump going = found.get();
        if (going.does().isPresent()) {
            return Optional.of(new Input.Jump(going));
        }
        if (going.unsupported().isPresent()) {
            return words.text(going.unsupported()).map(Input.Unsupported::new);
        }
        note = words.text(going.note()).orElse(null);
        return Optional.of(new Input.Consumed());
    }

    /** The screen's keys (ADR 0120): those the index has the features for (ADR 0044). */
    public Keys keys() {
        Keys.Builder keys = Keys.builder(words);
        boolean filtered = view != null && view.filter().isPresent();
        if (filtered) {
            keys.key(MOVE, "←→", "tui-key-match");
        } else {
            keys.key(MOVE, "←→", "tui-key-doc");
        }
        walk().ifPresent(walk ->
                keys.key(MOVE, "[ ]", walk == DocumentsWalk.TERM_DOCS ? "tui-key-term-docs" : "tui-key-hits"));
        boolean segments = view != null && !view.segments().isEmpty();
        boolean pinned = view != null && view.pinned().isPresent();
        boolean hideEmpty = view != null && view.hideEmpty();
        keys.key(MOVE, "i", "tui-key-go-to-doc")
                .moreIf(segments, MOVE, "< >", "tui-key-segment")
                .moreIf(segments, MOVE, "P", pinned ? "tui-key-unpin-segment" : "tui-key-pin-segment")
                .key(FIND, "/", "tui-key-seek-field")
                .keyIf(supports(Feature.TERM_VECTORS), SHOW, "⏎", "tui-key-term-vector")
                .keyIf(supports(Feature.STORED_VALUES), SHOW, "v", "tui-key-view")
                .more(SHOW, "n", "tui-key-number-format")
                .moreIf(supports(Feature.POINTS), SHOW, "t", "tui-key-point-format")
                .more(SHOW, "e", hideEmpty ? "tui-key-show-empty-fields" : "tui-key-hide-empty-fields")
                .key(SORT, "s/S", "tui-key-sort")
                .keyIf(filtered, DO, "b", "tui-key-unfilter")
                .moreIf(supports(Feature.RECONSTRUCT), DO, "I", "tui-key-indexed-terms")
                .keyIf(supports(Feature.STORED_VALUES), DO, "E", "tui-key-export");
        return keys.build();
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

    /** Edits the prompt. Returns the document id once a valid one is submitted. */
    private OptionalInt promptKey(DocIdPrompt prompt, KeyEvent key, int maxDoc) {
        if (key.code() != KeyCode.ENTER) {
            // Only digits are typed, and ten at most.
            String typed = LineInput.typed(key);
            if (typed != null
                    && !(typed.codePointAt(0) >= '0'
                            && typed.codePointAt(0) <= '9'
                            && prompt.input.text().length() < 10)) {
                return OptionalInt.empty();
            }
            if (prompt.input.handleKey(key, LineInput::wordStart) == LineInput.Edit.CHANGED) {
                prompt.error = null;
            }
            return OptionalInt.empty();
        }
        try {
            int docId = Integer.parseInt(prompt.input.text());
            if (docId < maxDoc) {
                return OptionalInt.of(docId);
            }
        } catch (NumberFormatException _) {
            // Said below.
        }
        prompt.error = words.t("common-documents-enter-number", Arg.text("last", Integer.toString(maxDoc - 1)));
        return OptionalInt.empty();
    }

    /** What a viewer event asks of the caller: the documents' steps as the screen's own keys ask them. */
    private Optional<Input> viewerInput(Viewer.Event event) {
        DocumentsView shown = view;
        return switch (event) {
            case Viewer.Event.StepDocument step -> {
                viewerAtLast = !step.forward();
                yield Optional.of(new Input.Step(step.forward()));
            }
            case Viewer.Event.Walk walk ->
                shown == null ? Optional.empty() : shown.walk().map(kind -> new Input.Walk(kind, walk.forward()));
            case Viewer.Event.StepSegment step -> Optional.of(new Input.StepSegment(step.forward()));
            case Viewer.Event.Pin _ ->
                shown == null || shown.segments().isEmpty()
                        ? Optional.empty()
                        : Optional.of(new Input.Pin(shown.pinned().isEmpty()));
            case Viewer.Event.AskDocument _ -> {
                if (maxDoc() > 0) {
                    prompt = new DocIdPrompt();
                }
                yield Optional.of(new Input.Consumed());
            }
            case Viewer.Event.Fetch fetch ->
                Optional.of(new Input.FetchValue(fetch.docId(), fetch.field(), fetch.index()));
            case Viewer.Event.Copy copy -> Optional.of(new Input.Copy(copy.text()));
            case Viewer.Event.Analyze analyze ->
                Optional.of(new Input.Analyze(analyze.docId(), analyze.field(), analyze.text()));
            case Viewer.Event.GoTo _ -> Optional.of(new Input.GoTo());
            case Viewer.Event.Help _ -> Optional.of(new Input.Help());
            case Viewer.Event.Close _ -> Optional.empty();
        };
    }

    public void render(Frame frame, Rect area) {
        List<Rect> parts = Layout.vertical()
                .constraints(Constraint.length(3), Constraint.fill())
                .split(area);
        frame.renderWidget(
                Paragraph.builder()
                        .text(Text.from(header()))
                        .block(Panels.box().title(Title.from(title())).build())
                        .build(),
                parts.get(0));
        Rect bottom = parts.get(1);
        List<Rect> panels = bottom.width() >= SIDE_BY_SIDE_WIDTH
                ? Layout.horizontal()
                        .constraints(Constraint.fill(), Constraint.length(DETAILS_PANEL_WIDTH))
                        .split(bottom)
                : Layout.vertical()
                        .constraints(Constraint.fill(), Constraint.percentage(50))
                        .split(bottom);
        renderFields(frame, panels.get(0));
        renderDetails(frame, panels.get(1));
        if (viewer != null) {
            viewer.render(frame, area);
        }
        // Over the viewer too, whose i asks for it.
        if (prompt != null) {
            renderPrompt(frame, area, prompt, maxDoc());
        }
    }

    /** The title of the document's panel, with what the filter says: in red if it failed. */
    private Line title() {
        List<Span> spans = new ArrayList<>();
        spans.add(Span.raw(" " + words.t("common-column-document") + " "));
        if (view == null) {
            return Line.from(spans);
        }
        String pinned = view.pinned().isPresent()
                ? words.t(
                        "tui-documents-pinned-segment",
                        Arg.text(
                                "segment",
                                view.segments().get(view.pinned().getAsInt()).name()))
                : null;
        String segment = Stream.of(pinned, words.text(view.note()).orElse(null), note)
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" · "));
        if (!segment.isEmpty()) {
            spans.add(Span.styled(
                    segment + " ",
                    Palette.current().heading().patch(Palette.current().accent())));
        }
        view.filter().ifPresent(filter -> {
            Style style = Palette.current()
                    .heading()
                    .patch(
                            filter.error()
                                    ? Palette.current().error()
                                    : Palette.current().warning());
            spans.add(Span.styled(words.text(filter.title()) + " ", style));
        });
        return Line.from(spans);
    }

    private Line header() {
        DocumentsView shown = view;
        if (shown == null) {
            return Line.from("");
        }
        int docId = shown.docId();
        int maxDoc = shown.maxDoc();
        if (maxDoc == 0) {
            return Line.from(words.t("tui-documents-no-documents"));
        }
        List<Span> spans = new ArrayList<>();
        spans.add(Span.styled("#" + docId, Palette.current().heading()));
        spans.add(Span.raw(" " + words.t("common-documents-of-range", Arg.text("last", Integer.toString(maxDoc - 1)))));
        shown.index()
                .ifPresent(index -> spans.add(Span.raw("   "
                        + words.t(
                                "common-documents-in-index",
                                Arg.text("index", TextFormat.firstChars(TextFormat.escapeControl(index), 60))))));
        if (shown.segment().isPresent()) {
            DocumentsSegment segment = shown.segments().get(shown.segment().getAsInt());
            spans.add(Span.raw("   " + segment.name() + " #" + (docId - segment.docBase()) + " "
                    + words.t("common-documents-of-range", Arg.text("last", Integer.toString(segment.maxDoc() - 1)))));
        }
        if (shown.error().isPresent()) {
            spans.add(Span.raw("   "
                    + words.t(
                            "tui-documents-cannot-read",
                            Arg.text("error", words.text(shown.error().get())))));
        } else if (shown.deleted()) {
            spans.add(Span.raw("   "));
            spans.add(Span.styled(
                    words.t("common-deleted"),
                    Palette.current().heading().patch(Palette.current().error())));
        }
        shown.hit()
                .ifPresent(hit ->
                        // Dimmed while another document is shown.
                        spans.add(Span.styled(
                                "   " + TextFormat.firstChars(TextFormat.escapeControl(hit.field()), 30) + ":"
                                        + TextFormat.firstChars(
                                                TextFormat.bytesText(
                                                        hit.term().value(),
                                                        hit.term().binary()),
                                                40)
                                        + "  "
                                        + words.t(
                                                "tui-documents-hit-of",
                                                Arg.number("index", hit.index() + 1L),
                                                Arg.number("count", hit.docFreq()),
                                                Arg.text("keys", "[ ]")),
                                shown.hitShown()
                                        ? Style.EMPTY
                                        : Palette.current().muted())));
        return Line.from(spans);
    }

    private void renderFields(Frame frame, Rect area) {
        boolean focused = focus == Focus.FIELDS;
        DocumentsView shown = view;
        if (shown == null || !shown.loaded()) {
            frame.renderWidget(panel(" " + words.t("common-column-fields") + " ", focused), area);
            return;
        }
        NumberFormat format = numbers();
        List<String[]> cells = new ArrayList<>();
        for (DocumentsRow row : shown.rows()) {
            DocumentField field = row.field();
            cells.add(new String[] {
                row.indexed().map(indexed -> Integer.toString(indexed.number())).orElse("-"),
                TextFormat.escapeControl(field.name()),
                row.flags(),
                field.norm().isPresent() ? Long.toString(field.norm().getAsLong()) : "-",
                valueSummary(field, format)
            });
        }
        String[] titles = {
            "#",
            words.t("common-column-field"),
            words.t("common-column-flags"),
            words.t("common-column-norm"),
            words.t("common-column-value")
        };
        int[] widths = columnWidths(titles, cells);
        // The TUI's sorts, # and the field's name; the GUI's titles sort by the others (ADR 0169).
        int sorted = switch (shown.sort()) {
            case NUMBER -> 0;
            case NAME -> 1;
            case FLAGS, NORM, VALUE -> -1;
        };
        Row header = Row.from(
                        sorted == 0
                                ? right(Panels.sortedTitle(titles[0], shown.descending()), widths[0])
                                : right(titles[0], widths[0]),
                        sorted == 1
                                ? Cell.from(Panels.sortedTitle(titles[1], shown.descending()))
                                : Cell.from(titles[1]),
                        Cell.from(titles[2]),
                        right(titles[3], widths[3]),
                        Cell.from(titles[4]))
                .style(Palette.current().heading());
        List<Row> tableRows = new ArrayList<>();
        for (int i = 0; i < cells.size(); i++) {
            String[] cellRow = cells.get(i);
            DocumentsRow row = shown.rows().get(i);
            Cell name = row.matched()
                    ? Cell.from(
                            Line.from(Span.styled(cellRow[1], Palette.current().match())))
                    : Cell.from(cellRow[1]);
            Row tableRow = Row.from(
                    right(cellRow[0], widths[0]),
                    name,
                    Cell.from(cellRow[2]),
                    right(cellRow[3], widths[3]),
                    Cell.from(cellRow[4]));
            tableRows.add(row.empty() ? tableRow.style(Palette.current().muted()) : tableRow);
        }
        String title = fieldsTitle(shown);
        if (shown.selectedRow().isPresent()) {
            table.select(shown.selectedRow().getAsInt());
        } else {
            table.clearSelection();
        }
        Table widget = Table.builder()
                .rows(tableRows)
                .header(header)
                .widths(
                        Constraint.length(widths[0]),
                        Constraint.length(Math.min(widths[1], NAME_MAX_WIDTH)),
                        Constraint.length(widths[2]),
                        Constraint.length(widths[3]),
                        Constraint.fill())
                .columnSpacing(COLUMN_SPACING)
                .highlightStyle(highlight(focused))
                .highlightSymbol("")
                .highlightSpacing(Table.HighlightSpacing.NEVER)
                .block(panel(title, focused))
                .build();
        frame.renderStatefulWidget(widget, area, table);
    }

    /**
     * The widths of the first four columns: of their title or their widest cell, the sortable
     * columns with room for the marker.
     */
    private static int[] columnWidths(String[] titles, List<String[]> cells) {
        int[] widths = new int[4];
        for (int column = 0; column < 4; column++) {
            int width = CharWidth.of(titles[column]) + (column < 2 ? SORT_MARKER_WIDTH : 0);
            for (String[] cellRow : cells) {
                width = Math.max(width, cellRow[column].codePointCount(0, cellRow[column].length()));
            }
            widths[column] = width;
        }
        return widths;
    }

    /** How many fields there are, how many are shown, and the seek. */
    private String fieldsTitle(DocumentsView shown) {
        int rows = shown.rows().size();
        int total = shown.fields();
        String count = (rows == total
                        ? words.count(total)
                        : words.t(
                                "tui-documents-fields-shown",
                                Arg.number("shown", rows),
                                Arg.number("count", total),
                                Arg.text("key", "e")))
                + matchesTitle(shown);
        LineInput open = seek;
        String fields = " " + words.t("common-column-fields") + " (";
        if (open == null) {
            return fields + count + ", " + words.t("tui-documents-seeks", Arg.text("key", "/")) + ") ";
        }
        String typed = fields + count + ") /" + TextFormat.escapeControl(open.before()) + "▏"
                + TextFormat.escapeControl(open.after());
        if (seekFoundNothing()) {
            return typed + " " + words.t("tui-documents-no-match") + " ";
        }
        return typed + " ";
    }

    private void renderDetails(Frame frame, Rect area) {
        boolean focused = focus == Focus.DETAILS;
        Optional<DocumentsRow> selected = selectedRow();
        DocumentsView shown = view;
        if (selected.isEmpty() || shown == null) {
            frame.renderWidget(panel(" " + words.t("tui-documents-details") + " ", focused), area);
            return;
        }
        DocumentField field = selected.get().field();
        String title = " " + TextFormat.firstChars(TextFormat.escapeControl(field.name()), 40) + " ";
        TermsHit fieldHit = shown.hitShown()
                ? shown.hit().filter(hit -> hit.field().equals(field.name())).orElse(null)
                : null;
        List<Line> lines = detailLines(
                selected.get().indexed().orElse(null),
                field,
                fieldHit,
                matchesLine(shown).orElse(null),
                shown.matches().flatMap(DocumentsMatches::selected).orElse(null),
                shown.positions().orElse(null),
                shown.termVector()
                        .filter(vector -> vector.field().equals(field.name()))
                        .orElse(null),
                shown.rebuild()
                        .filter(rebuild -> rebuild.field().equals(field.name()))
                        .orElse(null),
                numbers(),
                pointFormats,
                features,
                selected.get().normLength().orElse(null));
        // TamboUI scrolls no further than to show the last line at the bottom, so the scroll stops
        // there too: the next key after End moves.
        Block block = panel(title, focused);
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

    /** What the fields table's title says about the matches of the search hit shown (ADR 0043). */
    private String matchesTitle(DocumentsView shown) {
        Optional<DocumentsMatches> matches = shown.matches();
        if (matches.isEmpty()) {
            return "";
        }
        if (matches.get().error().isPresent()) {
            return ", " + words.t("tui-documents-matches-failed");
        }
        if (matches.get().finding()) {
            return ", " + words.t("tui-documents-finding-matches");
        }
        return ", "
                + words.t(
                        "tui-documents-matches-in",
                        Arg.number("count", matches.get().fields()));
    }

    /**
     * The details' line about the matches of the search hit in the selected field: how many there
     * are, where their offsets came from, or why they could not be found; empty if the field has none.
     */
    private Optional<String> matchesLine(DocumentsView shown) {
        Optional<DocumentsMatches> matches = shown.matches();
        Optional<String> error = words.text(matches.flatMap(DocumentsMatches::error));
        if (error.isPresent()) {
            return Optional.of(words.t("tui-documents-cannot-find-them", Arg.text("error", error.get())));
        }
        return matches.flatMap(DocumentsMatches::selected).map(found -> {
            int count =
                    found.values().stream().mapToInt(ValueHighlight::matchCount).sum();
            return words.t(
                            "tui-documents-matches-line",
                            Arg.number("count", count),
                            Arg.text(
                                    "values",
                                    words.counted(
                                            "common-count-values",
                                            found.values().size())),
                            Arg.text("source", Search.offsetSourceText(words, found.offsetSource())),
                            Arg.text("key", "v"))
                    + (found.truncated()
                            ? " "
                                    + words.t(
                                            "tui-documents-cut-at",
                                            Arg.size("size", HighlightOptions.MAX_DOCUMENT_CHARS))
                            : "");
        });
    }

    /**
     * Where the matches of stored value {@code index} fall in {@code shown}, the beginning of its
     * {@code text}: as {@link TextFormat#charRanges}, cut to the characters that {@code shown} has of
     * {@code text}.
     */
    private static List<int[]> valueMarks(String text, String shown, @Nullable FieldMatches matches, int index) {
        Optional<ValueHighlight> value = Optional.ofNullable(matches)
                .flatMap(found -> found.values().stream()
                        .filter(each -> each.valueIndex() == index)
                        .findFirst());
        if (value.isEmpty()) {
            return List.of();
        }
        // Without the … that firstChars adds.
        int length = shown.equals(text) ? shown.length() : shown.length() - 1;
        return TextFormat.charRanges(text.substring(0, length), 0, value.get().spans());
    }

    /** Whether the document has nothing that {@code getDocument} reports in the field. It may still have postings there. */
    static boolean isEmpty(DocumentField field) {
        return FieldFlags.isEmpty(field);
    }

    /** As {@link FieldFlags#of}. */
    static String flags(@Nullable IndexField schema, DocumentField field) {
        return FieldFlags.of(schema, field);
    }

    /** The letters of {@link #flags}, in order. */
    private static final String FLAGS = FieldFlags.LETTERS;

    /** The keys of what each letter of {@link #FLAGS} stands for. */
    private static final List<String> FLAG_WORDS = List.of(
            "common-flag-indexed",
            "common-flag-norm",
            "common-flag-payloads",
            "common-flag-stored",
            "common-flag-term-vector",
            "common-flag-doc-values",
            "common-flag-points",
            "common-flag-knn-vector");

    /** The flags that {@link #flags} set, in words: {@code IN-S----} is {@code indexed, norm, stored}. */
    static String flagWords(Words words, String flags) {
        List<String> set = new ArrayList<>();
        for (int i = 0; i < flags.length(); i++) {
            if (flags.charAt(i) == FLAGS.charAt(i)) {
                set.add(words.t(FLAG_WORDS.get(i)));
            }
        }
        return set.isEmpty() ? words.t("common-flag-none") : String.join(", ", set);
    }

    /** One line for the value column: the first stored value, or else the doc values, or else the vector. */
    private String valueSummary(DocumentField field, NumberFormat numbers) {
        if (!field.stored().isEmpty()) {
            String text = TextFormat.escapeControl(
                    TextFormat.firstChars(storedText(field.stored().getFirst()), SUMMARY_CHARS));
            int count = field.stored().size();
            return count == 1 ? text : text + " " + words.t("tui-documents-more", Arg.number("count", count - 1L));
        }
        Optional<DocValues> docValues = field.docValues();
        if (docValues.isPresent()) {
            return words.t("tui-documents-dv") + " "
                    + TextFormat.escapeControl(TextFormat.firstChars(
                            String.join(", ", docValueTexts(docValues.get(), numbers)), SUMMARY_CHARS));
        }
        return field.vector().map(Documents::vectorSummary).orElse("");
    }

    /** A vector's first components and its dimension: {@code [0.734, -0.211, …] 8d}. */
    static String vectorSummary(KnnVector vector) {
        List<String> components = vectorTexts(vector);
        StringBuilder text = new StringBuilder("[");
        for (int i = 0; i < components.size(); i++) {
            String next = (i == 0 ? "" : ", ") + components.get(i);
            if (text.length() + next.length() > SUMMARY_CHARS) {
                text.append(", …");
                break;
            }
            text.append(next);
        }
        return text.append("] ").append(vector.dimension()).append('d').toString();
    }

    /** Each component of a vector as text: floats exactly, as Java writes them, and bytes as signed numbers. */
    static List<String> vectorTexts(KnnVector vector) {
        return switch (vector.encoding()) {
            case FLOAT32 -> vector.floats().stream().map(f -> Float.toString(f)).toList();
            case BYTE -> vector.bytes().stream().map(b -> Byte.toString(b)).toList();
        };
    }

    /** A vector's euclidean length; a field compared by dot product holds vectors of length 1. */
    static double vectorLength(KnnVector vector) {
        double sum = 0;
        for (Float f : vector.floats()) {
            sum += (double) f * f;
        }
        for (Byte b : vector.bytes()) {
            sum += (double) b * b;
        }
        return Math.sqrt(sum);
    }

    /** A vector's components, {@link #VECTOR_LINE} to a line, each line after the index of its first. */
    static List<Line> vectorLines(KnnVector vector) {
        List<String> components = vectorTexts(vector);
        int width = Integer.toString(Math.max(components.size() - 1, 0)).length();
        List<Line> lines = new ArrayList<>();
        Style dim = Palette.current().muted();
        String index = "  %" + width + "d  ";
        for (int from = 0; from < components.size(); from += VECTOR_LINE) {
            List<String> line = components.subList(from, Math.min(from + VECTOR_LINE, components.size()));
            lines.add(Line.from(
                    Span.styled(String.format(Locale.ROOT, index, from), dim), Span.raw(String.join("  ", line))));
        }
        return lines;
    }

    /** A stored value as text, unescaped: binary values that are not UTF-8 as {@code 0x} and their hex. */
    private static String storedText(StoredValue value) {
        return value.binary() ? "0x" + value.value() : value.value();
    }

    /** Each doc value as text: numbers in {@code numbers}' format, byte strings as text or hex. */
    private static List<String> docValueTexts(DocValues values, NumberFormat numbers) {
        List<String> texts = new ArrayList<>();
        for (long number : values.numbers()) {
            texts.add(numbers.format(number));
        }
        for (BytesValue value : values.values()) {
            texts.add(TextFormat.bytesText(value.value(), value.binary()));
        }
        return texts;
    }

    private static Span label(String text) {
        return Span.styled(
                String.format(Locale.ROOT, "%-12s", text), Palette.current().label());
    }

    private Line labelled(String label, String text) {
        return Line.from(label(label), Span.raw(text));
    }

    /**
     * Everything about the selected field: how it is indexed, then what the document has in it, as
     * far as the index has the {@code features} to read it (ADR 0044).
     */
    // Separate options of the call (ADR 0088)
    @SuppressWarnings("java:S107")
    private List<Line> detailLines(
            @Nullable IndexField schema,
            DocumentField field,
            @Nullable TermsHit hit,
            @Nullable String matchesLine,
            @Nullable FieldMatches matches,
            @Nullable DocumentsPositions positions,
            @Nullable DocumentsTermVector termVector,
            @Nullable DocumentsRebuild rebuild,
            NumberFormat numbers,
            PointFormats pointFormats,
            Set<Feature> features,
            @Nullable DocumentsNormLength normLength) {
        List<Line> lines = new ArrayList<>();
        String flags = flags(schema, field);
        lines.add(labelled(words.t("common-column-flags"), flags + "  " + flagWords(words, flags)));
        if (schema != null) {
            lines.addAll(schemaLines(schema));
        }
        lines.add(labelled(
                words.t("common-column-norm"),
                field.norm().isPresent() ? normText(words, field.norm().getAsLong(), normLength) : "-"));
        if (matchesLine != null) {
            lines.add(labelled(words.t("common-column-matches"), matchesLine));
        }
        if (hit != null) {
            lines.add(Line.empty());
            lines.addAll(hitLines(hit, positions));
        }

        lines.add(Line.empty());
        lines.addAll(storedLines(field, matches));

        lines.add(Line.empty());
        lines.addAll(docValuesLines(field, numbers));

        lines.addAll(vectorSection(schema, field));

        lines.add(Line.empty());
        lines.addAll(termVectorLines(field, termVector, features));

        if (features.contains(Feature.RECONSTRUCT) && schema != null && DocumentsModel.rebuildable(schema)) {
            lines.add(Line.empty());
            lines.addAll(reconstructionLines(rebuild, schema, pointFormats));
        }
        return lines;
    }

    /** How the field is indexed, and what else it has. */
    private List<Line> schemaLines(IndexField index) {
        List<Line> lines = new ArrayList<>();
        List<String> indexed = new ArrayList<>();
        indexed.add(
                index.indexOptions() == IndexOptions.NONE
                        ? words.t("common-field-not-indexed")
                        : Structures.postings(words, index.indexOptions()));
        if (index.hasPayloads()) {
            indexed.add(words.t("common-field-payloads"));
        }
        lines.add(labelled(words.t("common-column-indexed"), String.join(", ", indexed)));
        List<String> other = new ArrayList<>();
        if (index.hasNorms()) {
            other.add(words.t("common-field-norms"));
        }
        if (index.hasTermVectors()) {
            other.add(words.t("common-field-term-vectors"));
        }
        if (index.docValuesType() != DocValuesType.NONE) {
            other.add(words.t(
                    "common-field-doc-values", Arg.text("type", Structures.docValues(words, index.docValuesType()))));
        }
        if (index.pointDimensionCount() > 0) {
            other.add(words.t(
                    "common-field-points",
                    Arg.text("points", index.pointDimensionCount() + "×" + index.pointNumBytes() + "B")));
        }
        if (index.vectorDimension() > 0) {
            other.add(words.t(
                    "common-field-vectors",
                    Arg.text(
                            "vector",
                            index.vectorDimension() + "d"
                                    + index.vectorEncoding()
                                            .map(e -> " " + Structures.vectorEncoding(words, e))
                                            .orElse("")
                                    + index.vectorSimilarity()
                                            .map(s -> " " + Structures.vectorSimilarity(words, s))
                                            .orElse(""))));
        }
        if (!other.isEmpty()) {
            lines.add(labelled(words.t("common-documents-field-has"), String.join(", ", other)));
        }
        return lines;
    }

    private List<Line> storedLines(DocumentField field, @Nullable FieldMatches matches) {
        if (field.stored().isEmpty()) {
            return List.of(labelled(words.t("common-column-stored"), "-"));
        }
        List<Line> lines = new ArrayList<>();
        lines.add(labelled(
                words.t("common-column-stored"),
                words.counted("common-count-values", field.stored().size())));
        for (int v = 0; v < field.stored().size(); v++) {
            lines.addAll(storedValueLines(field.stored().get(v), v, matches));
        }
        return List.copyOf(lines);
    }

    /**
     * Multi-line text keeps its lines, indented under the first; a long value shows its beginning,
     * and the viewer the rest.
     */
    private List<Line> storedValueLines(StoredValue value, int v, @Nullable FieldMatches matches) {
        List<Line> lines = new ArrayList<>();
        Style dim = Palette.current().muted();
        String text = storedText(value);
        String shown = TextFormat.firstChars(text, DETAIL_VALUE_CHARS);
        boolean more = !shown.equals(text);
        List<int[]> marks = valueMarks(text, shown, matches, v);
        String[] valueLines = shown.split("\n", -1);
        int lineStart = 0;
        for (int i = 0; i < valueLines.length; i++) {
            if (i == DETAIL_VALUE_LINES) {
                more = true;
                break;
            }
            String prefix =
                    i == 0 ? String.format(Locale.ROOT, "  %-8s", Viewer.storedType(value.type())) : " ".repeat(10);
            List<Span> spans = new ArrayList<>();
            spans.add(Span.styled(prefix, dim));
            spans.addAll(TextFormat.marked(shown, lineStart, lineStart + valueLines[i].length(), marks));
            lines.add(Line.from(spans));
            lineStart += valueLines[i].length() + 1;
        }
        if (value.fullLength().isPresent()) {
            lines.add(Line.styled(
                    " ".repeat(10)
                            + words.t(
                                    "tui-documents-value-cut",
                                    Arg.text("cut", Viewer.cutSize()),
                                    Arg.size("size", value.fullLength().getAsLong()),
                                    Arg.text("key", "v")),
                    dim));
        } else if (more) {
            lines.add(Line.styled(
                    " ".repeat(10) + "… " + words.t("tui-documents-views-whole", Arg.text("key", "v")), dim));
        }
        return lines;
    }

    private List<Line> docValuesLines(DocumentField field, NumberFormat numbers) {
        Optional<DocValues> docValues = field.docValues();
        if (docValues.isEmpty()) {
            return List.of(labelled(words.t("common-column-doc-values"), "-"));
        }
        List<Line> lines = new ArrayList<>();
        DocValues values = docValues.get();
        String heading = Structures.docValues(words, values.type());
        if (!values.numbers().isEmpty()) {
            heading += ", " + words.t("common-as", Arg.text("format", Structures.number(words, numbers))) + " (n)";
        }
        lines.add(labelled(words.t("common-column-doc-values"), heading));
        for (String text : docValueTexts(values, numbers)) {
            lines.add(Line.from("  " + text));
        }
        return List.copyOf(lines);
    }

    /** The field's vector, for a field with vectors. */
    private List<Line> vectorSection(@Nullable IndexField schema, DocumentField field) {
        if (field.vector().isEmpty() && (schema == null || schema.vectorDimension() <= 0)) {
            return List.of();
        }
        List<Line> lines = new ArrayList<>();
        lines.add(Line.empty());
        Optional<KnnVector> knnVector = field.vector();
        if (knnVector.isEmpty()) {
            lines.add(labelled(words.t("common-column-vector"), "-"));
            return List.copyOf(lines);
        }
        KnnVector vector = knnVector.get();
        lines.add(labelled(
                words.t("common-column-vector"),
                vector.dimension() + "d " + Structures.vectorEncoding(words, vector.encoding()) + ", "
                        + words.t(
                                "tui-documents-vector-length",
                                Arg.text("length", String.format(Locale.ROOT, "%.6g", vectorLength(vector))),
                                Arg.text("nearest", "N"),
                                Arg.text("node", "T"))));
        lines.addAll(vectorLines(vector));
        return List.copyOf(lines);
    }

    private List<Line> termVectorLines(
            DocumentField field, @Nullable DocumentsTermVector termVector, Set<Feature> features) {
        if (!field.hasTermVector()) {
            return List.of(labelled(words.t("common-term-vector"), "-"));
        }
        List<Line> lines = new ArrayList<>();
        String label = words.t("common-term-vector");
        if (termVector == null) {
            lines.add(labelled(
                    label,
                    features.contains(Feature.TERM_VECTORS)
                            ? words.t("tui-documents-loads-it", Arg.text("key", "⏎"))
                            : words.t("tui-documents-not-read")));
        } else if (termVector.error().isPresent()) {
            lines.add(labelled(
                    label,
                    words.t(
                            "tui-documents-cannot-read-it",
                            Arg.text("error", words.text(termVector.error().get())))));
        } else {
            lines.add(labelled(
                    label,
                    words.counted("common-count-terms", termVector.terms().size())));
            lines.addAll(termLines(termVector.terms(), true));
        }
        return List.copyOf(lines);
    }

    /**
     * The terms and points the field was indexed with, once rebuilt: the terms in position order if
     * they have positions, then term by term; the points one per line, decoded.
     */
    private List<Line> reconstructionLines(
            @Nullable DocumentsRebuild rebuild, IndexField field, PointFormats pointFormats) {
        boolean terms = field.indexOptions() != IndexOptions.NONE;
        boolean points = field.pointDimensionCount() > 0;
        if (rebuild == null) {
            String what = "terms"; // not words: variants
            if (points) {
                what = terms ? "both" : "points"; // not words: variants
            }
            return List.of(labelled(
                    words.t("common-rebuilt"),
                    words.t("tui-documents-rebuild-hint", Arg.text("key", "I"), Arg.text("what", what))));
        }
        List<Line> lines = new ArrayList<>();
        PointFormat format = pointFormats.of(field);
        String summary = words.text(rebuild.summary())
                + (rebuild.state() == DocumentsRebuildState.RUNNING
                        ? ", " + words.t("tui-documents-esc-stops", Arg.text("key", words.keys("Esc")))
                        : "");
        boolean onlyPoints = points && !terms && rebuild.state() == DocumentsRebuildState.DONE;
        lines.add(labelled(
                words.t("common-rebuilt"),
                onlyPoints
                        ? summary + ", "
                                + words.t("common-as", Arg.text("format", Structures.point(words, format)))
                                + " (t)"
                        : summary));
        rebuild.result().ifPresent(done -> lines.addAll(rebuiltLines(rebuild, done, terms, points, format)));
        return List.copyOf(lines);
    }

    /** The terms and the points that a rebuild found. */
    private List<Line> rebuiltLines(
            DocumentsRebuild rebuild, ReconstructedField done, boolean terms, boolean points, PointFormat format) {
        List<Line> lines = new ArrayList<>();
        if (terms) {
            rebuild.tokens().ifPresent(tokens -> {
                lines.add(Line.from("  " + tokens));
                lines.add(Line.empty());
            });
            lines.addAll(termLines(done.terms(), rebuild.freqs()));
        }
        if (points) {
            if (terms) {
                lines.add(Line.empty());
                lines.add(labelled(
                        words.t("common-column-points"),
                        words.counted("common-count-points", done.points().size()) + ", "
                                + words.t("common-as", Arg.text("format", Structures.point(words, format)))
                                + " (t)"));
            }
            for (PointValue point : done.points()) {
                lines.add(Line.from("  " + format.format(point)));
            }
        }
        return lines;
    }

    /** One line per term: the term, {@code ×freq} if {@code freqs}, and where it occurs if known. */
    static List<Line> termLines(List<TermVectorTerm> terms, boolean freqs) {
        List<Line> lines = new ArrayList<>();
        for (TermVectorTerm term : terms) {
            List<Span> spans = new ArrayList<>();
            spans.add(Span.raw("  " + TextFormat.bytesText(term.term(), term.binary())));
            if (freqs) {
                spans.add(Span.styled(" ×" + term.freq(), Palette.current().muted()));
            }
            if (!term.positions().isEmpty()) {
                spans.add(Span.raw("  "
                        + term.positions().stream().map(Documents::positionText).collect(Collectors.joining(", "))));
            }
            lines.add(Line.from(spans));
        }
        return lines;
    }

    /** The term of the hit, how often it occurs, and where. */
    private List<Line> hitLines(TermsHit hit, @Nullable DocumentsPositions positions) {
        List<Span> heading = new ArrayList<>();
        heading.add(label(words.t("common-column-term")));
        heading.add(Span.raw(TextFormat.bytesText(hit.term().value(), hit.term().binary())));
        if (hit.freq().isPresent()) {
            heading.add(
                    Span.styled(" ×" + hit.freq().getAsInt(), Palette.current().muted()));
        }
        heading.add(Span.raw(", "
                + words.t(
                        "tui-documents-hit-doc",
                        Arg.number("index", hit.index() + 1L),
                        Arg.number("count", hit.docFreq()),
                        Arg.text("keys", "[ ]"))));
        List<Line> lines = new ArrayList<>();
        lines.add(Line.from(heading));
        // Fetched right after the document, so none shows only for a moment.
        if (positions != null && positions.error().isPresent()) {
            lines.add(Line.from("  "
                    + words.t(
                            "tui-documents-cannot-read-positions",
                            Arg.text("error", words.text(positions.error().get())))));
        } else if (positions != null && positions.positions().isEmpty()) {
            lines.add(Line.from("  " + words.t("tui-documents-no-positions")));
        } else if (positions != null) {
            lines.add(Line.from("  "
                    + positions.positions().stream()
                            .map(Documents::positionText)
                            .collect(Collectors.joining(", "))));
        }
        return lines;
    }

    /** {@code 3}, {@code 3 [9–12]}, {@code [9–12]} or with a payload {@code 3 [9–12] ⟨0a0b⟩}. */
    static String positionText(TermPosition position) {
        List<String> parts = new ArrayList<>();
        position.position().ifPresent(at -> parts.add(Integer.toString(at)));
        if (position.startOffset().isPresent() && position.endOffset().isPresent()) {
            parts.add("[" + position.startOffset().getAsInt() + "–"
                    + position.endOffset().getAsInt() + "]");
        }
        position.payload().ifPresent(payload -> parts.add("⟨" + payload + "⟩"));
        return String.join(" ", parts);
    }

    /** The norm, and the field lengths it stands for, as the view says. Before 7, norms include the index-time boost. */
    static String normText(Words words, long norm, @Nullable DocumentsNormLength length) {
        if (length == null) {
            return Long.toString(norm);
        }
        String lengths =
                length.low() == length.high() ? Long.toString(length.low()) : length.low() + "–" + length.high();
        return norm + " → "
                + words.t(
                        "tui-documents-norm-length",
                        Arg.text("length", lengths),
                        Arg.text("boost", length.atBoost() ? "yes" : "no")); // not words: variants
    }

    private void renderPrompt(Frame frame, Rect area, DocIdPrompt prompt, int maxDoc) {
        int width = Math.min(area.width(), 48);
        int height = 4;
        Rect popup = new Rect(
                area.x() + (area.width() - width) / 2,
                area.y() + Math.max(area.height() - height, 0) / 2,
                width,
                Math.min(height, area.height()));
        String message = prompt.error != null
                ? prompt.error
                : words.t(
                        "tui-documents-go-to-hint",
                        Arg.text("last", Integer.toString(maxDoc - 1)),
                        Arg.text("enter", words.keys("Enter")),
                        Arg.text("esc", words.keys("Esc")));
        Panels.clear(frame, popup);
        frame.renderWidget(
                Paragraph.builder()
                        .text(Text.from(
                                Line.from(prompt.input.before() + "▏" + prompt.input.after()),
                                Line.styled(message, Palette.current().muted())))
                        .block(Panels.box(" " + words.t("tui-documents-go-to") + " "))
                        .build(),
                popup);
    }
}
