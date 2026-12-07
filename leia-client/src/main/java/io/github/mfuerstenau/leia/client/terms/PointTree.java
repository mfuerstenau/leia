package io.github.mfuerstenau.leia.client.terms;

import io.github.mfuerstenau.leia.client.session.ScrollAnchor;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.points.GetPointCellResult;
import io.github.mfuerstenau.leia.protocol.points.GetPointTreeResult;
import io.github.mfuerstenau.leia.protocol.points.LeafPoint;
import io.github.mfuerstenau.leia.protocol.points.PointCell;
import io.github.mfuerstenau.leia.protocol.points.PointSegment;
import io.github.mfuerstenau.leia.protocol.points.PointValue;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * A point field's BKD tree on the terms screen, as its model holds it (ADR 0136, ADR 0041): a row per segment, and below an expanded
 * one its cells, fetched a level at a time; and the points of the leaf last opened.
 */
public final class PointTree {

    /** A segment's root cell, or a cell below it. */
    public static final class Node {

        final int segment;

        /** The child positions from the segment's root; empty for the root. */
        final List<Integer> path;

        /** The segment's name, for a root; null for the others. */
        final @Nullable String name;

        final PointValue min;
        final PointValue max;
        final long size;

        /** Whether the cell is a leaf; null until the server says, which it does for children. */
        @Nullable
        Boolean leaf;

        /** The children once fetched; null before. */
        @Nullable
        List<Node> children;

        /** The points of a leaf once fetched; null before. */
        @Nullable
        List<LeafPoint> points;

        boolean pointsCut;
        boolean expanded;
        boolean loading;

        @Nullable
        Message error;

        Node(int segment, List<Integer> path, @Nullable String name, PointCell cell) {
            this(segment, path, name, cell.min(), cell.max(), cell.size(), cell.leaf());
        }

        Node(
                int segment,
                List<Integer> path,
                @Nullable String name,
                PointValue min,
                PointValue max,
                long size,
                @Nullable Boolean leaf) {
            this.segment = segment;
            this.path = List.copyOf(path);
            this.name = name;
            this.min = min;
            this.max = max;
            this.size = size;
            this.leaf = leaf;
        }

        public int depth() {
            return path.size();
        }

        /** Takes the cell's children, or its points if it is a leaf. */
        void loaded(GetPointCellResult result) {
            loading = false;
            error = null;
            leaf = result.cell().leaf();
            if (result.cell().leaf()) {
                points = List.copyOf(result.points());
                pointsCut = result.pointsCut();
                return;
            }
            List<Node> nodes = new ArrayList<>();
            for (int i = 0; i < result.children().size(); i++) {
                List<Integer> childPath = new ArrayList<>(path);
                childPath.add(i);
                nodes.add(new Node(segment, childPath, null, result.children().get(i)));
            }
            children = List.copyOf(nodes);
            expanded = true;
        }

        public int segment() {
            return segment;
        }

        public List<Integer> path() {
            return Collections.unmodifiableList(path);
        }

        public @Nullable String name() {
            return name;
        }

        public PointValue min() {
            return min;
        }

        public PointValue max() {
            return max;
        }

        public long size() {
            return size;
        }

        public @Nullable Boolean leaf() {
            return leaf;
        }

        public @Nullable List<Node> children() {
            return children;
        }

        public @Nullable List<LeafPoint> points() {
            return points;
        }

        public boolean pointsCut() {
            return pointsCut;
        }

        public boolean expanded() {
            return expanded;
        }

        public boolean loading() {
            return loading;
        }

        public @Nullable Message error() {
            return error;
        }
    }

    /** The serial of the {@code getPointTree} call this tree came from; replies for another are dropped. */
    final long serial;

    final String field;

    /** The tree; null if it could not be fetched. */
    final @Nullable GetPointTreeResult tree;

    final @Nullable Message error;

    final List<Node> segments;

    /** The selected visible row. */
    int selected;

    /** The leaf whose points are shown; null before one is opened. */
    @Nullable
    Node leaf;

    int pointSelected;

    /** Where the frontend scrolled the visible rows and the leaf's points to (ADR 0153). */
    final ScrollAnchor anchor = new ScrollAnchor();

    final ScrollAnchor pointAnchor = new ScrollAnchor();

    /** The id of the shown leaf's points (ADR 0141); 0 before one is opened. */
    long leafList;

    PointTree(long serial, String field, GetPointTreeResult tree) {
        this.serial = serial;
        this.field = field;
        this.tree = tree;
        this.error = null;
        this.segments = tree.segments().stream().map(PointTree::root).toList();
    }

    PointTree(long serial, String field, Message error) {
        this.serial = serial;
        this.field = field;
        this.tree = null;
        this.error = error;
        this.segments = List.of();
    }

    private static Node root(PointSegment segment) {
        return new Node(
                segment.segment(),
                List.of(),
                segment.name().orElse(null),
                segment.min(),
                segment.max(),
                segment.size(),
                null);
    }

    /** The rows shown: the segments, each followed by its cells as far as it is expanded. */
    public List<Node> visible() {
        List<Node> rows = new ArrayList<>();
        for (Node segment : segments) {
            addVisible(segment, rows);
        }
        return rows;
    }

    private static void addVisible(Node node, List<Node> rows) {
        rows.add(node);
        if (node.expanded && node.children != null) {
            for (Node child : node.children) {
                addVisible(child, rows);
            }
        }
    }

    public Optional<Node> selectedNode() {
        List<Node> rows = visible();
        return selected < rows.size() ? Optional.of(rows.get(selected)) : Optional.empty();
    }

    /** The node of a segment at a path, if it is in the tree as far as fetched. */
    public Optional<Node> find(int segment, List<Integer> path) {
        Node node =
                segments.stream().filter(s -> s.segment == segment).findFirst().orElse(null);
        for (int i = 0; node != null && i < path.size(); i++) {
            int child = path.get(i);
            node = node.children != null && child < node.children.size() ? node.children.get(child) : null;
        }
        return Optional.ofNullable(node);
    }

    /** The selected point of the shown leaf. */
    public Optional<LeafPoint> selectedPoint() {
        Node shown = leaf;
        List<LeafPoint> points = shown == null ? null : shown.points;
        return points != null && pointSelected < points.size()
                ? Optional.of(points.get(pointSelected))
                : Optional.empty();
    }

    /** Shows the points of {@code node}, a fetched leaf, as list {@code list}. */
    void showLeaf(Node node, long list) {
        leaf = node;
        leafList = list;
        pointSelected = 0;
    }

    public long serial() {
        return serial;
    }

    public String field() {
        return field;
    }

    public @Nullable GetPointTreeResult tree() {
        return tree;
    }

    public @Nullable Message error() {
        return error;
    }

    public List<Node> segments() {
        return segments;
    }

    /** Keeps the selected row among the visible ones, after a collapse took some away. */
    public void clampSelection() {
        selected = Math.min(selected, visible().size() - 1);
    }

    public int selected() {
        return selected;
    }

    public @Nullable Node leaf() {
        return leaf;
    }

    public int pointSelected() {
        return pointSelected;
    }

    /** The id of the shown leaf's points (ADR 0141); 0 before one is opened. */
    public long leafList() {
        return leafList;
    }
}
