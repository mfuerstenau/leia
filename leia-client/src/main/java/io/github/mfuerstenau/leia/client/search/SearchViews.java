package io.github.mfuerstenau.leia.client.search;

import io.github.mfuerstenau.leia.client.documents.DocumentsModel;
import io.github.mfuerstenau.leia.client.query.HitFields;
import io.github.mfuerstenau.leia.client.query.LikeSettings;
import io.github.mfuerstenau.leia.client.query.ParserSettings;
import io.github.mfuerstenau.leia.client.query.ScoringSettings;
import io.github.mfuerstenau.leia.client.search.SearchModel.Explain;
import io.github.mfuerstenau.leia.client.search.SearchModel.Highlighting;
import io.github.mfuerstenau.leia.client.search.SearchModel.HitList;
import io.github.mfuerstenau.leia.client.search.SearchModel.Mode;
import io.github.mfuerstenau.leia.client.search.SearchModel.Running;
import io.github.mfuerstenau.leia.client.search.SearchModel.Submitted;
import io.github.mfuerstenau.leia.client.session.ListOrder;
import io.github.mfuerstenau.leia.client.session.Slice;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsMatchQuery;
import io.github.mfuerstenau.leia.protocol.app.search.SearchClauseComparison;
import io.github.mfuerstenau.leia.protocol.app.search.SearchComparison;
import io.github.mfuerstenau.leia.protocol.app.search.SearchExplain;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHandOff;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHighlighting;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHighlights;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHitList;
import io.github.mfuerstenau.leia.protocol.app.search.SearchMode;
import io.github.mfuerstenau.leia.protocol.app.search.SearchRecall;
import io.github.mfuerstenau.leia.protocol.app.search.SearchRunning;
import io.github.mfuerstenau.leia.protocol.app.search.SearchScan;
import io.github.mfuerstenau.leia.protocol.app.search.SearchSettings;
import io.github.mfuerstenau.leia.protocol.app.search.SearchSubmitted;
import io.github.mfuerstenau.leia.protocol.app.search.SearchView;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.search.Hit;
import io.github.mfuerstenau.leia.protocol.search.MoreLikeThisQuery;
import io.github.mfuerstenau.leia.protocol.search.StartSearchParams;
import io.github.mfuerstenau.leia.protocol.search.StoredScanHit;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/**
 * The search screen's view (ADR 0140, ADR 0143): {@link #of} makes it from the model, as the search
 * screen's session hands it out, the hits and the regex scan's hits each as a window around its
 * selection; the rest reads it, for a frontend in Java that draws it.
 */
public final class SearchViews {

    private SearchViews() {}

    /**
     * What {@code model} shows, as version {@code version} of session {@code session}'s view, the hits
     * from {@code window} rows before the selected one to as many after it, with {@code busy} if a
     * call of the session's is under way and {@code handOff} as what it handed over last.
     */
    public static SearchView of(
            SearchModel model, long session, long version, int window, @Nullable SearchHandOff handOff) {
        SearchOrders orders = new SearchOrders();
        orders.update(model);
        return of(model, session, version, window, handOff, orders);
    }

    /** What {@code model} shows, its lists in the orders of {@code orders}, brought up to it (ADR 0170). */
    static SearchView of(
            SearchModel model,
            long session,
            long version,
            int window,
            @Nullable SearchHandOff handOff,
            SearchOrders orders) {
        Mode mode = model.mode();
        List<String> fields = model.fields();
        Running running = model.runningSearch();
        return new SearchView(
                session,
                version,
                model.maxDoc(),
                model.modes().stream().map(SearchViews::mode).toList(),
                mode(mode),
                model.scores(),
                fields,
                model.field() < fields.size() ? Optional.of(fields.get(model.field())) : Optional.empty(),
                model.docValuesFields(),
                model.docValuesField().map(IndexField::name),
                model.numberField(),
                model.vectorFields(),
                model.vectorField().map(IndexField::name),
                model.line(),
                model.binary(),
                model.knnFilterLine(),
                model.k(),
                model.knnExact(),
                Optional.ofNullable(model.lineError()),
                model.operator(),
                model.exact(),
                SearchHighlights.valueOf(model.highlights().name()),
                model.caseInsensitive(),
                model.includeDeleted(),
                model.number(),
                model.hex(),
                settings(model),
                running == null
                        ? Optional.empty()
                        : Optional.of(new SearchRunning(running.more(), running.docsSearched())),
                Optional.ofNullable(model.submitted())
                        .map(submitted -> submitted(model, submitted, window, orders.hits)),
                model.shownExplanation().map(explain -> explain(model, explain, true)),
                Optional.ofNullable(model.highlighting()).map(SearchViews::highlighting),
                mode == Mode.REGEX
                        ? Optional.ofNullable(model.scan()).map(scan -> scan(model, scan, window, orders.scan))
                        : Optional.empty(),
                mode == Mode.KNN ? Optional.ofNullable(model.recall()).map(SearchViews::recall) : Optional.empty(),
                model.running(),
                model.document(),
                matches(model),
                Optional.ofNullable(handOff),
                Optional.ofNullable(model.pinned()).map(pinned -> explain(model, pinned, false)),
                model.comparison().map(comparison -> comparison(model, comparison)));
    }

    /** The pinned explanation compared with the one shown (ADR 0161). */
    private static SearchComparison comparison(SearchModel model, ExplainComparison comparison) {
        return new SearchComparison(
                Objects.requireNonNull(model.pinned()).params().docId(),
                model.shownExplanation().orElseThrow().params().docId(),
                comparison.pinnedScore(),
                comparison.shownScore(),
                comparison.difference(),
                comparison.clauses().stream()
                        .map(clause -> new SearchClauseComparison(
                                clause.clause(),
                                Optional.ofNullable(clause.pinned()),
                                Optional.ofNullable(clause.shown()),
                                clause.difference()))
                        .toList());
    }

    /** The mode on the wire. */
    public static SearchMode mode(Mode mode) {
        return SearchMode.valueOf(mode.name());
    }

    /** The mode in the model. */
    public static Mode mode(SearchMode mode) {
        return Mode.valueOf(mode.name());
    }

    /** The query whose matches a document of the hits shows; none for queries without terms. */
    static Optional<DocumentsMatchQuery> matches(SearchModel model) {
        return model.matchesQuery().map(SearchViews::matches);
    }

    static DocumentsMatchQuery matches(DocumentsModel.MatchQuery query) {
        return new DocumentsMatchQuery(query.query(), query.options());
    }

    private static SearchSettings settings(SearchModel model) {
        ParserSettings parser = model.parser();
        ScoringSettings scoring = model.scoring();
        LikeSettings like = model.like();
        HitFields hitFields = model.hitFields();
        return new SearchSettings(
                parser.toRecord(),
                parser.dateFields(),
                scoring.toRecord(),
                scoring.sortable(),
                like.toRecord(),
                like.names(),
                hitFields.names(),
                hitFields.shownNames(),
                parser.changed(model.mode() != Mode.STANDARD),
                parser.pointsText(),
                like.fieldsText(),
                like.limitsText(),
                scoring.similarityText(),
                scoring.sortText(),
                hitFields.text(),
                model.analyzerText());
    }

    private static SearchSubmitted submitted(SearchModel model, Submitted submitted, int window, ListOrder<Hit> order) {
        Optional<MoreLikeThisQuery> like = submitted.params().query().moreLikeThis();
        OptionalInt likeSource = like.map(MoreLikeThisQuery::docId).orElse(OptionalInt.empty());
        HitList list = submitted.hits();
        return new SearchSubmitted(
                Optional.ofNullable(submitted.error()),
                list == null ? Optional.empty() : Optional.of(hitList(model, submitted.list(), list, window, order)),
                like.isPresent(),
                likeSource);
    }

    private static SearchHitList hitList(SearchModel model, long id, HitList list, int window, ListOrder<Hit> order) {
        int size = list.hits().size();
        int selected = model.selected();
        Slice slice = Slice.around(order.position(model.hitsCentre()), size, window);
        List<Integer> ranks = new java.util.ArrayList<>();
        if (order.sorted()) {
            for (int position = slice.from(); position < slice.to(); position++) {
                ranks.add(order.natural(position) + 1);
            }
        }
        return new SearchHitList(
                list.query(),
                list.rewrittenQuery(),
                list.total(),
                list.tookMillis(),
                Optional.ofNullable(list.moreLikeThisTerms()),
                list.more(),
                !list.more() && size >= StartSearchParams.MAX_WINDOW,
                Optional.ofNullable(list.error()),
                id,
                slice.from(),
                size,
                size > 0 && selected >= 0
                        ? OptionalInt.of(order.position(Math.min(selected, size - 1)))
                        : OptionalInt.empty(),
                order.rows(list.hits(), slice),
                order.view(OptionalLong.empty()),
                List.copyOf(ranks));
    }

    /** An explanation; {@code shown} with the look for why it doesn't match, which the pinned one hasn't (ADR 0162). */
    private static SearchExplain explain(SearchModel model, Explain explain, boolean shown) {
        int docId = explain.params().docId();
        return new SearchExplain(
                docId,
                explain.asked(),
                model.rankOf(docId),
                Optional.ofNullable(explain.explanation()),
                Optional.ofNullable(explain.error()),
                shown ? Optional.ofNullable(explain.whyNot()) : Optional.empty());
    }

    private static SearchHighlighting highlighting(Highlighting highlighting) {
        return new SearchHighlighting(
                highlighting.params().docId(),
                highlighting.params().field().orElse(""),
                highlighting.valueIndex(),
                Optional.ofNullable(highlighting.error()));
    }

    private static SearchScan scan(SearchModel model, StoredScan scan, int window, ListOrder<StoredScanHit> order) {
        int size = scan.hits().size();
        int selected = scan.selectedRow();
        Slice slice = Slice.around(order.position(model.scanCentre()), size, window);
        return new SearchScan(
                scan.params(),
                scan.running(),
                scan.scannedDocs(),
                scan.matchedValues(),
                Optional.ofNullable(scan.result()),
                Optional.ofNullable(scan.error()),
                model.scanId(),
                slice.from(),
                size,
                size > 0 && selected >= 0
                        ? OptionalInt.of(order.position(Math.min(selected, size - 1)))
                        : OptionalInt.empty(),
                order.rows(scan.hits(), slice),
                order.view(OptionalLong.empty()));
    }

    private static SearchRecall recall(KnnRecall recall) {
        return new SearchRecall(
                recall.params(),
                recall.running(),
                recall.checked(),
                Optional.ofNullable(recall.result()),
                Optional.ofNullable(recall.error()),
                recall.rowCount(),
                recall.selectedRow());
    }
}
