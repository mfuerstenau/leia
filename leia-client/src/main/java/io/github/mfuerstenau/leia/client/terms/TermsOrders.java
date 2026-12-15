package io.github.mfuerstenau.leia.client.terms;

import io.github.mfuerstenau.leia.client.session.ListOrder;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.session.ListColumn;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsColumn;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueEntry;
import io.github.mfuerstenau.leia.protocol.points.LeafPoint;
import io.github.mfuerstenau.leia.protocol.terms.Posting;
import io.github.mfuerstenau.leia.protocol.terms.TermEntry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The orders of the terms screen's lists (ADR 0170), each sorted whole in the client: the terms, a
 * sorted field's doc values, a BKD tree's cells and an HNSW graph's rows on {@code TERMS}; the
 * postings and a leaf's points on {@code POSTINGS}. A seek, another field or another term is another
 * list, which goes back to its own order.
 */
final class TermsOrders {

    final ListOrder<TermEntry> terms = new ListOrder<TermEntry>(Map.of(
                    ListColumn.TERM, Comparator.comparing(TermEntry::term),
                    ListColumn.DOC_FREQ, Comparator.comparingInt(TermEntry::docFreq),
                    ListColumn.TOTAL_TERM_FREQ, Comparator.comparingLong(TermEntry::totalTermFreq)))
            // A field without frequencies has none (-1).
            .without(ListColumn.TOTAL_TERM_FREQ, entry -> entry.totalTermFreq() < 0);

    final ListOrder<Posting> postings = new ListOrder<Posting>(Map.of(
                    ListColumn.DOC, Comparator.comparingInt(Posting::docId),
                    ListColumn.FREQ,
                            Comparator.comparingInt(posting -> posting.freq().orElse(0))))
            .without(ListColumn.FREQ, posting -> posting.freq().isEmpty());

    final ListOrder<DocValueEntry> values = new ListOrder<>(Map.of(
            ListColumn.VALUE, Comparator.comparing(entry -> entry.value().value()),
            ListColumn.SEGMENTS, Comparator.comparingInt(DocValueEntry::segments)));

    final ListOrder<PointTree.Node> cells = new ListOrder<PointTree.Node>(Map.of(
                    ListColumn.CELL,
                    TermsOrders.cellOrder(),
                    ListColumn.POINTS,
                    Comparator.comparingLong(PointTree.Node::size)))
            .tree(PointTree.Node::depth);

    final ListOrder<LeafPoint> points = new ListOrder<>(Map.of(
            ListColumn.DOC, Comparator.comparingInt(LeafPoint::docId),
            ListColumn.VALUE, Comparator.comparing(point -> point.value().dimensions(), TermsOrders::lexically)));

    final ListOrder<KnnGraphTree.Item> graph = new ListOrder<KnnGraphTree.Item>(
                    Map.of(ListColumn.NODE, TermsOrders.graphOrder()))
            .tree(TermsOrders::graphDepth);

    /** A cell by its segment's name, then by its path in the tree. */
    private static Comparator<PointTree.Node> cellOrder() {
        return Comparator.comparing((PointTree.Node node) -> Objects.requireNonNullElse(node.name(), ""))
                .thenComparingInt(PointTree.Node::segment)
                .thenComparing(PointTree.Node::path, TermsOrders::lexically);
    }

    private static <T extends Comparable<? super T>> int lexically(List<T> a, List<T> b) {
        for (int i = 0; i < Math.min(a.size(), b.size()); i++) {
            int ordering = a.get(i).compareTo(b.get(i));
            if (ordering != 0) {
                return ordering;
            }
        }
        return Integer.compare(a.size(), b.size());
    }

    /** A graph's rows among their siblings: segments by name, levels by number, nodes by ord. */
    private static Comparator<KnnGraphTree.Item> graphOrder() {
        return Comparator.comparing(TermsOrders::graphKey);
    }

    private static String graphKey(KnnGraphTree.Item item) {
        return switch (item) {
            case KnnGraphTree.Item.SegmentItem segment ->
                "%010d".formatted(segment.segment().info().segment());
            // The entry point stays before the levels, and More after the nodes, either way.
            case KnnGraphTree.Item.EntryItem entry -> "";
            case KnnGraphTree.Item.LevelItem level ->
                "%010d".formatted(level.level().number());
            case KnnGraphTree.Item.NodeItem node ->
                "%010d".formatted(node.node().ord());
            case KnnGraphTree.Item.MoreItem more -> "~";
        };
    }

    private static int graphDepth(KnnGraphTree.Item item) {
        return switch (item) {
            case KnnGraphTree.Item.SegmentItem segment -> 0;
            case KnnGraphTree.Item.EntryItem entry -> 1;
            case KnnGraphTree.Item.LevelItem level -> 1;
            case KnnGraphTree.Item.NodeItem node -> 2;
            case KnnGraphTree.Item.MoreItem more -> 2;
        };
    }

    /** The order of the list {@code column} shows for the selected field, or null for its fields. */
    @Nullable
    ListOrder<?> of(TermsModel model, TermsColumn column) {
        return switch (column) {
            case FIELDS -> null;
            case TERMS -> {
                if (model.showsDocValues()) {
                    yield values;
                }
                if (model.showsGraph()) {
                    yield graph;
                }
                yield model.showsPoints() ? cells : terms;
            }
            case POSTINGS -> {
                if (model.showsGraph()) {
                    // A node's neighbours come whole, and the frontend sorts them.
                    yield null;
                }
                yield model.showsPoints() ? points : postings;
            }
        };
    }

    /**
     * Sorts the list {@code column} shows, or back to its own order.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a column the list doesn't show, or a list that
     *     sorts in the frontend
     */
    void sort(TermsModel model, TermsColumn column, @Nullable ListColumn by, boolean descending) throws RpcException {
        ListOrder<?> order = of(model, column);
        if (order == null) {
            throw new RpcException(
                    io.github.mfuerstenau.leia.protocol.ErrorCode.INVALID_PARAMS,
                    "the " + column + " column's rows come whole; the frontend sorts them");
        }
        order.sort(listOf(model, order), by, descending);
    }

    /** The id of the list {@code order} is for, as the model shows it now. */
    private long listOf(TermsModel model, ListOrder<?> order) {
        if (order == terms) {
            return model.terms() == null
                    ? -1
                    : Objects.requireNonNull(model.terms()).list();
        }
        if (order == postings) {
            return model.postings() == null
                    ? -1
                    : Objects.requireNonNull(model.postings()).list();
        }
        if (order == values) {
            DocValuesRows.ValueList list = model.docValues().values();
            return list == null ? -1 : list.list();
        }
        if (order == cells) {
            return model.pointTree() == null
                    ? -1
                    : Objects.requireNonNull(model.pointTree()).serial();
        }
        if (order == points) {
            return model.pointTree() == null
                    ? -1
                    : Objects.requireNonNull(model.pointTree()).leafList();
        }
        return model.knnTree() == null
                ? -1
                : Objects.requireNonNull(model.knnTree()).serial();
    }

    /**
     * Brings every order up to the model's lists; answers the columns whose list the session should
     * load a page more of, for a sort.
     */
    List<TermsColumn> update(TermsModel model) {
        List<TermsColumn> more = new ArrayList<>();
        TermsModel.TermList termList = model.terms();
        if (termList != null
                && terms.update(
                        termList.list(), termList.entries(), termList.next() == null || termList.error() != null)
                && of(model, TermsColumn.TERMS) == terms) {
            more.add(TermsColumn.TERMS);
        }
        TermsModel.PostingList postingList = model.postings();
        if (postingList != null
                && postings.update(
                        postingList.list(),
                        postingList.postings(),
                        postingList.nextDoc() == null || postingList.error() != null)
                && of(model, TermsColumn.POSTINGS) == postings) {
            more.add(TermsColumn.POSTINGS);
        }
        DocValuesRows.ValueList valueList = model.docValues().values();
        if (valueList != null
                && values.update(
                        valueList.list(), valueList.entries(), valueList.next() == null || valueList.error() != null)
                && of(model, TermsColumn.TERMS) == values) {
            more.add(TermsColumn.TERMS);
        }
        PointTree tree = model.pointTree();
        if (tree != null) {
            cells.update(tree.serial(), tree.visible(), true);
            PointTree.Node leaf = tree.leaf();
            List<LeafPoint> leafPoints = leaf == null ? null : leaf.points();
            if (leafPoints != null) {
                points.update(tree.leafList(), leafPoints, true);
            }
        }
        KnnGraphTree knn = model.knnTree();
        if (knn != null) {
            graph.update(knn.serial(), knn.visible(), true);
        }
        return more;
    }
}
