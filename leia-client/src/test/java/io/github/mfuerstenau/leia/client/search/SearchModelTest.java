package io.github.mfuerstenau.leia.client.search;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.search.SearchModel.Mode;
import io.github.mfuerstenau.leia.client.search.SearchModel.Request;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.StoredType;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.search.Explanation;
import io.github.mfuerstenau.leia.protocol.search.GetExplainResult;
import io.github.mfuerstenau.leia.protocol.search.GetSearchResult;
import io.github.mfuerstenau.leia.protocol.search.Hit;
import io.github.mfuerstenau.leia.protocol.search.HitField;
import io.github.mfuerstenau.leia.protocol.search.SearchResults;
import io.github.mfuerstenau.leia.protocol.search.TermQuery;
import io.github.mfuerstenau.leia.protocol.search.TotalHitsRelation;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * The search screen's model (ADR 0136): the query line and its mode, the searches with their ids, the
 * pages of hits, the explanation and the regex scan; keys, popups and drawing are the frontend's.
 */
class SearchModelTest {

    private static final Explanation NO_MATCH = new Explanation(false, "0.0", "no matching term", List.of());

    private static IndexField field(String name, int number, IndexOptions options) {
        return new IndexField(
                name,
                number,
                options,
                true,
                false,
                false,
                DocValuesType.NONE,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.of(new TermStats(1, 1, 1)));
    }

    /** {@code id} with docs only, {@code title} with positions, the default field. */
    private static SearchModel model() {
        return new SearchModel(
                List.of(
                        field("id", 0, IndexOptions.DOCS),
                        field("title", 1, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS)),
                500);
    }

    private static Hit hit(int docId) {
        return new Hit(
                docId,
                1.5f,
                List.of(),
                List.of(new HitField("id", List.of(new StoredValue(StoredType.STRING, "doc-" + docId, false)))),
                List.of());
    }

    private static GetSearchResult results(int from, int to, long totalHits) {
        return new GetSearchResult(
                500,
                Optional.of(new SearchResults(
                        "title:red",
                        "title:red",
                        totalHits,
                        TotalHitsRelation.EQUAL_TO,
                        IntStream.range(from, to).mapToObj(SearchModelTest::hit).toList(),
                        3,
                        Optional.empty())));
    }

    private static Request.Start start(Optional<Request> request) {
        assertThat(request).isPresent().get().isInstanceOf(Request.Start.class);
        return (Request.Start) request.orElseThrow();
    }

    /** A classic query for {@code red} on {@code title}, its first page of 100 of 150 hits in. */
    private static SearchModel searched() {
        SearchModel model = model();
        model.typeLine("red");
        Request.Start first = start(model.submit());
        model.searchStarted(first.searchId(), 7);
        assertThat(model.searchProgress(first.searchId(), results(0, 100, 150))).isEmpty();
        return model;
    }

    @Test
    void searchesTheLineInTheDefaultFieldWithPositions() {
        SearchModel model = model();
        model.typeLine("red");

        Request.Start start = start(model.submit());

        assertThat(model.fields().get(model.field())).isEqualTo("title");
        assertThat(start.params().query().classic().orElseThrow().expression()).isEqualTo("red");
        assertThat(start.params().offset()).isZero();
        assertThat(start.params().limit()).isEqualTo(SearchModel.SEARCH_PAGE);
        assertThat(start.cancel()).isEmpty();
        assertThat(model.running()).isTrue();
    }

    @Test
    void aBlankLineSearchesNothing() {
        assertThat(model().submit()).isEmpty();
    }

    @Test
    void showsTheFirstPageAndFetchesTheNextOnceTheLastHitIsSelected() {
        SearchModel model = searched();

        assertThat(model.hitList().orElseThrow().hits).hasSize(100);
        assertThat(model.selected()).isZero();
        assertThat(model.searchJob()).isEmpty();

        Request.Start next = start(model.selectHit(99));
        assertThat(next.params().offset()).isEqualTo(100);
        model.searchProgress(next.searchId(), results(100, 150, 150));
        assertThat(model.hitList().orElseThrow().hits).hasSize(150);
        assertThat(model.selectHit(149)).as("no more hits").isEmpty();
    }

    @Test
    void aNewSearchCancelsTheOldOneAndDropsItsReplies() {
        SearchModel model = model();
        model.typeLine("red");
        Request.Start first = start(model.submit());
        model.searchStarted(first.searchId(), 7);

        model.typeLine("blue");
        Request.Start second = start(model.submit());

        assertThat(second.cancel()).containsExactly(7L);
        assertThat(model.searchProgress(first.searchId(), results(0, 3, 3))).isEmpty();
        assertThat(model.hitList()).isEmpty();
        assertThat(model.searchStarted(first.searchId(), 8))
                .as("a late start is cancelled")
                .hasValue(8);
    }

    @Test
    void cancelStopsTheFirstPage() {
        SearchModel model = model();
        model.typeLine("red");
        Request.Start first = start(model.submit());
        model.searchStarted(first.searchId(), 7);

        assertThat(model.cancel()).containsExactly(7L);

        assertThat(model.running()).isFalse();
        assertThat(Objects.requireNonNull(model.submitted().error).fallback()).isEqualTo("Cancelled.");
    }

    @Test
    void aTermFromAnotherScreenSearchesExactlyThatTerm() {
        SearchModel model = model();

        Request.Start start = start(model.termQuery("id", new BytesValue("00ff", true)));

        assertThat(model.mode()).isEqualTo(Mode.TERM);
        assertThat(model.line()).isEqualTo("00ff");
        assertThat(model.binary()).isTrue();
        assertThat(start.params().query().term()).hasValue(new TermQuery("id", new BytesValue("00ff", true)));
        model.typeLine("00fe");
        assertThat(model.binary()).as("an edit makes it text again").isFalse();
    }

    @Test
    void switchesTheModeAndSearchesAgainInIt() {
        SearchModel model = searched();

        Optional<Request> standard = model.setMode(Mode.STANDARD);

        assertThat(model.mode()).isEqualTo(Mode.STANDARD);
        assertThat(start(standard).params().query().standard()).isPresent();
    }

    @Test
    void explainsTheSelectedHitOnce() {
        SearchModel model = searched();

        Optional<Request> explain = model.explainSelected();
        assertThat(explain).isPresent().get().isInstanceOf(Request.Explain.class);
        Request.Explain started = (Request.Explain) explain.orElseThrow();
        assertThat(started.params().docId()).isZero();
        assertThat(model.explainSelected()).isEmpty();
        assertThat(model.explainStarted(started.explainId(), 9)).isEmpty();
        assertThat(model.explainJob()).isPresent();
    }

    @Test
    void explainsADocumentThatIsNoHitAgainstTheShownSearch() {
        SearchModel model = searched();
        model.selectHit(3);

        Request.Explain started = (Request.Explain) model.explainDocument(400).orElseThrow();

        assertThat(started.params().docId()).isEqualTo(400);
        assertThat(started.params().query())
                .isEqualTo(model.submitted().params().query());
        assertThat(started.params().similarity())
                .isEqualTo(model.submitted().params().similarity());
        SearchModel.Explain shown = model.shownExplanation().orElseThrow();
        assertThat(shown.asked()).isTrue();
        assertThat(model.rankOf(400)).isEmpty();
        assertThat(model.explainDocument(400)).as("explained already").isEmpty();
        model.explainProgress(started.explainId(), new GetExplainResult(Optional.of(NO_MATCH)));
        assertThat(model.shownExplanation().orElseThrow().explanation()).isEqualTo(NO_MATCH);
    }

    @Test
    void explainsAHitAskedForByItsIdWithItsRank() {
        SearchModel model = searched();

        model.explainDocument(42).orElseThrow();

        assertThat(model.rankOf(42)).hasValue(43);
        assertThat(model.shownExplanation()).isPresent();
    }

    @Test
    void anAskedExplanationGivesWayToTheSelectionMoving() {
        SearchModel model = searched();
        model.selectHit(3);
        model.explainDocument(400).orElseThrow();

        model.scrollHits(50);
        assertThat(model.shownExplanation()).as("a scroll leaves the selection").isPresent();
        model.selectHit(4);
        assertThat(model.shownExplanation()).isEmpty();
        model.selectHit(3);
        assertThat(model.shownExplanation()).as("back where it was asked").isPresent();
        model.step(true);
        assertThat(model.shownExplanation()).isEmpty();
    }

    @Test
    void anAskedExplanationGivesWayToAnotherSearch() {
        SearchModel model = searched();
        model.explainDocument(400).orElseThrow();

        model.typeLine("blue");
        Request.Start blue = start(model.submit());
        model.searchStarted(blue.searchId(), 8);
        model.searchProgress(blue.searchId(), results(0, 10, 10));

        assertThat(model.shownExplanation()).isEmpty();
    }

    @Test
    void explainingTheSelectedHitReplacesAnAskedExplanation() {
        SearchModel model = searched();
        Request.Explain asked = (Request.Explain) model.explainDocument(400).orElseThrow();
        model.explainStarted(asked.explainId(), 9);

        Request.Explain hit = (Request.Explain) model.explainSelected().orElseThrow();

        assertThat(hit.cancel()).containsExactly(9L);
        assertThat(model.shownExplanation().orElseThrow().asked()).isFalse();
    }

    @Test
    void explainsNoDocumentWithoutASearchOrInTheRegexMode() {
        assertThat(model().explainDocument(1)).isEmpty();

        SearchModel regex = searched();
        regex.setMode(Mode.REGEX);
        assertThat(regex.explainDocument(1)).isEmpty();
    }

    @Test
    void stepsThroughTheHitsForTheDocumentsScreen() {
        SearchModel model = searched();

        assertThat(model.step(true)).hasValue(new Request.Document(1));
        assertThat(model.step(false)).hasValue(new Request.Document(0));
        assertThat(model.step(false)).isEmpty();
    }

    @Test
    void comesBackToAMark() {
        SearchModel model = searched();
        model.selectHit(4);
        SearchModel.Mark mark = model.mark();
        model.typeLine("blue");
        Request.Start blue = start(model.submit());
        model.searchStarted(blue.searchId(), 8);

        assertThat(model.restore(mark)).hasValue(new Request.Cancel(List.of(8L)));
        assertThat(model.line()).isEqualTo("red");
        assertThat(model.selected()).isEqualTo(4);
        assertThat(model.restore(model.mark())).isEmpty();
    }

    @Test
    void theRegexModeScansTheStoredValues() {
        SearchModel model = model();
        assertThat(model.setMode(Mode.REGEX)).isEmpty();
        model.typeLine("r.d");

        Optional<Request> scan = model.submit();

        assertThat(scan).isPresent().get().isInstanceOf(Request.StoredScan.class);
        assertThat(((Request.StoredScan) scan.orElseThrow()).params().pattern()).isEqualTo("r.d");
        assertThat(model.scan()).isNotNull();
        assertThat(model.setOptions(
                        model.operator(),
                        model.exact(),
                        model.highlights(),
                        true,
                        model.includeDeleted(),
                        model.knnExact(),
                        model.number(),
                        model.hex()))
                .isPresent();
        assertThat(model.caseInsensitive()).isTrue();
    }

    @Test
    void anUnreadableKnnLineSaysWhy() {
        SearchModel model = new SearchModel(
                List.of(new IndexField(
                        "embedding",
                        0,
                        IndexOptions.NONE,
                        false,
                        false,
                        false,
                        DocValuesType.NONE,
                        0,
                        0,
                        4,
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty())),
                10);
        model.switchMode(Mode.KNN);
        model.typeLine("[1, 2");

        assertThat(model.submit()).isEmpty();
        assertThat(Objects.requireNonNull(model.lineError()).fallback()).isNotBlank();
    }

    @Test
    void aSubmitClampsTheKOrKeepsIt() {
        SearchModel model = model();

        model.submit("", "", null);
        assertThat(model.k()).isEqualTo(SearchModel.DEFAULT_K);
        model.submit("", "", 25);
        assertThat(model.k()).isEqualTo(25);
        model.submit("", "", Integer.MAX_VALUE);
        assertThat(model.k()).isEqualTo(io.github.mfuerstenau.leia.protocol.search.KnnQuery.MAX_K);
        model.submit("", "", 0);
        assertThat(model.k()).isEqualTo(1);
    }
}
