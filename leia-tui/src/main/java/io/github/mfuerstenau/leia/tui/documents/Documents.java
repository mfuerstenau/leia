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
import io.github.mfuerstenau.leia.client.documents.DocFilter;
import io.github.mfuerstenau.leia.client.documents.DocFilter.FilterStep;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.IndexStart;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.Locate;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.Mark;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.MatchQuery;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.MatchesStart;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.Positions;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.Request;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.SegmentStart;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.TermVector;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.Walk;
import io.github.mfuerstenau.leia.client.documents.NumberFormat;
import io.github.mfuerstenau.leia.client.documents.Reconstruction;
import io.github.mfuerstenau.leia.client.terms.TermsModel.TermHit;
import io.github.mfuerstenau.leia.client.values.FieldFlags;
import io.github.mfuerstenau.leia.client.values.IndexFormat;
import io.github.mfuerstenau.leia.client.values.PointFormat;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.DocValues;
import io.github.mfuerstenau.leia.protocol.document.DocumentField;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentResult;
import io.github.mfuerstenau.leia.protocol.document.GetReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.KnnVector;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.document.TermPosition;
import io.github.mfuerstenau.leia.protocol.document.TermVectorTerm;
import io.github.mfuerstenau.leia.protocol.filter.FilterMatch;
import io.github.mfuerstenau.leia.protocol.filter.GetFilterResult;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.filter.StepFilterParams;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.points.PointValue;
import io.github.mfuerstenau.leia.protocol.search.FieldMatches;
import io.github.mfuerstenau.leia.protocol.search.GetHighlightResult;
import io.github.mfuerstenau.leia.protocol.search.HighlightOptions;
import io.github.mfuerstenau.leia.protocol.search.MatchSpan;
import io.github.mfuerstenau.leia.protocol.search.ValueHighlight;
import io.github.mfuerstenau.leia.tui.points.PointFormats;
import io.github.mfuerstenau.leia.tui.prompt.LineInput;
import io.github.mfuerstenau.leia.tui.search.Search;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.GoMenu;
import io.github.mfuerstenau.leia.tui.widgets.Jump;
import io.github.mfuerstenau.leia.tui.widgets.Keys;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import io.github.mfuerstenau.leia.tui.widgets.Selection;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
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
 * 0029). Through a {@link DocFilter}, ←/→ step through the documents that match a query only (ADR
 * 0031).
 *
 * <p>What it shows and what it fetches is leia-client's {@link DocumentsModel} (ADR 0136): the
 * document asked for last, its rows, the filter, the rebuilds and the matches. This class turns the
 * keys into the model's operations, holds the viewer, the prompts and the scroll, and draws it.
 */
// A screen that wires its own forms and popups (ADR 0088)
@SuppressWarnings("java:S6539")
public final class Documents {

    private static final String AS = ", as ";

    private static final String FIELDS_TITLE = " Fields (";

    private static final String FLAGS_LABEL = "Flags";

    private static final String TERM_VECTOR = "Term vector";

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

    private final DocumentsModel model;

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

    public Documents(List<IndexField> fields, int maxDoc) {
        this(new DocumentsModel(fields, maxDoc));
    }

    private Documents(DocumentsModel model) {
        this.model = model;
    }

    /**
     * Shows which index directory a document is in: each with the document id it starts at, its
     * name and its version, in order. With one, no name is shown.
     */
    public Documents withIndexes(List<IndexStart> indexes) {
        model.withIndexes(indexes);
        return this;
    }

    /**
     * Shows which segment of the open reader a document is in, and lets {@code P} pin it (ADR
     * 0051): {@code segments} in document order.
     */
    public Documents withSegments(List<SegmentStart> segments) {
        model.withSegments(segments);
        return this;
    }

    /** Shows points in {@code formats}, which the terms screen shares. */
    public Documents withPointFormats(PointFormats formats) {
        this.pointFormats = formats;
        return this;
    }

    /** Offers only the keys that {@code features} allow (ADR 0044). */
    public Documents withFeatures(Set<Feature> features) {
        model.withFeatures(features);
        return this;
    }

    private boolean supports(Feature... needed) {
        return model.supports(needed);
    }

    /** What the index says about the field {@code name}; empty if it doesn't know it. */
    public Optional<IndexField> field(String name) {
        return model.field(name);
    }

    /** The name of the index directory that {@code docId} is in, with several of them. */
    public Optional<String> indexOf(int docId) {
        return model.indexOf(docId);
    }

    /** The segment of the open reader that {@code docId} is in, if the segments are known. */
    Optional<SegmentStart> segmentOf(int docId) {
        return model.segmentOf(docId);
    }

    /** The segment {@code name} of the index directory at {@code index}, if the open reader has it. */
    public Optional<SegmentStart> segment(int index, String name) {
        return model.segment(index, name);
    }

    /**
     * Pins {@code segment}, as the commits screen asks for (ADR 0051), and forgets the term hit or
     * search hits. Returns its first document to fetch.
     */
    public Request showSegment(SegmentStart segment) {
        return model.showSegment(segment);
    }

    /**
     * The screen for the reopened index (ADR 0019): the same document id, clamped to the new {@code
     * maxDoc}, with the same field selected, and values shown as before. The document is fetched
     * again; walks through term docs or hits end. The backend forgets the filter, which is built
     * again under a new serial (ADR 0032). A pinned segment that the new reader still has stays
     * pinned, with the same document of it shown; one merged away is dropped (ADR 0051).
     */
    public Documents reopened(List<IndexField> fields, int maxDoc, List<SegmentStart> segments) {
        Documents documents = new Documents(model.reopened(fields, maxDoc, segments));
        documents.pointFormats = pointFormats;
        documents.delimiters = delimiters;
        return documents;
    }

    /** The first document to fetch when the screen is shown, if nothing was fetched yet. */
    public Optional<Request> initialRequest() {
        return model.initialRequest();
    }

    /** {@code docId} is fetched: a reply for any other document is dropped from now on. */
    public void want(int docId) {
        model.want(docId);
    }

    /**
     * Shows the document of {@code hit} once it is loaded, with the hit's field selected and where its
     * term occurs in it.
     */
    public void showHit(TermHit hit) {
        model.showHit(hit);
    }

    /**
     * Forgets the term hit: the terms screen opened a document with a point of {@code field} (ADR
     * 0041), or a vector (ADR 0085), which is selected once the document is in.
     */
    public void showPoint(String field) {
        model.showPoint(field);
    }

    /**
     * Forgets the term hit: the search screen opened hit {@code docId}, so {@code [}/{@code ]} step
     * through its hits. With {@code query}, the next load of the document finds the query's matches in
     * it (ADR 0043), unless they are in already.
     */
    public void showSearchHit(int docId, @Nullable MatchQuery query) {
        model.showSearchHit(docId, query);
    }

    /** Forgets the matches that {@link #showSearchHit} asked for if no load fetched them: the document was shown already. */
    public void forgetUnsentMatches() {
        model.forgetUnsentMatches();
    }

    /**
     * The matches to find with the load of {@code docId}, if {@link #showSearchHit} asked for them;
     * adds the jobs of dropped matches to {@code cancel}.
     */
    public Optional<MatchesStart> matchesFor(int docId, List<Long> cancel) {
        return model.matchesFor(docId, cancel);
    }

    /** The job of matches {@code matchesId} has started. Returns the job to cancel if they were dropped. */
    public OptionalLong matchesStarted(long matchesId, long jobId) {
        return model.matchesStarted(matchesId, jobId);
    }

    /** The matches job to poll, while it runs: the matches' id and the job id. */
    public Optional<long[]> matchesJob() {
        return model.matchesJob();
    }

    /** Takes the matches {@code matchesId} once they are in. */
    public void matchesProgress(long matchesId, GetHighlightResult result) {
        model.matchesProgress(matchesId, result);
    }

    public void matchesFailed(long matchesId, String error) {
        model.matchesFailed(matchesId, error);
    }

    /**
     * Views a stored value of {@code docId} with its matches highlighted, as the regex scan of the
     * search screen asks for: at once if the document is shown, otherwise once it is loaded. Returns
     * the document to fetch, or the whole value if it is cut.
     */
    public Optional<Request> viewMatches(int docId, String field, int index, List<MatchSpan> spans, int matchCount) {
        Optional<Request> load = model.viewMatches(docId, field, index, spans, matchCount);
        return load.isPresent() ? load : openPendingView();
    }

    /**
     * Opens the viewer on the value that {@link #viewMatches} asked for, if the shown document is its
     * document. Returns the fetch of the whole value, if it is cut.
     */
    public Optional<Request> openPendingView() {
        Optional<DocumentsModel.PendingView> taken = model.takePendingView();
        Optional<DocumentField> selected = model.selectedField();
        if (taken.isEmpty() || selected.isEmpty()) {
            return Optional.empty();
        }
        DocumentsModel.PendingView pending = taken.get();
        List<Viewer.Value> values = viewerValues(selected.get());
        closeViewer();
        Viewer opened = Viewer.withMatches(
                pending.docId(),
                pending.field(),
                values,
                delimiters,
                pending.index(),
                pending.spans(),
                pending.matchCount());
        viewer = opened;
        return opened.fetch().flatMap(Documents::viewerRequest);
    }

    /** Where the screen is, for {@link #restore} to come back to (ADR 0053). */
    public Mark mark() {
        return model.mark();
    }

    /**
     * Shows the screen as {@code mark} left it (ADR 0053). If it still shows that document, hit and
     * pin, nothing changes; otherwise returns the document to fetch, which shows the hit again.
     */
    public Optional<Request> restore(Mark mark) {
        return model.restore(mark);
    }

    /** What {@code [}/{@code ]} step through, if anything. */
    public Optional<Walk> walk() {
        return model.walk();
    }

    /**
     * Starts a filter (ADR 0031) on {@code label}, built from {@code params}, which starts on {@code
     * startDoc} once it is built. Returns its start, with the job to cancel and the filter to release
     * of the filter it replaces.
     */
    public Request.StartFilter startFilter(String label, StartFilterParams params, int startDoc) {
        return model.startFilter(label, params, startDoc);
    }

    /** Whether ←/→ step through a filter, or would once it is built. */
    public boolean filtered() {
        return model.filtered();
    }

    /** The filter the backend keeps, once it is built. */
    public OptionalLong filterId() {
        return model.filterId();
    }

    /** The job that builds the filter, while it runs. */
    public OptionalLong filterJob() {
        return model.filterJob();
    }

    /** The serial of the filter, if there is one. */
    public OptionalLong filterSerial() {
        return model.filterSerial();
    }

    /** Whether the filter is being built. */
    public boolean filterBuilding() {
        return model.filterBuilding();
    }

    /**
     * The filter to locate {@code docId} in once it is loaded, if it is built and doesn't know yet
     * whether the document matches.
     */
    public Optional<Locate> filterToLocate(int docId) {
        return model.filterToLocate(docId);
    }

    /**
     * The job of filter {@code serial} has started. Returns whether it is still wanted: if the filter
     * was replaced or cleared meanwhile, the job is to be cancelled.
     */
    public boolean filterStarted(long serial, long jobId) {
        return model.filterStarted(serial, jobId);
    }

    /**
     * Takes the progress of the job that builds filter {@code serial}. Once it is built, returns the
     * step to the document it starts on, or for a filter built again after a reopen, the step that
     * locates the shown document in it.
     */
    public Optional<Request> filterProgress(long serial, GetFilterResult result) {
        return model.filterProgress(serial, result);
    }

    /** What to build the filter from again after a reopen (ADR 0032), until it is started. */
    public Optional<Request.StartFilter> filterToRebuild() {
        return model.filterToRebuild();
    }

    /**
     * Building or stepping through filter {@code serial} failed: the title says why until {@code b}
     * clears it, and ←/→ step through every document again.
     */
    public void filterFailed(long serial, String error) {
        model.filterFailed(serial, error);
    }

    /**
     * Takes what {@code stepFilter} found, unless the filter was replaced since. Returns the document
     * to show, or the step back that {@code NEAREST} takes when nothing matches forward.
     */
    public Optional<Request> filterStepped(
            long serial, StepFilterParams params, FilterStep step, @Nullable FilterMatch found) {
        return model.filterStepped(serial, params, step, found);
    }

    /** The next queued ←/→ step through the filter, once the one before is done. */
    public Optional<Request> queuedStep() {
        return model.queuedStep();
    }

    /** Forgets the filter. Returns what clears it in the backend, if there is a filter. */
    public Optional<Request> clearFilter() {
        return model.clearFilter();
    }

    /** The positions to fetch, if the shown document is the hit's and they are not in yet. */
    public Optional<Request> positionsRequest() {
        return model.positionsRequest();
    }

    public void positionsLoaded(int docId, String field, BytesValue term, List<TermPosition> positions) {
        model.positionsLoaded(docId, field, term, positions);
    }

    public void positionsFailed(int docId, String field, BytesValue term, String error) {
        model.positionsFailed(docId, field, term, error);
    }

    /**
     * Shows {@code document}, unless another one is wanted. The selection stays on its field if the
     * new document shows it. Returns whether it is shown.
     */
    public boolean loaded(GetDocumentResult document) {
        if (!model.loaded(document)) {
            return false;
        }
        closeViewer();
        detailsScroll = 0;
        return true;
    }

    /** Shows why {@code docId} could not be read, unless another document is wanted. */
    public void failed(int docId, String error) {
        if (model.failed(docId, error)) {
            closeViewer();
            detailsScroll = 0;
        }
    }

    public void termVectorLoaded(int docId, String field, List<TermVectorTerm> terms) {
        model.termVectorLoaded(docId, field, terms);
    }

    public void termVectorFailed(int docId, String field, String error) {
        model.termVectorFailed(docId, field, error);
    }

    /** The rebuild job, while one runs. */
    public OptionalLong reconstructJob() {
        return model.reconstructJob();
    }

    /** Whether a rebuild is asked for or runs. */
    public boolean rebuilding() {
        return model.rebuilding();
    }

    /**
     * Forgets the rebuild that is asked for or runs, so that {@code I} can start it again. Returns
     * its job to cancel, if it has started; otherwise {@link #reconstructStarted} says to cancel it
     * once it has.
     */
    public OptionalLong stopRebuild() {
        return model.stopRebuild();
    }

    /**
     * The job of the rebuild of {@code field} of {@code docId} has started. Returns whether it is
     * still wanted: if it was stopped meanwhile, the job is to be cancelled.
     */
    public boolean reconstructStarted(int docId, String field, long jobId) {
        return model.reconstructStarted(docId, field, jobId);
    }

    /** Shows why the rebuild of {@code field} of {@code docId} couldn't start, if it is still wanted. */
    public void reconstructStartFailed(int docId, String field, String error) {
        model.reconstructStartFailed(docId, field, error);
    }

    /** Shows the progress of rebuild job {@code jobId}, or the rebuilt field, if it is the running one. */
    public void reconstructProgress(long jobId, GetReconstructResult result) {
        model.reconstructProgress(jobId, result);
    }

    /** Shows why rebuild job {@code jobId} failed, if it is the running one. */
    public void reconstructFailed(long jobId, String error) {
        model.reconstructFailed(jobId, error);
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
        return model.selectedField();
    }

    /** Whether the go-to-document prompt, the field seek or the viewer takes the keys, Esc included. */
    public boolean prompting() {
        return prompt != null || seek != null || viewer != null;
    }

    /** Whether the field seek takes the keys. */
    public boolean seeking() {
        return seek != null;
    }

    /** Whether the go-to-document prompt takes the keys. */
    public boolean goingTo() {
        return prompt != null;
    }

    /**
     * Edits the field seek, and selects the first shown field whose name starts with its text,
     * ignoring case, or else the first that contains it. Enter and Esc close it.
     */
    private void seekKey(KeyEvent key) {
        LineInput input = Objects.requireNonNull(seek);
        if (key.code() == KeyCode.ENTER || key.code() == KeyCode.ESCAPE) {
            seek = null;
            return;
        }
        if (input.handleKey(key, LineInput::wordStart) != LineInput.Edit.CHANGED) {
            return;
        }
        OptionalInt match = model.seekRow(input.text());
        if (match.isPresent() && model.selectRow(match.getAsInt())) {
            detailsScroll = 0;
        }
    }

    /** The row that the field seek's text finds, if it finds one. An empty text finds nothing. */
    private OptionalInt seekMatch() {
        return seek == null ? OptionalInt.empty() : model.seekRow(seek.text());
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

    /** Opens the viewer on the selected field's stored values and doc values, if it has any. */
    private Optional<Request> view() {
        Optional<DocumentField> field = model.selectedField();
        if (field.isEmpty()) {
            return Optional.empty();
        }
        List<Viewer.Value> values = viewerValues(field.get());
        if (values.isEmpty()) {
            return Optional.empty();
        }
        Optional<FieldMatches> found = model.matchesIn(field.get().name());
        Viewer opened = found.isPresent()
                ? Viewer.withMatches(
                        model.docId(),
                        field.get().name(),
                        values,
                        delimiters,
                        found.get().values().getFirst().valueIndex(),
                        found.get().values())
                : new Viewer(model.docId(), field.get().name(), values, delimiters);
        viewer = opened;
        return opened.fetch().flatMap(Documents::viewerRequest);
    }

    /** A field's stored values and doc values, as the viewer shows them. */
    private List<Viewer.Value> viewerValues(DocumentField field) {
        List<Viewer.Value> values = new ArrayList<>();
        for (int i = 0; i < field.stored().size(); i++) {
            values.add(Viewer.Value.stored(i, field.stored().get(i)));
        }
        NumberFormat numbers = model.numbers();
        field.docValues().ifPresent(docValues -> {
            String kind = IndexFormat.docValues(docValues.type());
            for (long number : docValues.numbers()) {
                values.add(Viewer.Value.docValueNumber(kind, number, numbers.format(number)));
            }
            for (BytesValue value : docValues.values()) {
                values.add(Viewer.Value.docValue(kind, value));
            }
        });
        field.vector().ifPresent(vector -> values.add(Viewer.Value.vector(vector)));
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
    public Optional<Request> handleKey(KeyEvent key) {
        if (viewer != null) {
            return viewerKey(key);
        }
        if (seek != null) {
            seekKey(key);
            return Optional.empty();
        }
        if (prompt != null) {
            return docIdPromptKey(key);
        }
        model.clearNotes();
        KeyCode code = key.code();
        // A key pressed before the last step's document is in goes on from that document.
        if (code == KeyCode.LEFT) {
            return model.previous();
        }
        if (code == KeyCode.RIGHT) {
            return model.next();
        }
        Optional<String> unsupported = unsupported(key);
        if (unsupported.isPresent()) {
            return unsupported.map(Request.Unsupported::new);
        }
        if (code == KeyCode.ENTER) {
            return model.termVectorRequest();
        }
        if (code == KeyCode.TAB) {
            focus = focus == Focus.FIELDS ? Focus.DETAILS : Focus.FIELDS;
            return Optional.empty();
        }
        if (code == KeyCode.CHAR) {
            Optional<Optional<Request>> handled = charKey(key);
            if (handled.isPresent()) {
                return handled.get();
            }
        }
        moveKey(key);
        return Optional.empty();
    }

    private Optional<Request> viewerKey(KeyEvent key) {
        Optional<Viewer.Event> event = Objects.requireNonNull(viewer).handleKey(key);
        if (event.isPresent() && event.get() instanceof Viewer.Event.Close) {
            closeViewer();
        }
        return event.flatMap(Documents::viewerRequest);
    }

    private Optional<Request> docIdPromptKey(KeyEvent key) {
        if (key.code() == KeyCode.ESCAPE) {
            prompt = null;
            return Optional.empty();
        }
        DocIdPrompt open = prompt;
        if (open == null) {
            return Optional.empty();
        }
        OptionalInt chosen = promptKey(open, key, model.maxDoc());
        if (chosen.isEmpty()) {
            return Optional.empty();
        }
        prompt = null;
        return model.goTo(chosen.getAsInt());
    }

    /** A letter's command; empty for a key that moves the selection. */
    // Long cases that each end in a return read better as statements than with yield
    @SuppressWarnings("RefactorSwitch")
    private Optional<Optional<Request>> charKey(KeyEvent key) {
        switch (key.codePoint()) {
            case 'i' -> {
                if (model.maxDoc() > 0) {
                    prompt = new DocIdPrompt();
                }
                return Optional.of(Optional.empty());
            }
            case 'P' -> {
                model.togglePin();
                return Optional.of(Optional.empty());
            }
            case '<', '>' -> {
                return Optional.of(model.jumpSegment(key.codePoint() == '>'));
            }
            case '/' -> {
                if (!model.rows().isEmpty()) {
                    seek = new LineInput("");
                    focus = Focus.FIELDS;
                }
                return Optional.of(Optional.empty());
            }
            case '[', ']' -> {
                return Optional.of(model.step(key.codePoint() == ']'));
            }
            case 'v' -> {
                return Optional.of(view());
            }
            case 'I' -> {
                return Optional.of(model.reconstruct());
            }
            case 'b' -> {
                return Optional.of(model.clearFilter());
            }
            case 'n' -> {
                model.cycleNumbers();
                return Optional.of(Optional.empty());
            }
            case 't' -> {
                model.selectedField()
                        .flatMap(field -> model.field(field.name()))
                        .filter(field -> field.pointDimensionCount() > 0)
                        .ifPresent(pointFormats::cycle);
                return Optional.of(Optional.empty());
            }
            case 'E' -> {
                return Optional.of(model.export());
            }
            case 'e' -> {
                model.toggleHideEmpty();
                return Optional.of(Optional.empty());
            }
            case 's' -> {
                model.cycleSort();
                return Optional.of(Optional.empty());
            }
            case 'S' -> {
                model.toggleDescending();
                return Optional.of(Optional.empty());
            }
            default -> {
                return Optional.empty();
            }
        }
    }

    /** Moves the selected field, or scrolls the details. */
    private void moveKey(KeyEvent key) {
        if (focus == Focus.DETAILS) {
            scrollDetails(key);
        } else if (!model.rows().isEmpty()) {
            OptionalInt moved = Selection.moved(model.row(), model.rows().size(), key);
            if (moved.isPresent() && model.selectRow(moved.getAsInt())) {
                detailsScroll = 0;
            }
        }
    }

    /** What {@code key} is called if the index lacks a feature it needs (ADR 0044); empty otherwise. */
    private Optional<String> unsupported(KeyEvent key) {
        if (key.code() == KeyCode.ENTER) {
            return supports(Feature.TERM_VECTORS) ? Optional.empty() : Optional.of(TERM_VECTOR);
        }
        if (key.code() != KeyCode.CHAR) {
            return Optional.empty();
        }
        return switch (key.codePoint()) {
            case 'v' -> supports(Feature.STORED_VALUES) ? Optional.empty() : Optional.of("View");
            case 'E' -> supports(Feature.STORED_VALUES) ? Optional.empty() : Optional.of("Export");
            case 'I' -> supports(Feature.RECONSTRUCT) ? Optional.empty() : Optional.of("Rebuild");
            case 't' -> supports(Feature.POINTS) ? Optional.empty() : Optional.of("Points");
            case 'b' -> supports(Feature.FILTER) ? Optional.empty() : Optional.of("Filter");
            default -> Optional.empty();
        };
    }

    /** What {@code jump} is called if the index lacks a feature it needs (ADR 0044); empty otherwise. */
    private Optional<String> unsupported(Jump jump) {
        boolean has = switch (jump) {
            case TERMS -> supports(Feature.TERMS);
            case SEARCH -> model.searchesValues();
            case COMMIT -> supports(Feature.COMMITS);
            case SIMILAR -> model.findsSimilar();
            case NEAREST -> model.nearest();
            case ANALYSIS, DOCUMENT -> true;
        };
        if (has) {
            return Optional.empty();
        }
        return Optional.of(
                switch (jump) {
                    case TERMS -> "Terms";
                    case SEARCH -> "Search value";
                    case COMMIT -> "Commits";
                    case SIMILAR -> "Similar";
                    default -> "Nearest";
                });
    }

    /**
     * The jumps of the {@code g} menu that the index and the selected field allow (ADR 0120); the
     * viewer's while it is open.
     */
    public List<GoMenu.Target> jumps() {
        if (viewer != null) {
            return viewer.jumps();
        }
        List<GoMenu.Target> jumps = new ArrayList<>();
        Optional<DocumentField> selected = model.selectedField();
        String name =
                selected.map(field -> TextFormat.escapeControl(field.name())).orElse("");
        Optional<IndexField> field = selected.map(DocumentField::name).flatMap(model::field);
        if (supports(Feature.TERMS) && field.isPresent()) {
            IndexField indexed = field.get();
            if (indexed.indexOptions() != IndexOptions.NONE) {
                jumps.add(new GoMenu.Target(Jump.TERMS, "terms of " + name));
            } else if (indexed.pointDimensionCount() > 0) {
                jumps.add(new GoMenu.Target(Jump.TERMS, "points of " + name));
            } else if (indexed.vectorDimension() > 0
                    && supports(Feature.KNN_GRAPH)
                    && selected.get().vector().isPresent()) {
                jumps.add(new GoMenu.Target(Jump.TERMS, "graph node of " + name));
            }
        }
        if (model.searchesValues() && selected.flatMap(DocumentField::docValues).isPresent()) {
            jumps.add(new GoMenu.Target(Jump.SEARCH, "search the doc values of " + name));
        }
        if (model.analyze().isPresent()) {
            jumps.add(new GoMenu.Target(Jump.ANALYSIS, "analyze " + name));
        }
        Optional<SegmentStart> segment = model.segmentOf(model.current());
        if (supports(Feature.COMMITS) && segment.isPresent()) {
            jumps.add(new GoMenu.Target(
                    Jump.COMMIT, "commit of segment " + segment.get().name()));
        }
        if (model.findsSimilar() && model.maxDoc() > 0) {
            jumps.add(new GoMenu.Target(Jump.SIMILAR, "documents like this one"));
        }
        if (model.nearest() && selected.flatMap(DocumentField::vector).isPresent()) {
            jumps.add(new GoMenu.Target(Jump.NEAREST, "nearest to the vector of " + name));
        }
        return jumps;
    }

    /**
     * Where {@code g} and {@code jump} go from the selected field or the document (ADR 0052, ADR
     * 0120); the viewer's jump while it is open.
     */
    public Optional<Request> jump(Jump jump) {
        if (viewer != null) {
            return viewer.jump(jump).flatMap(Documents::viewerRequest);
        }
        model.clearNotes();
        Optional<String> unsupported = unsupported(jump);
        if (unsupported.isPresent()) {
            return unsupported.map(Request.Unsupported::new);
        }
        return switch (jump) {
            case TERMS -> model.browseTerms();
            case SEARCH -> model.searchDocValues();
            case ANALYSIS -> model.analyze();
            case COMMIT -> model.showCommit();
            case SIMILAR -> model.moreLikeThis();
            case NEAREST -> model.searchKnn();
            case DOCUMENT -> Optional.empty();
        };
    }

    /** The screen's keys (ADR 0120): those the index has the features for (ADR 0044). */
    public Keys keys() {
        Keys.Builder keys = Keys.builder();
        if (model.filtered()) {
            keys.key(MOVE, "←→", "match");
        } else {
            keys.key(MOVE, "←→", "doc");
        }
        model.walk().ifPresent(walk -> keys.key(MOVE, "[ ]", walk == Walk.TERM_DOCS ? "term docs" : "hits"));
        boolean segments = !model.segments().isEmpty();
        keys.key(MOVE, "i", "go to doc")
                .moreIf(segments, MOVE, "< >", "segment")
                .moreIf(segments, MOVE, "P", model.pinned() != null ? "unpin segment" : "pin segment")
                .key(FIND, "/", "seek field")
                .keyIf(supports(Feature.TERM_VECTORS), SHOW, "⏎", "term vector")
                .keyIf(supports(Feature.STORED_VALUES), SHOW, "v", "view")
                .more(SHOW, "n", "number format")
                .moreIf(supports(Feature.POINTS), SHOW, "t", "point format")
                .more(SHOW, "e", model.hideEmpty() ? "show empty fields" : "hide empty fields")
                .key(SORT, "s/S", "sort")
                .keyIf(model.filtered(), DO, "b", "unfilter")
                .moreIf(supports(Feature.RECONSTRUCT), DO, "I", "indexed terms")
                .keyIf(supports(Feature.STORED_VALUES), DO, "E", "export");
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
    private static OptionalInt promptKey(DocIdPrompt prompt, KeyEvent key, int maxDoc) {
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
        prompt.error = "Enter a number from 0 to " + (maxDoc - 1) + ".";
        return OptionalInt.empty();
    }

    /** What a viewer event asks of the caller. */
    private static Optional<Request> viewerRequest(Viewer.Event event) {
        return switch (event) {
            case Viewer.Event.Fetch fetch ->
                Optional.of(new Request.StoredValue(fetch.docId(), fetch.field(), fetch.index()));
            case Viewer.Event.Copy copy -> Optional.of(new Request.Copy(copy.text()));
            case Viewer.Event.Analyze analyze ->
                Optional.of(new Request.Analyze(analyze.docId(), analyze.field(), analyze.text()));
            case Viewer.Event.GoTo _ -> Optional.of(new Request.GoTo());
            case Viewer.Event.Help _ -> Optional.of(new Request.Help());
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
        if (prompt != null) {
            renderPrompt(frame, area, prompt, model.maxDoc());
        }
        if (viewer != null) {
            viewer.render(frame, area);
        }
    }

    /** The title of the document's panel, with what the filter says: in red if it failed. */
    private Line title() {
        SegmentStart pinned = model.pinned();
        String note = model.note();
        DocFilter filter = model.filter();
        List<Span> spans = new ArrayList<>();
        spans.add(Span.raw(" Document "));
        String segment = Stream.of(pinned != null ? "segment " + pinned.name() : null, note)
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" · "));
        if (!segment.isEmpty()) {
            spans.add(Span.styled(
                    segment + " ",
                    Palette.current().heading().patch(Palette.current().accent())));
        }
        if (filter != null) {
            DocFilter.Title title = filter.title(model.docId(), model.maxDoc());
            Style style = Palette.current()
                    .heading()
                    .patch(
                            title.error()
                                    ? Palette.current().error()
                                    : Palette.current().warning());
            spans.add(Span.styled(title.text() + " ", style));
        }
        return Line.from(spans);
    }

    private Line header() {
        int docId = model.docId();
        int maxDoc = model.maxDoc();
        GetDocumentResult document = model.document();
        String error = model.error();
        TermHit hit = model.hit();
        if (maxDoc == 0) {
            return Line.from("The index has no documents.");
        }
        List<Span> spans = new ArrayList<>();
        spans.add(Span.styled("#" + docId, Palette.current().heading()));
        spans.add(Span.raw(" of 0–" + (maxDoc - 1)));
        indexOf(docId)
                .ifPresent(index ->
                        spans.add(Span.raw("   in " + TextFormat.firstChars(TextFormat.escapeControl(index), 60))));
        segmentOf(docId)
                .ifPresent(segment -> spans.add(Span.raw("   " + segment.name() + " #" + (docId - segment.docBase())
                        + " of 0–" + (segment.maxDoc() - 1))));
        if (error != null) {
            spans.add(Span.raw("   Cannot read it: " + error));
        } else if (document != null && document.deleted()) {
            spans.add(Span.raw("   "));
            spans.add(Span.styled(
                    "deleted",
                    Palette.current().heading().patch(Palette.current().error())));
        }
        if (hit != null) {
            // Dimmed while another document is shown.
            spans.add(Span.styled(
                    "   " + TextFormat.firstChars(TextFormat.escapeControl(hit.field()), 30) + ":"
                            + TextFormat.firstChars(
                                    TextFormat.bytesText(
                                            hit.term().value(), hit.term().binary()),
                                    40)
                            + "  " + (hit.index() + 1) + " of " + hit.docFreq() + "  [ ] steps",
                    model.shows(hit.docId()) ? Style.EMPTY : Palette.current().muted()));
        }
        return Line.from(spans);
    }

    private void renderFields(Frame frame, Rect area) {
        boolean focused = focus == Focus.FIELDS;
        GetDocumentResult document = model.document();
        if (document == null) {
            frame.renderWidget(panel(" Fields ", focused), area);
            return;
        }
        List<String[]> cells = new ArrayList<>();
        List<Boolean> empty = new ArrayList<>();
        List<Boolean> matched = new ArrayList<>();
        for (int i : model.rows()) {
            DocumentField field = document.fields().get(i);
            empty.add(isEmpty(field));
            matched.add(model.matchesIn(field.name()).isPresent());
            cells.add(new String[] {
                model.fieldNumber(field).isPresent()
                        ? Integer.toString(model.fieldNumber(field).getAsInt())
                        : "-",
                TextFormat.escapeControl(field.name()),
                flags(model.field(field.name()).orElse(null), field),
                field.norm().isPresent() ? Long.toString(field.norm().getAsLong()) : "-",
                valueSummary(field, model.numbers())
            });
        }
        String[] titles = {"#", "Field", FLAGS_LABEL, "Norm", "Value"};
        int[] widths = columnWidths(titles, cells);
        Row header = Row.from(
                        model.sort().column() == 0
                                ? right(Panels.sortedTitle(titles[0], model.descending()), widths[0])
                                : right(titles[0], widths[0]),
                        model.sort().column() == 1
                                ? Cell.from(Panels.sortedTitle(titles[1], model.descending()))
                                : Cell.from(titles[1]),
                        Cell.from(FLAGS_LABEL),
                        right("Norm", widths[3]),
                        Cell.from("Value"))
                .style(Palette.current().heading());
        List<Row> tableRows = new ArrayList<>();
        for (int i = 0; i < cells.size(); i++) {
            String[] cellRow = cells.get(i);
            Cell name = matched.get(i).booleanValue()
                    ? Cell.from(
                            Line.from(Span.styled(cellRow[1], Palette.current().match())))
                    : Cell.from(cellRow[1]);
            Row tableRow = Row.from(
                    right(cellRow[0], widths[0]),
                    name,
                    Cell.from(cellRow[2]),
                    right(cellRow[3], widths[3]),
                    Cell.from(cellRow[4]));
            tableRows.add(
                    empty.get(i).booleanValue()
                            ? tableRow.style(Palette.current().muted())
                            : tableRow);
        }
        String title = fieldsTitle();
        if (model.row() >= 0) {
            table.select(model.row());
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
            int width = titles[column].length() + (column < 2 ? SORT_MARKER_WIDTH : 0);
            for (String[] cellRow : cells) {
                width = Math.max(width, cellRow[column].codePointCount(0, cellRow[column].length()));
            }
            widths[column] = width;
        }
        return widths;
    }

    /** How many fields there are, how many are shown, and the seek. */
    private String fieldsTitle() {
        int shown = model.rows().size();
        int total = Objects.requireNonNull(model.document()).fields().size();
        String count =
                (shown == total ? Integer.toString(total) : shown + " of " + total + ", e shows all") + matchesTitle();
        if (seek == null) {
            return FIELDS_TITLE + count + ", / seeks) ";
        }
        String typed = FIELDS_TITLE + count + ") /" + TextFormat.escapeControl(seek.before()) + "▏"
                + TextFormat.escapeControl(seek.after());
        if (!seek.text().isEmpty() && seekMatch().isEmpty()) {
            return typed + " no match ";
        }
        return typed + " ";
    }

    private void renderDetails(Frame frame, Rect area) {
        boolean focused = focus == Focus.DETAILS;
        Optional<DocumentField> selected = selectedField();
        if (selected.isEmpty()) {
            frame.renderWidget(panel(" Details ", focused), area);
            return;
        }
        DocumentField field = selected.get();
        String title = " " + TextFormat.firstChars(TextFormat.escapeControl(field.name()), 40) + " ";
        Optional<TermHit> fieldHit =
                model.shownHit().filter(shown -> shown.field().equals(field.name()));
        List<Line> lines = detailLines(
                model.field(field.name()).orElse(null),
                field,
                fieldHit.orElse(null),
                matchesLine(field.name()).orElse(null),
                model.matchesIn(field.name()).orElse(null),
                model.positions(),
                model.termVector(field.name()),
                model.reconstruction(field.name()),
                model.numbers(),
                pointFormats,
                model.features(),
                model.createdVersionMajorOf(model.docId()));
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
    private String matchesTitle() {
        Optional<DocumentsModel.Matches> shown = model.shownMatches();
        if (shown.isEmpty()) {
            return "";
        }
        if (shown.get().error() != null) {
            return ", cannot find the matches";
        }
        Map<String, FieldMatches> found = shown.get().fields();
        if (found == null) {
            return ", finding matches…";
        }
        long fields = found.values().stream()
                .filter(field -> !field.values().isEmpty())
                .count();
        return ", matches in " + fields;
    }

    /**
     * The details' line about the matches of the search hit in {@code field}: how many there are,
     * where their offsets came from, or why they could not be found; empty if the field has none.
     */
    private Optional<String> matchesLine(String field) {
        Optional<DocumentsModel.Matches> shown = model.shownMatches();
        String error = shown.map(DocumentsModel.Matches::error).orElse(null);
        if (error != null) {
            return Optional.of("cannot find them: " + error);
        }
        return model.matchesIn(field).map(found -> {
            int count =
                    found.values().stream().mapToInt(ValueHighlight::matchCount).sum();
            return count + " in " + TextFormat.count(found.values().size(), "value") + ", offsets from "
                    + Search.offsetSourceText(found.offsetSource()) + ", v views them"
                    + (found.truncated()
                            ? " (cut at " + TextFormat.size(HighlightOptions.MAX_DOCUMENT_CHARS) + ")"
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

    /** What each letter of {@link #FLAGS} stands for. */
    private static final List<String> FLAG_WORDS =
            List.of("indexed", "norm", "payloads", "stored", "term vector", "doc values", "points", "KNN vector");

    /** The flags that {@link #flags} set, in words: {@code IN-S----} is {@code indexed, norm, stored}. */
    static String flagWords(String flags) {
        List<String> words = new ArrayList<>();
        for (int i = 0; i < flags.length(); i++) {
            if (flags.charAt(i) == FLAGS.charAt(i)) {
                words.add(FLAG_WORDS.get(i));
            }
        }
        return words.isEmpty() ? "none" : String.join(", ", words);
    }

    /** One line for the value column: the first stored value, or else the doc values, or else the vector. */
    private static String valueSummary(DocumentField field, NumberFormat numbers) {
        if (!field.stored().isEmpty()) {
            String text = TextFormat.escapeControl(
                    TextFormat.firstChars(storedText(field.stored().getFirst()), SUMMARY_CHARS));
            int count = field.stored().size();
            return count == 1 ? text : text + " (+" + (count - 1) + " more)";
        }
        Optional<DocValues> docValues = field.docValues();
        if (docValues.isPresent()) {
            return "dv: "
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

    private static Line labelled(String label, String text) {
        return Line.from(label(label), Span.raw(text));
    }

    /**
     * Everything about the selected field: how it is indexed, then what the document has in it, as
     * far as the index has the {@code features} to read it (ADR 0044).
     */
    // Separate options of the call (ADR 0088)
    @SuppressWarnings("java:S107")
    private static List<Line> detailLines(
            @Nullable IndexField schema,
            DocumentField field,
            @Nullable TermHit hit,
            @Nullable String matchesLine,
            @Nullable FieldMatches matches,
            @Nullable Positions positions,
            @Nullable TermVector termVector,
            @Nullable Reconstruction reconstruction,
            NumberFormat numbers,
            PointFormats pointFormats,
            Set<Feature> features,
            int createdVersionMajor) {
        List<Line> lines = new ArrayList<>();
        String flags = flags(schema, field);
        lines.add(labelled(FLAGS_LABEL, flags + "  " + flagWords(flags)));
        if (schema != null) {
            lines.addAll(schemaLines(schema));
        }
        lines.add(labelled(
                "Norm", field.norm().isPresent() ? normText(field.norm().getAsLong(), createdVersionMajor) : "-"));
        if (matchesLine != null) {
            lines.add(labelled("Matches", matchesLine));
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
            lines.addAll(reconstructionLines(reconstruction, schema, pointFormats));
        }
        return lines;
    }

    /** How the field is indexed, and what else it has. */
    private static List<Line> schemaLines(IndexField index) {
        List<Line> lines = new ArrayList<>();
        List<String> indexed = new ArrayList<>();
        indexed.add(
                index.indexOptions() == IndexOptions.NONE ? "not indexed" : IndexFormat.postings(index.indexOptions()));
        if (index.hasPayloads()) {
            indexed.add("payloads");
        }
        lines.add(labelled("Indexed", String.join(", ", indexed)));
        List<String> other = new ArrayList<>();
        if (index.hasNorms()) {
            other.add("norms");
        }
        if (index.hasTermVectors()) {
            other.add("term vectors");
        }
        if (index.docValuesType() != DocValuesType.NONE) {
            other.add(IndexFormat.docValues(index.docValuesType()) + " doc values");
        }
        if (index.pointDimensionCount() > 0) {
            other.add("points " + index.pointDimensionCount() + "×" + index.pointNumBytes() + "B");
        }
        if (index.vectorDimension() > 0) {
            other.add("vectors " + index.vectorDimension() + "d"
                    + index.vectorEncoding()
                            .map(e -> " " + IndexFormat.vectorEncoding(e))
                            .orElse("")
                    + index.vectorSimilarity()
                            .map(s -> " " + IndexFormat.vectorSimilarity(s))
                            .orElse(""));
        }
        if (!other.isEmpty()) {
            lines.add(labelled("Field has", String.join(", ", other)));
        }
        return lines;
    }

    private static List<Line> storedLines(DocumentField field, @Nullable FieldMatches matches) {
        if (field.stored().isEmpty()) {
            return List.of(labelled("Stored", "-"));
        }
        List<Line> lines = new ArrayList<>();
        lines.add(labelled("Stored", TextFormat.count(field.stored().size(), "value")));
        for (int v = 0; v < field.stored().size(); v++) {
            lines.addAll(storedValueLines(field.stored().get(v), v, matches));
        }
        return lines;
    }

    /**
     * Multi-line text keeps its lines, indented under the first; a long value shows its beginning,
     * and the viewer the rest.
     */
    private static List<Line> storedValueLines(StoredValue value, int v, @Nullable FieldMatches matches) {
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
                    " ".repeat(10) + "cut at " + Viewer.cutSize() + " of "
                            + TextFormat.size(value.fullLength().getAsLong()) + ", v views it whole",
                    dim));
        } else if (more) {
            lines.add(Line.styled(" ".repeat(10) + "… v views it whole", dim));
        }
        return lines;
    }

    private static List<Line> docValuesLines(DocumentField field, NumberFormat numbers) {
        Optional<DocValues> docValues = field.docValues();
        if (docValues.isEmpty()) {
            return List.of(labelled("Doc values", "-"));
        }
        List<Line> lines = new ArrayList<>();
        DocValues values = docValues.get();
        String heading = IndexFormat.docValues(values.type());
        if (!values.numbers().isEmpty()) {
            heading += AS + numbers.label() + " (n)";
        }
        lines.add(labelled("Doc values", heading));
        for (String text : docValueTexts(values, numbers)) {
            lines.add(Line.from("  " + text));
        }
        return lines;
    }

    /** The field's vector, for a field with vectors. */
    private static List<Line> vectorSection(@Nullable IndexField schema, DocumentField field) {
        if (field.vector().isEmpty() && (schema == null || schema.vectorDimension() <= 0)) {
            return List.of();
        }
        List<Line> lines = new ArrayList<>();
        lines.add(Line.empty());
        Optional<KnnVector> knnVector = field.vector();
        if (knnVector.isEmpty()) {
            lines.add(labelled("Vector", "-"));
            return lines;
        }
        KnnVector vector = knnVector.get();
        lines.add(labelled(
                "Vector",
                vector.dimension() + "d " + IndexFormat.vectorEncoding(vector.encoding()) + ", length "
                        + String.format(Locale.ROOT, "%.6g", vectorLength(vector))
                        + ", N finds the nearest, T its graph node"));
        lines.addAll(vectorLines(vector));
        return lines;
    }

    private static List<Line> termVectorLines(
            DocumentField field, @Nullable TermVector termVector, Set<Feature> features) {
        if (!field.hasTermVector()) {
            return List.of(labelled(TERM_VECTOR, "-"));
        }
        List<Line> lines = new ArrayList<>();
        switch (termVector) {
            case null ->
                lines.add(labelled(TERM_VECTOR, features.contains(Feature.TERM_VECTORS) ? "⏎ loads it" : "not read"));
            case TermVector.Failed failed -> lines.add(labelled(TERM_VECTOR, "cannot read it: " + failed.error()));
            case TermVector.Loaded loaded -> {
                lines.add(labelled(TERM_VECTOR, TextFormat.count(loaded.terms().size(), "term")));
                lines.addAll(termLines(loaded.terms(), true));
            }
        }
        return lines;
    }

    /**
     * The terms and points the field was indexed with, once rebuilt: the terms in position order if
     * they have positions, then term by term; the points one per line, decoded.
     */
    private static List<Line> reconstructionLines(
            @Nullable Reconstruction reconstruction, IndexField field, PointFormats pointFormats) {
        boolean terms = field.indexOptions() != IndexOptions.NONE;
        boolean points = field.pointDimensionCount() > 0;
        if (reconstruction == null) {
            String what = "the terms";
            if (points) {
                what = terms ? "the terms and points" : "the points";
            }
            return List.of(labelled("Rebuilt", "I rebuilds " + what + " it was indexed with"));
        }
        List<Line> lines = new ArrayList<>();
        PointFormat format = pointFormats.of(field);
        String summary = reconstruction.summary(terms, points);
        boolean onlyPoints = points && !terms && reconstruction instanceof Reconstruction.Done;
        lines.add(labelled("Rebuilt", onlyPoints ? summary + AS + format.label() + " (t)" : summary));
        if (reconstruction instanceof Reconstruction.Done done) {
            lines.addAll(rebuiltLines(done, terms, points, format));
        }
        return lines;
    }

    /** The terms and the points that a rebuild found. */
    private static List<Line> rebuiltLines(
            Reconstruction.Done done, boolean terms, boolean points, PointFormat format) {
        List<Line> lines = new ArrayList<>();
        if (terms) {
            Optional<String> tokens = Reconstruction.tokenLine(done.field().terms());
            if (tokens.isPresent()) {
                lines.add(Line.from("  " + tokens.get()));
                lines.add(Line.empty());
            }
            lines.addAll(termLines(done.field().terms(), Reconstruction.hasFreqs(done.field())));
        }
        if (points) {
            if (terms) {
                lines.add(Line.empty());
                lines.add(labelled(
                        "Points",
                        TextFormat.count(done.field().points().size(), "point") + AS + format.label() + " (t)"));
            }
            for (PointValue point : done.field().points()) {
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
    private static List<Line> hitLines(TermHit hit, @Nullable Positions positions) {
        List<Span> heading = new ArrayList<>();
        heading.add(label("Term"));
        heading.add(Span.raw(TextFormat.bytesText(hit.term().value(), hit.term().binary())));
        if (hit.freq() != null) {
            heading.add(Span.styled(" ×" + hit.freq(), Palette.current().muted()));
        }
        heading.add(Span.raw(", doc " + (hit.index() + 1) + " of " + hit.docFreq() + " ([ ])"));
        List<Line> lines = new ArrayList<>();
        lines.add(Line.from(heading));
        switch (positions) {
            // Fetched right after the document, so this shows only for a moment.
            case null -> {}
            case Positions.Failed failed -> lines.add(Line.from("  cannot read the positions: " + failed.error()));
            case Positions.Loaded loaded
            when loaded.positions().isEmpty() -> lines.add(Line.from("  no positions indexed"));
            case Positions.Loaded loaded ->
                lines.add(Line.from("  "
                        + loaded.positions().stream()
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

    /** The first major Lucene version whose similarities encode the field length itself. */
    static final int LENGTH_NORMS_SINCE = DocumentsModel.LENGTH_NORMS_SINCE;

    /**
     * The norm, and the field length it stands for if Lucene's similarities wrote it in an index
     * that Lucene {@code createdVersionMajor} created. Before 7, norms include the index-time boost.
     */
    static String normText(long norm, int createdVersionMajor) {
        String boost = createdVersionMajor < LENGTH_NORMS_SINCE ? " at boost 1" : "";
        return normLength(norm, createdVersionMajor)
                .map(length -> length.low() == length.high()
                        ? norm + " → length " + length.low() + boost
                        : norm + " → length " + length.low() + "–" + length.high() + boost)
                .orElse(Long.toString(norm));
    }

    /** The field lengths a norm stands for, from {@code low} to {@code high}. */
    record NormLength(long low, long high) {}

    /**
     * The field lengths a norm stands for if Lucene's similarities wrote it. From Lucene 7 they all
     * encode the number of terms with {@code SmallFloat.intToByte4}, which is exact below 40 and a
     * range above. Before 7, the default and BM25 similarities stored {@code
     * floatToByte315(boost / √length)}; the lengths are those at boost 1. Empty for a norm that is not
     * a byte, which some other similarity wrote, and before 7 for one that no length gives at boost 1.
     */
    static Optional<NormLength> normLength(long norm, int createdVersionMajor) {
        if (norm < Byte.MIN_VALUE || norm > Byte.MAX_VALUE) {
            return Optional.empty();
        }
        int b = (int) norm & 0xff;
        if (createdVersionMajor < LENGTH_NORMS_SINCE) {
            return byte315Length(b);
        }
        long low = byte4ToInt(b);
        long high = b < 0xff ? byte4ToInt(b + 1) - 1 : low;
        return Optional.of(new NormLength(low, high));
    }

    /**
     * The lengths L with {@code floatToByte315(1 / √L) == b}: those with {@code byte315ToFloat(b) ≤ 1 /
     * √L < byte315ToFloat(b + 1)}, adjusted at the edges by encoding them. Byte 255 is length 0, whose
     * norm is infinite.
     */
    private static Optional<NormLength> byte315Length(int b) {
        if (b == 0xff) {
            return Optional.of(new NormLength(0, 0));
        }
        if (b == 0) {
            return Optional.empty();
        }
        double low = 1 / Math.pow(byte315ToFloat(b + 1), 2);
        double high = 1 / Math.pow(byte315ToFloat(b), 2);
        long from = Math.max((long) Math.floor(low), 1);
        long to = Math.min((long) Math.ceil(high), Integer.MAX_VALUE);
        while (from <= to && lengthNorm(from) != b) {
            from++;
        }
        while (to >= from && lengthNorm(to) != b) {
            to--;
        }
        return from <= to ? Optional.of(new NormLength(from, to)) : Optional.empty();
    }

    /** The norm byte that Lucene's {@code DefaultSimilarity} before 7 stored for {@code length} terms. */
    private static int lengthNorm(long length) {
        return floatToByte315((float) (1.0 / Math.sqrt((double) length)));
    }

    /** {@code SmallFloat.byte315ToFloat}: 3 mantissa bits, 5 exponent bits, zero exponent at 15. */
    private static float byte315ToFloat(int b) {
        if (b == 0) {
            return 0f;
        }
        int bits = (b & 0xff) << (24 - 3);
        bits += (63 - 15) << 24;
        return Float.intBitsToFloat(bits);
    }

    /** {@code SmallFloat.floatToByte315}, as an unsigned byte; it rounds down. */
    private static int floatToByte315(float f) {
        int bits = Float.floatToRawIntBits(f);
        int smallfloat = bits >> (24 - 3);
        if (smallfloat <= ((63 - 15) << 3)) {
            return bits <= 0 ? 0 : 1;
        }
        if (smallfloat >= ((63 - 15) << 3) + 0x100) {
            return 0xff;
        }
        return smallfloat - ((63 - 15) << 3);
    }

    /**
     * {@code SmallFloat.byte4ToInt}: values below 24 stand for themselves, the others are a 4-bit
     * float ({@code int4ToLong}) on top of 24.
     */
    private static long byte4ToInt(int b) {
        int numFreeValues = 24;
        if (b < numFreeValues) {
            return b;
        }
        long int4 = (long) b - numFreeValues;
        long bits = int4 & 0x07;
        long exponent = int4 >>> 3;
        long decoded = exponent == 0 ? bits : (bits | 0x08) << (exponent - 1);
        return numFreeValues + decoded;
    }

    private static void renderPrompt(Frame frame, Rect area, DocIdPrompt prompt, int maxDoc) {
        int width = Math.min(area.width(), 48);
        int height = 4;
        Rect popup = new Rect(
                area.x() + (area.width() - width) / 2,
                area.y() + Math.max(area.height() - height, 0) / 2,
                width,
                Math.min(height, area.height()));
        String message =
                prompt.error != null ? prompt.error : "0 to " + (maxDoc - 1) + "; Enter goes there, Esc cancels.";
        Panels.clear(frame, popup);
        frame.renderWidget(
                Paragraph.builder()
                        .text(Text.from(
                                Line.from(prompt.input.before() + "▏" + prompt.input.after()),
                                Line.styled(message, Palette.current().muted())))
                        .block(Panels.box(" Go to document "))
                        .build(),
                popup);
    }
}
