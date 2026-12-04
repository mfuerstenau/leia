package io.github.mfuerstenau.leia.client.terms;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.session.Slice;
import io.github.mfuerstenau.leia.client.terms.TermsModel.Request;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsColumn;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocument;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocumentKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsHit;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsOpen;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsSearch;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsTermList;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.points.GetPointCellResult;
import io.github.mfuerstenau.leia.protocol.points.GetPointTreeResult;
import io.github.mfuerstenau.leia.protocol.points.LeafPoint;
import io.github.mfuerstenau.leia.protocol.points.PointCell;
import io.github.mfuerstenau.leia.protocol.points.PointSegment;
import io.github.mfuerstenau.leia.protocol.points.PointValue;
import io.github.mfuerstenau.leia.protocol.terms.GetPostingsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.Posting;
import io.github.mfuerstenau.leia.protocol.terms.TermEntry;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** The terms screen's view (ADR 0140, ADR 0141): each long list a window around its selection. */
class TermsViewsTest {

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
                pointDimensions == 0 ? 0 : 4,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.of(new TermStats(1, 1, 1)));
    }

    private static BytesValue text(String value) {
        return new BytesValue(value, false);
    }

    private static TermsModel model() {
        return new TermsModel(List.of(field("id", 0, IndexOptions.DOCS, 0), field("price", 1, IndexOptions.NONE, 1)));
    }

    /** The terms t0 … t{@code count - 1} of {@code id}, with the postings of t0, docs 3 and 8. */
    private static TermsModel loaded(int count) {
        TermsModel model = model();
        Request.LoadTerms first = (Request.LoadTerms) model.initialRequest().orElseThrow();
        List<TermEntry> entries = IntStream.range(0, count)
                .mapToObj(i -> new TermEntry("t" + i, false, 2, 2))
                .toList();
        Request.LoadPostings postings =
                (Request.LoadPostings) model.termsLoaded(first, new GetTermsResult(entries, Optional.empty()))
                        .orElseThrow();
        model.postingsLoaded(
                postings,
                new GetPostingsResult(
                        2,
                        2,
                        List.of(new Posting(3, false, 1, null), new Posting(8, false, 1, null)),
                        OptionalInt.empty()));
        return model;
    }

    @Test
    void aWindowAtTheStartRunsFromTheFirstRow() {
        assertThat(TermsViews.slice(0, 10, 2)).isEqualTo(new Slice(0, 3));
        assertThat(TermsViews.slice(1, 10, 2)).isEqualTo(new Slice(0, 4));
    }

    @Test
    void aWindowInTheMiddleHasAsManyRowsOnEitherSide() {
        assertThat(TermsViews.slice(5, 10, 2)).isEqualTo(new Slice(3, 8));
    }

    @Test
    void aWindowAtTheEndRunsToTheLastRow() {
        assertThat(TermsViews.slice(9, 10, 2)).isEqualTo(new Slice(7, 10));
        assertThat(TermsViews.slice(0, 0, 2)).isEqualTo(new Slice(0, 0));
    }

    @Test
    void theTermsComeAsAWindowAroundTheSelection() {
        TermsModel model = loaded(10);
        model.selectTerm(5);

        TermsTermList terms = TermsViews.of(model, 3, 1, 2).terms().orElseThrow();

        assertThat(terms.offset()).isEqualTo(3);
        assertThat(terms.size()).isEqualTo(10);
        assertThat(terms.selected()).isEqualTo(5);
        assertThat(terms.entries()).extracting(TermEntry::term).containsExactly("t3", "t4", "t5", "t6", "t7");
        assertThat(terms.more()).isFalse();
    }

    @Test
    void aScrolledListIsAWindowAroundTheRowShownUntilTheSelectionMoves() {
        TermsModel model = loaded(10);
        model.selectTerm(1);
        model.scroll(TermsColumn.TERMS, 8);

        TermsTermList terms = TermsViews.of(model, 3, 1, 2).terms().orElseThrow();
        assertThat(terms.offset()).isEqualTo(6);
        assertThat(terms.entries()).extracting(TermEntry::term).containsExactly("t6", "t7", "t8", "t9");
        assertThat(terms.selected()).isEqualTo(1);

        model.selectTerm(2);
        assertThat(TermsViews.of(model, 3, 2, 2).terms().orElseThrow().offset()).isZero();
    }

    @Test
    void aTermsRowShowsItsTermsAndPostingsOnly() {
        TermsView view = TermsViews.of(loaded(2), 3, 7, 100);

        assertThat(view.session()).isEqualTo(3);
        assertThat(view.version()).isEqualTo(7);
        assertThat(view.rows()).hasSize(2);
        assertThat(view.selectedRow()).hasValue(0);
        assertThat(view.postings().orElseThrow().postings()).hasSize(2);
        assertThat(view.pointTree()).isEmpty();
        assertThat(view.graph()).isEmpty();
        assertThat(view.canSeek()).isTrue();
        assertThat(view.exportField()).hasValue("id");
        assertThat(view.filter()).isEqualTo(OptionalLong.empty());
    }

    @Test
    void enterMovesRightUntilThePostingsThenOpensTheDocument() {
        TermsModel model = loaded(2);

        assertThat(TermsViews.of(model, 1, 1, 100).open()).isEqualTo(TermsOpen.FOCUS_RIGHT);
        model.setFocus(TermsColumn.TERMS);
        assertThat(TermsViews.of(model, 1, 1, 100).open()).isEqualTo(TermsOpen.FOCUS_RIGHT);
        model.setFocus(TermsColumn.POSTINGS);
        model.selectPosting(1);

        TermsView view = TermsViews.of(model, 1, 1, 100);
        assertThat(view.open()).isEqualTo(TermsOpen.DOCUMENT);
        assertThat(view.document()).hasValue(new TermsDocument(TermsDocumentKind.POSTING, "id", 8));
        assertThat(view.hit()).hasValue(new TermsHit("id", text("t0"), 8, 1, 2, OptionalInt.of(1)));
        assertThat(view.search()).hasValue(new TermsSearch("id", text("t0")));
        assertThat(TermsViews.hit(view)).hasValue(new TermHit("id", text("t0"), 8, 1, 2, 1));
    }

    @Test
    void aSearchOnTheTermsColumnLooksForTheSelectedTerm() {
        TermsModel model = loaded(3);
        model.setFocus(TermsColumn.TERMS);
        model.selectTerm(2);

        assertThat(TermsViews.of(model, 1, 1, 100).search()).hasValue(new TermsSearch("id", text("t2")));
        assertThat(TermsViews.of(model, 1, 1, 100).document()).isEmpty();
    }

    @Test
    void aPointRowShowsItsTreeAndALeafsPointPointsAtItsDocument() {
        TermsModel model = loaded(1);
        Request.LoadPointTree tree =
                (Request.LoadPointTree) model.selectField(1).orElseThrow();
        PointValue one = new PointValue(List.of("01"));
        model.pointTreeLoaded(
                tree,
                new GetPointTreeResult(
                        "price",
                        1,
                        1,
                        4,
                        2,
                        2,
                        Optional.of(one),
                        Optional.of(one),
                        List.of(new PointSegment(0, 0, Optional.of("_0"), 0, 2, 2, 2, one, one))));
        model.setFocus(TermsColumn.TERMS);
        assertThat(TermsViews.of(model, 1, 1, 100).open()).isEqualTo(TermsOpen.OPEN);
        Request.LoadPointCell cell = (Request.LoadPointCell) model.openCell().orElseThrow();
        model.pointCellLoaded(
                cell,
                new GetPointCellResult(
                        new PointCell(one, one, 2, true),
                        List.of(),
                        List.of(new LeafPoint(4, false, one), new LeafPoint(6, false, one)),
                        false));
        model.selectPoint(1);

        TermsView view = TermsViews.of(model, 1, 1, 100);

        assertThat(view.terms()).isEmpty();
        assertThat(view.focus()).isEqualTo(TermsColumn.POSTINGS);
        assertThat(view.pointTree().orElseThrow().rows()).hasSize(1);
        assertThat(view.pointTree().orElseThrow().rows().getFirst().name()).hasValue("_0");
        assertThat(view.pointTree().orElseThrow().leaf().orElseThrow().points()).hasSize(2);
        assertThat(view.pointTree().orElseThrow().leaf().orElseThrow().selected())
                .isEqualTo(1);
        assertThat(view.open()).isEqualTo(TermsOpen.DOCUMENT);
        assertThat(view.document()).hasValue(new TermsDocument(TermsDocumentKind.POINT, "price", 6));
        assertThat(view.canSeek()).isFalse();
        assertThat(view.exportField()).isEmpty();
        assertThat(view.search()).isEmpty();
    }

    @Test
    void aRowWithoutItsTreeYetWaitsPastTheFields() {
        TermsModel model = loaded(1);
        model.selectField(1);
        model.setFocus(TermsColumn.TERMS);

        TermsView view = TermsViews.of(model, 1, 1, 100);

        assertThat(view.waiting()).isTrue();
        assertThat(view.loading()).isTrue();
        assertThat(view.pointTree()).isEmpty();
    }

    @Test
    void theViewOfARowKindNamesIt() {
        assertThat(TermsViews.of(model(), 1, 1, 100).rows())
                .extracting(row -> row.kind())
                .containsExactly(TermsRowKind.TERMS, TermsRowKind.POINTS);
    }
}
