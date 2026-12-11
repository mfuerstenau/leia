package io.github.mfuerstenau.leia.tui.search;

import dev.tamboui.layout.Rect;
import dev.tamboui.terminal.Frame;
import dev.tamboui.tui.event.KeyEvent;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import io.github.mfuerstenau.leia.client.query.LikeSettings;
import io.github.mfuerstenau.leia.client.query.ParserSettings;
import io.github.mfuerstenau.leia.client.query.ScoringSettings;
import io.github.mfuerstenau.leia.client.search.SearchModel;
import io.github.mfuerstenau.leia.client.search.SearchModel.Highlights;
import io.github.mfuerstenau.leia.client.search.SearchModel.Mode;
import io.github.mfuerstenau.leia.client.search.SearchModel.Request;
import io.github.mfuerstenau.leia.client.search.SearchViews;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.GetReconstructResult;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnRecallResult;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.search.GetExplainResult;
import io.github.mfuerstenau.leia.protocol.search.GetHighlightResult;
import io.github.mfuerstenau.leia.protocol.search.GetQueryTermsResult;
import io.github.mfuerstenau.leia.protocol.search.GetSearchResult;
import io.github.mfuerstenau.leia.protocol.search.GetStoredScanResult;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsResult;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.widgets.GoMenu;
import io.github.mfuerstenau.leia.tui.widgets.Jump;
import io.github.mfuerstenau.leia.tui.widgets.Keys;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The search screen over a {@link SearchModel} on the test's thread, as its session drives it (ADR
 * 0140, ADR 0143): a key's operation goes to the model as {@code SearchSession} hands it on, and the
 * model's view goes to the screen after every step. What the session would send the server, or hand
 * to the documents screen, comes back as the model's {@link Request}, so that a test reads as it did
 * when the screen held the model. The session's own work, its calls, polls and hand-offs, is {@code
 * SearchSessionTest}'s.
 */
final class SearchPlay {

    private SearchModel model;
    private final Search screen;
    private long version;
    private Search.@Nullable Input jumped;

    SearchPlay(List<IndexField> fields, int maxDoc) {
        this(Words.english(), fields, maxDoc);
    }

    /** The screen in the language of {@code words}. */
    SearchPlay(Words words, List<IndexField> fields, int maxDoc) {
        this.model = new SearchModel(fields, maxDoc);
        this.screen = new Search(words, Feature.all());
        refresh();
    }

    /** Offers only the modes and keys that {@code features} allow. */
    SearchPlay withFeatures(Set<Feature> features) {
        model.withFeatures(features);
        screen.withFeatures(features);
        refresh();
        return this;
    }

    /** The screen for the reopened index, as the session takes it. */
    SearchPlay reopened(List<IndexField> fields, int maxDoc, boolean sameFields) {
        model = model.reopened(fields, maxDoc, sameFields);
        refresh();
        return this;
    }

    /** Shows the model's state as the session's next view. */
    private void refresh() {
        screen.show(SearchViews.of(model, 1, ++version, Search.WINDOW, null));
    }

    private <T> T refreshed(T result) {
        refresh();
        return result;
    }

    /** A key: what the session would do with its operation, or the screen's own answer. */
    Optional<Request> handleKey(KeyEvent key) {
        Optional<Search.Input> input = screen.handleKey(key);
        Optional<Request> request = switch (input.orElse(null)) {
            case null -> Optional.empty();
            case Search.Input.Consumed _ -> Optional.empty();
            case Search.Input.Unsupported unsupported -> Optional.of(new Request.Unsupported(unsupported.what()));
            case Search.Input.ShowDocument show -> Optional.of(new Request.Document(show.docId()));
            case Search.Input.ShowTerm show -> {
                jumped = show;
                yield Optional.empty();
            }
            case Search.Input.ShowDocumentField show -> {
                jumped = show;
                yield Optional.empty();
            }
            case Search.Op op -> apply(op);
        };
        return refreshed(request);
    }

    /** What the session does with {@code op}, on the model. */
    // The dispatch over the sealed Op (ADR 0088)
    @SuppressWarnings("java:S1479")
    private Optional<Request> apply(Search.Op op) {
        return switch (op) {
            case Search.Op.Submit submit -> model.submit(submit.line(), submit.knnFilter(), submit.k());
            case Search.Op.SetMode mode -> model.setMode(SearchViews.mode(mode.mode()));
            case Search.Op.SetField field -> model.setField(field.field()).orElse(Optional.empty());
            case Search.Op.SetOptions o ->
                model.setOptions(
                        o.operator(),
                        o.exactCount(),
                        Highlights.valueOf(o.highlights().name()),
                        o.caseInsensitive(),
                        o.includeDeleted(),
                        o.knnExact(),
                        o.number(),
                        o.hex());
            case Search.Op.SetParser parser ->
                model.apply(ParserSettings.of(parser.parser(), model.parser().dateFields()));
            case Search.Op.SetScoring scoring ->
                model.apply(
                        ScoringSettings.of(scoring.scoring(), model.scoring().fields()));
            case Search.Op.ReverseSort _ -> model.reverseFirstSort();
            case Search.Op.SetLike like ->
                model.apply(LikeSettings.of(like.like(), model.like().names()));
            case Search.Op.SetHitFields fields -> model.apply(model.hitFields().withShown(fields.shown()));
            case Search.Op.SetStoredFields stored -> {
                model.storedFieldsKnown(stored.stored());
                yield Optional.empty();
            }
            case Search.Op.SelectRow row -> select(row);
            case Search.Op.Open _ -> model.open();
            case Search.Op.Step step -> model.step(step.forward());
            case Search.Op.Explain _ -> model.explainSelected();
            case Search.Op.ExplainDocument doc -> model.explainDocument(doc.docId());
            case Search.Op.Pin _ -> {
                model.pinExplanation();
                yield Optional.empty();
            }
            case Search.Op.View _ -> model.view();
            case Search.Op.CheckRecall _ -> model.mode() == Mode.KNN ? model.startRecall() : Optional.empty();
            case Search.Op.Filter filter -> model.filter(filter.withDeleted());
            case Search.Op.Cancel _ -> {
                List<Long> jobs = model.cancel();
                yield jobs.isEmpty() ? Optional.empty() : Optional.of(new Request.Cancel(jobs));
            }
            case Search.Op.Term term -> model.termQuery(term.field(), term.term());
            case Search.Op.Like like -> model.moreLikeThis(like.docId());
            case Search.Op.DocValues values ->
                model.docValuesQuery(values.field(), values.number(), values.hex(), values.values());
            case Search.Op.Nearest nearest -> model.knnQuery(nearest.field(), nearest.docId());
            case Search.Op.Mark _, Search.Op.Restore _ -> Optional.empty();
        };
    }

    private Optional<Request> select(Search.Op.SelectRow row) {
        switch (row.list()) {
            case HITS -> {
                int size = model.hitList().map(list -> list.hits().size()).orElse(0);
                return size > 0 ? model.selectHit(Math.clamp(row.row(), 0, size - 1)) : Optional.empty();
            }
            case SCAN -> model.selectScanRow(row.row());
            case RECALL -> model.selectRecallRow(row.row());
        }
        return Optional.empty();
    }

    // What another screen asks for, as the app hands it to the session.

    Optional<Request> termQuery(String field, BytesValue term) {
        screen.closePrompt();
        return refreshed(model.termQuery(field, term));
    }

    Optional<Request> moreLikeThis(int docId) {
        screen.closePrompt();
        return refreshed(model.moreLikeThis(docId));
    }

    Optional<Request> docValuesQuery(String field, DocValuesNumber number, boolean hex, List<String> values) {
        screen.closePrompt();
        return refreshed(model.docValuesQuery(field, number, hex, values));
    }

    Optional<Request> knnQuery(String field, int docId) {
        screen.closePrompt();
        return refreshed(model.knnQuery(field, docId));
    }

    void storedFieldsKnown(List<String> stored) {
        model.storedFieldsKnown(stored);
        refresh();
    }

    void setAnalyzer(AnalysisSettings settings) {
        model.setAnalyzer(settings);
        refresh();
    }

    Optional<Request> step(boolean forward) {
        return refreshed(model.step(forward));
    }

    SearchModel.Mark mark() {
        return model.mark();
    }

    Optional<Request.Cancel> restore(SearchModel.Mark mark) {
        screen.closePrompt();
        return refreshed(model.restore(mark));
    }

    List<Long> cancel() {
        return refreshed(model.cancel());
    }

    // The replies of the server, as the session takes them.

    OptionalLong searchStarted(long searchId, long jobId) {
        return refreshed(model.searchStarted(searchId, jobId));
    }

    Optional<Request> searchProgress(long searchId, GetSearchResult result) {
        return refreshed(model.searchProgress(searchId, result));
    }

    void searchFailed(long searchId, String error) {
        model.searchFailed(searchId, Messages.verbatim(error));
        refresh();
    }

    OptionalLong explainStarted(long explainId, long jobId) {
        return refreshed(model.explainStarted(explainId, jobId));
    }

    /** The explanation's progress: for a miss, the request that starts the look for why (ADR 0162). */
    Optional<Request> explainProgress(long explainId, GetExplainResult result) {
        return refreshed(model.explainProgress(explainId, result));
    }

    List<Request> whyNotLeaves(long explainId, GetQueryTermsResult result) {
        return refreshed(model.whyNotLeaves(explainId, result));
    }

    List<Request> whyNotDocFreqs(long explainId, GetTermDocFreqsParams params, GetTermDocFreqsResult result) {
        return refreshed(model.whyNotDocFreqs(explainId, params, result));
    }

    OptionalLong whyNotRebuildStarted(long explainId, long jobId) {
        return refreshed(model.whyNotRebuildStarted(explainId, jobId));
    }

    List<Request> whyNotRebuildProgress(long explainId, GetReconstructResult result) {
        return refreshed(model.whyNotRebuildProgress(explainId, result));
    }

    /** The {@code g} menu's jumps. */
    List<GoMenu.Target> jumps() {
        return screen.jumps();
    }

    /** {@code g} and the letter of {@code to}: what the screen answers. */
    Optional<Search.Input> jump(Jump to) {
        return screen.jump(to);
    }

    /** The jump to another screen that a key asked for last; null for none. */
    Search.@Nullable Input jumped() {
        return jumped;
    }

    OptionalLong highlightStarted(long highlightId, long jobId) {
        return refreshed(model.highlightStarted(highlightId, jobId));
    }

    Optional<Request> highlightProgress(long highlightId, GetHighlightResult result) {
        return refreshed(model.highlightProgress(highlightId, result));
    }

    OptionalLong storedScanStarted(long id, long jobId) {
        return refreshed(model.storedScanStarted(id, jobId));
    }

    void storedScanProgress(long id, GetStoredScanResult result) {
        model.storedScanProgress(id, result);
        refresh();
    }

    OptionalLong knnRecallStarted(long id, long jobId) {
        return refreshed(model.knnRecallStarted(id, jobId));
    }

    void knnRecallProgress(long id, GetKnnRecallResult result) {
        model.knnRecallProgress(id, result);
        refresh();
    }

    // What the session polls and reports.

    Optional<long[]> searchJob() {
        return model.searchJob();
    }

    Optional<long[]> explainJob() {
        return model.explainJob();
    }

    Optional<long[]> highlightJob() {
        return model.highlightJob();
    }

    Optional<long[]> storedScanJob() {
        return model.storedScanJob();
    }

    int storedScanFromHit() {
        return model.storedScanFromHit();
    }

    Optional<long[]> knnRecallJob() {
        return model.knnRecallJob();
    }

    List<Long> jobs() {
        return model.jobs();
    }

    boolean running() {
        return model.running();
    }

    Optional<DocumentsModel.MatchQuery> matchesQuery() {
        return model.matchesQuery();
    }

    // What the screen draws and keeps.

    boolean prompting() {
        return screen.prompting();
    }

    Optional<String> promptKeys() {
        return screen.promptKeys();
    }

    Keys keys() {
        return screen.keys();
    }

    void render(Frame frame, Rect area) {
        screen.render(frame, area);
    }

    Mode mode() {
        return model.mode();
    }

    String inputText() {
        return screen.inputText();
    }

    boolean hasForm() {
        return screen.hasForm();
    }

    boolean hasScan() {
        return model.scan() != null;
    }

    DocValuesNumber number() {
        return model.number();
    }

    void setNumber(DocValuesNumber number) {
        model.setNumber(number);
        refresh();
    }

    boolean hex() {
        return model.hex();
    }

    Optional<String> docValuesFieldName() {
        return model.docValuesField().map(IndexField::name);
    }
}
