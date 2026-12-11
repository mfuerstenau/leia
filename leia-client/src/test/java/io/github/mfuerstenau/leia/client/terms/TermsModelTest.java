package io.github.mfuerstenau.leia.client.terms;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.terms.TermsModel.Request;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsColumn;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsSearch;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.points.GetPointTreeResult;
import io.github.mfuerstenau.leia.protocol.terms.GetPostingsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.Posting;
import io.github.mfuerstenau.leia.protocol.terms.PostingsFilter;
import io.github.mfuerstenau.leia.protocol.terms.TermEntry;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * The terms screen's model (ADR 0136): it takes the replies, decides what to fetch next, and drops a
 * reply that no longer fits what it shows. Keys and drawing are the frontend's.
 */
class TermsModelTest {

    private static IndexField field(String name, int number, IndexOptions indexOptions, int pointDimensions) {
        return new IndexField(
                name,
                number,
                indexOptions,
                false,
                false,
                false,
                DocValuesType.NONE,
                pointDimensions,
                pointDimensions == 0 ? 0 : 8,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.of(new TermStats(1, 1, 1)));
    }

    /** {@code id} and {@code body} have postings, {@code rank} has none, {@code price} has points. */
    private static TermsModel model() {
        return new TermsModel(List.of(
                field("id", 0, IndexOptions.DOCS, 0),
                field("rank", 1, IndexOptions.NONE, 0),
                field("body", 2, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS, 0),
                field("price", 3, IndexOptions.NONE, 1)));
    }

    private static BytesValue text(String value) {
        return new BytesValue(value, false);
    }

    private static GetTermsResult page(List<String> terms, @Nullable String next) {
        return new GetTermsResult(
                terms.stream().map(term -> new TermEntry(term, false, 3, 6L)).toList(),
                Optional.ofNullable(next).map(TermsModelTest::text));
    }

    /** A page with the {@code before} terms before its {@code from} ahead of it (ADR 0164). */
    private static GetTermsResult page(List<String> terms, @Nullable String next, int before) {
        return new GetTermsResult(
                terms.stream().map(term -> new TermEntry(term, false, 3, 6L)).toList(),
                Optional.ofNullable(next).map(TermsModelTest::text),
                before);
    }

    private static GetPostingsResult postings(List<Integer> docIds, @Nullable Integer nextDoc) {
        return new GetPostingsResult(
                5,
                10,
                docIds.stream().map(doc -> new Posting(doc, false, 2, null)).toList(),
                nextDoc == null ? OptionalInt.empty() : OptionalInt.of(nextDoc));
    }

    private static Request.LoadTerms terms(String field, @Nullable String from, boolean more) {
        return new Request.LoadTerms(field, from == null ? null : text(from), more);
    }

    private static Request.LoadPostings postingsOf(String field, String term, int fromDoc, boolean more) {
        return new Request.LoadPostings(field, text(term), fromDoc, more, null);
    }

    /** The terms of {@code id}, a, b, c and more from d, and the postings of a, 1 and 4 and more from 7. */
    private static TermsModel loaded() {
        TermsModel model = model();
        assertThat(model.initialRequest()).hasValue(terms("id", null, false));
        assertThat(model.termsLoaded(terms("id", null, false), page(List.of("a", "b", "c"), "d")))
                .hasValue(postingsOf("id", "a", 0, false));
        assertThat(model.postingsLoaded(postingsOf("id", "a", 0, false), postings(List.of(1, 4), 7)))
                .isEmpty();
        return model;
    }

    @Test
    void listsAFieldRowPerKindOfData() {
        assertThat(model().fields())
                .extracting(row -> row.field().name() + " " + row.kind())
                .containsExactly("id TERMS", "body TERMS", "price POINTS");
    }

    @Test
    void fetchesTheFirstTermsThenThePostingsOfTheFirstTerm() {
        TermsModel model = loaded();

        assertThat(model.loading()).isFalse();
        assertThat(model.terms()).isNotNull();
        assertThat(model.terms().entries()).extracting(TermEntry::term).containsExactly("a", "b", "c");
        assertThat(model.postings().postings()).extracting(Posting::docId).containsExactly(1, 4);
        assertThat(model.postings().docFreq()).isEqualTo(5);
    }

    @Test
    void aFetchUnderWayIsNotAskedForAgain() {
        TermsModel model = model();

        assertThat(model.initialRequest()).isPresent();
        assertThat(model.initialRequest()).isEmpty();
        assertThat(model.loading()).isTrue();
    }

    @Test
    void theNextPageOfTermsComesOnceTheLastTermIsSelected() {
        TermsModel model = loaded();

        assertThat(model.selectTerm(1)).hasValue(postingsOf("id", "b", 0, false));
        model.postingsLoaded(postingsOf("id", "b", 0, false), postings(List.of(2), null));
        assertThat(model.selectTerm(2)).hasValue(terms("id", "d", true));
        assertThat(model.termsLoaded(terms("id", "d", true), page(List.of("d"), null)))
                .hasValue(postingsOf("id", "c", 0, false));

        assertThat(model.terms().entries()).hasSize(4);
        assertThat(model.terms().next()).isNull();
    }

    @Test
    void theNextPageOfPostingsComesOnceTheLastPostingIsSelected() {
        TermsModel model = loaded();

        assertThat(model.selectPosting(1)).hasValue(postingsOf("id", "a", 7, true));
        model.postingsLoaded(postingsOf("id", "a", 7, true), postings(List.of(7, 9), null));

        assertThat(model.postings().postings()).extracting(Posting::docId).containsExactly(1, 4, 7, 9);
    }

    @Test
    void scrollingToTheLastTermFetchesTheNextPageAndKeepsTheSelection() {
        TermsModel model = loaded();

        assertThat(model.scroll(TermsColumn.TERMS, 1)).isEmpty();
        assertThat(model.scroll(TermsColumn.TERMS, 2)).hasValue(terms("id", "d", true));
        assertThat(model.scroll(TermsColumn.TERMS, 2)).as("a fetch under way").isEmpty();
        model.termsLoaded(terms("id", "d", true), page(List.of("d", "e"), null));

        assertThat(model.terms().entries()).hasSize(5);
        assertThat(model.terms().selected()).isZero();
        assertThat(model.postings().term()).isEqualTo(text("a"));
    }

    @Test
    void scrollingToTheLastPostingFetchesTheNextPageAndKeepsTheSelection() {
        TermsModel model = loaded();

        assertThat(model.scroll(TermsColumn.POSTINGS, 99)).hasValue(postingsOf("id", "a", 7, true));
        model.postingsLoaded(postingsOf("id", "a", 7, true), postings(List.of(7, 9), null));

        assertThat(model.postings().postings()).extracting(Posting::docId).containsExactly(1, 4, 7, 9);
        assertThat(model.postings().selected()).isZero();
        assertThat(model.scroll(TermsColumn.POSTINGS, 3)).as("no more pages").isEmpty();
        assertThat(model.scroll(TermsColumn.FIELDS, 1)).isEmpty();
    }

    @Test
    void dropsThePostingsOfATermNoLongerSelected() {
        TermsModel model = loaded();
        Optional<Request> ofB = model.selectTerm(1);
        Optional<Request> ofC = model.selectTerm(2);

        assertThat(ofB).hasValue(postingsOf("id", "b", 0, false));
        assertThat(ofC).hasValue(terms("id", "d", true));
        assertThat(model.postingsLoaded(postingsOf("id", "b", 0, false), postings(List.of(2), null)))
                .isEmpty();
        assertThat(model.postings().term()).isEqualTo(text("a"));
    }

    @Test
    void dropsAFirstPageOfTermsThatIsNoLongerWanted() {
        TermsModel model = loaded();
        model.selectField(1);

        assertThat(model.seek("x")).hasValue(terms("body", "x", false));
        assertThat(model.seek("xy")).hasValue(terms("body", "xy", false));
        assertThat(model.termsLoaded(terms("body", "x", false), page(List.of("x"), null)))
                .isEmpty();
        assertThat(model.termsLoaded(terms("body", "xy", false), page(List.of("xy"), null)))
                .hasValue(postingsOf("body", "xy", 0, false));
        assertThat(model.terms().from()).isEqualTo(text("xy"));
    }

    @Test
    void aSoughtListStartsWithTheTermsBeforeTheSoughtOneAndSelectsIt() {
        TermsModel model = loaded();

        assertThat(model.seek("m")).hasValue(terms("id", "m", false));
        assertThat(model.termsLoaded(terms("id", "m", false), page(List.of("k", "l", "m", "n"), "o", 2)))
                .hasValue(postingsOf("id", "m", 0, false));
        assertThat(model.terms().selected()).isEqualTo(2);
        assertThat(model.terms().from()).isEqualTo(text("m"));
        assertThat(model.note()).isNull();
        // The next page still continues after the last term.
        model.selectRow(TermsColumn.TERMS, 3);
        assertThat(model.termsLoaded(terms("id", "o", true), page(List.of("o"), null)))
                .hasValue(postingsOf("id", "n", 0, false));
        assertThat(model.terms().entries()).extracting(TermEntry::term).containsExactly("k", "l", "m", "n", "o");
    }

    @Test
    void aSoughtTermPastTheLastSelectsTheLastBeforeIt() {
        TermsModel model = loaded();
        model.seek("zz");

        model.termsLoaded(terms("id", "zz", false), page(List.of("y", "z"), null, 2));

        assertThat(model.terms().selected()).isEqualTo(1);
        assertThat(model.terms().selectedTerm()).hasValue(text("z"));
    }

    @Test
    void anotherScreensTermInNoDocumentShowsTheTermsAroundIt() {
        TermsModel model = loaded();
        model.show("body", TermsRowKind.TERMS, text("lampshade"));

        assertThat(model.termsLoaded(
                        terms("body", "lampshade", false), page(List.of("lamp", "lamps", "large"), null, 2)))
                .hasValue(postingsOf("body", "large", 0, false));

        assertThat(model.focus()).isEqualTo(TermsColumn.TERMS);
        assertThat(model.terms().selectedTerm()).hasValue(text("large"));
        assertThat(Objects.requireNonNull(model.note()).key()).isEqualTo("client-terms-in-no-document");
        assertThat(Objects.requireNonNull(model.note()).fallback())
                .isEqualTo("lampshade is in no document: the terms around it");
        // A seek that finds no such term says nothing: it changes with each key.
        model.seek("lampz");
        model.termsLoaded(terms("body", "lampz", false), page(List.of("lamps", "large"), null, 1));
        assertThat(model.note()).isNull();
    }

    @Test
    void anotherScreensTermThatIsThereKeepsTheFocusOnItsPostings() {
        TermsModel model = loaded();
        model.show("body", TermsRowKind.TERMS, text("m"));

        model.termsLoaded(terms("body", "m", false), page(List.of("k", "l", "m"), null, 2));

        assertThat(model.focus()).isEqualTo(TermsColumn.POSTINGS);
        assertThat(model.terms().selectedTerm()).hasValue(text("m"));
        assertThat(model.note()).isNull();
    }

    @Test
    void anEmptySeekStartsFromTheFirstTerm() {
        TermsModel model = loaded();

        assertThat(model.seek("")).hasValue(terms("id", null, false));
    }

    @Test
    void aFailedPageEndsThePagingOfItsList() {
        TermsModel model = loaded();
        model.selectTerm(2);

        assertThat(model.termsFailed(terms("id", "d", true), Messages.verbatim("boom")))
                .hasValue(postingsOf("id", "c", 0, false));
        assertThat(Objects.requireNonNull(model.terms().error()).fallback()).isEqualTo("boom");
        model.postingsLoaded(postingsOf("id", "c", 0, false), postings(List.of(3), null));
        assertThat(model.selectTerm(2)).isEmpty();
    }

    @Test
    void stepsToTheNextPostingFetchingItsPageFirst() {
        TermsModel model = loaded();

        // On the last posting fetched, the next page comes, as a selection's would.
        assertThat(model.step(true)).hasValue(postingsOf("id", "a", 7, true));
        assertThat(model.hit()).hasValue(new TermHit("id", text("a"), 4, 1, 5, 2));
        assertThat(model.step(true)).isEmpty();
        assertThat(model.stepping()).isTrue();
        assertThat(model.postingsLoaded(postingsOf("id", "a", 7, true), postings(List.of(7), null)))
                .isEmpty();
        assertThat(model.stepping()).isFalse();
        assertThat(model.hit()).hasValue(new TermHit("id", text("a"), 7, 2, 5, 2));
        assertThat(model.step(false)).isEmpty();
        assertThat(model.hit()).hasValue(new TermHit("id", text("a"), 4, 1, 5, 2));
    }

    @Test
    void theFilterReadsThePostingsAgainAndShowsOnlyItsOnes() {
        TermsModel model = loaded();
        model.setFilter(42L);

        assertThat(model.filtered()).isTrue();
        assertThat(model.setOnlyFiltered(true))
                .hasValue(new Request.LoadPostings("id", text("a"), 0, false, new PostingsFilter(42L, true)));
        assertThat(model.onlyFiltered()).isTrue();

        model.setFilter(null);
        assertThat(model.onlyFiltered()).isFalse();
        assertThat(model.setOnlyFiltered(true)).isEmpty();
    }

    @Test
    void searchesTheSelectedTermAndHasTheSelectedPosting() {
        TermsModel model = loaded();

        assertThat(model.searchedTerm()).hasValue(new TermsSearch("id", text("a")));
        assertThat(model.hit()).hasValue(new TermHit("id", text("a"), 1, 0, 5, 2));
    }

    @Test
    void selectsARowOfAColumnOrTheNearestThereIs() {
        TermsModel model = loaded();

        assertThat(model.rows(TermsColumn.TERMS)).isEqualTo(3);
        assertThat(model.selectRow(TermsColumn.TERMS, 9)).hasValue(terms("id", "d", true));
        assertThat(model.terms().selected()).isEqualTo(2);
        assertThat(model.selectRow(TermsColumn.POSTINGS, -3)).isEmpty();
        assertThat(model.postings().selected()).isZero();
        assertThat(model.selectRow(TermsColumn.FIELDS, 7)).hasValue(new Request.LoadPointTree("price", 1));
        assertThat(model.fieldRow()).isEqualTo(2);
    }

    @Test
    void aReplacedListHasANewIdAndAnAppendedPageKeepsIt() {
        TermsModel model = loaded();
        long terms = model.terms().list();
        long postings = model.postings().list();

        model.selectTerm(2);
        assertThat(model.termsLoaded(terms("id", "d", true), page(List.of("d"), null)))
                .hasValue(postingsOf("id", "c", 0, false));

        assertThat(model.terms().list()).isEqualTo(terms);
        model.postingsLoaded(postingsOf("id", "c", 0, false), postings(List.of(2), null));
        assertThat(model.postings().list()).isNotEqualTo(postings).isNotEqualTo(terms);
    }

    @Test
    void movesTheFocusAcrossTheColumns() {
        TermsModel model = model();

        model.focusRight(false);
        assertThat(model.focus()).isEqualTo(TermsColumn.TERMS);
        model.focusRight(false);
        model.focusRight(false);
        assertThat(model.focus()).isEqualTo(TermsColumn.POSTINGS);
        model.focusRight(true);
        assertThat(model.focus()).isEqualTo(TermsColumn.FIELDS);
        model.focusLeft(true);
        assertThat(model.focus()).isEqualTo(TermsColumn.POSTINGS);
    }

    @Test
    void aPointFieldFetchesItsTreeAndWaitsForItPastTheFieldsColumn() {
        TermsModel model = loaded();

        assertThat(model.selectField(2)).hasValue(new Request.LoadPointTree("price", 1));
        assertThat(model.showsPoints()).isTrue();
        assertThat(model.awaitingTree()).isFalse();
        model.focusRight(false);
        assertThat(model.awaitingTree()).isTrue();

        model.pointTreeLoaded(
                new Request.LoadPointTree("price", 1),
                new GetPointTreeResult("price", 1, 1, 8, 0, 0, Optional.empty(), Optional.empty(), List.of()));
        assertThat(model.awaitingTree()).isFalse();
        assertThat(model.pointTree()).isNotNull();
        assertThat(model.pointTree().field()).isEqualTo("price");
    }

    @Test
    void showsAnotherScreensTermWithTheFocusOnItsPostings() {
        TermsModel model = loaded();

        assertThat(model.show("body", TermsRowKind.TERMS, text("m"))).hasValue(Optional.of(terms("body", "m", false)));
        assertThat(model.focus()).isEqualTo(TermsColumn.POSTINGS);
        assertThat(model.show("nope", TermsRowKind.TERMS, null)).isEmpty();
        assertThat(model.show("price", TermsRowKind.POINTS, null))
                .hasValue(Optional.of(new Request.LoadPointTree("price", 1)));
        assertThat(model.focus()).isEqualTo(TermsColumn.TERMS);
    }

    @Test
    void comesBackToAMark() {
        TermsModel model = loaded();
        TermsModel.Mark mark = model.mark();
        model.selectField(1);

        model.restore(mark);

        assertThat(model.fieldRow()).isZero();
        assertThat(model.terms().field()).isEqualTo("id");
        assertThat(model.initialRequest()).isEmpty();
    }

    @Test
    void aReopenKeepsTheFieldAndFetchesItsTermsAgain() {
        TermsModel model = loaded();
        model.selectField(1);

        TermsModel reopened =
                model.reopened(List.of(field("body", 0, IndexOptions.DOCS, 0), field("id", 1, IndexOptions.DOCS, 0)));

        assertThat(reopened.selectedRow().orElseThrow().field().name()).isEqualTo("body");
        assertThat(reopened.initialRequest()).hasValue(terms("body", null, false));
    }

    @Test
    void offersWhatTheFeaturesAllow() {
        TermsModel model = model().withFeatures(Set.of(Feature.TERMS, Feature.POSTINGS));

        assertThat(model.features()).doesNotContain(Feature.EXPORT_TERMS);
    }
}
