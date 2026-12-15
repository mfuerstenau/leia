package io.github.mfuerstenau.leia.client.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.session.ListColumn;
import io.github.mfuerstenau.leia.protocol.app.session.ListSort;
import io.github.mfuerstenau.leia.protocol.app.session.ListSorting;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * A list of a view sorted whole in the client (ADR 0170): its own order until a column is asked for,
 * the rows loaded whole first, a cap past which it refuses, and the positions of the order shown
 * mapped to the rows' own indexes and back.
 */
class ListOrderTest {

    private record Row(String term, int docs) {}

    private static final List<Row> ROWS = List.of(new Row("b", 3), new Row("a", 7), new Row("c", 3), new Row("d", 1));

    private static ListOrder<Row> order() {
        return new ListOrder<>(Map.of(
                ListColumn.TERM, Comparator.comparing(Row::term),
                ListColumn.DOC_FREQ, Comparator.comparingInt(Row::docs)));
    }

    private static List<String> shown(ListOrder<Row> order, List<Row> rows) {
        return order.rows(rows, new Slice(0, rows.size())).stream()
                .map(Row::term)
                .toList();
    }

    @Test
    void aListIsInItsOwnOrderUntilAColumnIsAskedFor() throws RpcException {
        ListOrder<Row> order = order();

        assertThat(order.update(1, ROWS, true)).isFalse();
        assertThat(shown(order, ROWS)).containsExactly("b", "a", "c", "d");
        assertThat(order.position(2)).isEqualTo(2);
        assertThat(order.view(OptionalLong.empty())).isEmpty();
    }

    @Test
    void aWholeListSortsAtOnceItsOwnOrderBreakingTies() throws RpcException {
        ListOrder<Row> order = order();
        order.update(1, ROWS, true);

        order.sort(1, ListColumn.DOC_FREQ, true);
        assertThat(order.update(1, ROWS, true)).isFalse();

        assertThat(shown(order, ROWS)).containsExactly("a", "b", "c", "d");
        assertThat(order.natural(0)).isEqualTo(1);
        assertThat(order.position(1)).isEqualTo(0);
        assertThat(order.position(3)).isEqualTo(3);
        assertThat(order.view(OptionalLong.empty())).hasValue(new ListSort(ListColumn.DOC_FREQ, true));
        order.sort(1, ListColumn.DOC_FREQ, false);
        order.update(1, ROWS, true);
        assertThat(shown(order, ROWS)).containsExactly("d", "b", "c", "a");
    }

    @Test
    void aWindowTakesTheRowsAtItsPositions() throws RpcException {
        ListOrder<Row> order = order();
        order.sort(1, ListColumn.TERM, true);
        order.update(1, ROWS, true);

        assertThat(order.rows(ROWS, new Slice(1, 3)).stream().map(Row::term)).containsExactly("c", "b");
    }

    @Test
    void anIncompleteListLoadsWholeBeforeItSorts() throws RpcException {
        ListOrder<Row> order = order();
        order.sort(1, ListColumn.TERM, false);

        assertThat(order.update(1, ROWS.subList(0, 2), false)).isTrue();
        assertThat(order.sorted()).isFalse();
        assertThat(shown(order, ROWS.subList(0, 2))).containsExactly("b", "a");
        assertThat(order.view(OptionalLong.of(4)))
                .hasValue(new ListSort(
                        ListColumn.TERM, false, Optional.of(new ListSorting(2, OptionalLong.of(4), Optional.empty()))));
        assertThat(order.update(1, ROWS, true)).isFalse();
        assertThat(order.sorted()).isTrue();
        assertThat(shown(order, ROWS)).containsExactly("a", "b", "c", "d");
    }

    @Test
    void aListPastTheCapIsRefusedAndKeepsItsOrder() throws RpcException {
        ListOrder<Row> order = new ListOrder<>(Map.of(ListColumn.TERM, Comparator.comparing(Row::term)), 3);
        order.sort(1, ListColumn.TERM, false);

        assertThat(order.update(1, ROWS, false)).isFalse();
        ListSorting sorting =
                order.view(OptionalLong.empty()).orElseThrow().sorting().orElseThrow();
        assertThat(sorting.refused()).isPresent();
        assertThat(sorting.refused().orElseThrow().key()).isEqualTo("client-sort-too-many");
        assertThat(order.update(1, ROWS, true)).isFalse();
        assertThat(order.sorted()).isFalse();
        assertThat(shown(order, ROWS)).containsExactly("b", "a", "c", "d");
    }

    @Test
    void anotherListGoesBackToItsOwnOrder() throws RpcException {
        ListOrder<Row> order = order();
        order.sort(1, ListColumn.TERM, true);
        order.update(1, ROWS, true);

        assertThat(order.update(2, ROWS, true)).isFalse();

        assertThat(order.sorted()).isFalse();
        assertThat(order.view(OptionalLong.empty())).isEmpty();
        assertThat(shown(order, ROWS)).containsExactly("b", "a", "c", "d");
    }

    @Test
    void rowsThatComeLaterAreSortedIn() throws RpcException {
        ListOrder<Row> order = order();
        order.sort(1, ListColumn.TERM, false);
        order.update(1, ROWS.subList(0, 3), true);

        order.update(1, ROWS, true);

        assertThat(shown(order, ROWS)).containsExactly("a", "b", "c", "d");
    }

    @Test
    void noColumnIsTheOwnOrderAndStopsALoad() throws RpcException {
        ListOrder<Row> order = order();
        order.sort(1, ListColumn.TERM, false);
        assertThat(order.update(1, ROWS.subList(0, 2), false)).isTrue();

        order.sort(1, null, false);

        assertThat(order.update(1, ROWS.subList(0, 2), false)).isFalse();
        assertThat(order.view(OptionalLong.empty())).isEmpty();
    }

    @Test
    void rowsWithoutAValueComeLastEitherWay() throws RpcException {
        ListOrder<Row> order = order().without(ListColumn.DOC_FREQ, row -> row.docs() == 3);

        order.sort(1, ListColumn.DOC_FREQ, false);
        order.update(1, ROWS, true);
        assertThat(shown(order, ROWS)).containsExactly("d", "a", "b", "c");
        order.sort(1, ListColumn.DOC_FREQ, true);
        order.update(1, ROWS, true);
        assertThat(shown(order, ROWS)).containsExactly("a", "d", "b", "c");
    }

    @Test
    void aColumnInTheOwnOrderTurnsItAround() throws RpcException {
        ListOrder<Row> order = new ListOrder<>(Map.of(ListColumn.RANK, ListOrder.<Row>own()));

        order.sort(1, ListColumn.RANK, true);
        order.update(1, ROWS, true);

        assertThat(shown(order, ROWS)).containsExactly("d", "c", "a", "b");
    }

    @Test
    void aColumnTheListDoesntShowIsRefused() {
        assertThatThrownBy(() -> order().sort(1, ListColumn.SCORE, false))
                .isInstanceOfSatisfying(
                        RpcException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_PARAMS));
    }

    @Test
    void aTreeSortsItsSiblingsUnderTheirParent() throws RpcException {
        record Node(String name, int depth) {}
        List<Node> tree = List.of(
                new Node("r1", 0),
                new Node("b", 1),
                new Node("b2", 2),
                new Node("a", 1),
                new Node("r0", 0),
                new Node("z", 1));
        ListOrder<Node> order =
                new ListOrder<Node>(Map.of(ListColumn.NODE, Comparator.comparing(Node::name))).tree(Node::depth);

        order.sort(1, ListColumn.NODE, false);
        order.update(1, tree, true);

        assertThat(order.rows(tree, new Slice(0, tree.size())).stream().map(Node::name))
                .containsExactly("r0", "z", "r1", "a", "b", "b2");
        assertThat(IntStream.range(0, tree.size()).map(order::position)).containsExactly(2, 4, 5, 3, 0, 1);
    }
}
