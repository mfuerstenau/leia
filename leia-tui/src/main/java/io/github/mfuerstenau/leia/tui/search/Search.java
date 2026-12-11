package io.github.mfuerstenau.leia.tui.search;

import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.DO;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.FIND;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.SHOW;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.SORT;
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
import io.github.mfuerstenau.leia.client.documents.NumberFormat;
import io.github.mfuerstenau.leia.client.query.HitFields;
import io.github.mfuerstenau.leia.client.query.LikeSettings;
import io.github.mfuerstenau.leia.client.query.ParserSettings;
import io.github.mfuerstenau.leia.client.query.ScoringSettings;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsMatchQuery;
import io.github.mfuerstenau.leia.protocol.app.search.SearchClauseComparison;
import io.github.mfuerstenau.leia.protocol.app.search.SearchComparison;
import io.github.mfuerstenau.leia.protocol.app.search.SearchExplain;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHandOff;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHighlighting;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHighlights;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHint;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHintJump;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHitList;
import io.github.mfuerstenau.leia.protocol.app.search.SearchLike;
import io.github.mfuerstenau.leia.protocol.app.search.SearchList;
import io.github.mfuerstenau.leia.protocol.app.search.SearchMode;
import io.github.mfuerstenau.leia.protocol.app.search.SearchParser;
import io.github.mfuerstenau.leia.protocol.app.search.SearchRecall;
import io.github.mfuerstenau.leia.protocol.app.search.SearchRunning;
import io.github.mfuerstenau.leia.protocol.app.search.SearchScan;
import io.github.mfuerstenau.leia.protocol.app.search.SearchScoring;
import io.github.mfuerstenau.leia.protocol.app.search.SearchSettings;
import io.github.mfuerstenau.leia.protocol.app.search.SearchSubmitted;
import io.github.mfuerstenau.leia.protocol.app.search.SearchView;
import io.github.mfuerstenau.leia.protocol.app.search.SearchWhyNot;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.search.Explanation;
import io.github.mfuerstenau.leia.protocol.search.HighlightPassage;
import io.github.mfuerstenau.leia.protocol.search.Hit;
import io.github.mfuerstenau.leia.protocol.search.HitField;
import io.github.mfuerstenau.leia.protocol.search.HitHighlight;
import io.github.mfuerstenau.leia.protocol.search.KnnQuery;
import io.github.mfuerstenau.leia.protocol.search.LikeTerm;
import io.github.mfuerstenau.leia.protocol.search.OffsetSource;
import io.github.mfuerstenau.leia.protocol.search.QueryOperator;
import io.github.mfuerstenau.leia.protocol.search.SortValue;
import io.github.mfuerstenau.leia.protocol.search.StartSearchParams;
import io.github.mfuerstenau.leia.tui.prompt.LineInput;
import io.github.mfuerstenau.leia.tui.text.Structures;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.Form;
import io.github.mfuerstenau.leia.tui.widgets.GoMenu;
import io.github.mfuerstenau.leia.tui.widgets.Jump;
import io.github.mfuerstenau.leia.tui.widgets.KeyLegend;
import io.github.mfuerstenau.leia.tui.widgets.Keys;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import io.github.mfuerstenau.leia.tui.widgets.Selection;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The search screen (ADR 0010 to ADR 0014): a query line, the hits of the last query, and a details
 * panel with the parsed query or the explanation of a hit. Enter on a hit shows its document on the
 * documents screen, where {@code [}/{@code ]} step through the hits. Popups set the query parser
 * options (point types included), the More-Like-This settings, the similarity and the sort, and the
 * stored fields per hit. A fifth mode scans the stored values with a regular expression (ADR 0027).
 *
 * <p>It draws the view of the search screen's session (ADR 0140, ADR 0143): the query, the settings,
 * the hits as a window around the selected one, the explanation, the regex scan and the recall check.
 * This class turns the keys into {@link Input}s, which the app turns into the session's operations,
 * and holds the popups, the line editors, the focus and the scrolls.
 */
// A screen that wires its own forms and popups (ADR 0088)
@SuppressWarnings("java:S6539")
public final class Search {

    /** The words of the app, in its language. */
    private final Words words;

    /** How many hits before and after the selected one the session's view carries (ADR 0141). */
    public static final int WINDOW = 100;

    /** Rows that PageUp and PageDown scroll the details. */
    private static final int PAGE = 10;

    /** The widest the sort values of a hit get in the hit list. */
    private static final int MAX_SORT_WIDTH = 32;

    /** How many documents {@code K} on a blank KNN line samples (ADR 0086). */
    static final int RECALL_SAMPLE = 100;

    /** Marks the source document among the hits of a More-Like-This query. */
    private static final String SOURCE_MARK = "◆";

    private static final int COLUMN_SPACING = 1;

    /** What a key asks of the search screen's session or of the app. */
    public sealed interface Input {

        /** A key that changed only what the screen draws itself. */
        record Consumed() implements Input {}

        /** A key that the index lacks a feature for (ADR 0044); {@code what} names it. */
        record Unsupported(String what) implements Input {}

        /** {@code g d}: shows {@code docId} on the documents screen, with the matches of {@code matches}. */
        record ShowDocument(int docId, @Nullable DocumentsMatchQuery matches) implements Input {}

        /** {@code g t} on a hint why a document doesn't match (ADR 0162): {@code term} of {@code field} on the terms screen. */
        record ShowTerm(String field, String term) implements Input {}

        /** {@code g d} on a hint why a document doesn't match (ADR 0162): {@code field} of {@code docId} on the documents screen. */
        record ShowDocumentField(int docId, String field) implements Input {}
    }

    /** An operation of the search screen's session (ADR 0143), which the app sends. */
    public sealed interface Op extends Input {

        /** Searches for the lines as typed; {@code k} null keeps the k. */
        record Submit(
                String line, String knnFilter, @Nullable Integer k) implements Op {}

        record SetMode(SearchMode mode) implements Op {}

        record SetField(String field) implements Op {}

        record SetOptions(
                QueryOperator operator,
                boolean exactCount,
                SearchHighlights highlights,
                boolean caseInsensitive,
                boolean includeDeleted,
                boolean knnExact,
                DocValuesNumber number,
                boolean hex)
                implements Op {}

        record SetParser(SearchParser parser) implements Op {}

        record SetScoring(SearchScoring scoring) implements Op {}

        record ReverseSort() implements Op {}

        record SetLike(SearchLike like) implements Op {}

        record SetHitFields(List<String> shown) implements Op {}

        record SetStoredFields(List<String> stored) implements Op {}

        record SelectRow(SearchList list, int row) implements Op {}

        record Open() implements Op {}

        record Step(boolean forward) implements Op {}

        record Explain() implements Op {}

        /** Explains any document for the search shown, a hit or not (SE-10). */
        record ExplainDocument(int docId) implements Op {}

        /** Pins the shown explanation for comparison, or unpins it (ADR 0161). */
        record Pin() implements Op {}

        record View() implements Op {}

        record CheckRecall() implements Op {}

        record Filter(boolean withDeleted) implements Op {}

        record Cancel() implements Op {}

        record Term(String field, BytesValue term) implements Op {}

        record Like(int docId) implements Op {}

        record DocValues(String field, DocValuesNumber number, boolean hex, List<String> values) implements Op {}

        record Nearest(String field, int docId) implements Op {}

        record Mark(long mark) implements Op {}

        record Restore(long mark) implements Op {}
    }

    /** The line that the keys edit while {@link #editing}. */
    private enum EditLine {
        /** The query line. */
        QUERY,
        /** The filter line of the KNN mode. */
        FILTER,
        /** The k of the KNN mode. */
        K,
        /** The document to explain for the search shown (SE-10). */
        DOC
    }

    /** The panel that the navigation keys move in. */
    enum Focus {
        HITS,
        DETAILS
    }

    /** What the index can do (ADR 0044). */
    private Set<Feature> features;

    /** The session's view shown; null before the session started. */
    private @Nullable SearchView view;

    /** The popup that takes the keys, while it is open: one of the four forms, or null. */
    private @Nullable Object form;

    /** The query line's editor: the view's line, or what was typed since. */
    private final LineInput input = new LineInput("");

    /** The KNN filter line's editor. */
    private final LineInput knnFilter = new LineInput("");

    /** The k being typed. */
    private LineInput kInput = new LineInput("");

    /** The document id being typed, to explain (SE-10). */
    private LineInput docInput = new LineInput("");

    private EditLine editLine = EditLine.QUERY;

    private boolean editing;

    private Focus focus = Focus.HITS;

    /** The first line of the details panel that is shown. */
    private int detailsScroll;

    /**
     * The hint marked among those why the explained document doesn't match that jump somewhere
     * (ADR 0164), which {@code [} and {@code ]} move and {@code g t} or {@code g d} follow.
     */
    private int hintCursor;

    /** The serial of the last hand-off taken (ADR 0143 §5). */
    private long handedOff;

    private final Scrolls scrolls = new Scrolls();

    /** The search screen of an index that can do {@code features}, before its session started. */
    public Search(Words words, Set<Feature> features) {
        this.words = words;
        this.features = Set.copyOf(features);
    }

    /** Offers only the keys that {@code features} allow (ADR 0044). */
    public Search withFeatures(Set<Feature> features) {
        this.features = Set.copyOf(features);
        return this;
    }

    private boolean supports(Feature... needed) {
        return features.containsAll(List.of(needed));
    }

    /** The session's id; only once it started. */
    public long session() {
        return Objects.requireNonNull(view).session();
    }

    /** The view shown; null before the session started. */
    public @Nullable SearchView view() {
        return view;
    }

    /** Whether the keys wait for the session to start. */
    public boolean waiting() {
        return view == null;
    }

    /** Whether a search, explanation, highlight, scan or check runs: what Esc stops. */
    public boolean busy() {
        return view != null && view.busy();
    }

    /**
     * Shows {@code next}, unless a newer view of the session is shown; returns what it handed to the
     * documents screen since the view before, once (ADR 0143 §5). A line that another screen set
     * replaces what was typed.
     */
    public Optional<SearchHandOff> show(SearchView next) {
        SearchView before = view;
        if (before != null && before.session() == next.session() && before.version() >= next.version()) {
            return Optional.empty();
        }
        view = next;
        if (before == null || !jumpingHints(before).equals(jumpingHints(next))) {
            hintCursor = 0;
        }
        if (before == null || before.session() != next.session()) {
            handedOff = next.handOff().map(SearchHandOff::serial).orElse(0L);
            syncLines(next, true);
            return Optional.empty();
        }
        if (!listOf(before).equals(listOf(next)) || mode(before) != mode(next)) {
            focus = Focus.HITS;
            detailsScroll = 0;
        } else if (!before.document().equals(next.document())) {
            detailsScroll = 0;
        }
        syncLines(
                next, !before.line().equals(next.line()) || !before.knnFilter().equals(next.knnFilter()));
        Optional<SearchHandOff> handOff = next.handOff().filter(h -> h.serial() > handedOff);
        handOff.ifPresent(h -> handedOff = h.serial());
        return handOff;
    }

    /** The list a view shows: its hits' id, its scan's or its recall check's, for the focus to start over on a new one. */
    private static String listOf(SearchView shown) {
        if (shown.recall().isPresent()) {
            return "recall:" + shown.recall().get().params(); // not words: an id
        }
        if (shown.scan().isPresent()) {
            return "scan:" + shown.scan().get().list(); // not words: an id
        }
        return "hits:" // not words: an id
                + shown.submitted()
                        .flatMap(SearchSubmitted::hits)
                        .map(SearchHitList::list)
                        .orElse(-1L);
    }

    private static SearchMode mode(SearchView shown) {
        return shown.mode();
    }

    /**
     * The editors take the view's lines if {@code changed}: the session set them, as a search from
     * another screen does, which closes the line being edited. Otherwise what was typed stays.
     */
    private void syncLines(SearchView shown, boolean changed) {
        if (!changed) {
            return;
        }
        editing = false;
        if (!input.text().equals(shown.line())) {
            input.set(shown.line());
        }
        if (!knnFilter.text().equals(shown.knnFilter())) {
            knnFilter.set(shown.knnFilter());
        }
    }

    /** What {@code key} is called if the index lacks a feature it needs (ADR 0044); empty otherwise. */
    private Optional<String> unsupported(KeyEvent key) {
        boolean regex = view != null && view.mode() == SearchMode.REGEX;
        if (key.code() == KeyCode.ENTER) {
            return need("tui-feature-open-doc", Feature.DOCUMENTS);
        }
        if (key.code() != KeyCode.CHAR) {
            return Optional.empty();
        }
        return switch (key.codePoint()) {
            case 'm' ->
                view == null || view.modes().size() > 1
                        ? Optional.empty()
                        : Optional.of(words.t("tui-feature-other-modes"));
            case 'b', 'B' -> need("tui-feature-browse", Feature.FILTER);
            case 's', 'S' ->
                regex || view == null || view.scores()
                        ? Optional.empty()
                        : Optional.of(words.t("common-search-scoring"));
            case 'x', 'y', 'P' -> regex ? Optional.empty() : need("common-feature-explain", Feature.EXPLAIN);
            case 'H' -> regex ? Optional.empty() : need("common-feature-highlight", Feature.HIGHLIGHT);
            case 'v' -> regex ? Optional.empty() : need("common-view", Feature.HIGHLIGHT);
            default -> Optional.empty();
        };
    }

    private Optional<String> need(String what, Feature feature) {
        return supports(feature) ? Optional.empty() : Optional.of(words.t(what));
    }

    /** Whether the query line or a popup takes the keys, Esc included. */
    public boolean prompting() {
        return editing || form != null;
    }

    /** Closes the query line and the popup, as a jump into the screen does. */
    public void closePrompt() {
        editing = false;
        form = null;
    }

    /**
     * Edits the query line while it is open (Enter searches, Esc closes it), or a popup (Enter applies
     * and searches again, Esc cancels). Otherwise {@code /} opens the line, {@code m} cycles classic
     * syntax, standard syntax, a term, doc values, More-Like-This for a document or a text, and a
     * regex over stored values, {@code p} opens the parser options or the More-Like-This settings,
     * {@code s} the similarity and the sort, {@code S} reverses the first sort level, {@code l} the stored fields per hit, {@code f}/{@code F}
     * step the field, {@code n} the encoding of a doc values number field, {@code h} switches its bytes
     * between text and hex, {@code a} switches between OR and AND, {@code t} between an exact and an
     * approximate count, {@code x} explains the selected hit, {@code y} any document by its id (SE-10),
     * Enter shows its document, {@code
     * b}/{@code B} browse the documents that match without or with the deleted ones (ADR 0031, ADR
     * 0032 for the regex), and Tab switches between the hits and the details.
     */
    public Optional<Input> handleKey(KeyEvent key) {
        if (form != null) {
            return formKey(key);
        }
        if (editing) {
            return editKey(key);
        }
        Optional<String> unsupported = unsupported(key);
        if (unsupported.isPresent()) {
            return unsupported.map(Input.Unsupported::new);
        }
        SearchView shown = view;
        if (shown == null) {
            return Optional.empty();
        }
        if (shown.mode() == SearchMode.REGEX) {
            Optional<Optional<Input>> handled = regexKey(shown, key);
            if (handled.isPresent()) {
                return handled.get();
            }
        }
        KeyCode code = key.code();
        boolean recalls = shown.mode() == SearchMode.KNN && shown.recall().isPresent();
        if (code == KeyCode.ENTER) {
            return Optional.of(new Op.Open());
        }
        if (code == KeyCode.TAB) {
            focus = focus == Focus.HITS ? Focus.DETAILS : Focus.HITS;
            return Optional.of(new Input.Consumed());
        }
        if (code == KeyCode.CHAR) {
            Optional<Optional<Input>> handled = charKey(shown, key.codePoint());
            if (handled.isPresent()) {
                return handled.get();
            }
        }
        return moveKey(shown, key, recalls);
    }

    /** A key while a line of the query is edited: Enter submits, Esc stops. */
    private Optional<Input> editKey(KeyEvent key) {
        switch (key.code()) {
            case ENTER -> {
                editing = false;
                if (editLine == EditLine.DOC) {
                    Integer docId = parseDocId(docInput.text());
                    return Optional.of(docId == null ? new Input.Consumed() : new Op.ExplainDocument(docId));
                }
                Integer k = editLine == EditLine.K ? parseK(kInput.text()) : null;
                return Optional.of(new Op.Submit(input.text(), knnFilter.text(), k));
            }
            case ESCAPE -> editing = false;
            default -> typeKey(key);
        }
        return Optional.of(new Input.Consumed());
    }

    /** {@code text} as a k: from 1 to the most a KNN query takes, the nearest of those if out of range; null if blank. */
    static @Nullable Integer parseK(String text) {
        if (text.isBlank()) {
            return null;
        }
        try {
            return Math.clamp(Long.parseLong(text.strip()), 1, KnnQuery.MAX_K);
        } catch (NumberFormatException _) {
            // More digits than a long has.
            return KnnQuery.MAX_K;
        }
    }

    /** {@code text} as a document id, the largest int if it has more digits; null if blank. */
    static @Nullable Integer parseDocId(String text) {
        if (text.isBlank()) {
            return null;
        }
        try {
            return (int) Math.min(Long.parseLong(text.strip()), Integer.MAX_VALUE);
        } catch (NumberFormatException _) {
            // More digits than a long has.
            return Integer.MAX_VALUE;
        }
    }

    /** Edits the line being edited. */
    private void typeKey(KeyEvent key) {
        String typed = LineInput.typed(key);
        // A document id and k have digits only.
        boolean nonDigit = typed != null && !typed.chars().allMatch(c -> c >= '0' && c <= '9');
        switch (editLine) {
            case FILTER -> knnFilter.handleKey(key, LineInput::wordStart);
            case K -> {
                if (!nonDigit) {
                    kInput.handleKey(key, LineInput::wordStart);
                }
            }
            case DOC -> {
                if (!nonDigit) {
                    docInput.handleKey(key, LineInput::wordStart);
                }
            }
            case QUERY -> {
                boolean like = view != null && view.mode() == SearchMode.LIKE;
                if (!(like && nonDigit)) {
                    input.handleKey(key, LineInput::wordStart);
                }
            }
        }
    }

    private Optional<Input> moveKey(SearchView shown, KeyEvent key, boolean recalls) {
        if (focus == Focus.DETAILS) {
            scrollDetails(key);
            return Optional.empty();
        }
        if (recalls) {
            SearchRecall recall = shown.recall().orElseThrow();
            return Selection.moved(recall.selected(), recall.rows(), key).stream()
                    .<Input>mapToObj(row -> new Op.SelectRow(SearchList.RECALL, row))
                    .findFirst();
        }
        Optional<SearchHitList> list = shown.submitted().flatMap(SearchSubmitted::hits);
        if (list.isEmpty()) {
            return Optional.empty();
        }
        OptionalInt row =
                Selection.moved(list.get().selected().orElse(0), list.get().size(), key);
        return row.isEmpty() ? Optional.empty() : Optional.of(new Op.SelectRow(SearchList.HITS, row.getAsInt()));
    }

    /** The toggles as the view has them, for a key to change one of. */
    private static Op.SetOptions options(SearchView shown) {
        return new Op.SetOptions(
                shown.operator(),
                shown.exactCount(),
                shown.highlights(),
                shown.caseInsensitive(),
                shown.includeDeleted(),
                shown.knnExact(),
                shown.number(),
                shown.hex());
    }

    /** Whether the mode parses a query, with the parser's options and operator. */
    private static boolean parses(SearchMode mode) {
        return mode == SearchMode.CLASSIC || mode == SearchMode.STANDARD || mode == SearchMode.KNN;
    }

    /** Whether the mode has a field to search. */
    private static boolean hasFields(SearchView shown) {
        return switch (shown.mode()) {
            case DOC_VALUES -> !shown.docValuesFields().isEmpty();
            case KNN -> !shown.vectorFields().isEmpty();
            case REGEX -> true;
            default -> !shown.fields().isEmpty();
        };
    }

    /** The character keys of every mode but the regex one; empty for a key they don't take. */
    // Long cases that each end in a return read better as statements than with yield
    @SuppressWarnings("RefactorSwitch")
    private Optional<Optional<Input>> charKey(SearchView shown, int c) {
        Optional<Input> consumed = Optional.of(new Input.Consumed());
        SearchMode mode = shown.mode();
        boolean knn = mode == SearchMode.KNN;
        Op.SetOptions o = options(shown);
        switch (c) {
            case '/' -> {
                edit(hasFields(shown), EditLine.QUERY);
                return Optional.of(consumed);
            }
            case '[', ']' -> {
                int hints = jumpingHints(shown).size();
                if (hints < 2) {
                    return Optional.empty();
                }
                hintCursor = Math.clamp(hintCursor + (c == ']' ? 1L : -1L), 0, hints - 1);
                return Optional.of(consumed);
            }
            case 'w' -> {
                edit(knn && hasFields(shown), EditLine.FILTER);
                return Optional.of(consumed);
            }
            case 'k' -> {
                return editK(shown);
            }
            case 'e' -> {
                return knn
                        ? Optional.of(Optional.of(new Op.SetOptions(
                                o.operator(),
                                o.exactCount(),
                                o.highlights(),
                                o.caseInsensitive(),
                                o.includeDeleted(),
                                !o.knnExact(),
                                o.number(),
                                o.hex())))
                        : Optional.empty();
            }
            case 'K' -> {
                return knn ? Optional.of(Optional.of(new Op.CheckRecall())) : Optional.empty();
            }
            case 'm' -> {
                List<SearchMode> modes = shown.modes();
                return Optional.of(Optional.of(new Op.SetMode(modes.get((modes.indexOf(mode) + 1) % modes.size()))));
            }
            case 'p' -> {
                openParserForm(shown);
                return Optional.of(consumed);
            }
            case 's' -> {
                SearchSettings settings = shown.settings();
                form = new ScoringForm(
                        words, ScoringSettings.of(settings.scoring(), ScoringSettings.fields(settings.sortable())));
                return Optional.of(consumed);
            }
            case 'S' -> {
                return Optional.of(Optional.of(new Op.ReverseSort()));
            }
            case 'l' -> {
                form = new FieldsForm(words, hitFields(shown.settings()));
                return Optional.of(consumed);
            }
            case 'f', 'F' -> {
                return Optional.of(
                        nextField(shown, c == 'f').<Input>map(Op.SetField::new).or(() -> consumed));
            }
            case 'n' -> {
                return mode == SearchMode.DOC_VALUES && shown.numberField()
                        ? Optional.of(Optional.of(new Op.SetOptions(
                                o.operator(),
                                o.exactCount(),
                                o.highlights(),
                                o.caseInsensitive(),
                                o.includeDeleted(),
                                o.knnExact(),
                                nextNumber(o.number()),
                                o.hex())))
                        : Optional.empty();
            }
            case 'h' -> {
                return mode == SearchMode.DOC_VALUES && !shown.numberField()
                        ? Optional.of(Optional.of(new Op.SetOptions(
                                o.operator(),
                                o.exactCount(),
                                o.highlights(),
                                o.caseInsensitive(),
                                o.includeDeleted(),
                                o.knnExact(),
                                o.number(),
                                !o.hex())))
                        : Optional.empty();
            }
            case 'a' -> {
                return parses(mode)
                        ? Optional.of(Optional.of(new Op.SetOptions(
                                o.operator() == QueryOperator.OR ? QueryOperator.AND : QueryOperator.OR,
                                o.exactCount(),
                                o.highlights(),
                                o.caseInsensitive(),
                                o.includeDeleted(),
                                o.knnExact(),
                                o.number(),
                                o.hex())))
                        : Optional.of(consumed);
            }
            case 't' -> {
                return Optional.of(Optional.of(new Op.SetOptions(
                        o.operator(),
                        !o.exactCount(),
                        o.highlights(),
                        o.caseInsensitive(),
                        o.includeDeleted(),
                        o.knnExact(),
                        o.number(),
                        o.hex())));
            }
            case 'x' -> {
                return Optional.of(Optional.of(new Op.Explain()));
            }
            case 'P' -> {
                return Optional.of(Optional.of(new Op.Pin()));
            }
            case 'y' -> {
                if (shown.submitted().isPresent()) {
                    editing = true;
                    editLine = EditLine.DOC;
                    docInput = new LineInput("");
                }
                return Optional.of(consumed);
            }
            case 'H' -> {
                if (mode == SearchMode.DOC_VALUES || knn) {
                    return Optional.empty();
                }
                SearchHighlights next = switch (o.highlights()) {
                    case QUERY_FIELDS -> SearchHighlights.ANY_FIELD;
                    case ANY_FIELD -> SearchHighlights.OFF;
                    case OFF -> SearchHighlights.QUERY_FIELDS;
                };
                return Optional.of(Optional.of(new Op.SetOptions(
                        o.operator(),
                        o.exactCount(),
                        next,
                        o.caseInsensitive(),
                        o.includeDeleted(),
                        o.knnExact(),
                        o.number(),
                        o.hex())));
            }
            case 'v' -> {
                return Optional.of(Optional.of(new Op.View()));
            }
            case 'b', 'B' -> {
                return Optional.of(Optional.of(new Op.Filter(c == 'B')));
            }
            default -> {
                return Optional.empty();
            }
        }
    }

    /** The field after the mode's, or the one before, round; empty if the mode has none to step. */
    private static Optional<String> nextField(SearchView shown, boolean forward) {
        List<String> names;
        Optional<String> current;
        switch (shown.mode()) {
            case DOC_VALUES -> {
                names = shown.docValuesFields().stream().map(IndexField::name).toList();
                current = shown.docValuesField();
            }
            case KNN -> {
                names = shown.vectorFields().stream().map(IndexField::name).toList();
                current = shown.vectorField();
            }
            case LIKE, LIKE_TEXT, REGEX -> {
                return Optional.empty();
            }
            default -> {
                names = shown.fields();
                current = shown.field();
            }
        }
        if (names.isEmpty()) {
            return Optional.empty();
        }
        int at = Math.max(current.map(names::indexOf).orElse(0), 0);
        int size = names.size();
        return Optional.of(names.get(forward ? (at + 1) % size : (at + size - 1) % size));
    }

    /** The fields per hit as the popup edits them. */
    private static HitFields hitFields(SearchSettings settings) {
        return new HitFields(
                settings.hitFields(),
                settings.hitFields().stream()
                        .map(settings.shownHitFields()::contains)
                        .toList());
    }

    /** Starts editing {@code line}, if {@code allowed}. */
    private void edit(boolean allowed, EditLine line) {
        if (allowed) {
            editing = true;
            editLine = line;
        }
    }

    private Optional<Optional<Input>> editK(SearchView shown) {
        if (shown.mode() == SearchMode.KNN && hasFields(shown)) {
            editing = true;
            editLine = EditLine.K;
            kInput = new LineInput(Integer.toString(shown.k()));
            return Optional.of(Optional.of(new Input.Consumed()));
        }
        return Optional.empty();
    }

    /** The More Like This options for its modes, the parser's for those that parse a query. */
    private void openParserForm(SearchView shown) {
        // The KNN filter is a classic query, with the classic mode's parser options and operator.
        SearchMode mode = shown.mode();
        SearchSettings settings = shown.settings();
        if (mode == SearchMode.LIKE || mode == SearchMode.LIKE_TEXT) {
            form = new LikeForm(words, LikeSettings.of(settings.like(), settings.likeFields()));
        } else if (parses(mode)) {
            form = new OptionsForm(
                    words, ParserSettings.of(settings.parser(), settings.dateFields()), mode != SearchMode.STANDARD);
        }
    }

    /** Passes a key to the open popup, and takes its outcome: a changed setting searches again. */
    private Optional<Input> formKey(KeyEvent key) {
        Form.Event<?> event = switch (Objects.requireNonNull(form)) {
            case OptionsForm options -> options.handleKey(key);
            case LikeForm likeForm -> likeForm.handleKey(key);
            case ScoringForm scoringForm -> scoringForm.handleKey(key);
            case FieldsForm fieldsForm -> fieldsForm.handleKey(key);
            default -> throw new IllegalStateException(form.toString());
        };
        if (event instanceof Form.Event.None<?>) {
            return Optional.of(new Input.Consumed());
        }
        form = null;
        if (!(event instanceof Form.Event.Apply<?> apply)) {
            return Optional.of(new Input.Consumed());
        }
        return Optional.of(
                switch (apply.draft()) {
                    case ParserSettings parser -> new Op.SetParser(parser.toRecord());
                    case LikeSettings like -> new Op.SetLike(like.toRecord());
                    case ScoringSettings scoring -> new Op.SetScoring(scoring.toRecord());
                    case HitFields fields -> new Op.SetHitFields(fields.shownNames());
                    default -> new Input.Consumed();
                });
    }

    /**
     * The keys of the regex mode: {@code /} edits the pattern, {@code i} switches case-insensitivity,
     * {@code d} whether deleted documents are scanned, Enter shows the selected hit's document, {@code
     * v} its value with the matches, and the navigation keys move through the hits. The parser,
     * scoring, field, operator, count and explain keys do nothing. Empty for the keys the other modes
     * share: {@code m}, {@code l}, {@code b}/{@code B} and Tab.
     */
    private Optional<Optional<Input>> regexKey(SearchView shown, KeyEvent key) {
        Optional<Input> consumed = Optional.of(new Input.Consumed());
        Op.SetOptions o = options(shown);
        if (key.code() == KeyCode.ENTER) {
            return Optional.of(Optional.of(new Op.Open()));
        }
        if (key.code() == KeyCode.CHAR) {
            switch (key.codePoint()) {
                case '/' -> {
                    edit(true, EditLine.QUERY);
                    return Optional.of(consumed);
                }
                case 'i' -> {
                    return Optional.of(Optional.of(new Op.SetOptions(
                            o.operator(),
                            o.exactCount(),
                            o.highlights(),
                            !o.caseInsensitive(),
                            o.includeDeleted(),
                            o.knnExact(),
                            o.number(),
                            o.hex())));
                }
                case 'd' -> {
                    return Optional.of(Optional.of(new Op.SetOptions(
                            o.operator(),
                            o.exactCount(),
                            o.highlights(),
                            o.caseInsensitive(),
                            !o.includeDeleted(),
                            o.knnExact(),
                            o.number(),
                            o.hex())));
                }
                case 'p', 's', 'S', 'f', 'F', 'a', 't', 'x', 'y' -> {
                    return Optional.of(consumed);
                }
                case 'v' -> {
                    return Optional.of(Optional.of(new Op.View()));
                }
                default -> {}
            }
        }
        Optional<SearchScan> scan = shown.scan();
        if (focus == Focus.HITS && key.code() != KeyCode.TAB && scan.isPresent()) {
            OptionalInt row =
                    Selection.moved(scan.get().selected().orElse(0), scan.get().size(), key);
            if (row.isPresent()) {
                return Optional.of(Optional.of(new Op.SelectRow(SearchList.SCAN, row.getAsInt())));
            }
        }
        return Optional.empty();
    }

    private void scrollDetails(KeyEvent key) {
        switch (key.code()) {
            case DOWN -> detailsScroll = saturated(detailsScroll + 1L);
            case UP -> detailsScroll = Math.max(detailsScroll - 1, 0);
            case PAGE_DOWN -> detailsScroll = saturated(detailsScroll + (long) PAGE);
            case PAGE_UP -> detailsScroll = Math.max(detailsScroll - PAGE, 0);
            case HOME -> detailsScroll = 0;
            case END -> detailsScroll = Integer.MAX_VALUE;
            case CHAR -> {
                switch (key.codePoint()) {
                    case 'j' -> detailsScroll = saturated(detailsScroll + 1L);
                    case 'k' -> detailsScroll = Math.max(detailsScroll - 1, 0);
                    case 'g' -> detailsScroll = 0;
                    case 'G' -> detailsScroll = Integer.MAX_VALUE;
                    default -> {}
                }
            }
            default -> {}
        }
    }

    private static int saturated(long value) {
        return (int) Math.min(value, Integer.MAX_VALUE);
    }

    /** The keys of the query line or the popup while one takes the keys; empty otherwise. */
    public Optional<String> promptKeys() {
        switch (form) {
            case OptionsForm options -> {
                return Optional.of(options.keys());
            }
            case LikeForm likeForm -> {
                return Optional.of(likeForm.keys());
            }
            case ScoringForm scoring -> {
                return Optional.of(scoring.keys());
            }
            case FieldsForm fields -> {
                return Optional.of(fields.keys());
            }
            case null, default -> {}
        }
        if (editing && editLine == EditLine.DOC) {
            return Optional.of(KeyLegend.legend(
                    KeyLegend.entry(words, "⏎", "tui-key-explain"),
                    KeyLegend.entry(words, "Esc", "tui-key-cancel"),
                    words.t("tui-search-digits-only"),
                    KeyLegend.clear(words)));
        }
        if (editing && editLine == EditLine.K) {
            return Optional.of(KeyLegend.legend(
                    KeyLegend.entry(words, "⏎", "tui-key-set-k-and-search"),
                    KeyLegend.entry(words, "Esc", "tui-key-cancel"),
                    words.t("tui-search-digits-only"),
                    KeyLegend.clear(words)));
        }
        if (editing) {
            return Optional.of(KeyLegend.legend(
                    KeyLegend.entry(words, "⏎", "tui-key-search"),
                    KeyLegend.entry(words, "Esc", "tui-key-done"),
                    KeyLegend.entry(words, "←→ Ctrl+A/E/K/W", "tui-key-edit"),
                    KeyLegend.clear(words)));
        }
        return Optional.empty();
    }

    /** The keys of the mode (ADR 0120): those the index has the features for (ADR 0044). */
    public Keys keys() {
        SearchMode mode = view == null ? SearchMode.CLASSIC : view.mode();
        boolean like = mode == SearchMode.LIKE || mode == SearchMode.LIKE_TEXT;
        boolean knn = mode == SearchMode.KNN;
        Keys.Builder keys = Keys.builder(words)
                .key(
                        FIND,
                        "/",
                        switch (mode) {
                            case REGEX -> "tui-key-pattern";
                            case LIKE -> "tui-key-doc-id";
                            case LIKE_TEXT -> "tui-key-text";
                            case DOC_VALUES -> "tui-key-values";
                            case KNN -> "tui-key-target";
                            case TERM -> "tui-key-term";
                            default -> "tui-key-query";
                        })
                .keyIf(view != null && view.modes().size() > 1, FIND, "m", "tui-key-mode");
        if (mode == SearchMode.REGEX) {
            return keys.more(FIND, "i", "tui-key-case")
                    .more(FIND, "d", "tui-key-deleted")
                    .keyIf(supports(Feature.DOCUMENTS), SHOW, "⏎", "tui-key-open-doc")
                    .key(SHOW, "v", "tui-key-view-value")
                    .more(SHOW, "l", "tui-key-stored-fields")
                    .build();
        }
        boolean highlights = supports(Feature.HIGHLIGHT) && mode != SearchMode.DOC_VALUES && !knn;
        // Enter on a sampled target of a recall check searches its nearest (ADR 0086).
        boolean sampled = knn
                && view != null
                && view.recall().filter(KnnRecallPanel::sampled).isPresent();
        return keys.moreIf(knn, FIND, "w", "tui-key-filter")
                .moreIf(knn, FIND, "k", "tui-key-k")
                .moreIf(knn, FIND, "e", "tui-key-exact")
                .moreIf(!like, FIND, "f/F", "tui-key-field")
                .moreIf(mode == SearchMode.DOC_VALUES, FIND, "n", "tui-key-number")
                .moreIf(mode == SearchMode.DOC_VALUES, FIND, "h", "tui-key-hex")
                .moreIf(mode == SearchMode.CLASSIC || mode == SearchMode.STANDARD || knn, FIND, "a", "tui-key-and-or")
                .moreIf(like, FIND, "p", "tui-key-more-like-this-settings")
                .moreIf(parses(mode), FIND, "p", "tui-key-parser-options")
                .keyIf(sampled, SHOW, "⏎", "tui-key-nearest")
                .keyIf(!sampled && supports(Feature.DOCUMENTS), SHOW, "⏎", "tui-key-open-doc")
                .keyIf(highlights, SHOW, "v", "tui-key-view")
                .moreIf(highlights, SHOW, "H", "tui-key-highlight")
                .keyIf(supports(Feature.EXPLAIN), SHOW, "x", "tui-key-explain")
                .moreIf(supports(Feature.EXPLAIN), SHOW, "y", "tui-key-explain-doc")
                .keyIf(pinnable(), SHOW, "P", unpins() ? "tui-key-unpin" : "tui-key-pin")
                .keyIf(stepsHints(), SHOW, "[/]", "tui-key-hint")
                .more(SHOW, "t", "tui-key-count")
                .more(SHOW, "l", "tui-key-stored-fields")
                .keyIf(view != null && view.scores(), SORT, "s/S", "tui-key-sort")
                .moreIf(knn, DO, "K", "tui-key-recall")
                .keyIf(supports(Feature.FILTER), DO, "b/B", "tui-key-browse")
                .build();
    }

    /**
     * The jumps of the {@code g} menu (ADR 0120): the selected hit's document, or the field of a hint
     * why the explained document doesn't match; and the term of such a hint (ADR 0162).
     */
    public List<GoMenu.Target> jumps() {
        List<GoMenu.Target> jumps = new ArrayList<>();
        Optional<SearchHint> field = whyHint(SearchHintJump.DOCUMENT_FIELD);
        OptionalInt doc = view == null ? OptionalInt.empty() : view.document();
        if (supports(Feature.DOCUMENTS) && field.isPresent()) {
            jumps.add(new GoMenu.Target(
                    Jump.DOCUMENT,
                    words.t(
                            "tui-search-go-field",
                            Arg.text("field", field.get().field().orElseThrow()),
                            Arg.text("doc", Integer.toString(explainedDoc())))));
        } else if (supports(Feature.DOCUMENTS) && doc.isPresent()) {
            jumps.add(new GoMenu.Target(
                    Jump.DOCUMENT,
                    words.t("tui-search-go-document", Arg.text("doc", Integer.toString(doc.getAsInt())))));
        }
        Optional<SearchHint> term = whyHint(SearchHintJump.TERM);
        if (supports(Feature.TERMS) && term.isPresent()) {
            jumps.add(new GoMenu.Target(
                    Jump.TERMS,
                    words.t(
                            "tui-search-go-term",
                            Arg.text("term", term.get().term().orElseThrow()),
                            Arg.text("field", term.get().field().orElseThrow()))));
        }
        return jumps;
    }

    /**
     * The hint why the explained document doesn't match that jumps {@code jump} (ADR 0162): the marked
     * one if it does, else the first that does (ADR 0164).
     */
    private Optional<SearchHint> whyHint(SearchHintJump jump) {
        List<SearchHint> hints = view == null ? List.of() : jumpingHints(view);
        if (hintCursor < hints.size() && hints.get(hintCursor).jump() == jump) {
            return Optional.of(hints.get(hintCursor));
        }
        return hints.stream().filter(hint -> hint.jump() == jump).findFirst();
    }

    /** The hints why the explained document doesn't match that jump somewhere, as {@code g} would. */
    private static List<SearchHint> jumpingHints(SearchView shown) {
        return shown.explain()
                .flatMap(SearchExplain::whyNot)
                .map(why -> why.hints().stream().filter(Search::jumps).toList())
                .orElse(List.of());
    }

    /** Whether {@code hint} leads somewhere: to its term on the terms screen, or to its field of the document. */
    private static boolean jumps(SearchHint hint) {
        return switch (hint.jump()) {
            case TERM -> hint.field().isPresent() && hint.term().isPresent();
            case DOCUMENT_FIELD -> hint.field().isPresent();
            case NONE -> false;
        };
    }

    /** Whether {@code [} and {@code ]} have hints to step through: two or more that jump. */
    private boolean stepsHints() {
        return view != null && jumpingHints(view).size() > 1;
    }

    /** The explained document; -1 without one. */
    private int explainedDoc() {
        return Optional.ofNullable(view)
                .flatMap(SearchView::explain)
                .map(SearchExplain::docId)
                .orElse(-1);
    }

    /**
     * Where {@code g} and {@code jump} go: {@code g d} shows the field of a hint why the explained
     * document doesn't match, else the selected hit's document, as Enter does; {@code g t} the term of
     * such a hint.
     */
    public Optional<Input> jump(Jump jump) {
        if (jump == Jump.TERMS) {
            Optional<SearchHint> term = whyHint(SearchHintJump.TERM);
            if (term.isEmpty()) {
                return Optional.empty();
            }
            if (!supports(Feature.TERMS)) {
                return Optional.of(new Input.Unsupported(words.t("tui-feature-term-docs")));
            }
            return Optional.of(new Input.ShowTerm(
                    term.get().field().orElseThrow(), term.get().term().orElseThrow()));
        }
        if (jump != Jump.DOCUMENT) {
            return Optional.empty();
        }
        if (!supports(Feature.DOCUMENTS)) {
            return Optional.of(new Input.Unsupported(words.t("tui-feature-open-doc")));
        }
        Optional<SearchHint> field = whyHint(SearchHintJump.DOCUMENT_FIELD);
        if (field.isPresent()) {
            return Optional.of(new Input.ShowDocumentField(
                    explainedDoc(), field.get().field().orElseThrow()));
        }
        SearchView shown = view;
        if (shown == null || shown.document().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Input.ShowDocument(
                shown.document().getAsInt(), shown.matches().orElse(null)));
    }

    public void render(Frame frame, Rect area) {
        SearchView shown = view;
        if (shown == null) {
            frame.renderWidget(panel(queryPanelTitle(), true), area);
            return;
        }
        if (!hasFields(shown)) {
            String text = switch (shown.mode()) {
                case DOC_VALUES -> words.t("tui-search-no-doc-values", Arg.text("key", "m"));
                case KNN -> words.t("tui-search-no-vectors", Arg.text("key", "m"));
                default -> words.t("tui-search-no-postings");
            };
            frame.renderWidget(Panels.wrapped(text, panel(queryPanelTitle(), true), area), area);
            return;
        }
        List<Rect> parts = Layout.vertical()
                // The KNN mode has a second line, for the filter.
                .constraints(
                        Constraint.length(shown.mode() == SearchMode.KNN ? 4 : 3),
                        Constraint.fill(3),
                        Constraint.fill(2))
                .split(area);
        renderQuery(frame, parts.get(0), shown);
        renderHits(frame, parts.get(1), shown);
        renderDetails(frame, parts.get(2), shown);
        switch (form) {
            case OptionsForm options -> options.render(frame, area);
            case LikeForm likeForm -> likeForm.render(frame, area);
            case ScoringForm scoringForm -> scoringForm.render(frame, area);
            case FieldsForm fieldsForm -> fieldsForm.render(frame, area);
            case null, default -> {}
        }
    }

    private void renderQuery(Frame frame, Rect area, SearchView shown) {
        String fieldName = shown.field().map(TextFormat::escapeControl).orElse("");
        String title = queryTitle(shown, fieldName);
        Block block = panel(title, editing);
        Rect inner = block.inner(area);
        frame.renderWidget(block, area);
        if (shown.mode() == SearchMode.KNN && inner.height() > 1) {
            renderKnnSecondLine(frame, new Rect(inner.x(), inner.y() + 1, inner.width(), 1), fieldName);
            inner = new Rect(inner.x(), inner.y(), inner.width(), 1);
        }
        if (editing && editLine == EditLine.DOC) {
            String label = words.t("tui-search-explain-doc") + " ";
            Rect rest = new Rect(
                    inner.x() + CharWidth.of(label), inner.y(), Math.max(inner.width() - CharWidth.of(label), 0), 1);
            LineInput.Visible visible = docInput.visible(rest.width());
            frame.renderWidget(
                    Paragraph.from(
                            Line.from(Span.styled(label, Palette.current().label()), Span.raw(visible.text()))),
                    inner);
            frame.setCursorPosition(rest.x() + visible.cursorColumn(), rest.y());
        } else if (editing && editLine == EditLine.QUERY) {
            LineInput.Visible visible = input.visible(inner.width());
            frame.renderWidget(Paragraph.from(Line.from(visible.text())), inner);
            frame.setCursorPosition(inner.x() + visible.cursorColumn(), inner.y());
        } else if (input.text().isEmpty()) {
            String key = switch (shown.mode()) {
                case LIKE -> "tui-search-hint-like";
                case LIKE_TEXT -> "tui-search-hint-like-text";
                case REGEX -> "tui-search-hint-regex";
                case DOC_VALUES -> "tui-search-hint-doc-values";
                case KNN -> "tui-search-hint-knn";
                default -> "tui-search-hint";
            };
            String hint = words.t(key, Arg.text("key", "/"), Arg.text("like", "g m"), Arg.text("knn", "g n"));
            // A language's hint may be longer than the line: shortened with …, never cut in a word.
            frame.renderWidget(
                    Paragraph.from(Line.styled(Panels.ellipsized(hint, inner.width()), Form.muted())), inner);
        } else {
            frame.renderWidget(Paragraph.from(Line.from(TextFormat.escapeControl(input.text()))), inner);
        }
    }

    private String queryTitle(SearchView shown, String fieldName) {
        String count = words.t(shown.exactCount() ? "tui-search-exact-count" : "tui-search-count-to-1000");
        QueryOperator operator = shown.operator();
        SearchSettings settings = shown.settings();
        String highlights = highlightsTitle(shown.highlights());
        return switch (shown.mode()) {
            case CLASSIC ->
                " " + words.t("tui-search-title-classic", Arg.text("field", fieldName)) + " · " + operator + " · "
                        + count + highlights + " ";
            case STANDARD ->
                " " + words.t("tui-search-title-standard", Arg.text("field", fieldName)) + " · " + operator + " · "
                        + count + highlights + " ";
            case TERM ->
                " " + words.t("tui-search-title-term", Arg.text("field", fieldName))
                        + (shown.binary() ? " · " + words.t("tui-search-encoding-hex") : "") + " · " + count
                        + highlights + " ";
            case LIKE ->
                " " + words.t("tui-search-title-like") + " · " + words.text(settings.likeFieldsText()) + " · " + count
                        + highlights + " ";
            case LIKE_TEXT ->
                " " + words.t("tui-search-title-like-text") + " · " + words.text(settings.likeFieldsText()) + " · "
                        + count + highlights + " ";
            case REGEX -> regexTitle(shown, settings);
            case DOC_VALUES -> docValuesTitle(shown, count);
            case KNN ->
                " " + words.t("tui-search-title-knn") + " · "
                        + vectorField(shown).map(this::vectorText).orElse("") + " · "
                        + (shown.knnExact()
                                ? words.t("tui-search-exact")
                                : "k " + shown.k() + " · " + words.t("tui-search-approximate"))
                        + " ";
        };
    }

    /** The title of the regex mode: the fields, the case and whether deleted documents are scanned too. */
    private String regexTitle(SearchView shown, SearchSettings settings) {
        String fields = words.text(settings.hitFieldsText()).orElse(words.t("tui-search-all-fields"));
        List<String> parts = new ArrayList<>();
        parts.add(words.t("tui-search-title-regex", Arg.text("fields", fields)));
        parts.add(words.t(shown.caseInsensitive() ? "tui-search-ignore-case" : "tui-search-match-case"));
        if (shown.includeDeleted()) {
            parts.add(words.t("tui-search-deleted-too"));
        }
        return " " + String.join(" · ", parts) + " ";
    }

    private static Optional<IndexField> vectorField(SearchView shown) {
        return shown.vectorFields().stream()
                .filter(f -> shown.vectorField().filter(f.name()::equals).isPresent())
                .findFirst();
    }

    private static Optional<IndexField> docValuesField(SearchView shown) {
        return shown.docValuesFields().stream()
                .filter(f -> shown.docValuesField().filter(f.name()::equals).isPresent())
                .findFirst();
    }

    private String docValuesTitle(SearchView shown, String count) {
        Optional<IndexField> field = docValuesField(shown);
        String name = field.map(f -> TextFormat.escapeControl(f.name())).orElse("");
        DocValuesType type = field.map(IndexField::docValuesType).orElse(DocValuesType.NONE);
        String encoding = words.t(shown.hex() ? "tui-search-encoding-hex" : "tui-search-encoding-text");
        if (shown.numberField()) {
            encoding = numberLabel(words, shown.number());
        }
        return " "
                + words.t(
                        "tui-search-title-doc-values",
                        Arg.text("field", name),
                        Arg.text("type", type == DocValuesType.NONE ? words.t("tui-search-type-none") : type.name()))
                + " · " + encoding + " · " + count + " ";
    }

    /** The KNN mode's second line: the filter, or the k while it is typed. */
    private void renderKnnSecondLine(Frame frame, Rect area, String defaultField) {
        String where = words.t("tui-search-where");
        String label = editing && editLine == EditLine.K
                ? Form.padded("k", Math.max(7, CharWidth.of(where) + 2))
                : Form.padded(where, Math.max(7, CharWidth.of(where) + 2));
        LineInput line = editing && editLine == EditLine.K ? kInput : knnFilter;
        Span labelSpan = Span.styled(label, Palette.current().label());
        Rect rest =
                new Rect(area.x() + CharWidth.of(label), area.y(), Math.max(area.width() - CharWidth.of(label), 0), 1);
        if (editing && (editLine == EditLine.FILTER || editLine == EditLine.K)) {
            LineInput.Visible visible = line.visible(rest.width());
            frame.renderWidget(Paragraph.from(Line.from(labelSpan, Span.raw(visible.text()))), area);
            frame.setCursorPosition(rest.x() + visible.cursorColumn(), rest.y());
        } else if (knnFilter.text().isEmpty()) {
            frame.renderWidget(
                    Paragraph.from(Line.from(
                            labelSpan,
                            Span.styled(
                                    words.t(
                                            "tui-search-filter-hint",
                                            Arg.text("key", "w"),
                                            Arg.text("field", defaultField)),
                                    Form.muted()))),
                    area);
        } else {
            frame.renderWidget(
                    Paragraph.from(Line.from(labelSpan, Span.raw(TextFormat.escapeControl(knnFilter.text())))), area);
        }
    }

    /** A vector field for a title: {@code embedding (8d float, cosine)}. */
    private String vectorText(IndexField field) {
        return TextFormat.escapeControl(field.name()) + " (" + field.vectorDimension() + "d"
                + field.vectorEncoding()
                        .map(e -> " " + Structures.vectorEncoding(words, e))
                        .orElse("")
                + field.vectorSimilarity()
                        .map(s -> ", " + Structures.vectorSimilarity(words, s))
                        .orElse("") + ")";
    }

    private void renderHits(Frame frame, Rect area, SearchView shown) {
        boolean focused = focus == Focus.HITS && !editing;
        Optional<SearchRecall> recall = shown.recall();
        if (shown.mode() == SearchMode.KNN && recall.isPresent()) {
            KnnRecallPanel.render(words, frame, area, focused, recall.get(), scrolls);
            return;
        }
        if (shown.mode() == SearchMode.REGEX) {
            Optional<SearchScan> scan = shown.scan();
            if (scan.isPresent()) {
                StoredScanPanel.render(words, frame, area, focused, shown.maxDoc(), scan.get(), scrolls);
            } else {
                frame.renderWidget(panel(hitsPanelTitle(), focused), area);
            }
            return;
        }
        String searching = searchingText(shown);
        Optional<String> lineError = words.text(shown.lineError());
        if (lineError.isPresent()) {
            String what = " "
                    + words.t(
                            shown.mode() == SearchMode.KNN
                                    ? "tui-search-cannot-read-target"
                                    : "tui-search-cannot-read-values")
                    + " ";
            message(
                    frame,
                    area,
                    what,
                    focused,
                    Line.styled(lineError.get(), Palette.current().error()));
            return;
        }
        Optional<SearchSubmitted> submitted = shown.submitted();
        if (submitted.isEmpty()) {
            frame.renderWidget(panel(hitsPanelTitle(), focused), area);
            return;
        }
        Optional<String> error = words.text(submitted.get().error());
        if (error.isPresent()) {
            message(
                    frame,
                    area,
                    " " + words.t("tui-search-failed") + " ",
                    focused,
                    Line.styled(error.get(), Palette.current().error()));
            return;
        }
        Optional<SearchHitList> hits = submitted.get().hits();
        if (hits.isEmpty()) {
            frame.renderWidget(panel(" " + (searching == null ? "" : searching) + " ", focused), area);
            return;
        }
        renderHitList(frame, area, shown, hits.get(), hitsTitle(shown, hits.get(), searching), focused);
    }

    /** How far the running search is, if one runs. */
    private @Nullable String searchingText(SearchView shown) {
        Optional<SearchRunning> running = shown.running();
        if (running.isEmpty()) {
            return null;
        }
        int maxDoc = shown.maxDoc();
        long percent = maxDoc > 0 ? running.get().docsSearched() * 100 / maxDoc : 0;
        return words.t("tui-search-searching", Arg.text("percent", Long.toString(percent)));
    }

    /** The title of the hit list; the sort's arrows in the theme's sort marker style (ADR 0130). */
    private Line hitsTitle(SearchView shown, SearchHitList list, @Nullable String searching) {
        List<Span> spans = new ArrayList<>();
        spans.add(Span.raw(" "
                + words.t(
                        "common-search-total-in",
                        Arg.text("total", words.text(list.total())),
                        Arg.number("ms", list.tookMillis()))
                + " "));
        Optional<String> sort = shown.settings().sortText().isEmpty()
                ? Optional.empty()
                : Optional.of(words.join(shown.settings().sortText(), " · "));
        if (sort.isPresent()) {
            spans.add(Span.raw("· " + words.t("tui-search-sorted-by") + " "));
            spans.addAll(Panels.sortMarked(sort.get()));
            spans.add(Span.raw(" "));
        }
        String state = "";
        Optional<SearchHighlighting> highlighting = shown.highlighting();
        if (searching != null) {
            state += "· " + searching + " ";
        } else if (highlighting.isPresent() && highlighting.get().error().isEmpty()) {
            state += "· " + words.t("common-finding-matches") + " ";
        } else if (list.error().isPresent()) {
            state += "· " + words.t("tui-search-cannot-read-more") + " ";
        } else if (list.capped()) {
            state += "· " + words.t("tui-search-first-only", Arg.number("count", StartSearchParams.MAX_WINDOW)) + " ";
        }
        spans.add(Span.raw(state));
        return Line.from(spans);
    }

    private void renderHitList(
            Frame frame, Rect area, SearchView shown, SearchHitList list, Line title, boolean focused) {
        if (list.hits().isEmpty()) {
            message(frame, area, title, focused, Line.from(words.t("tui-search-no-match")));
            return;
        }
        int rankWidth = Math.max(Integer.toString(list.size()).length(), 1);
        int docWidth = Selection.numberWidth(list.hits().stream().mapToLong(Hit::docId));
        List<String> sortTexts = list.hits().stream().map(Search::sortText).toList();
        int sortWidth = Math.min(
                sortTexts.stream()
                        .mapToInt(text -> text.codePointCount(0, text.length()))
                        .max()
                        .orElse(0),
                MAX_SORT_WIDTH);
        boolean sorted = sortWidth > 0;
        OptionalInt source = shown.submitted().orElseThrow().likeSource();
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < list.hits().size(); i++) {
            Hit hit = list.hits().get(i);
            List<Cell> cells = new ArrayList<>();
            cells.add(right(Integer.toString(list.offset() + i + 1), rankWidth));
            cells.add(right(Integer.toString(hit.docId()), docWidth));
            cells.add(right(TextFormat.score(hit.score(), 9), 9));
            if (sorted) {
                cells.add(Cell.from(sortTexts.get(i)));
            }
            boolean isSource = source.isPresent() && source.getAsInt() == hit.docId();
            cells.add(Cell.from(Line.from(fieldSpans(hit, isSource))));
            rows.add(Row.from(cells.toArray(Cell[]::new)));
        }
        if (list.offset() + list.hits().size() == list.size()) {
            tailRow(words, list.more(), words.text(list.error()).orElse(null)).ifPresent(rows::add);
        }
        String score = words.t("common-column-score");
        List<Cell> header = new ArrayList<>(List.of(
                Cell.from("#"),
                Cell.from(words.t("common-column-doc")),
                Cell.from(" ".repeat(Math.max(9 - CharWidth.of(score), 0)) + score)));
        List<Constraint> widths = new ArrayList<>(
                List.of(Constraint.length(rankWidth), Constraint.length(docWidth), Constraint.length(9)));
        if (sorted) {
            header.add(Cell.from(words.t("common-column-sorted-by")));
            widths.add(Constraint.length(Math.max(sortWidth, 9)));
        }
        header.add(Cell.from(words.t("common-column-fields")));
        widths.add(Constraint.fill());
        Table widget = Table.builder()
                .rows(rows)
                .header(Row.from(header.toArray(Cell[]::new))
                        .style(Palette.current().heading()))
                .widths(widths.toArray(Constraint[]::new))
                .columnSpacing(COLUMN_SPACING)
                .highlightStyle(highlight(focused))
                .highlightSymbol("")
                .highlightSpacing(Table.HighlightSpacing.NEVER)
                .block(panel(title, focused))
                .build();
        int selected = Math.clamp(
                list.selected().orElse(0) - list.offset(), 0, list.hits().size() - 1);
        scrolls.render(frame, area, widget, "hits:" + list.list(), list.offset(), selected); // not words: an id
    }

    /** The selected hit of {@code shown}, which its window carries. */
    private static Optional<Hit> selectedHit(SearchView shown) {
        Optional<SearchHitList> list = shown.submitted().flatMap(SearchSubmitted::hits);
        if (list.isEmpty() || list.get().selected().isEmpty()) {
            return Optional.empty();
        }
        int at = list.get().selected().getAsInt() - list.get().offset();
        return at >= 0 && at < list.get().hits().size()
                ? Optional.of(list.get().hits().get(at))
                : Optional.empty();
    }

    /** A hit's fields: the first passage of each highlighted field, or else its stored fields. */
    private static List<Span> fieldSpans(Hit hit, boolean isSource) {
        List<Span> fieldSpans = new ArrayList<>();
        if (isSource) {
            fieldSpans.add(Span.raw(SOURCE_MARK + " "));
        }
        if (hit.highlights().isEmpty()) {
            fieldSpans.add(Span.raw(fieldsText(hit)));
            return fieldSpans;
        }
        // The first passage of each field, as the stored fields would be.
        for (int i = 0; i < hit.highlights().size(); i++) {
            HitHighlight highlight = hit.highlights().get(i);
            if (i > 0) {
                fieldSpans.add(Span.raw("  "));
            }
            fieldSpans.add(Span.styled(TextFormat.escapeControl(highlight.field()) + ": ", Form.muted()));
            fieldSpans.addAll(passageSpans(hit, highlight, highlight.passages().getFirst()));
        }
        return fieldSpans;
    }

    private static void message(Frame frame, Rect area, String title, boolean focused, Line line) {
        frame.renderWidget(Panels.wrapped(List.of(line), panel(title, focused), area), area);
    }

    private static void message(Frame frame, Rect area, Line title, boolean focused, Line line) {
        frame.renderWidget(Panels.wrapped(List.of(line), panel(title, focused), area), area);
    }

    /** Whether {@code P} pins or unpins: there is an explanation in, or one pinned (ADR 0161). */
    private boolean pinnable() {
        return supports(Feature.EXPLAIN)
                && view != null
                && (view.pinned().isPresent()
                        || view.explain().flatMap(SearchExplain::explanation).isPresent());
    }

    /** Whether {@code P} unpins, as the session does: nothing else is explained, or the pinned document is. */
    private boolean unpins() {
        if (view == null || view.pinned().isEmpty()) {
            return false;
        }
        Optional<SearchExplain> explained =
                view.explain().filter(e -> e.explanation().isPresent());
        return explained.isEmpty()
                || explained.get().docId() == view.pinned().get().docId();
    }

    private void renderDetails(Frame frame, Rect area, SearchView shown) {
        boolean focused = focus == Focus.DETAILS && !editing;
        String title;
        List<Line> lines;
        Optional<SearchExplain> explained = shown.explain();
        Optional<SearchExplain> pinned = shown.pinned();
        boolean pinnedOnly = pinned.isPresent()
                && (explained.isEmpty()
                        || explained.get().docId() == pinned.get().docId());
        if (shown.comparison().isPresent() && pinned.isPresent() && explained.isPresent()) {
            title = " "
                    + words.t(
                            "tui-search-explanation-compared",
                            Arg.text("doc", Integer.toString(explained.get().docId())),
                            Arg.text("pinned", Integer.toString(pinned.get().docId())))
                    + " ";
            lines = comparisonLines(
                    shown.comparison().get(),
                    pinned.get().explanation().orElseThrow(),
                    explained.get().explanation().orElseThrow(),
                    Math.max(area.width() - 2, 0));
        } else if (pinnedOnly) {
            title = " "
                    + words.t(
                            "tui-search-explanation-pinned",
                            Arg.text("doc", Integer.toString(pinned.get().docId())))
                    + " ";
            lines = new ArrayList<>();
            lines.add(Line.styled(words.t("tui-search-pinned-hint", Arg.text("key", "x")), Form.muted()));
            pinned.get().explanation().ifPresent(explanation -> explanationLines(explanation, 0, lines));
        } else if (explained.isPresent()) {
            title = " "
                    + (pinned.isPresent()
                            ? words.t(
                                    "tui-search-explanation-compared",
                                    Arg.text(
                                            "doc",
                                            Integer.toString(explained.get().docId())),
                                    Arg.text(
                                            "pinned",
                                            Integer.toString(pinned.get().docId())))
                            : words.t(
                                    "tui-search-explanation",
                                    Arg.text(
                                            "doc",
                                            Integer.toString(explained.get().docId()))))
                    + " ";
            lines = new ArrayList<>();
            Optional<String> error = words.text(explained.get().error());
            Optional<Explanation> explanation = explained.get().explanation();
            if (error.isPresent()) {
                lines.add(Line.styled(error.get(), Palette.current().error()));
            } else if (explanation.isPresent()) {
                if (explained.get().asked()) {
                    lines.add(askedLine(explained.get(), explanation.get()));
                }
                explained.get().whyNot().ifPresent(why -> lines.addAll(whyNotLines(why)));
                explanationLines(explanation.get(), 0, lines);
            } else {
                lines.add(Line.styled(words.t("common-search-explaining"), Form.muted()));
            }
        } else if (shown.mode() == SearchMode.REGEX) {
            title = " " + words.t("common-search-scan") + " ";
            lines = scanLines(shown);
        } else if (shown.mode() == SearchMode.KNN && shown.recall().isPresent()) {
            title = " " + words.t("common-column-recall") + " ";
            lines = KnnRecallPanel.detailLines(words, shown.recall().get());
        } else {
            title = queryPanelTitle();
            lines = queryLines(shown);
        }
        // TamboUI scrolls no further than to show the last line at the bottom, so the scroll stops
        // there too (ADR 0034 §10, the commits screen).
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

    /** The narrowest column of a tree beside the other (ADR 0161). */
    static final int TREE_MIN_WIDTH = 40;

    /** Between the two trees side by side. */
    private static final String TREE_GAP = " │ ";

    /**
     * The pinned explanation compared with the shown one, {@code width} columns wide (ADR 0161): the
     * scores and their difference, a row per clause, then both trees, side by side where each gets
     * {@link #TREE_MIN_WIDTH} columns, else the pinned one above the shown one.
     */
    private List<Line> comparisonLines(SearchComparison comparison, Explanation pinned, Explanation shown, int width) {
        String pinnedDoc = Integer.toString(comparison.pinnedDoc());
        String shownDoc = Integer.toString(comparison.shownDoc());
        List<Line> lines = new ArrayList<>();
        lines.add(Line.styled(
                words.t(
                        "tui-search-compare-scores",
                        Arg.text("pinned", pinnedDoc),
                        Arg.text("pinned-score", comparison.pinnedScore()),
                        Arg.text("shown", shownDoc),
                        Arg.text("shown-score", comparison.shownScore()),
                        Arg.text("difference", comparison.difference())),
                Palette.current().label()));
        lines.add(Line.empty());
        lines.addAll(clauseLines(comparison, width));
        lines.add(Line.empty());
        List<Line> left = new ArrayList<>();
        left.add(Line.styled(
                words.t("tui-search-pinned-doc", Arg.text("doc", pinnedDoc)),
                Palette.current().heading()));
        explanationLines(pinned, 0, left);
        List<Line> right = new ArrayList<>();
        right.add(Line.styled(
                words.t("tui-search-shown-doc", Arg.text("doc", shownDoc)),
                Palette.current().heading()));
        explanationLines(shown, 0, right);
        if (width >= 2 * TREE_MIN_WIDTH + TREE_GAP.length()) {
            int column = (width - TREE_GAP.length()) / 2;
            for (int i = 0; i < Math.max(left.size(), right.size()); i++) {
                List<Span> spans = new ArrayList<>(cell(i < left.size() ? left.get(i) : Line.empty(), column));
                spans.add(Span.styled(TREE_GAP, Form.muted()));
                spans.addAll(cell(i < right.size() ? right.get(i) : Line.empty(), column));
                lines.add(Line.from(spans));
            }
        } else {
            lines.addAll(left);
            lines.add(Line.empty());
            lines.addAll(right);
        }
        return lines;
    }

    /** {@code line} in {@code width} columns: cut with {@code …}, or padded, in its first span's style. */
    private static List<Span> cell(Line line, int width) {
        String text = line.rawContent();
        Style style =
                line.spans().isEmpty() ? Style.EMPTY : line.spans().getFirst().style();
        String shown = Panels.ellipsized(text, width);
        return List.of(Span.styled(shown + " ".repeat(Math.max(width - CharWidth.of(shown), 0)), style));
    }

    /**
     * The clauses compared, a row each: the clause, cut with {@code …} to leave room for the values,
     * the pinned and the shown value, a {@code –} in the warning's colour where the clause doesn't
     * match, and the difference.
     */
    private List<Line> clauseLines(SearchComparison comparison, int width) {
        String missing = "–";
        String[] titles = {
            words.t("tui-search-compare-clause"),
            words.t("tui-search-compare-doc", Arg.text("doc", Integer.toString(comparison.pinnedDoc()))),
            words.t("tui-search-compare-doc", Arg.text("doc", Integer.toString(comparison.shownDoc()))),
            "Δ" // not words: the difference's sign
        };
        int[] widths = new int[4];
        for (int column = 1; column < 4; column++) {
            widths[column] = CharWidth.of(titles[column]);
        }
        for (SearchClauseComparison clause : comparison.clauses()) {
            widths[1] = Math.max(widths[1], CharWidth.of(clause.pinned().orElse(missing)));
            widths[2] = Math.max(widths[2], CharWidth.of(clause.shown().orElse(missing)));
            widths[3] = Math.max(widths[3], CharWidth.of(clause.difference()));
        }
        widths[0] = Math.max(width - widths[1] - widths[2] - widths[3] - 3 * 2, 8);
        Style heading = Palette.current().heading();
        List<Line> lines = new ArrayList<>();
        lines.add(Line.from(
                Span.styled(Form.padded(Panels.ellipsized(titles[0], widths[0]), widths[0]), heading),
                Span.styled("  " + padLeft(titles[1], widths[1]), heading),
                Span.styled("  " + padLeft(titles[2], widths[2]), heading),
                Span.styled("  " + padLeft(titles[3], widths[3]), heading)));
        Style warning = Palette.current().warning();
        for (SearchClauseComparison clause : comparison.clauses()) {
            String text = TextFormat.escapeControl(clause.clause());
            lines.add(Line.from(
                    Span.raw(Form.padded(Panels.ellipsized(text, widths[0]), widths[0])),
                    valueSpan(clause.pinned(), widths[1], missing, warning),
                    valueSpan(clause.shown(), widths[2], missing, warning),
                    Span.raw("  " + padLeft(clause.difference(), widths[3]))));
        }
        return lines;
    }

    private static Span valueSpan(Optional<String> value, int width, String missing, Style warning) {
        return value.isPresent()
                ? Span.raw("  " + padLeft(value.get(), width))
                : Span.styled("  " + padLeft(missing, width), warning);
    }

    private static String padLeft(String text, int width) {
        return " ".repeat(Math.max(width - CharWidth.of(text), 0)) + text;
    }

    /**
     * Why the explained document doesn't match (SE-15, ADR 0162): the hints, the look while it runs,
     * and the {@code g} keys of the hints' jumps; a blank line before the tree.
     */
    private List<Line> whyNotLines(SearchWhyNot why) {
        List<Line> lines = new ArrayList<>();
        lines.add(Line.styled(words.t("common-search-why"), Palette.current().heading()));
        // With hints to step through, the marked one has › for its bullet (ADR 0164).
        boolean marks = stepsHints();
        int jumping = 0;
        for (SearchHint hint : why.hints()) {
            boolean marked = false;
            if (jumps(hint)) {
                marked = marks && jumping == hintCursor;
                jumping++;
            }
            lines.add(Line.from((marked ? "› " : "• ") + words.text(hint.message())));
        }
        if (why.running()) {
            lines.add(Line.styled(
                    why.total().isPresent()
                            ? words.t(
                                    "common-search-why-rebuilding",
                                    Arg.number("scanned", why.scanned()),
                                    Arg.number("total", why.total().getAsLong()))
                            : words.t("common-search-why-looking"),
                    Form.muted()));
        } else if (why.hints().isEmpty() && why.error().isEmpty()) {
            lines.add(Line.styled(words.t("common-search-why-none"), Form.muted()));
        }
        words.text(why.error())
                .ifPresent(
                        error -> lines.add(Line.styled(error, Palette.current().error())));
        if (!why.running()) {
            whyHint(SearchHintJump.TERM)
                    .filter(_ -> supports(Feature.TERMS))
                    .ifPresent(hint -> lines.add(Line.styled(
                            words.t(
                                    "tui-search-why-go-term",
                                    Arg.text("key", "g t"),
                                    Arg.text("term", hint.term().orElseThrow()),
                                    Arg.text("field", hint.field().orElseThrow())),
                            Form.muted())));
            whyHint(SearchHintJump.DOCUMENT_FIELD)
                    .filter(_ -> supports(Feature.DOCUMENTS))
                    .ifPresent(hint -> lines.add(Line.styled(
                            words.t(
                                    "tui-search-why-go-field",
                                    Arg.text("key", "g d"),
                                    Arg.text("field", hint.field().orElseThrow()),
                                    Arg.text("doc", Integer.toString(explainedDoc()))),
                            Form.muted())));
        }
        lines.add(Line.from(""));
        return lines;
    }

    /** Whether a document asked for by its id is a hit, doesn't match, or matches beyond the hits fetched (SE-10). */
    private Line askedLine(SearchExplain explained, Explanation explanation) {
        OptionalInt rank = explained.rank();
        if (rank.isPresent()) {
            return Line.styled(
                    words.t("common-search-explain-hit", Arg.number("rank", rank.getAsInt())),
                    Palette.current().label());
        }
        return Line.styled(
                words.t(explanation.match() ? "common-search-explain-beyond" : "common-search-explain-no-match"),
                Palette.current().label());
    }

    /** The columns of the details' labels, the widest and a space. */
    private static final int LABEL_WIDTH = 11;

    /** A label of the details, padded as its others, and its value. */
    private static Line labelled(String label, String value) {
        return Line.from(Form.padded(label, Math.max(LABEL_WIDTH, CharWidth.of(label) + 1)) + value);
    }

    private String queryPanelTitle() {
        return " " + words.t("common-search-query") + " ";
    }

    private String hitsPanelTitle() {
        return " " + words.t("tui-search-hits") + " ";
    }

    /** The regex scan, or how it works. */
    private List<Line> scanLines(SearchView shown) {
        if (shown.scan().isPresent()) {
            return StoredScanPanel.detailLines(words, shown.scan().get());
        }
        return dimmed(List.of(
                words.t("tui-search-about-regex"),
                "  sku\\d{4}  (?i)lamp  \"name\":\\s*\"[^\"]*\"  (?s)begin.*end  ^$", // not words: examples
                words.t("tui-search-about-regex-slow", Arg.text("key", words.keys("Esc"))),
                words.t(
                        "tui-search-about-regex-keys",
                        Arg.text("case", "i"),
                        Arg.text("deleted", "d"),
                        Arg.text("fields", "l"))));
    }

    private static List<Line> dimmed(List<String> texts) {
        return new ArrayList<>(
                texts.stream().map(text -> Line.styled(text, Form.muted())).toList());
    }

    /** The parsed and rewritten query, or how to write one. */
    private List<Line> queryLines(SearchView shown) {
        Optional<SearchHitList> found = shown.submitted().flatMap(SearchSubmitted::hits);
        SearchMode mode = shown.mode();
        if (found.isEmpty()) {
            List<Line> lines = dimmed(
                    switch (mode) {
                        case CLASSIC ->
                            List.of(
                                    words.t("tui-search-about-classic"),
                                    "  fox  title:fox  +fox -dog  fox AND (red OR blue)", // not words: examples
                                    "  \"quick fox\"  \"quick fox\"~2  qu*  f?x  fox~  /f[ao]x/", // not words: examples
                                    "  title:[a TO m]  fox^2"); // not words: examples
                        case STANDARD ->
                            List.of(
                                    words.t("tui-search-about-standard"),
                                    "  price:[10 TO 20]  quantity>=5  rating:{2.5 TO *]  quantity:7", // not words:
                                    // examples
                                    words.t("tui-search-about-standard-points", Arg.text("key", "p")));
                        case TERM -> List.of(words.t("tui-search-about-term"));
                        case DOC_VALUES ->
                            List.of(
                                    words.t("tui-search-about-doc-values"),
                                    "  42   -1 0 1   [10 TO 20]   {0 TO *]   \"new york\" boston   kit*", // not words:
                                    // examples
                                    words.t(
                                            "tui-search-about-doc-values-more",
                                            Arg.text("number", "n"),
                                            Arg.text("format", "x"),
                                            Arg.text("hex", "h"),
                                            Arg.text("esc", words.keys("Esc"))));
                        case KNN ->
                            List.of(
                                    words.t("tui-search-about-knn"),
                                    "  42   [0.5, -1, 2.25]   [12 -7 0 3]",
                                    words.t(
                                            "tui-search-about-knn-more",
                                            Arg.number("sample", RECALL_SAMPLE),
                                            Arg.text("k", "k"),
                                            Arg.text("exact", "e"),
                                            Arg.text("filter", "w"),
                                            Arg.text("parser", "p"),
                                            Arg.text("operator", "a"),
                                            Arg.text("recall", "K")));
                        case REGEX -> List.of();
                        case LIKE -> List.of(words.t("tui-search-about-like", Arg.text("key", "p")));
                        case LIKE_TEXT -> List.of(words.t("tui-search-about-like-text", Arg.text("key", "p")));
                    });
            lines.addAll(parserLines(shown));
            lines.add(Line.empty());
            lines.add(settingsLine(shown));
            return lines;
        }
        SearchHitList list = found.get();
        List<Line> lines = highlightLines(shown);
        lines.add(labelled(words.t("common-search-parsed"), TextFormat.escapeControl(list.query())));
        lines.add(labelled(words.t("common-search-rewritten"), TextFormat.escapeControl(list.rewrittenQuery())));
        lines.addAll(parserLines(shown));
        lines.add(Line.empty());
        if (shown.submitted().orElseThrow().moreLikeThis()) {
            List<LikeTerm> likeTerms = list.likeTerms().orElse(List.of());
            if (!likeTerms.isEmpty()) {
                lines.addAll(likeTermLines(likeTerms));
                lines.add(Line.empty());
            }
            OptionalInt docId = shown.submitted().orElseThrow().likeSource();
            if (list.rewrittenQuery().startsWith("MatchNoDocsQuery")) { // not words: Lucene's query
                lines.add(Line.styled(
                        words.t(
                                docId.isPresent() ? "tui-search-like-no-terms-doc" : "tui-search-like-no-terms-text",
                                Arg.text("key", "p")),
                        Form.muted()));
            } else if (docId.isPresent() && list.hits().stream().anyMatch(hit -> hit.docId() == docId.getAsInt())) {
                lines.add(Line.styled(
                        words.t(
                                "tui-search-like-source",
                                Arg.text("mark", SOURCE_MARK),
                                Arg.text("doc", Integer.toString(docId.getAsInt()))),
                        Form.muted()));
            }
        }
        if (!list.hits().isEmpty() && supports(Feature.EXPLAIN)) {
            lines.add(Line.styled(words.t("tui-search-explain-hint", Arg.text("key", "x")), Form.muted()));
        }
        lines.add(settingsLine(shown));
        return lines;
    }

    /** How the hits are highlighted (ADR 0042), for the query line's title: nothing for the default. */
    private String highlightsTitle(SearchHighlights highlights) {
        return switch (highlights) {
            case QUERY_FIELDS -> "";
            case ANY_FIELD -> " · " + words.t("tui-search-highlights-any-field");
            case OFF -> " · " + words.t("tui-search-highlights-off");
        };
    }

    /** How the details name a setting of the highlights. */
    private String highlightsText(SearchHighlights highlights) {
        return words.t(
                switch (highlights) {
                    case QUERY_FIELDS -> "tui-search-highlights-text-field";
                    case ANY_FIELD -> "tui-search-highlights-text-any-field";
                    case OFF -> "tui-search-highlights-text-off";
                });
    }

    /**
     * What the settings popups set, for the footer's {@code p/s/l settings}; {@code s} only if the
     * index has the features for it (ADR 0044).
     */
    private Line settingsLine(SearchView shown) {
        List<String> popups = new ArrayList<>();
        switch (shown.mode()) {
            case LIKE, LIKE_TEXT -> popups.add(KeyLegend.entry(words, "p", "tui-key-more-like-this"));
            case CLASSIC, STANDARD -> popups.add(KeyLegend.entry(words, "p", "tui-key-parser-options"));
            case KNN -> popups.add(KeyLegend.entry(words, "p", "tui-key-filter-parser-options"));
            case TERM, DOC_VALUES, REGEX -> {}
        }
        if (shown.mode() == SearchMode.REGEX) {
            popups.add(KeyLegend.entry(words, "l", "tui-key-fields-to-scan"));
        } else {
            if (shown.scores()) {
                popups.add(KeyLegend.entry(words, "s", "tui-key-similarity-and-sort"));
            }
            popups.add(KeyLegend.entry(words, "l", "tui-key-stored-fields-per-hit"));
        }
        return Line.styled(String.join(" · ", popups), Form.muted());
    }

    /**
     * The parser options that differ from Lucene's defaults, the point types of the standard parser or
     * the More-Like-This limits, a similarity other than Lucene's default, an analyzer other than the
     * standard one, and the stored fields per hit unless they are all of them.
     */
    private List<Line> parserLines(SearchView shown) {
        List<Line> lines = new ArrayList<>();
        SearchMode mode = shown.mode();
        SearchSettings settings = shown.settings();
        words.text(settings.similarityText())
                .ifPresent(text -> lines.add(labelled(words.t("common-search-similarity"), text)));
        words.text(settings.hitFieldsText())
                .ifPresent(text -> lines.add(labelled(words.t("common-column-fields"), text)));
        if (mode != SearchMode.TERM && mode != SearchMode.DOC_VALUES) {
            if (!settings.analyzer().isEmpty()) {
                lines.add(labelled(words.t("common-analyzer"), words.join(settings.analyzer(), " · ")));
            }
        }
        switch (mode) {
            case TERM, REGEX, DOC_VALUES -> {
                return lines;
            }
            case LIKE, LIKE_TEXT -> {
                lines.add(labelled(words.t("common-search-like"), words.join(settings.likeLimits(), " · ")));
                return lines;
            }
            default -> {}
        }
        if (!settings.parserChanged().isEmpty()) {
            lines.add(labelled(words.t("common-search-options"), words.join(settings.parserChanged(), " · ")));
        }
        if (mode == SearchMode.STANDARD) {
            lines.add(labelled(words.t("common-column-points"), words.join(settings.points(), " · ")));
        }
        return lines;
    }

    /**
     * The passages of the selected hit, per field with the source of its offsets (ADR 0042), and how
     * the search for every match of {@code v} goes.
     */
    private List<Line> highlightLines(SearchView shown) {
        List<Line> lines = new ArrayList<>();
        Optional<Hit> hit = selectedHit(shown);
        if (hit.isEmpty() || hit.get().highlights().isEmpty()) {
            return lines;
        }
        lines.add(Line.from(
                Span.styled(
                        words.t(
                                "tui-search-highlights-of",
                                Arg.text("doc", Integer.toString(hit.get().docId()))),
                        Palette.current().heading()),
                Span.styled(" · " + highlightsText(shown.highlights()), Form.muted())));
        for (HitHighlight highlight : hit.get().highlights()) {
            lines.add(Line.from(
                    Span.styled(
                            TextFormat.escapeControl(highlight.field()),
                            Palette.current().accent()),
                    Span.styled(
                            " · "
                                    + words.t(
                                            "common-search-offsets-from",
                                            Arg.text("source", offsetSourceText(words, highlight.offsetSource()))),
                            Form.muted())));
            for (HighlightPassage passage : highlight.passages()) {
                List<Span> spans = new ArrayList<>();
                spans.add(Span.styled("  [" + passage.valueIndex() + "] ", Form.muted()));
                spans.addAll(passageSpans(hit.get(), highlight, passage));
                lines.add(Line.from(spans));
            }
        }
        Optional<SearchHighlighting> highlighting = shown.highlighting();
        if (highlighting.isPresent() && highlighting.get().docId() == hit.get().docId()) {
            Optional<String> error = words.text(highlighting.get().error());
            if (error.isPresent()) {
                lines.add(Line.styled(
                        words.t("tui-search-cannot-view-matches", Arg.text("error", error.get())),
                        Palette.current().error()));
            } else {
                lines.add(Line.styled(
                        words.t(
                                "tui-search-finding-every-match",
                                Arg.text(
                                        "value",
                                        TextFormat.escapeControl(
                                                        highlighting.get().field()) + "["
                                                + highlighting.get().valueIndex() + "]")),
                        Form.muted()));
            }
        } else {
            HitHighlight first = hit.get().highlights().getFirst();
            lines.add(Line.styled(
                    words.t(
                            "tui-search-views-value",
                            Arg.text("key", "v"),
                            Arg.text(
                                    "value",
                                    TextFormat.escapeControl(first.field()) + "["
                                            + first.passages().getFirst().valueIndex() + "]")),
                    Form.muted()));
        }
        lines.add(Line.empty());
        return lines;
    }

    /** The next encoding {@code n} steps to, in the order of the documents screen's {@code x}. */
    static DocValuesNumber nextNumber(DocValuesNumber number) {
        return switch (number) {
            case LONG -> DocValuesNumber.DOUBLE;
            case DOUBLE -> DocValuesNumber.SORTABLE_DOUBLE;
            case SORTABLE_DOUBLE -> DocValuesNumber.FLOAT;
            case FLOAT -> DocValuesNumber.SORTABLE_FLOAT;
            case SORTABLE_FLOAT -> DocValuesNumber.LONG;
        };
    }

    /** How the title names an encoding, as the documents screen's {@code x} does. */
    static String numberLabel(Words words, DocValuesNumber number) {
        return Structures.number(words, NumberFormat.of(number));
    }

    /**
     * The terms a More-Like-This query chose, best first, as a table: score, term frequency in the
     * source, document frequency, field and term (ADR 0028).
     */
    List<Line> likeTermLines(List<LikeTerm> terms) {
        int tfWidth = Selection.numberWidth(terms.stream().mapToLong(LikeTerm::tf));
        int dfWidth = Selection.numberWidth(terms.stream().mapToLong(LikeTerm::docFreq));
        List<String> names = terms.stream()
                .map(term -> TextFormat.escapeControl(term.field()))
                .toList();
        int fieldWidth = Math.max(
                names.stream()
                        .mapToInt(name -> name.codePointCount(0, name.length()))
                        .max()
                        .orElse(0),
                CharWidth.of(words.t("tui-search-like-column-field")));
        List<Line> lines = new ArrayList<>();
        String label = Form.padded(words.t("common-column-terms"), LABEL_WIDTH);
        String header = "%s%9s  %" + tfWidth + "s  %" + dfWidth + "s  %s  %s";
        String row = " ".repeat(CharWidth.of(label)) + "%9s  %" + tfWidth + "d  %" + dfWidth + "d  %s  %s";
        lines.add(Line.styled(
                String.format(
                        Locale.ROOT,
                        header,
                        label,
                        words.t("tui-search-like-column-score"),
                        "tf", // not words: term frequency's abbreviation
                        "df", // not words: document frequency's abbreviation
                        Form.padded(words.t("tui-search-like-column-field"), fieldWidth),
                        words.t("tui-search-like-column-term")),
                Form.muted()));
        for (int i = 0; i < terms.size(); i++) {
            LikeTerm term = terms.get(i);
            lines.add(Line.from(String.format(
                    Locale.ROOT,
                    row,
                    TextFormat.score(term.score(), 9),
                    term.tf(),
                    term.docFreq(),
                    Form.padded(names.get(i), fieldWidth),
                    TextFormat.escapeControl(term.term()))));
        }
        return lines;
    }

    /** The values a hit was sorted by, one after the other; {@code –} for a missing value. */
    static String sortText(Hit hit) {
        return hit.sortValues().stream()
                .map((SortValue value) -> value.number()
                        .orElseGet(() -> value.term()
                                .map(term -> TextFormat.bytesText(term.value(), term.binary()))
                                .orElse("–")))
                .collect(Collectors.joining(" · "));
    }

    /**
     * A passage of a hit, with its matches marked, and {@code …} where its value goes on (ADR 0042).
     */
    static List<Span> passageSpans(Hit hit, HitHighlight highlight, HighlightPassage passage) {
        return StoredScanPanel.snippetSpans(
                passage.snippet(), passage.spans(), valueLength(hit, highlight.field(), passage.valueIndex()));
    }

    /**
     * The length in bytes of a stored text value of a hit, from its cut text or its full length; -1
     * if the hit doesn't have it.
     */
    private static long valueLength(Hit hit, String field, int index) {
        for (HitField hitField : hit.fields()) {
            if (hitField.name().equals(field) && index < hitField.values().size()) {
                StoredValue value = hitField.values().get(index);
                if (value.fullLength().isPresent()) {
                    return value.fullLength().getAsLong();
                }
                return value.binary() ? -1 : value.value().getBytes(StandardCharsets.UTF_8).length;
            }
        }
        return -1;
    }

    /** Where the offsets of a highlight came from, in words. */
    public static String offsetSourceText(Words words, OffsetSource source) {
        return words.t(
                switch (source) {
                    case POSTINGS -> "common-offsets-postings";
                    case TERM_VECTORS -> "common-offsets-term-vector";
                    case POSTINGS_WITH_TERM_VECTORS -> "common-offsets-postings-and-term-vector";
                    case ANALYSIS -> "common-offsets-analysis";
                    case NONE -> "common-offsets-none";
                });
    }

    /**
     * The stored fields of a hit on one line: {@code name=value, value  name=value}. A value that the
     * backend cut ends with {@code …}.
     */
    static String fieldsText(Hit hit) {
        return hit.fields().stream()
                .map((HitField f) -> TextFormat.escapeControl(f.name()) + "="
                        + f.values().stream().map(Search::valueText).collect(Collectors.joining(", ")))
                .collect(Collectors.joining("  "));
    }

    private static String valueText(StoredValue value) {
        String text = TextFormat.bytesText(value.value(), value.binary());
        return value.fullLength().isPresent() ? text + "…" : text;
    }

    /** The explanation as an indented tree: each node's value, then what it is. Parts that don't match are dimmed. */
    static void explanationLines(Explanation explanation, int depth, List<Line> lines) {
        String text =
                "  ".repeat(depth) + explanation.value() + "  " + TextFormat.escapeControl(explanation.description());
        lines.add(explanation.match() ? Line.from(text) : Line.styled(text, Form.muted()));
        for (Explanation detail : explanation.details()) {
            explanationLines(detail, depth + 1, lines);
        }
    }

    // For the tests.

    SearchMode mode() {
        return Objects.requireNonNull(view).mode();
    }

    String inputText() {
        return input.text();
    }

    boolean hasForm() {
        return form != null;
    }

    Focus focus() {
        return focus;
    }

    int detailsScroll() {
        return detailsScroll;
    }
}
