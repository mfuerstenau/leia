package io.github.mfuerstenau.leia.client.terms;

import io.github.mfuerstenau.leia.client.session.ScrollAnchor;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphNodeResult;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphNodesResult;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphResult;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphLevel;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphNeighbour;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphNode;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphSegment;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphShape;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The HNSW graphs of a KNN vector field on the terms screen, as its model holds it (ADR 0136, ADR 0085): a row per segment and, below
 * an expanded one, its entry node and its levels, top first, each of which expands to its nodes,
 * fetched a page at a time. On the right, the neighbours of the node last opened, by level; a walk
 * from neighbour to neighbour keeps the nodes it went through, for {@code <} to go back.
 */
public final class KnnGraphTree {

    /** A segment's graph. */
    public static final class Segment {

        final KnnGraphSegment info;

        /** Its levels, top first; empty without a graph. */
        final List<Level> levels;

        boolean expanded;

        Segment(KnnGraphSegment info) {
            this.info = info;
            List<Level> topFirst = new ArrayList<>();
            info.shape().ifPresent(shape -> {
                for (int level = shape.levelSizes().size() - 1; level >= 0; level--) {
                    topFirst.add(
                            new Level(info.segment(), level, shape.levelSizes().get(level)));
                }
            });
            this.levels = List.copyOf(topFirst);
        }

        public KnnGraphSegment info() {
            return info;
        }

        public List<Level> levels() {
            return levels;
        }

        public boolean expanded() {
            return expanded;
        }
    }

    /** A level of a segment's graph, and its nodes as far as they are fetched. */
    public static final class Level {

        final int segment;
        final int number;
        final int total;

        /** The nodes fetched, in ordinal order; empty before the first page. */
        final List<KnnGraphNode> nodes = new ArrayList<>();

        boolean expanded;
        boolean loading;

        @Nullable
        Message error;

        Level(int segment, int level, int total) {
            this.segment = segment;
            this.number = level;
            this.total = total;
        }

        public boolean fetched() {
            return !nodes.isEmpty() || total == 0;
        }

        public boolean more() {
            return nodes.size() < total && error == null;
        }

        void loaded(GetKnnGraphNodesResult result) {
            loading = false;
            error = null;
            nodes.addAll(result.nodes());
            expanded = true;
        }

        public int segment() {
            return segment;
        }

        public int number() {
            return number;
        }

        public int total() {
            return total;
        }

        public List<KnnGraphNode> nodes() {
            return Collections.unmodifiableList(nodes);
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

    /** A row of the middle column. */
    public sealed interface Item {

        /** A segment, which expands to its entry node and levels. */
        record SegmentItem(Segment segment) implements Item {}

        /** The entry node of a segment's graph. */
        record EntryItem(Segment segment, KnnGraphNode node) implements Item {}

        /** A level, which expands to its nodes. */
        record LevelItem(Level level) implements Item {}

        /** A node of a level. */
        record NodeItem(Level level, KnnGraphNode node) implements Item {}

        /** The row after the last fetched node of a level that has more. */
        record MoreItem(Level level) implements Item {}
    }

    /** A node whose neighbours are shown, and the selected one among them. */
    public static final class Shown {

        final GetKnnGraphNodeResult node;

        /** The id of this step of the walk (ADR 0141). */
        final long list;

        /** The selected neighbour, an index into {@link #neighbours()}. */
        int selected;

        Shown(GetKnnGraphNodeResult node, long list) {
            this.node = node;
            this.list = list;
        }

        public long list() {
            return list;
        }

        /** The neighbours of every level, top level first, as the right column lists them. */
        public List<KnnGraphNeighbour> neighbours() {
            List<KnnGraphNeighbour> all = new ArrayList<>();
            for (KnnGraphLevel level : node.levels()) {
                all.addAll(level.neighbours());
            }
            return all;
        }

        public Optional<KnnGraphNeighbour> selectedNeighbour() {
            List<KnnGraphNeighbour> all = neighbours();
            return selected < all.size() ? Optional.of(all.get(selected)) : Optional.empty();
        }

        public GetKnnGraphNodeResult node() {
            return node;
        }

        public int selected() {
            return selected;
        }
    }

    /** The serial of the {@code getKnnGraph} call this tree came from; replies for another are dropped. */
    final long serial;

    final String field;

    /** The graphs; null if they could not be fetched. */
    final @Nullable GetKnnGraphResult graph;

    final @Nullable Message error;

    final List<Segment> segments;

    /** The selected visible row. */
    int selected;

    /** Where the frontend scrolled the visible rows to (ADR 0153). */
    final ScrollAnchor anchor = new ScrollAnchor();

    /** The nodes walked through, the last one shown; empty before one is opened. */
    final List<Shown> path = new ArrayList<>();

    /** Why the last node asked for could not be fetched; cleared by the next one. */
    @Nullable
    Message nodeError;

    KnnGraphTree(long serial, String field, GetKnnGraphResult graph) {
        this.serial = serial;
        this.field = field;
        this.graph = graph;
        this.error = null;
        this.segments = graph.segments().stream().map(Segment::new).toList();
    }

    KnnGraphTree(long serial, String field, Message error) {
        this.serial = serial;
        this.field = field;
        this.graph = null;
        this.error = error;
        this.segments = List.of();
    }

    /** The rows shown: the segments, each followed by what of it is expanded. */
    public List<Item> visible() {
        List<Item> rows = new ArrayList<>();
        for (Segment segment : segments) {
            rows.add(new Item.SegmentItem(segment));
            Optional<KnnGraphShape> shape = segment.info.shape();
            if (!segment.expanded || shape.isEmpty()) {
                continue;
            }
            rows.add(new Item.EntryItem(segment, shape.get().entry()));
            for (Level level : segment.levels) {
                rows.add(new Item.LevelItem(level));
                if (level.expanded) {
                    level.nodes.forEach(node -> rows.add(new Item.NodeItem(level, node)));
                    if (level.more()) {
                        rows.add(new Item.MoreItem(level));
                    }
                }
            }
        }
        return rows;
    }

    public Optional<Item> selectedItem() {
        List<Item> rows = visible();
        return selected < rows.size() ? Optional.of(rows.get(selected)) : Optional.empty();
    }

    /** Level {@code level} of segment {@code segment}'s graph. */
    public Optional<Level> level(int segment, int level) {
        return segments.stream()
                .filter(s -> s.info.segment() == segment)
                .flatMap(s -> s.levels.stream())
                .filter(l -> l.number == level)
                .findFirst();
    }

    /** The node whose neighbours are shown. */
    public Optional<Shown> shown() {
        return path.isEmpty() ? Optional.empty() : Optional.of(path.getLast());
    }

    public long serial() {
        return serial;
    }

    public String field() {
        return field;
    }

    public @Nullable GetKnnGraphResult graph() {
        return graph;
    }

    public @Nullable Message error() {
        return error;
    }

    public List<Segment> segments() {
        return segments;
    }

    /** Keeps the selected row among the visible ones, after a collapse took some away. */
    public void clampSelection() {
        selected = Math.min(selected, visible().size() - 1);
    }

    public int selected() {
        return selected;
    }

    public List<Shown> path() {
        return Collections.unmodifiableList(path);
    }

    public @Nullable Message nodeError() {
        return nodeError;
    }
}
