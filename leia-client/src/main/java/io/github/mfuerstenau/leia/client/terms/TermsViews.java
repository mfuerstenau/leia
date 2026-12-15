package io.github.mfuerstenau.leia.client.terms;

import io.github.mfuerstenau.leia.client.session.ListOrder;
import io.github.mfuerstenau.leia.client.session.Slice;
import io.github.mfuerstenau.leia.client.terms.TermsModel.FieldRow;
import io.github.mfuerstenau.leia.client.terms.TermsModel.PostingList;
import io.github.mfuerstenau.leia.client.terms.TermsModel.TermList;
import io.github.mfuerstenau.leia.client.values.DocValuesNumbers;
import io.github.mfuerstenau.leia.client.values.Optionals;
import io.github.mfuerstenau.leia.protocol.app.terms.KnnGraphRow;
import io.github.mfuerstenau.leia.protocol.app.terms.KnnGraphRowKind;
import io.github.mfuerstenau.leia.protocol.app.terms.PointTreeRow;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsColumn;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocValueList;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocValueNumber;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocValues;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocValuesComparison;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocValuesStats;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocument;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocumentKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsFieldRow;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsHit;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsKnnGraph;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsOpen;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsPointLeaf;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsPointTree;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsPostingList;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsTermList;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueEntry;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesComparison;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesStats;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphNode;
import io.github.mfuerstenau.leia.protocol.points.LeafPoint;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.terms.Posting;
import io.github.mfuerstenau.leia.protocol.terms.TermEntry;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/**
 * The terms screen's view (ADR 0140, ADR 0141): {@link #of} makes it from the model, as the terms
 * screen's session hands it out, each long list as a window around its selection; the rest reads it,
 * for a frontend in Java that draws it.
 */
public final class TermsViews {

    private TermsViews() {}

    /** The window of {@code size} rows around row {@code selected}, {@code window} rows on either side. */
    static Slice slice(int selected, int size, int window) {
        return Slice.around(selected, size, window);
    }

    /**
     * What {@code model} shows, as version {@code version} of session {@code session}'s view, each long
     * list from {@code window} rows before its selection to as many after it.
     */
    public static TermsView of(TermsModel model, long session, long version, int window) {
        TermsOrders orders = new TermsOrders();
        orders.update(model);
        return of(model, session, version, window, orders);
    }

    /** What {@code model} shows, its lists in the orders of {@code orders}, brought up to it (ADR 0170). */
    static TermsView of(TermsModel model, long session, long version, int window, TermsOrders orders) {
        List<TermsFieldRow> rows = model.fields().stream()
                .map(row -> new TermsFieldRow(row.field(), row.kind()))
                .toList();
        TermsRowKind kind = model.selectedRow().map(FieldRow::kind).orElse(null);
        Long filter = model.filter();
        boolean terms = kind == TermsRowKind.TERMS;
        return new TermsView(
                session,
                version,
                rows,
                rows.isEmpty() ? OptionalInt.empty() : OptionalInt.of(model.fieldRow()),
                model.focus(),
                filter == null ? OptionalLong.empty() : OptionalLong.of(filter),
                model.onlyFiltered(),
                Optional.ofNullable(model.note()),
                model.loading(),
                model.awaitingTree(),
                model.stepping(),
                model.canSeek(),
                terms
                        ? Optional.ofNullable(model.terms()).map(list -> termList(list, window, orders.terms))
                        : Optional.empty(),
                terms
                        ? Optional.ofNullable(model.postings()).map(list -> postingList(list, window, orders.postings))
                        : Optional.empty(),
                kind == TermsRowKind.POINTS
                        ? Optional.ofNullable(model.pointTree()).map(tree -> pointTree(tree, window, orders))
                        : Optional.empty(),
                kind == TermsRowKind.GRAPH
                        ? Optional.ofNullable(model.knnTree()).map(tree -> graph(tree, window, orders.graph))
                        : Optional.empty(),
                open(model, kind),
                terms ? model.hit().map(TermsViews::hit) : Optional.empty(),
                document(model, kind),
                terms ? model.searchedTerm() : Optional.empty(),
                model.selectedField().map(IndexField::name),
                model.selectedDocValuesField().map(field -> docValues(model, field, window, orders.values)));
    }

    /** The window of {@code size} rows around the row of own index {@code centre}, in {@code order}'s positions. */
    private static Slice slice(ListOrder<?> order, int centre, int size, int window) {
        return slice(order.position(centre), size, window);
    }

    private static TermsDocValues docValues(
            TermsModel model, IndexField field, int window, ListOrder<DocValueEntry> order) {
        DocValuesRows rows = model.docValues();
        boolean sorted = model.selectedSortedField().isPresent();
        DocValuesRows.ValueList list = rows.values();
        Optional<TermsDocValueList> values = Optional.empty();
        if (sorted && list != null && list.field().equals(field.name())) {
            Slice slice = slice(
                    order,
                    list.anchor.centre(list.list(), list.selected()),
                    list.entries().size(),
                    window);
            values = Optional.of(new TermsDocValueList(
                    list.field(),
                    Optional.ofNullable(list.from()),
                    list.list(),
                    slice.from(),
                    list.entries().size(),
                    order.rows(list.entries(), slice),
                    list.next() != null,
                    Optional.ofNullable(list.error()),
                    order.position(list.selected()),
                    order.view(OptionalLong.empty())));
        }
        DocValuesNumber number = rows.number();
        return new TermsDocValues(
                field.name(),
                field.docValuesType(),
                values,
                number,
                Optional.ofNullable(rows.stats(field.name())).map(job -> stats(job, number)),
                Optional.ofNullable(rows.comparison(field.name())).map(TermsViews::comparison),
                sorted,
                model.searchedDocValue());
    }

    private static TermsDocValuesStats stats(DocValuesRows.Job<DocValuesStats> job, DocValuesNumber number) {
        DocValuesStats stats = job.outcome();
        List<TermsDocValueNumber> numbers = stats == null
                ? List.of()
                : stats.topNumbers().stream()
                        .map(top -> new TermsDocValueNumber(
                                top.value(), DocValuesNumbers.format(number, top.value()), top.documents()))
                        .toList();
        return new TermsDocValuesStats(
                job.running(),
                job.progress(),
                Optional.ofNullable(stats),
                numbers,
                stats == null || stats.min().isEmpty()
                        ? Optional.empty()
                        : Optional.of(
                                DocValuesNumbers.format(number, stats.min().getAsLong())),
                stats == null || stats.max().isEmpty()
                        ? Optional.empty()
                        : Optional.of(
                                DocValuesNumbers.format(number, stats.max().getAsLong())),
                Optional.ofNullable(job.error()));
    }

    private static TermsDocValuesComparison comparison(DocValuesRows.Job<DocValuesComparison> job) {
        DocValuesComparison comparison = job.outcome();
        return new TermsDocValuesComparison(
                job.running(),
                job.progress(),
                Optional.ofNullable(comparison),
                Optional.ofNullable(comparison).map(DocValuesRows::summary),
                Optional.ofNullable(job.error()));
    }

    private static TermsTermList termList(TermList list, int window, ListOrder<TermEntry> order) {
        Slice slice = slice(
                order,
                list.anchor.centre(list.list(), list.selected()),
                list.entries().size(),
                window);
        return new TermsTermList(
                list.field(),
                Optional.ofNullable(list.from()),
                list.list(),
                slice.from(),
                list.entries().size(),
                order.rows(list.entries(), slice),
                list.next() != null,
                Optional.ofNullable(list.error()),
                order.position(list.selected()),
                order.view(OptionalLong.empty()));
    }

    private static TermsPostingList postingList(PostingList list, int window, ListOrder<Posting> order) {
        Slice slice = slice(
                order,
                list.anchor.centre(list.list(), list.selected()),
                list.postings().size(),
                window);
        return new TermsPostingList(
                list.field(),
                list.term(),
                Optional.ofNullable(list.filter()),
                list.docFreq(),
                list.list(),
                slice.from(),
                list.postings().size(),
                order.rows(list.postings(), slice),
                list.nextDoc() != null,
                Optional.ofNullable(list.error()),
                order.position(list.selected()),
                order.view(OptionalLong.of(list.docFreq())));
    }

    private static TermsPointTree pointTree(PointTree tree, int window, TermsOrders orders) {
        ListOrder<PointTree.Node> order = orders.cells;
        List<PointTree.Node> visible = tree.visible();
        int selected = order.position(Math.clamp(tree.selected(), 0, Math.max(0, visible.size() - 1)));
        Slice slice = slice(order, tree.anchor.centre(tree.serial(), tree.selected()), visible.size(), window);
        List<PointTreeRow> rows =
                order.rows(visible, slice).stream().map(TermsViews::pointRow).toList();
        PointTree.Node leaf = tree.leaf();
        List<LeafPoint> points = leaf == null ? null : leaf.points();
        Optional<TermsPointLeaf> shown = Optional.empty();
        if (leaf != null && points != null) {
            ListOrder<LeafPoint> pointOrder = orders.points;
            Slice pointSlice = slice(
                    pointOrder, tree.pointAnchor.centre(tree.leafList(), tree.pointSelected()), points.size(), window);
            shown = Optional.of(new TermsPointLeaf(
                    leaf.segment(),
                    leaf.path(),
                    leaf.size(),
                    tree.leafList(),
                    pointSlice.from(),
                    points.size(),
                    pointOrder.rows(points, pointSlice),
                    leaf.pointsCut(),
                    pointOrder.position(tree.pointSelected()),
                    pointOrder.view(OptionalLong.empty())));
        }
        return new TermsPointTree(
                tree.field(),
                Optional.ofNullable(tree.tree()),
                Optional.ofNullable(tree.error()),
                tree.serial(),
                slice.from(),
                visible.size(),
                rows,
                selected,
                shown,
                order.view(OptionalLong.empty()));
    }

    private static PointTreeRow pointRow(PointTree.Node node) {
        return new PointTreeRow(
                node.segment(),
                node.path(),
                Optional.ofNullable(node.name()),
                node.min(),
                node.max(),
                node.size(),
                Optional.ofNullable(node.leaf()),
                node.expanded(),
                node.loading(),
                Optional.ofNullable(node.error()));
    }

    private static TermsKnnGraph graph(KnnGraphTree tree, int window, ListOrder<KnnGraphTree.Item> order) {
        List<KnnGraphTree.Item> visible = tree.visible();
        int selected = order.position(Math.clamp(tree.selected(), 0, Math.max(0, visible.size() - 1)));
        Slice slice = slice(order, tree.anchor.centre(tree.serial(), tree.selected()), visible.size(), window);
        Optional<KnnGraphTree.Shown> shown = tree.shown();
        return new TermsKnnGraph(
                tree.field(),
                Optional.ofNullable(tree.graph()),
                Optional.ofNullable(tree.error()),
                tree.serial(),
                slice.from(),
                visible.size(),
                order.rows(visible, slice).stream().map(TermsViews::graphRow).toList(),
                selected,
                shown.map(KnnGraphTree.Shown::node),
                shown.map(KnnGraphTree.Shown::list).orElse(0L),
                shown.map(KnnGraphTree.Shown::selected).orElse(0),
                tree.path().stream().map(step -> step.node().node().ord()).toList(),
                Optional.ofNullable(tree.nodeError()),
                order.view(OptionalLong.empty()));
    }

    private static KnnGraphRow graphRow(KnnGraphTree.Item item) {
        return switch (item) {
            case KnnGraphTree.Item.SegmentItem segment ->
                new KnnGraphRow(
                        KnnGraphRowKind.SEGMENT,
                        segment.segment().info().segment(),
                        Optional.of(segment.segment().info()),
                        segment.segment().expanded(),
                        OptionalInt.empty(),
                        0,
                        0,
                        Optional.empty(),
                        false,
                        Optional.empty());
            case KnnGraphTree.Item.EntryItem entry ->
                new KnnGraphRow(
                        KnnGraphRowKind.ENTRY,
                        entry.segment().info().segment(),
                        Optional.empty(),
                        false,
                        OptionalInt.empty(),
                        0,
                        0,
                        Optional.of(entry.node()),
                        false,
                        Optional.empty());
            case KnnGraphTree.Item.LevelItem levelItem -> {
                KnnGraphTree.Level level = levelItem.level();
                yield new KnnGraphRow(
                        KnnGraphRowKind.LEVEL,
                        level.segment(),
                        Optional.empty(),
                        level.expanded(),
                        OptionalInt.of(level.number()),
                        level.total(),
                        level.nodes().size(),
                        Optional.empty(),
                        level.loading(),
                        Optional.ofNullable(level.error()));
            }
            case KnnGraphTree.Item.NodeItem node ->
                new KnnGraphRow(
                        KnnGraphRowKind.NODE,
                        node.level().segment(),
                        Optional.empty(),
                        false,
                        OptionalInt.of(node.level().number()),
                        node.level().total(),
                        node.level().nodes().size(),
                        Optional.of(node.node()),
                        false,
                        Optional.empty());
            case KnnGraphTree.Item.MoreItem more ->
                new KnnGraphRow(
                        KnnGraphRowKind.MORE,
                        more.level().segment(),
                        Optional.empty(),
                        false,
                        OptionalInt.of(more.level().number()),
                        more.level().total(),
                        more.level().nodes().size(),
                        Optional.empty(),
                        more.level().loading(),
                        Optional.empty());
        };
    }

    /** What Enter does on the focused column, as the selected row shows. */
    private static TermsOpen open(TermsModel model, @Nullable TermsRowKind kind) {
        if (kind == null) {
            return TermsOpen.NONE;
        }
        TermsColumn focus = model.focus();
        if (focus == TermsColumn.FIELDS) {
            return TermsOpen.FOCUS_RIGHT;
        }
        return switch (kind) {
            case GRAPH -> model.graphShown() ? TermsOpen.OPEN : TermsOpen.NONE;
            case POINTS -> {
                PointTree tree = model.pointTree();
                if (tree == null) {
                    yield focus == TermsColumn.TERMS ? TermsOpen.FOCUS_RIGHT : TermsOpen.NONE;
                }
                if (focus == TermsColumn.TERMS) {
                    yield TermsOpen.OPEN;
                }
                yield tree.selectedPoint().isPresent() ? TermsOpen.DOCUMENT : TermsOpen.NONE;
            }
            case TERMS -> {
                if (focus == TermsColumn.TERMS) {
                    yield TermsOpen.FOCUS_RIGHT;
                }
                yield model.hit().isPresent() ? TermsOpen.DOCUMENT : TermsOpen.NONE;
            }
            // A value's documents are a search's (ADR 0167), which the view's docValues.search hands over.
            case DOC_VALUES -> TermsOpen.NONE;
        };
    }

    /** The document the focused selection points at. */
    private static Optional<TermsDocument> document(TermsModel model, @Nullable TermsRowKind kind) {
        if (kind == null) {
            return Optional.empty();
        }
        TermsColumn focus = model.focus();
        return switch (kind) {
            case TERMS ->
                focus == TermsColumn.POSTINGS
                        ? model.hit().map(hit -> new TermsDocument(TermsDocumentKind.POSTING, hit.field(), hit.docId()))
                        : Optional.empty();
            case POINTS -> {
                PointTree tree = model.pointTree();
                if (tree == null || focus != TermsColumn.POSTINGS) {
                    yield Optional.empty();
                }
                yield tree.selectedPoint()
                        .map(point -> new TermsDocument(TermsDocumentKind.POINT, tree.field(), point.docId()));
            }
            case GRAPH -> {
                KnnGraphTree tree = model.knnTree();
                if (tree == null || !model.graphShown()) {
                    yield Optional.empty();
                }
                yield model.graphNode()
                        .map(KnnGraphNode::docId)
                        .map(docId -> new TermsDocument(TermsDocumentKind.VECTOR, tree.field(), docId));
            }
            case DOC_VALUES -> Optional.empty();
        };
    }

    private static TermsHit hit(TermHit hit) {
        return new TermsHit(
                hit.field(),
                hit.term(),
                hit.docId(),
                hit.index(),
                hit.docFreq(),
                hit.freq() == null ? OptionalInt.empty() : OptionalInt.of(hit.freq()));
    }

    /** The view's selected posting, as the documents screen takes it. */
    public static Optional<TermHit> hit(TermsView view) {
        return view.hit()
                .map(hit -> new TermHit(
                        hit.field(),
                        hit.term(),
                        hit.docId(),
                        hit.index(),
                        hit.docFreq(),
                        Optionals.orNull(hit.freq())));
    }

    /** The row of the fields column that is selected, if there is one. */
    public static Optional<TermsFieldRow> selectedRow(TermsView view) {
        return view.selectedRow().stream().mapToObj(row -> view.rows().get(row)).findFirst();
    }
}
