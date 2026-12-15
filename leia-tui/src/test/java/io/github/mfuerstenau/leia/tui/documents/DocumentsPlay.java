package io.github.mfuerstenau.leia.tui.documents;

import dev.tamboui.tui.event.KeyEvent;
import io.github.mfuerstenau.leia.client.documents.DocFilter.FilterStep;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.IndexStart;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.Locate;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.MatchQuery;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.MatchesStart;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.Request;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.SegmentStart;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.Walk;
import io.github.mfuerstenau.leia.client.documents.DocumentsViews;
import io.github.mfuerstenau.leia.client.documents.NumberFormat;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.terms.TermHit;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsJump;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsSeek;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsValueOpen;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.DocumentField;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentResult;
import io.github.mfuerstenau.leia.protocol.document.GetReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.document.TermPosition;
import io.github.mfuerstenau.leia.protocol.document.TermVectorTerm;
import io.github.mfuerstenau.leia.protocol.filter.FilterMatch;
import io.github.mfuerstenau.leia.protocol.filter.GetFilterResult;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.filter.StepFilterParams;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.search.GetHighlightResult;
import io.github.mfuerstenau.leia.protocol.search.MatchSpan;
import io.github.mfuerstenau.leia.tui.points.PointFormats;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.widgets.GoMenu;
import io.github.mfuerstenau.leia.tui.widgets.Jump;
import io.github.mfuerstenau.leia.tui.widgets.Keys;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The documents screen over a {@link DocumentsModel} on the test's thread, as its session drives it
 * (ADR 0140, ADR 0142): a key's operation goes to the model as {@code DocumentsSession} hands it on,
 * and the model's view goes to the screen after every step. What the session would send the server
 * comes back as the model's {@link Request}, and what leaves the screen as the screen's {@link
 * Documents.Input}. The session's own work, its calls and jobs, is {@code
 * DocumentsSessionTest}'s.
 */
final class DocumentsPlay {

    final DocumentsModel model;
    final Documents documents;
    private final Words words;

    /** The format of each point field, which a reopened screen keeps. */
    private PointFormats formats = new PointFormats();

    private long version = 1;
    private long shown;
    private @Nullable DocumentsSeek seek;
    private @Nullable DocumentsValueOpen valueToOpen;
    private long nextValue = 1;

    /** What the screen asked for when it was shown last, such as the viewer's fetch of a cut value. */
    private Optional<Documents.Input> opened = Optional.empty();

    DocumentsPlay(List<IndexField> fields, int maxDoc) {
        this(Words.english(), fields, maxDoc);
    }

    /** The screen in the language of {@code words}. */
    DocumentsPlay(Words words, List<IndexField> fields, int maxDoc) {
        this(words, new DocumentsModel(fields, maxDoc), new PointFormats());
    }

    private DocumentsPlay(Words words, DocumentsModel model, PointFormats formats) {
        this.words = words;
        this.model = model;
        this.formats = formats;
        this.documents = new Documents(words, model.features()).withPointFormats(formats);
        refresh();
    }

    /** Hands the screen the model's view, as a session's answer or notification does. */
    void refresh() {
        opened = documents.show(
                DocumentsViews.of(model, 1, version++, new DocumentsViews.Extras(shown, false, seek, valueToOpen)));
    }

    DocumentsPlay withIndexes(List<IndexStart> indexes) {
        model.withIndexes(indexes);
        refresh();
        return this;
    }

    DocumentsPlay withSegments(List<SegmentStart> segments) {
        model.withSegments(segments);
        refresh();
        return this;
    }

    DocumentsPlay withFeatures(Set<Feature> features) {
        model.withFeatures(features);
        documents.withFeatures(features);
        refresh();
        return this;
    }

    DocumentsPlay withPointFormats(PointFormats formats) {
        this.formats = formats;
        documents.withPointFormats(formats);
        return this;
    }

    /** The screen for the reopened index, with a screen of its own that shares the point formats. */
    DocumentsPlay reopened(List<IndexField> fields, int maxDoc, List<SegmentStart> segments) {
        return new DocumentsPlay(words, model.reopened(fields, maxDoc, segments), formats);
    }

    /** What a key asks for: an operation's as the model's request, the rest as the screen's input. */
    Optional<Object> handleKey(KeyEvent key) {
        return documents.handleKey(key).flatMap(this::perform);
    }

    /** Where {@code jump} goes, as the model's request, or the screen's input if it goes nowhere. */
    Optional<Object> jump(Jump jump) {
        Optional<Object> request = documents.jump(jump).flatMap(this::perform);
        refresh();
        return request;
    }

    private Optional<Object> perform(Documents.Input input) {
        Optional<?> request = switch (input) {
            case Documents.Input.Consumed _ -> Optional.empty();
            case Documents.Input.ShowDocument show -> operation(() -> model.goTo(show.docId()));
            case Documents.Input.Step step -> operation(() -> step.forward() ? model.next() : model.previous());
            case Documents.Input.StepSegment step -> operation(() -> model.jumpSegment(step.forward()));
            case Documents.Input.Pin pin ->
                operation(() -> {
                    model.setPinned(pin.pinned());
                    return Optional.empty();
                });
            case Documents.Input.SelectRow select ->
                operation(() -> {
                    int rows = model.rows().size();
                    if (rows > 0) {
                        model.selectRow(Math.clamp(select.row(), 0, rows - 1));
                    }
                    return Optional.empty();
                });
            case Documents.Input.Seek sought -> {
                Optional<Request> none = operation(Optional::empty);
                OptionalInt row = model.seekRow(sought.text());
                row.ifPresent(model::selectRow);
                seek = new DocumentsSeek(sought.text(), row);
                yield none;
            }
            case Documents.Input.Arrange arrange ->
                operation(() -> {
                    model.arrange(
                            switch (arrange.sort()) {
                                case NUMBER -> DocumentsModel.SortKey.NUMBER;
                                case NAME -> DocumentsModel.SortKey.NAME;
                                case FLAGS -> DocumentsModel.SortKey.FLAGS;
                                case NORM -> DocumentsModel.SortKey.NORM;
                                case VALUE -> DocumentsModel.SortKey.VALUE;
                            },
                            arrange.descending(),
                            arrange.hideEmpty(),
                            NumberFormat.of(arrange.numbers()));
                    return Optional.empty();
                });
            case Documents.Input.OpenRow _ -> operation(model::termVectorRequest);
            case Documents.Input.Rebuild _ -> operation(model::reconstruct);
            case Documents.Input.ClearFilter _ -> operation(model::clearFilter);
            case Documents.Input.Jump jump -> Optional.of(request(jump.jump()));
            case Documents.Input.Analyze analyze ->
                Optional.of(new Request.Analyze(analyze.docId(), analyze.field(), analyze.text()));
            case Documents.Input.Walk _,
                    Documents.Input.Export _,
                    Documents.Input.FetchValue _,
                    Documents.Input.Copy _,
                    Documents.Input.GoTo _,
                    Documents.Input.Help _,
                    Documents.Input.Unsupported _ -> Optional.of(input);
        };
        refresh();
        return request.map(Object.class::cast);
    }

    /** An operation of the session: the notes and the field seek of the one before end. */
    private Optional<Request> operation(java.util.function.Supplier<Optional<Request>> operation) {
        model.clearNotes();
        seek = null;
        return operation.get();
    }

    /** The request of the screen's model that a jump of the view stands for. */
    private static Request request(DocumentsJump jump) {
        return switch (jump.kind()) {
            case TERMS ->
                jump.row().orElseThrow() == TermsRowKind.GRAPH
                        ? new Request.BrowseGraph(
                                jump.field().orElseThrow(), jump.docId().orElseThrow())
                        : new Request.BrowseTerms(
                                jump.field().orElseThrow(),
                                jump.term().orElse(null),
                                jump.row().orElseThrow() == TermsRowKind.POINTS);
            case SEARCH ->
                new Request.SearchDocValues(
                        jump.field().orElseThrow(), jump.number().orElseThrow(), jump.hex(), jump.values());
            case ANALYSIS ->
                new Request.Analyze(
                        jump.docId().orElseThrow(),
                        jump.field().orElseThrow(),
                        jump.text().orElseThrow());
            case COMMIT ->
                new Request.ShowCommit(
                        jump.index().orElseThrow(), jump.segment().orElseThrow());
            case SIMILAR -> new Request.MoreLikeThis(jump.docId().orElseThrow());
            case NEAREST ->
                new Request.SearchKnn(jump.field().orElseThrow(), jump.docId().orElseThrow());
            case EXPLAIN -> new Request.ExplainForSearch(jump.docId().orElseThrow());
        };
    }

    // What the session does with the model, each followed by the view.

    Optional<Request> initialRequest() {
        return model.initialRequest();
    }

    void want(int docId) {
        model.want(docId);
    }

    boolean loaded(GetDocumentResult document) {
        boolean loaded = model.loaded(document);
        if (loaded) {
            shown++;
            valueToOpen = null;
        }
        refresh();
        return loaded;
    }

    void failed(int docId, String error) {
        if (model.failed(docId, Messages.verbatim(error))) {
            shown++;
            valueToOpen = null;
        }
        refresh();
    }

    void showHit(TermHit hit) {
        model.showHit(hit);
        refresh();
    }

    void showPoint(String field) {
        model.showPoint(field);
        refresh();
    }

    void showSearchHit(int docId, @Nullable MatchQuery query) {
        model.showSearchHit(docId, query);
        refresh();
    }

    Request showSegment(SegmentStart segment) {
        Request request = model.showSegment(segment);
        refresh();
        return request;
    }

    Optional<SegmentStart> segmentOf(int docId) {
        return model.segmentOf(docId);
    }

    Optional<SegmentStart> segment(int index, String name) {
        return model.segment(index, name);
    }

    Optional<MatchesStart> matchesFor(int docId, List<Long> cancel) {
        return model.matchesFor(docId, cancel);
    }

    OptionalLong matchesStarted(long matchesId, long jobId) {
        OptionalLong cancel = model.matchesStarted(matchesId, jobId);
        refresh();
        return cancel;
    }

    Optional<long[]> matchesJob() {
        return model.matchesJob();
    }

    void matchesProgress(long matchesId, GetHighlightResult result) {
        model.matchesProgress(matchesId, result);
        refresh();
    }

    /** As the session's {@code viewDocumentsMatches}: the document to fetch, or the viewer's fetch of the value. */
    Optional<Object> viewMatches(int docId, String field, int index, List<MatchSpan> spans, int matchCount) {
        Optional<Request> load = model.viewMatches(docId, field, index, spans, matchCount);
        refresh();
        return load.isPresent() ? Optional.of(load.get()) : openPendingView();
    }

    /** Hands the screen the value that {@link #viewMatches} asked for, once its document is shown: the viewer's fetch. */
    Optional<Object> openPendingView() {
        model.takePendingView()
                .ifPresent(pending -> valueToOpen = new DocumentsValueOpen(
                        nextValue++,
                        pending.docId(),
                        pending.field(),
                        pending.index(),
                        pending.spans(),
                        pending.matchCount()));
        refresh();
        return opened.flatMap(this::perform);
    }

    /** What the screen asked for when the model's view was handed to it last, such as a row to select. */
    Optional<Documents.Input> opened() {
        return opened;
    }

    Optional<Walk> walk() {
        return model.walk();
    }

    Request.StartFilter startFilter(String label, StartFilterParams params, int startDoc) {
        model.clearNotes();
        Request.StartFilter start = model.startFilter(label, params, startDoc);
        refresh();
        return start;
    }

    boolean filtered() {
        return model.filterSerial().isPresent();
    }

    OptionalLong filterJob() {
        return model.filterJob();
    }

    Optional<Locate> filterToLocate(int docId) {
        return model.filterToLocate(docId);
    }

    boolean filterStarted(long serial, long jobId) {
        boolean wanted = model.filterStarted(serial, jobId);
        refresh();
        return wanted;
    }

    Optional<Request> filterProgress(long serial, GetFilterResult result) {
        Optional<Request> next = model.filterProgress(serial, result);
        refresh();
        return next;
    }

    Optional<Request.StartFilter> filterToRebuild() {
        return model.filterToRebuild();
    }

    void filterFailed(long serial, String error) {
        model.filterFailed(serial, Messages.verbatim(error));
        refresh();
    }

    Optional<Request> filterStepped(
            long serial, StepFilterParams params, FilterStep step, @Nullable FilterMatch found) {
        Optional<Request> next = model.filterStepped(serial, params, step, found);
        refresh();
        return next;
    }

    Optional<Request> queuedStep() {
        Optional<Request> next = model.queuedStep();
        refresh();
        return next;
    }

    Optional<Request> clearFilter() {
        Optional<Request> clear = model.clearFilter();
        refresh();
        return clear;
    }

    Optional<Request> positionsRequest() {
        return model.positionsRequest();
    }

    void positionsLoaded(int docId, String field, BytesValue term, List<TermPosition> positions) {
        model.positionsLoaded(docId, field, term, positions);
        refresh();
    }

    void positionsFailed(int docId, String field, BytesValue term, String error) {
        model.positionsFailed(docId, field, term, Messages.verbatim(error));
        refresh();
    }

    void termVectorLoaded(int docId, String field, List<TermVectorTerm> terms) {
        model.termVectorLoaded(docId, field, terms);
        refresh();
    }

    void termVectorFailed(int docId, String field, String error) {
        model.termVectorFailed(docId, field, Messages.verbatim(error));
        refresh();
    }

    OptionalLong reconstructJob() {
        return model.reconstructJob();
    }

    boolean rebuilding() {
        return model.rebuilding();
    }

    OptionalLong stopRebuild() {
        OptionalLong job = model.stopRebuild();
        refresh();
        return job;
    }

    boolean reconstructStarted(int docId, String field, long jobId) {
        boolean wanted = model.reconstructStarted(docId, field, jobId);
        refresh();
        return wanted;
    }

    void reconstructStartFailed(int docId, String field, String error) {
        model.reconstructStartFailed(docId, field, Messages.verbatim(error));
        refresh();
    }

    void reconstructProgress(long jobId, GetReconstructResult result) {
        model.reconstructProgress(jobId, result);
        refresh();
    }

    void reconstructFailed(long jobId, String error) {
        model.reconstructFailed(jobId, Messages.verbatim(error));
        refresh();
    }

    // What the screen keeps itself.

    void storedValueLoaded(int docId, String field, int index, StoredValue value) {
        documents.storedValueLoaded(docId, field, index, value);
    }

    Optional<DocumentField> selectedField() {
        return documents.selectedField();
    }

    Optional<Viewer> viewer() {
        return documents.viewer();
    }

    boolean prompting() {
        return documents.prompting();
    }

    boolean seeking() {
        return documents.seeking();
    }

    /** The footer's keys: the viewer's while it is open, as the app shows them. */
    Keys keys() {
        return documents.viewer().map(Viewer::keys).orElseGet(documents::keys);
    }

    List<GoMenu.Target> jumps() {
        return documents.jumps();
    }
}
