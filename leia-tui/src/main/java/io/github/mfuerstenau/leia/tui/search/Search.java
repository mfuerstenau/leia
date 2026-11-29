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
import dev.tamboui.terminal.Frame;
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
import io.github.mfuerstenau.leia.client.documents.DocumentsModel;
import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import io.github.mfuerstenau.leia.client.search.KnnRecall;
import io.github.mfuerstenau.leia.client.search.SearchModel;
import io.github.mfuerstenau.leia.client.search.SearchModel.Focus;
import io.github.mfuerstenau.leia.client.search.SearchModel.HitList;
import io.github.mfuerstenau.leia.client.search.SearchModel.Mark;
import io.github.mfuerstenau.leia.client.search.SearchModel.Mode;
import io.github.mfuerstenau.leia.client.search.SearchModel.Request;
import io.github.mfuerstenau.leia.client.search.StoredScan;
import io.github.mfuerstenau.leia.client.values.IndexFormat;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnRecallResult;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.search.Explanation;
import io.github.mfuerstenau.leia.protocol.search.GetExplainResult;
import io.github.mfuerstenau.leia.protocol.search.GetHighlightResult;
import io.github.mfuerstenau.leia.protocol.search.GetSearchResult;
import io.github.mfuerstenau.leia.protocol.search.GetStoredScanResult;
import io.github.mfuerstenau.leia.protocol.search.HighlightPassage;
import io.github.mfuerstenau.leia.protocol.search.Hit;
import io.github.mfuerstenau.leia.protocol.search.HitField;
import io.github.mfuerstenau.leia.protocol.search.HitHighlight;
import io.github.mfuerstenau.leia.protocol.search.LikeTerm;
import io.github.mfuerstenau.leia.protocol.search.MoreLikeThisQuery;
import io.github.mfuerstenau.leia.protocol.search.OffsetSource;
import io.github.mfuerstenau.leia.protocol.search.QueryOperator;
import io.github.mfuerstenau.leia.protocol.search.SortValue;
import io.github.mfuerstenau.leia.protocol.search.StartSearchParams;
import io.github.mfuerstenau.leia.protocol.search.TotalHitsRelation;
import io.github.mfuerstenau.leia.tui.prompt.LineInput;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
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
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The search screen (ADR 0010 to ADR 0014): a query line, the hits of the last query, and a details
 * panel with the parsed query or the explanation of a hit. Enter on a hit shows its document on the
 * documents screen, where {@code [}/{@code ]} step through the hits. Popups set the query parser
 * options (point types included), the More-Like-This settings, the similarity and the sort, and the
 * stored fields per hit. A fifth mode scans the stored values with a regular expression (ADR 0027).
 *
 * <p>What it shows and what it fetches is leia-client's {@link SearchModel} (ADR 0136): the query,
 * the settings, the searches with their ids, the hits, the explanation, the regex scan and the recall
 * check. This class turns the keys into the model's operations, holds the popups and the line
 * editors, and draws it.
 */
// A screen that wires its own forms and popups (ADR 0088)
@SuppressWarnings("java:S6539")
public final class Search {

    /** How many hits one {@code startSearch} call fetches. */
    public static final int SEARCH_PAGE = SearchModel.SEARCH_PAGE;

    /** Rows that PageUp and PageDown scroll the details. */
    private static final int PAGE = 10;

    /** The widest the sort values of a hit get in the hit list. */
    private static final int MAX_SORT_WIDTH = 32;

    /** The most passages per field that a hit shows (ADR 0042). */
    static final int HIGHLIGHT_PASSAGES = SearchModel.HIGHLIGHT_PASSAGES;

    /** The k of a KNN query until another is typed. */
    static final int DEFAULT_K = SearchModel.DEFAULT_K;

    /** How many documents {@code K} on a blank KNN line samples (ADR 0086). */
    static final int RECALL_SAMPLE = SearchModel.RECALL_SAMPLE;

    /** Marks the source document among the hits of a More-Like-This query. */
    private static final String SOURCE_MARK = "◆";

    private static final int COLUMN_SPACING = 1;

    /** The line that the keys edit while {@link #editing}. */
    private enum EditLine {
        /** The query line. */
        QUERY,
        /** The filter line of the KNN mode. */
        FILTER,
        /** The k of the KNN mode. */
        K
    }

    private final SearchModel model;

    /** The popup that takes the keys, while it is open: one of the four forms, or null. */
    private @Nullable Object form;

    /** The query line's editor; its text is the model's line. */
    private final LineInput input = new LineInput("");

    /** The KNN filter line's editor; its text is the model's. */
    private final LineInput knnFilter = new LineInput("");

    /** The k being typed. */
    private LineInput kInput = new LineInput("");

    private EditLine editLine = EditLine.QUERY;

    private boolean editing;

    private final TableState table = new TableState();

    /** The scroll of each regex scan's and recall check's list, by the scan or check. */
    private final Map<Object, TableState> tables = new WeakHashMap<>();

    /** The default field is the first one with positions, which is most likely text. */
    public Search(List<IndexField> indexFields, int maxDoc) {
        this(new SearchModel(indexFields, maxDoc));
    }

    private Search(SearchModel model) {
        this.model = model;
        syncLines();
    }

    /**
     * The screen for the reopened index (ADR 0019): the same query line, mode, field, operator, exact
     * count and analyzer, without hits; a search is not run again by itself. The parser,
     * More-Like-This, scoring and hit field settings are kept if {@code sameFields}, otherwise they
     * start over for the new fields.
     */
    public Search reopened(List<IndexField> indexFields, int maxDoc, boolean sameFields) {
        return new Search(model.reopened(indexFields, maxDoc, sameFields));
    }

    /**
     * Offers only {@code stored} as the fields per hit, those that a scan found documents store values
     * in (ADR 0113), each shown as it was.
     */
    public void storedFieldsKnown(List<String> stored) {
        model.storedFieldsKnown(stored);
    }

    /**
     * Offers only the modes and keys that {@code features} allow (ADR 0044): without {@link
     * Feature#HIGHLIGHT}, the hits aren't highlighted, and the mode is the first one left if its own
     * is gone.
     */
    public Search withFeatures(Set<Feature> features) {
        model.withFeatures(features);
        return this;
    }

    private boolean supports(Feature... needed) {
        return model.supports(needed);
    }

    /** What {@code key} is called if the index lacks a feature it needs (ADR 0044); empty otherwise. */
    private Optional<String> unsupported(KeyEvent key) {
        boolean regex = model.mode() == Mode.REGEX;
        if (key.code() == KeyCode.ENTER) {
            return need("Open doc", Feature.DOCUMENTS);
        }
        if (key.code() != KeyCode.CHAR) {
            return Optional.empty();
        }
        return switch (key.codePoint()) {
            case 'm' -> model.modes().size() > 1 ? Optional.empty() : Optional.of("Other modes");
            case 'b', 'B' -> need("Browse", Feature.FILTER);
            case 's', 'S' -> regex || model.scores() ? Optional.empty() : Optional.of("Similarity and sort");
            case 'x' -> regex ? Optional.empty() : need("Explain", Feature.EXPLAIN);
            case 'H' -> regex ? Optional.empty() : need("Highlight", Feature.HIGHLIGHT);
            case 'v' -> regex ? Optional.empty() : need("View", Feature.HIGHLIGHT);
            default -> Optional.empty();
        };
    }

    private Optional<String> need(String what, Feature feature) {
        return supports(feature) ? Optional.empty() : Optional.of(what);
    }

    /** From now on, queries are analyzed with {@code settings}; the shown hits stay as they are. */
    public void setAnalyzer(AnalysisSettings settings) {
        model.setAnalyzer(settings);
    }

    /** Whether the query line or a popup takes the keys, Esc included. */
    public boolean prompting() {
        return editing || form != null;
    }

    /** The search job to poll, while one runs: its search id and job id. */
    public Optional<long[]> searchJob() {
        return model.searchJob();
    }

    /** The explanation job to poll, while one runs: its explanation id and job id. */
    public Optional<long[]> explainJob() {
        return model.explainJob();
    }

    /** The regex scan job to poll, while one runs: its scan id and job id. */
    public Optional<long[]> storedScanJob() {
        return model.storedScanJob();
    }

    /** The first hit the next poll of the regex scan asks for. */
    public int storedScanFromHit() {
        return model.storedScanFromHit();
    }

    /** The recall check job to poll, while one runs: its check id and job id (ADR 0086). */
    public Optional<long[]> knnRecallJob() {
        return model.knnRecallJob();
    }

    /** The jobs that have started and still run. */
    List<Long> jobs() {
        return model.jobs();
    }

    /** The highlight job to poll, while one runs: its highlight id and job id. */
    public Optional<long[]> highlightJob() {
        return model.highlightJob();
    }

    /** Whether a search, explanation, scan or highlight runs, started or not: what Esc stops. */
    public boolean running() {
        return model.running();
    }

    /**
     * Stops what runs: a first page that was not in yet becomes an error, a regex scan keeps the hits
     * it has. Returns the jobs to cancel; one that hasn't started yet is cancelled when it starts.
     */
    public List<Long> cancel() {
        return model.cancel();
    }

    /** Where the screen is, for {@link #restore} to come back to (ADR 0054). */
    public Mark mark() {
        return model.mark();
    }

    /**
     * Shows the screen as {@code mark} left it (ADR 0054). If it still shows that search, nothing
     * changes; otherwise returns the jobs of the newer one to cancel, if any run.
     */
    public Optional<Request.Cancel> restore(Mark mark) {
        Optional<Request.Cancel> cancel = model.restore(mark);
        editing = false;
        syncLines();
        return cancel;
    }

    /** Searches for exactly {@code term} in {@code fieldName}, as the overview's top terms ask for. */
    public Optional<Request> termQuery(String fieldName, BytesValue term) {
        return fromElsewhere(model.termQuery(fieldName, term));
    }

    /** Searches for documents like {@code docId}, as the documents screen asks for. */
    public Optional<Request> moreLikeThis(int docId) {
        return fromElsewhere(model.moreLikeThis(docId));
    }

    /**
     * Searches {@code fieldName}'s doc values for {@code values} (ADR 0033), as the documents screen
     * asks for: numbers in {@code docValuesNumber}, bytes in hex if {@code inHex}.
     */
    public Optional<Request> docValuesQuery(
            String fieldName, DocValuesNumber docValuesNumber, boolean inHex, List<String> values) {
        return fromElsewhere(model.docValuesQuery(fieldName, docValuesNumber, inHex, values));
    }

    /**
     * Searches for the documents whose vectors in {@code fieldName} are nearest to document {@code
     * docId}'s (ADR 0040), as the documents screen asks for, with the k, exactness and filter set
     * before.
     */
    public Optional<Request> knnQuery(String fieldName, int docId) {
        return fromElsewhere(model.knnQuery(fieldName, docId));
    }

    /** What another screen's search returned: the line it set is shown, and not edited. */
    private Optional<Request> fromElsewhere(Optional<Request> request) {
        editing = false;
        syncLines();
        return request;
    }

    /** The editors take the model's lines, where the model set them. */
    private void syncLines() {
        if (!input.text().equals(model.line())) {
            input.set(model.line());
        }
        if (!knnFilter.text().equals(model.knnFilterLine())) {
            knnFilter.set(model.knnFilterLine());
        }
    }

    /**
     * The job of search {@code searchId} has started. Returns the job to cancel if that search was
     * replaced or stopped meanwhile.
     */
    public OptionalLong searchStarted(long searchId, long jobId) {
        return model.searchStarted(searchId, jobId);
    }

    /**
     * Shows the progress of search {@code searchId}, or its page of hits. Returns the next page if
     * the selection already waits for it, or the next document if a step waited for the page.
     */
    public Optional<Request> searchProgress(long searchId, GetSearchResult result) {
        return model.searchProgress(searchId, result);
    }

    /** Shows why search {@code searchId} could not start or failed. */
    public void searchFailed(long searchId, String error) {
        model.searchFailed(searchId, error);
    }

    /** The job of explanation {@code explainId} has started. Returns the job to cancel if it was replaced or stopped. */
    public OptionalLong explainStarted(long explainId, long jobId) {
        return model.explainStarted(explainId, jobId);
    }

    public void explainProgress(long explainId, GetExplainResult result) {
        model.explainProgress(explainId, result);
    }

    public void explainFailed(long explainId, String error) {
        model.explainFailed(explainId, error);
    }

    /**
     * The submitted query and how its hits are highlighted, for the documents screen to mark the
     * matches in a hit it opens (ADR 0043).
     */
    public Optional<DocumentsModel.MatchQuery> matchesQuery() {
        return model.matchesQuery();
    }

    /** The job of highlight {@code highlightId} has started. Returns the job to cancel if it was replaced or stopped. */
    public OptionalLong highlightStarted(long highlightId, long jobId) {
        return model.highlightStarted(highlightId, jobId);
    }

    /**
     * Takes the matches of highlight {@code highlightId} once they are in, and asks to view the value
     * with them marked.
     */
    public Optional<Request> highlightProgress(long highlightId, GetHighlightResult result) {
        return model.highlightProgress(highlightId, result);
    }

    public void highlightFailed(long highlightId, String error) {
        model.highlightFailed(highlightId, error);
    }

    /** The job of scan {@code id} has started. Returns the job to cancel if it was replaced or stopped. */
    public OptionalLong storedScanStarted(long id, long jobId) {
        return model.storedScanStarted(id, jobId);
    }

    public void storedScanProgress(long id, GetStoredScanResult result) {
        model.storedScanProgress(id, result);
    }

    /** Shows why the regex scan could not start or failed. */
    public void storedScanFailed(long id, String error) {
        model.storedScanFailed(id, error);
    }

    /** The job of recall check {@code id} has started. Returns the job to cancel if it was replaced or stopped. */
    public OptionalLong knnRecallStarted(long id, long jobId) {
        return model.knnRecallStarted(id, jobId);
    }

    public void knnRecallProgress(long id, GetKnnRecallResult result) {
        model.knnRecallProgress(id, result);
    }

    /** Shows why the recall check could not start or failed. */
    public void knnRecallFailed(long id, String error) {
        model.knnRecallFailed(id, error);
    }

    /**
     * Selects the previous or next hit and shows its document, for {@code [}/{@code ]} on the
     * documents screen. Past the last hit, the next page is fetched first, if there is one.
     */
    public Optional<Request> step(boolean forward) {
        return model.step(forward);
    }

    /**
     * Edits the query line while it is open (Enter searches, Esc closes it), or a popup (Enter applies
     * and searches again, Esc cancels). Otherwise {@code /} opens the line, {@code m} cycles classic
     * syntax, standard syntax, a term, doc values, More-Like-This for a document or a text, and a
     * regex over stored values, {@code p} opens the parser options or the More-Like-This settings,
     * {@code s} the similarity and the sort, {@code S} reverses the first sort level, {@code l} the stored fields per hit, {@code f}/{@code F}
     * step the field, {@code n} the encoding of a doc values number field, {@code h} switches its bytes
     * between text and hex, {@code a} switches between OR and AND, {@code t} between an exact and an
     * approximate count, {@code x} explains the selected hit, Enter shows its document, {@code
     * b}/{@code B} browse the documents that match without or with the deleted ones (ADR 0031, ADR
     * 0032 for the regex), and Tab switches between the hits and the details.
     */
    public Optional<Request> handleKey(KeyEvent key) {
        Optional<Request> request = dispatch(key);
        syncLines();
        return request;
    }

    private Optional<Request> dispatch(KeyEvent key) {
        if (form != null) {
            return formKey(key);
        }
        if (editing) {
            return editKey(key);
        }
        Optional<String> unsupported = unsupported(key);
        if (unsupported.isPresent()) {
            return unsupported.map(Request.Unsupported::new);
        }
        if (model.mode() == Mode.REGEX) {
            Optional<Optional<Request>> handled = regexKey(key);
            if (handled.isPresent()) {
                return handled.get();
            }
        }
        KeyCode code = key.code();
        boolean recalls = model.mode() == Mode.KNN && model.recall() != null;
        if (code == KeyCode.ENTER) {
            return recalls ? model.openRecallRow() : model.selectedHit().map(hit -> new Request.Document(hit.docId()));
        }
        if (code == KeyCode.TAB) {
            model.toggleFocus();
            return Optional.empty();
        }
        if (code == KeyCode.CHAR) {
            Optional<Optional<Request>> handled = charKey(key.codePoint());
            if (handled.isPresent()) {
                return handled.get();
            }
        }
        return moveKey(key, recalls);
    }

    /** A key while a line of the query is edited: Enter submits, Esc stops. */
    private Optional<Request> editKey(KeyEvent key) {
        switch (key.code()) {
            case ENTER -> {
                editing = false;
                if (editLine == EditLine.K) {
                    model.applyK(kInput.text());
                }
                return model.submit();
            }
            case ESCAPE -> editing = false;
            default -> typeKey(key);
        }
        return Optional.empty();
    }

    /** Edits the line being edited. */
    private void typeKey(KeyEvent key) {
        String typed = LineInput.typed(key);
        // A document id and k have digits only.
        boolean nonDigit = typed != null && !typed.chars().allMatch(c -> c >= '0' && c <= '9');
        switch (editLine) {
            case FILTER -> {
                knnFilter.handleKey(key, LineInput::wordStart);
                model.setKnnFilterLine(knnFilter.text());
            }
            case K -> {
                if (!nonDigit) {
                    kInput.handleKey(key, LineInput::wordStart);
                }
            }
            case QUERY -> {
                if (!(model.mode() == Mode.LIKE && nonDigit)
                        && input.handleKey(key, LineInput::wordStart) == LineInput.Edit.CHANGED) {
                    model.typeLine(input.text());
                }
            }
        }
    }

    private Optional<Request> moveKey(KeyEvent key, boolean recalls) {
        if (model.focus() == Focus.DETAILS) {
            scrollDetails(key);
            return Optional.empty();
        }
        if (recalls) {
            KnnRecall recall = Objects.requireNonNull(model.recall());
            Selection.moved(recall.selectedRow(), recall.rowCount(), key).ifPresent(recall::select);
            return Optional.empty();
        }
        Optional<HitList> list = model.hitList();
        if (list.isEmpty()) {
            return Optional.empty();
        }
        OptionalInt row =
                Selection.moved(Math.max(model.selected(), 0), list.get().hits().size(), key);
        return row.isEmpty() ? Optional.empty() : model.selectHit(row.getAsInt());
    }

    /** The character keys of every mode but the regex one; empty for a key they don't take. */
    // Long cases that each end in a return read better as statements than with yield
    @SuppressWarnings("RefactorSwitch")
    private Optional<Optional<Request>> charKey(int c) {
        Optional<Request> none = Optional.empty();
        boolean knn = model.mode() == Mode.KNN;
        switch (c) {
            case '/' -> {
                edit(model.hasFields(), EditLine.QUERY);
                return Optional.of(none);
            }
            case 'w' -> {
                edit(knn && model.hasFields(), EditLine.FILTER);
                return Optional.of(none);
            }
            case 'k' -> {
                return editK();
            }
            case 'e' -> {
                return model.toggleKnnExact();
            }
            case 'K' -> {
                return knn ? Optional.of(model.startRecall()) : Optional.empty();
            }
            case 'm' -> {
                return Optional.of(model.cycleMode());
            }
            case 'p' -> {
                openParserForm();
                return Optional.of(none);
            }
            case 's' -> {
                form = new ScoringForm(model.scoring());
                return Optional.of(none);
            }
            case 'S' -> {
                return Optional.of(model.reverseFirstSort());
            }
            case 'l' -> {
                form = new FieldsForm(model.hitFields());
                return Optional.of(none);
            }
            case 'f', 'F' -> {
                return Optional.of(model.cycleField(c == 'f'));
            }
            case 'n' -> {
                return model.nextNumberFormat();
            }
            case 'h' -> {
                return model.toggleHex();
            }
            case 'a' -> {
                return model.toggleOperator();
            }
            case 't' -> {
                return Optional.of(model.toggleExact());
            }
            case 'x' -> {
                return Optional.of(model.explainSelected());
            }
            case 'H' -> {
                return model.cycleHighlights();
            }
            case 'v' -> {
                return Optional.of(model.viewSelected());
            }
            case 'b', 'B' -> {
                return Optional.of(model.filter(c == 'B'));
            }
            default -> {
                return Optional.empty();
            }
        }
    }

    /** Starts editing {@code line}, if {@code allowed}. */
    private void edit(boolean allowed, EditLine line) {
        if (allowed) {
            editing = true;
            editLine = line;
        }
    }

    private Optional<Optional<Request>> editK() {
        if (model.mode() == Mode.KNN && model.hasFields()) {
            editing = true;
            editLine = EditLine.K;
            kInput = new LineInput(Integer.toString(model.k()));
            return Optional.of(Optional.empty());
        }
        return Optional.empty();
    }

    /** The More Like This options for its modes, the parser's for those that parse a query. */
    private void openParserForm() {
        // The KNN filter is a classic query, with the classic mode's parser options and operator.
        Mode mode = model.mode();
        if (mode == Mode.LIKE || mode == Mode.LIKE_TEXT) {
            form = new LikeForm(model.like());
        } else if (model.parses()) {
            form = new OptionsForm(model.parser(), mode != Mode.STANDARD);
        }
    }

    /** Passes a key to the open popup, and takes its outcome: a changed setting searches again. */
    private Optional<Request> formKey(KeyEvent key) {
        Form.Event<?> event = switch (Objects.requireNonNull(form)) {
            case OptionsForm options -> options.handleKey(key);
            case LikeForm likeForm -> likeForm.handleKey(key);
            case ScoringForm scoringForm -> scoringForm.handleKey(key);
            case FieldsForm fieldsForm -> fieldsForm.handleKey(key);
            default -> throw new IllegalStateException(form.toString());
        };
        if (event instanceof Form.Event.None<?>) {
            return Optional.empty();
        }
        form = null;
        if (!(event instanceof Form.Event.Apply<?> apply)) {
            return Optional.empty();
        }
        return model.apply(apply.draft());
    }

    /**
     * The keys of the regex mode: {@code /} edits the pattern, {@code i} switches case-insensitivity,
     * {@code d} whether deleted documents are scanned, Enter shows the selected hit's document, {@code
     * v} its value with the matches, and the navigation keys move through the hits. The parser,
     * scoring, field, operator, count and explain keys do nothing. Empty for the keys the other modes
     * share: {@code m}, {@code l}, {@code b}/{@code B} and Tab.
     */
    private Optional<Optional<Request>> regexKey(KeyEvent key) {
        Optional<Request> none = Optional.empty();
        StoredScan scan = model.scan();
        if (key.code() == KeyCode.ENTER) {
            return Optional.of(scan == null ? none : scan.selected().map(hit -> new Request.Document(hit.docId())));
        }
        if (key.code() == KeyCode.CHAR) {
            switch (key.codePoint()) {
                case '/' -> {
                    editing = true;
                    return Optional.of(none);
                }
                case 'i' -> {
                    return Optional.of(model.toggleCaseInsensitive());
                }
                case 'd' -> {
                    return Optional.of(model.toggleIncludeDeleted());
                }
                case 'p', 's', 'S', 'f', 'F', 'a', 't', 'x' -> {
                    return Optional.of(none);
                }
                case 'v' -> {
                    if (scan == null) {
                        return Optional.of(none);
                    }
                    return Optional.of(scan.selected()
                            .map(hit -> new Request.View(
                                    hit.docId(), hit.field(), hit.valueIndex(), hit.spans(), hit.matchCount())));
                }
                default -> {}
            }
        }
        if (model.focus() == Focus.HITS && key.code() != KeyCode.TAB && scan != null) {
            OptionalInt row =
                    Selection.moved(Math.max(scan.selectedRow(), 0), scan.hits().size(), key);
            if (row.isPresent()) {
                scan.select(row.getAsInt());
                return Optional.of(none);
            }
        }
        return Optional.empty();
    }

    private void scrollDetails(KeyEvent key) {
        int detailsScroll = model.detailsScroll();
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
        model.setDetailsScroll(detailsScroll);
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
            case ScoringForm _ -> {
                return Optional.of(ScoringForm.keys());
            }
            case FieldsForm _ -> {
                return Optional.of(FieldsForm.keys());
            }
            case null, default -> {}
        }
        if (editing && editLine == EditLine.K) {
            return Optional.of(" ⏎ set k and search   Esc cancel   digits only   " + KeyLegend.CLEAR);
        }
        if (editing) {
            return Optional.of(" ⏎ search   Esc done   ←→ Ctrl+A/E/K/W edit   " + KeyLegend.CLEAR);
        }
        return Optional.empty();
    }

    /** The keys of the mode (ADR 0120): those the index has the features for (ADR 0044). */
    public Keys keys() {
        Mode mode = model.mode();
        boolean like = mode == Mode.LIKE || mode == Mode.LIKE_TEXT;
        boolean knn = mode == Mode.KNN;
        Keys.Builder keys = Keys.builder()
                .key(
                        FIND,
                        "/",
                        switch (mode) {
                            case REGEX -> "pattern";
                            case LIKE -> "doc id";
                            case LIKE_TEXT -> "text";
                            case DOC_VALUES -> "values";
                            case KNN -> "target";
                            case TERM -> "term";
                            default -> "query";
                        })
                .keyIf(model.modes().size() > 1, FIND, "m", "mode");
        if (mode == Mode.REGEX) {
            return keys.more(FIND, "i", "case")
                    .more(FIND, "d", "deleted")
                    .keyIf(supports(Feature.DOCUMENTS), SHOW, "⏎", "open doc")
                    .key(SHOW, "v", "view value")
                    .more(SHOW, "l", "stored fields")
                    .build();
        }
        boolean highlights = supports(Feature.HIGHLIGHT) && mode != Mode.DOC_VALUES && !knn;
        // Enter on a sampled target of a recall check searches its nearest (ADR 0086).
        KnnRecall recall = model.recall();
        boolean sampled = knn && recall != null && recall.params().sample().isPresent();
        return keys.moreIf(knn, FIND, "w", "filter")
                .moreIf(knn, FIND, "k", "k")
                .moreIf(knn, FIND, "e", "exact")
                .moreIf(!like, FIND, "f/F", "field")
                .moreIf(mode == Mode.DOC_VALUES, FIND, "n", "number")
                .moreIf(mode == Mode.DOC_VALUES, FIND, "h", "hex")
                .moreIf(mode == Mode.CLASSIC || mode == Mode.STANDARD || knn, FIND, "a", "AND/OR")
                .moreIf(like, FIND, "p", "More Like This settings")
                .moreIf(model.parses(), FIND, "p", "parser options")
                .keyIf(sampled, SHOW, "⏎", "nearest")
                .keyIf(!sampled && supports(Feature.DOCUMENTS), SHOW, "⏎", "open doc")
                .keyIf(highlights, SHOW, "v", "view")
                .moreIf(highlights, SHOW, "H", "highlight")
                .keyIf(supports(Feature.EXPLAIN), SHOW, "x", "explain")
                .more(SHOW, "t", "count")
                .more(SHOW, "l", "stored fields")
                .keyIf(model.scores(), SORT, "s/S", "sort")
                .moreIf(knn, DO, "K", "recall")
                .keyIf(supports(Feature.FILTER), DO, "b/B", "browse")
                .build();
    }

    /** The jumps of the {@code g} menu (ADR 0120): the selected hit's document. */
    public List<GoMenu.Target> jumps() {
        Optional<Integer> doc = model.mode() == Mode.REGEX
                ? Optional.ofNullable(model.scan())
                        .flatMap(StoredScan::selected)
                        .map(hit -> hit.docId())
                : model.selectedHit().map(Hit::docId);
        return supports(Feature.DOCUMENTS) && doc.isPresent()
                ? List.of(new GoMenu.Target(Jump.DOCUMENT, "document " + doc.get()))
                : List.of();
    }

    /** Where {@code g} and {@code jump} go: {@code g d} shows the selected hit's document, as Enter does. */
    public Optional<Request> jump(Jump jump) {
        if (jump != Jump.DOCUMENT) {
            return Optional.empty();
        }
        if (!supports(Feature.DOCUMENTS)) {
            return Optional.of(new Request.Unsupported("Open doc"));
        }
        if (model.mode() == Mode.REGEX) {
            StoredScan scan = model.scan();
            return scan == null ? Optional.empty() : scan.selected().map(hit -> new Request.Document(hit.docId()));
        }
        return model.selectedHit().map(hit -> new Request.Document(hit.docId()));
    }

    /** The scroll of a regex scan's or a recall check's list. */
    private TableState table(Object list) {
        return tables.computeIfAbsent(list, _ -> new TableState());
    }

    public void render(Frame frame, Rect area) {
        if (!model.hasFields()) {
            String text = switch (model.mode()) {
                case DOC_VALUES -> "No field has doc values, so there is nothing to search. m switches the mode.";
                case KNN -> "No field has KNN vectors, so there is nothing to search. m switches the mode.";
                default -> "No field has postings, so there is nothing to search.";
            };
            frame.renderWidget(Panels.wrapped(text, panel(" Query ", true), area), area);
            return;
        }
        List<Rect> parts = Layout.vertical()
                // The KNN mode has a second line, for the filter.
                .constraints(
                        Constraint.length(model.mode() == Mode.KNN ? 4 : 3), Constraint.fill(3), Constraint.fill(2))
                .split(area);
        renderQuery(frame, parts.get(0));
        renderHits(frame, parts.get(1));
        renderDetails(frame, parts.get(2));
        switch (form) {
            case OptionsForm options -> options.render(frame, area);
            case LikeForm likeForm -> likeForm.render(frame, area);
            case ScoringForm scoringForm -> scoringForm.render(frame, area);
            case FieldsForm fieldsForm -> fieldsForm.render(frame, area);
            case null, default -> {}
        }
    }

    private void renderQuery(Frame frame, Rect area) {
        List<String> fields = model.fields();
        String fieldName = model.field() < fields.size() ? TextFormat.escapeControl(fields.get(model.field())) : "";
        String title = queryTitle(fieldName);
        Block block = panel(title, editing);
        Rect inner = block.inner(area);
        frame.renderWidget(block, area);
        if (model.mode() == Mode.KNN && inner.height() > 1) {
            renderKnnSecondLine(frame, new Rect(inner.x(), inner.y() + 1, inner.width(), 1), fieldName);
            inner = new Rect(inner.x(), inner.y(), inner.width(), 1);
        }
        if (editing && editLine == EditLine.QUERY) {
            LineInput.Visible visible = input.visible(inner.width());
            frame.renderWidget(Paragraph.from(Line.from(visible.text())), inner);
            frame.setCursorPosition(inner.x() + visible.cursorColumn(), inner.y());
        } else if (input.text().isEmpty()) {
            String hint = switch (model.mode()) {
                case LIKE -> "Press / to type a document id, or g m on the documents screen.";
                case LIKE_TEXT -> "Press / to type a text to find documents like it.";
                case REGEX -> "Press / to type a regular expression.";
                case DOC_VALUES -> "Press / to type a value, several values, a range, or a prefix.";
                case KNN -> "Press / to type a document id or a vector in brackets, or g n on the documents screen.";
                default -> "Press / to type a query.";
            };
            frame.renderWidget(Paragraph.from(Line.styled(hint, Form.muted())), inner);
        } else {
            frame.renderWidget(Paragraph.from(Line.from(TextFormat.escapeControl(input.text()))), inner);
        }
    }

    private String queryTitle(String fieldName) {
        String count = model.exact() ? "exact count" : "count to 1000";
        QueryOperator operator = model.operator();
        return switch (model.mode()) {
            case CLASSIC ->
                " Classic query · default field " + fieldName + " · " + operator + " · " + count + highlightsTitle()
                        + " ";
            case STANDARD ->
                " Standard query · default field " + fieldName + " · " + operator + " · " + count + highlightsTitle()
                        + " ";
            case TERM ->
                " Term · field " + fieldName + (model.binary() ? " · hex" : "") + " · " + count + highlightsTitle()
                        + " ";
            case LIKE ->
                " More like this document · " + model.like().fieldsText() + " · " + count + highlightsTitle() + " ";
            case LIKE_TEXT ->
                " More like this text · " + model.like().fieldsText() + " · " + count + highlightsTitle() + " ";
            case REGEX ->
                " Regex over stored values · fields " + model.hitFields().text().orElse("all") + " · "
                        + (model.caseInsensitive() ? "ignore case" : "match case")
                        + (model.includeDeleted() ? " · deleted docs too" : "") + " ";
            case DOC_VALUES -> docValuesTitle(count);
            case KNN ->
                " KNN · " + model.vectorField().map(Search::vectorText).orElse("") + " · "
                        + (model.knnExact() ? "exact" : "k " + model.k() + " · approximate") + " ";
        };
    }

    private String docValuesTitle(String count) {
        String name = model.docValuesField()
                .map(f -> TextFormat.escapeControl(f.name()))
                .orElse("");
        DocValuesType type =
                model.docValuesField().map(IndexField::docValuesType).orElse(DocValuesType.NONE);
        String encoding = model.hex() ? "hex" : "text";
        if (model.numberField()) {
            encoding = numberLabel(model.number());
        }
        return " Doc values · field " + name + " (" + (type == DocValuesType.NONE ? "none" : type.name()) + ") · "
                + encoding + " · " + count + " ";
    }

    /** The KNN mode's second line: the filter, or the k while it is typed. */
    private void renderKnnSecondLine(Frame frame, Rect area, String defaultField) {
        String label = editing && editLine == EditLine.K ? "k      " : "where  ";
        LineInput line = editing && editLine == EditLine.K ? kInput : knnFilter;
        Span labelSpan = Span.styled(label, Palette.current().label());
        Rect rest = new Rect(area.x() + label.length(), area.y(), Math.max(area.width() - label.length(), 0), 1);
        if (editing && editLine != EditLine.QUERY) {
            LineInput.Visible visible = line.visible(rest.width());
            frame.renderWidget(Paragraph.from(Line.from(labelSpan, Span.raw(visible.text()))), area);
            frame.setCursorPosition(rest.x() + visible.cursorColumn(), rest.y());
        } else if (knnFilter.text().isEmpty()) {
            frame.renderWidget(
                    Paragraph.from(Line.from(
                            labelSpan,
                            Span.styled(
                                    "w types a filter in classic syntax, default field " + defaultField,
                                    Form.muted()))),
                    area);
        } else {
            frame.renderWidget(
                    Paragraph.from(Line.from(labelSpan, Span.raw(TextFormat.escapeControl(knnFilter.text())))), area);
        }
    }

    /** A vector field for a title: {@code embedding (8d float, cosine)}. */
    private static String vectorText(IndexField field) {
        return TextFormat.escapeControl(field.name()) + " (" + field.vectorDimension() + "d"
                + field.vectorEncoding()
                        .map(e -> " " + IndexFormat.vectorEncoding(e))
                        .orElse("")
                + field.vectorSimilarity()
                        .map(s -> ", " + IndexFormat.vectorSimilarity(s))
                        .orElse("") + ")";
    }

    private void renderHits(Frame frame, Rect area) {
        boolean focused = model.focus() == Focus.HITS && !editing;
        KnnRecall recall = model.recall();
        if (model.mode() == Mode.KNN && recall != null) {
            KnnRecallPanel.render(frame, area, focused, recall, table(recall));
            return;
        }
        if (model.mode() == Mode.REGEX) {
            StoredScan scan = model.scan();
            if (scan != null) {
                StoredScanPanel.render(frame, area, focused, model.maxDoc(), scan, table(scan));
            } else {
                frame.renderWidget(panel(" Hits ", focused), area);
            }
            return;
        }
        String searching = searchingText();
        String lineError = model.lineError();
        if (lineError != null) {
            String what = model.mode() == Mode.KNN ? " Cannot read the target " : " Cannot read the values ";
            message(
                    frame,
                    area,
                    what,
                    focused,
                    Line.styled(lineError, Palette.current().error()));
            return;
        }
        SearchModel.Submitted submitted = model.submitted();
        if (submitted == null) {
            frame.renderWidget(panel(" Hits ", focused), area);
            return;
        }
        String error = submitted.error();
        if (error != null) {
            message(
                    frame,
                    area,
                    " Search failed ",
                    focused,
                    Line.styled(error, Palette.current().error()));
            return;
        }
        HitList hits = submitted.hits();
        if (hits == null) {
            frame.renderWidget(panel(" " + (searching == null ? "" : searching) + " ", focused), area);
            return;
        }
        renderHitList(frame, area, hits, hitsTitle(hits, searching), focused);
    }

    /** How far the running search is, if one runs. */
    private @Nullable String searchingText() {
        SearchModel.Running running = model.runningSearch();
        if (running == null) {
            return null;
        }
        int maxDoc = model.maxDoc();
        long percent = maxDoc > 0 ? running.docsSearched() * 100 / maxDoc : 0;
        return "searching… " + percent + "%";
    }

    /** The title of the hit list; the sort's arrows in the theme's sort marker style (ADR 0130). */
    private Line hitsTitle(HitList list, @Nullable String searching) {
        List<Span> spans = new ArrayList<>();
        spans.add(Span.raw(" " + list.total() + " in " + list.tookMillis() + " ms "));
        Optional<String> sort = model.scoring().sortText();
        if (sort.isPresent()) {
            spans.add(Span.raw("· sorted by "));
            spans.addAll(Panels.sortMarked(sort.get()));
            spans.add(Span.raw(" "));
        }
        String state = "";
        SearchModel.Highlighting highlighting = model.highlighting();
        if (searching != null) {
            state += "· " + searching + " ";
        } else if (highlighting != null && highlighting.error() == null) {
            state += "· finding the matches… ";
        } else if (list.error() != null) {
            state += "· cannot read more ";
        } else if (!list.more() && list.hits().size() >= StartSearchParams.MAX_WINDOW) {
            state += "· first " + StartSearchParams.MAX_WINDOW + " only ";
        }
        spans.add(Span.raw(state));
        return Line.from(spans);
    }

    private void renderHitList(Frame frame, Rect area, HitList list, Line title, boolean focused) {
        if (list.hits().isEmpty()) {
            message(frame, area, title, focused, Line.from("No document matches."));
            return;
        }
        int rankWidth = Math.max(Integer.toString(list.hits().size()).length(), 1);
        int docWidth = Selection.numberWidth(list.hits().stream().mapToLong(Hit::docId));
        List<String> sortTexts = list.hits().stream().map(Search::sortText).toList();
        int sortWidth = Math.min(
                sortTexts.stream()
                        .mapToInt(text -> text.codePointCount(0, text.length()))
                        .max()
                        .orElse(0),
                MAX_SORT_WIDTH);
        boolean sorted = sortWidth > 0;
        OptionalInt source = Objects.requireNonNull(model.submitted())
                .params()
                .query()
                .moreLikeThis()
                .map(MoreLikeThisQuery::docId)
                .orElse(OptionalInt.empty());
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < list.hits().size(); i++) {
            Hit hit = list.hits().get(i);
            List<Cell> cells = new ArrayList<>();
            cells.add(right(Integer.toString(i + 1), rankWidth));
            cells.add(right(Integer.toString(hit.docId()), docWidth));
            cells.add(right(TextFormat.score(hit.score(), 9), 9));
            if (sorted) {
                cells.add(Cell.from(sortTexts.get(i)));
            }
            boolean isSource = source.isPresent() && source.getAsInt() == hit.docId();
            cells.add(Cell.from(Line.from(fieldSpans(hit, isSource))));
            rows.add(Row.from(cells.toArray(Cell[]::new)));
        }
        tailRow(list.more(), list.error()).ifPresent(rows::add);
        List<Cell> header = new ArrayList<>(List.of(Cell.from("#"), Cell.from("Doc"), Cell.from("    Score")));
        List<Constraint> widths = new ArrayList<>(
                List.of(Constraint.length(rankWidth), Constraint.length(docWidth), Constraint.length(9)));
        if (sorted) {
            header.add(Cell.from("Sorted by"));
            widths.add(Constraint.length(Math.max(sortWidth, 9)));
        }
        header.add(Cell.from("Fields"));
        widths.add(Constraint.fill());
        table.select(Math.clamp(model.selected(), 0, list.hits().size() - 1));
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
        frame.renderStatefulWidget(widget, area, table);
    }

    /** A hit's fields: the first passage of each highlighted field, or else its stored fields. */
    private List<Span> fieldSpans(Hit hit, boolean isSource) {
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

    private void renderDetails(Frame frame, Rect area) {
        boolean focused = model.focus() == Focus.DETAILS && !editing;
        String title;
        List<Line> lines;
        Optional<SearchModel.Explain> shown = model.shownExplanation();
        if (shown.isPresent()) {
            SearchModel.Explain explained = shown.get();
            title = " Explanation of doc " + explained.params().docId() + " ";
            lines = new ArrayList<>();
            String error = explained.error();
            Explanation explanation = explained.explanation();
            if (error != null) {
                lines.add(Line.styled(error, Palette.current().error()));
            } else if (explanation != null) {
                explanationLines(explanation, 0, lines);
            } else {
                lines.add(Line.styled("Explaining…", Form.muted()));
            }
        } else if (model.mode() == Mode.REGEX) {
            title = " Scan ";
            lines = scanLines();
        } else if (model.mode() == Mode.KNN && model.recall() != null) {
            title = " Recall ";
            lines = KnnRecallPanel.detailLines(Objects.requireNonNull(model.recall()));
        } else {
            title = " Query ";
            lines = queryLines();
        }
        // TamboUI scrolls no further than to show the last line at the bottom, so the scroll stops
        // there too (ADR 0034 §10, the commits screen).
        Block block = panel(title, focused);
        Rect inner = block.inner(area);
        List<Line> wrapped = Panels.wrap(lines, inner.width());
        model.setDetailsScroll(Math.clamp(model.detailsScroll(), 0, Math.max(wrapped.size() - inner.height(), 0)));
        frame.renderWidget(
                Paragraph.builder()
                        .text(Text.from(wrapped))
                        .scroll(model.detailsScroll())
                        .block(block)
                        .build(),
                area);
    }

    /** The regex scan, or how it works. */
    private List<Line> scanLines() {
        StoredScan scan = model.scan();
        if (scan != null) {
            return StoredScanPanel.detailLines(scan);
        }
        return dimmed(List.of(
                "A Java regular expression, found anywhere in each stored text value and in each",
                "binary value that is UTF-8, for example:",
                "  sku\\d{4}  (?i)lamp  \"name\":\\s*\"[^\"]*\"  (?s)begin.*end  ^$",
                "Every document is read, which is slow on a large index: Esc stops the scan.",
                "i ignores case · d scans deleted documents too · l chooses the fields"));
    }

    private static List<Line> dimmed(List<String> texts) {
        return new ArrayList<>(
                texts.stream().map(text -> Line.styled(text, Form.muted())).toList());
    }

    /** The parsed and rewritten query, or how to write one. */
    private List<Line> queryLines() {
        Optional<HitList> found = model.hitList();
        Mode mode = model.mode();
        if (found.isEmpty()) {
            List<Line> lines = dimmed(
                    switch (mode) {
                        case CLASSIC ->
                            List.of(
                                    "Classic syntax, for example:",
                                    "  fox  title:fox  +fox -dog  fox AND (red OR blue)",
                                    "  \"quick fox\"  \"quick fox\"~2  qu*  f?x  fox~  /f[ao]x/",
                                    "  title:[a TO m]  fox^2");
                        case STANDARD ->
                            List.of(
                                    "Standard syntax: the classic one, plus point fields, for example:",
                                    "  price:[10 TO 20]  quantity>=5  rating:{2.5 TO *]  quantity:7",
                                    "Point fields need the type of their values: p sets it.");
                        case TERM ->
                            List.of("The line is one term of the field, as it is: nothing is analyzed or split.");
                        case DOC_VALUES ->
                            List.of(
                                    "Doc values: one value, several values, a range, or a prefix, for example:",
                                    "  42   -1 0 1   [10 TO 20]   {0 TO *]   \"new york\" boston   kit*",
                                    "A prefix is for bytes and stands alone; * matches any value, \"kit*\" is a value.",
                                    "Numbers are read as n says, as the documents screen's x shows them;",
                                    "h reads bytes as hex. A document matches if any of its values does.",
                                    "Every value of the field is read, and a BINARY field is scanned: Esc stops it.");
                        case KNN ->
                            List.of(
                                    "KNN: the documents whose vectors are nearest to a target, for example:",
                                    "  42   [0.5, -1, 2.25]   [12 -7 0 3]",
                                    "A document id takes that document's vector; a vector in brackets has the field's",
                                    "dimension, floats or bytes from -128 to 127. k sets how many the graph search",
                                    "finds; e scores every document with a vector instead, exactly, best first.",
                                    "w filters in classic syntax; p and a set its parser options and operator.",
                                    "K checks how many of the exact k nearest the graph search finds: for the line's",
                                    "target, or with a blank line for " + SearchModel.RECALL_SAMPLE
                                            + " documents spread over the segments.");
                        case REGEX -> List.of();
                        case LIKE ->
                            List.of(
                                    "More like this: the line is a document id. Its terms come from each",
                                    "field's term vector, or else from its stored text, analyzed with the",
                                    "analyzer of the analysis screen (6). p chooses the fields and the limits.");
                        case LIKE_TEXT ->
                            List.of(
                                    "More like this: the line is a text. Each chosen field analyzes it with the",
                                    "analyzer of the analysis screen (6), and the best terms of all fields make",
                                    "the query. p chooses the fields and the limits.");
                    });
            lines.addAll(parserLines());
            lines.add(Line.empty());
            lines.add(settingsLine());
            return lines;
        }
        HitList list = found.get();
        List<Line> lines = highlightLines();
        lines.add(Line.from("Parsed     " + TextFormat.escapeControl(list.query())));
        lines.add(Line.from("Rewritten  " + TextFormat.escapeControl(list.rewrittenQuery())));
        lines.addAll(parserLines());
        lines.add(Line.empty());
        Optional<MoreLikeThisQuery> source =
                Objects.requireNonNull(model.submitted()).params().query().moreLikeThis();
        if (source.isPresent()) {
            List<LikeTerm> likeTerms = list.moreLikeThisTerms();
            if (likeTerms != null && !likeTerms.isEmpty()) {
                lines.addAll(likeTermLines(likeTerms));
                lines.add(Line.empty());
            }
            OptionalInt docId = source.get().docId();
            if (list.rewrittenQuery().startsWith("MatchNoDocsQuery")) {
                lines.add(Line.styled(
                        docId.isPresent()
                                ? "No term of the document passed the limits (p), or its fields have neither a term "
                                        + "vector nor stored text."
                                : "No term of the text passed the limits (p), or none is in the chosen fields.",
                        Form.muted()));
            } else if (docId.isPresent() && list.hits().stream().anyMatch(hit -> hit.docId() == docId.getAsInt())) {
                lines.add(Line.styled(
                        SOURCE_MARK + " marks document " + docId.getAsInt() + ", the source.", Form.muted()));
            }
        }
        if (!list.hits().isEmpty() && supports(Feature.EXPLAIN)) {
            lines.add(Line.styled("x explains the selected hit.", Form.muted()));
        }
        lines.add(settingsLine());
        return lines;
    }

    /** How the hits are highlighted (ADR 0042), for the query line's title: nothing for the default. */
    private String highlightsTitle() {
        return switch (model.highlights()) {
            case QUERY_FIELDS -> "";
            case ANY_FIELD -> " · highlight any field's terms";
            case OFF -> " · no highlights";
        };
    }

    /**
     * What the settings popups set, for the footer's {@code p/s/l settings}; {@code s} only if the
     * index has the features for it (ADR 0044).
     */
    private Line settingsLine() {
        String popups = switch (model.mode()) {
            case TERM, DOC_VALUES -> "s similarity and sort · l stored fields per hit";
            case REGEX -> "l fields to scan";
            case LIKE, LIKE_TEXT -> "p more like this · s similarity and sort · l stored fields per hit";
            case CLASSIC, STANDARD -> "p parser options · s similarity and sort · l stored fields per hit";
            case KNN -> "p filter's parser options · s similarity and sort · l stored fields per hit";
        };
        if (!model.scores()) {
            popups = popups.replace("s similarity and sort · ", "");
        }
        return Line.styled(popups, Form.muted());
    }

    /**
     * The parser options that differ from Lucene's defaults, the point types of the standard parser or
     * the More-Like-This limits, a similarity other than Lucene's default, an analyzer other than the
     * standard one, and the stored fields per hit unless they are all of them.
     */
    private List<Line> parserLines() {
        List<Line> lines = new ArrayList<>();
        Mode mode = model.mode();
        AnalysisSettings analyzer = model.analyzer();
        model.scoring().similarityText().ifPresent(text -> lines.add(Line.from("Similarity " + text)));
        model.hitFields().text().ifPresent(text -> lines.add(Line.from("Fields     " + text)));
        if (mode != Mode.TERM && mode != Mode.DOC_VALUES && !analyzer.isStandard()) {
            lines.add(Line.from("Analyzer   " + analyzer.text()));
        }
        switch (mode) {
            case TERM, REGEX, DOC_VALUES -> {
                return lines;
            }
            case LIKE, LIKE_TEXT -> {
                lines.add(Line.from("Like       " + model.like().limitsText()));
                return lines;
            }
            default -> {}
        }
        List<String> changed = model.parser().changed(mode != Mode.STANDARD);
        if (!changed.isEmpty()) {
            lines.add(Line.from("Options    " + String.join(" · ", changed)));
        }
        if (mode == Mode.STANDARD) {
            lines.add(Line.from("Points     " + model.parser().pointsText()));
        }
        return lines;
    }

    /** The next encoding {@code n} steps to, in the order of the documents screen's {@code x}. */
    static DocValuesNumber nextNumber(DocValuesNumber number) {
        return SearchModel.nextNumber(number);
    }

    /** How the title names an encoding, as the documents screen's {@code x} does. */
    static String numberLabel(DocValuesNumber number) {
        return switch (number) {
            case LONG -> "long";
            case DOUBLE -> "double bits";
            case SORTABLE_DOUBLE -> "sortable double";
            case FLOAT -> "float bits";
            case SORTABLE_FLOAT -> "sortable float";
        };
    }

    /**
     * The terms a More-Like-This query chose, best first, as a table: score, term frequency in the
     * source, document frequency, field and term (ADR 0028).
     */
    static List<Line> likeTermLines(List<LikeTerm> terms) {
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
                "field".length());
        List<Line> lines = new ArrayList<>();
        String header = "Terms      %9s  %" + tfWidth + "s  %" + dfWidth + "s  %s  term";
        String row = "           %9s  %" + tfWidth + "d  %" + dfWidth + "d  %s  %s";
        lines.add(Line.styled(
                String.format(Locale.ROOT, header, "score", "tf", "df", Form.padded("field", fieldWidth)),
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

    /** Whether hits may follow a page: it was full, the window is not used up, and the count says so. */
    static boolean moreHits(boolean full, int fetched, long total, TotalHitsRelation relation) {
        return SearchModel.moreHits(full, fetched, total, relation);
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

    /**
     * The passages of the selected hit, per field with the source of its offsets (ADR 0042), and how
     * the search for every match of {@code v} goes.
     */
    private List<Line> highlightLines() {
        List<Line> lines = new ArrayList<>();
        Optional<Hit> hit = model.selectedHit();
        if (hit.isEmpty() || hit.get().highlights().isEmpty()) {
            return lines;
        }
        SearchModel.Highlighting highlighting = model.highlighting();
        lines.add(Line.from(
                Span.styled(
                        "Highlights of doc " + hit.get().docId(),
                        Palette.current().heading()),
                Span.styled(" · " + model.highlights().text(), Form.muted())));
        for (HitHighlight highlight : hit.get().highlights()) {
            lines.add(Line.from(
                    Span.styled(
                            TextFormat.escapeControl(highlight.field()),
                            Palette.current().accent()),
                    Span.styled(" · offsets from " + offsetSourceText(highlight.offsetSource()), Form.muted())));
            for (HighlightPassage passage : highlight.passages()) {
                List<Span> spans = new ArrayList<>();
                spans.add(Span.styled("  [" + passage.valueIndex() + "] ", Form.muted()));
                spans.addAll(passageSpans(hit.get(), highlight, passage));
                lines.add(Line.from(spans));
            }
        }
        if (highlighting != null && highlighting.params().docId() == hit.get().docId()) {
            String error = highlighting.error();
            if (error != null) {
                lines.add(Line.styled(
                        "Cannot view the matches: " + error, Palette.current().error()));
            } else {
                lines.add(Line.styled(
                        "Finding every match in "
                                + TextFormat.escapeControl(
                                        highlighting.params().field().orElseThrow()) + "[" + highlighting.valueIndex()
                                + "]…",
                        Form.muted()));
            }
        } else {
            HitHighlight first = hit.get().highlights().getFirst();
            lines.add(Line.styled(
                    "v views " + TextFormat.escapeControl(first.field()) + "["
                            + first.passages().getFirst().valueIndex() + "] with every match marked.",
                    Form.muted()));
        }
        lines.add(Line.empty());
        return lines;
    }

    public static String offsetSourceText(OffsetSource source) {
        return switch (source) {
            case POSTINGS -> "the postings";
            case TERM_VECTORS -> "the term vector";
            case POSTINGS_WITH_TERM_VECTORS -> "the postings and the term vector";
            case ANALYSIS -> "analysis";
            case NONE -> "nowhere: no terms";
        };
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

    Mode mode() {
        return model.mode();
    }

    String inputText() {
        return input.text();
    }

    boolean hasForm() {
        return form != null;
    }

    boolean hasScan() {
        return model.scan() != null;
    }

    DocValuesNumber number() {
        return model.number();
    }

    void setNumber(DocValuesNumber value) {
        model.setNumber(value);
    }

    boolean hex() {
        return model.hex();
    }

    Optional<String> docValuesFieldName() {
        return model.docValuesField().map(IndexField::name);
    }
}
