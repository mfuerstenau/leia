package io.github.mfuerstenau.leia.client.session;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.ListColumn;
import io.github.mfuerstenau.leia.protocol.app.session.ListSort;
import io.github.mfuerstenau.leia.protocol.app.session.ListSorting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import org.jspecify.annotations.Nullable;

/**
 * A list of a view sorted whole in the client (ADR 0170): in its own order until a column is asked
 * for; then, once its rows are all loaded, in that column's order, its own order breaking ties, and
 * again as rows come. A list that isn't loaded whole asks its session for the rest first, a page at a
 * time, up to a cap past which it refuses, and keeps its own order. Another list, which a seek or
 * another field makes, goes back to the own order.
 *
 * <p>The model keeps the rows in their own order, and the selection as their own index; a view's
 * window, offset and selection are positions in the order shown, which {@link #position} and {@link
 * #natural} map between, and so are the rows a frontend selects and scrolls to.
 *
 * @param <R> a row
 */
public final class ListOrder<R> {

    /** The list's own order, as a column such as a hit's rank sorts by it. */
    private static final Comparator<Object> OWN = new Own();

    /** The list's own order: every row ties, and their own indexes decide. */
    private static final class Own implements Comparator<Object> {
        @Override
        @SuppressWarnings("UnusedVariable") // Every row ties: neither is read.
        public int compare(Object a, Object b) {
            return 0;
        }
    }

    /** A column in the list's own order, such as a hit's rank: descending turns it around. */
    @SuppressWarnings("unchecked")
    public static <R> Comparator<R> own() {
        return (Comparator<R>) OWN;
    }

    /** The most rows a list is loaded and sorted whole to; past them it refuses. */
    public static final int MAX_ROWS = 1_000_000;

    private final Map<ListColumn, Comparator<? super R>> columns;
    private final int maxRows;
    private @Nullable ToIntFunction<? super R> depth;
    private final Map<ListColumn, Predicate<? super R>> without = new EnumMap<>(ListColumn.class);

    /** The list the order is for; another one goes back to the own order. */
    private long list = Long.MIN_VALUE;

    private @Nullable ListColumn column;
    private boolean descending;

    /** Why the list can't be sorted; it keeps its own order then. */
    private @Nullable Message refused;

    /** The rows by position, and each row's position; null in the own order. */
    private int @Nullable [] naturals;

    private int @Nullable [] positions;

    /** The rows loaded when the order was asked for or last updated. */
    private int loaded;

    /** A list whose columns sort by these comparators; any other column is refused. */
    public ListOrder(Map<ListColumn, ? extends Comparator<? super R>> columns) {
        this(columns, MAX_ROWS);
    }

    /** A list that refuses past {@code maxRows} rows. */
    ListOrder(Map<ListColumn, ? extends Comparator<? super R>> columns, int maxRows) {
        this.columns = new EnumMap<>(ListColumn.class);
        this.columns.putAll(columns);
        this.maxRows = maxRows;
    }

    /** The rows {@code none} holds have no value in {@code column}: they come last either way. */
    public ListOrder<R> without(ListColumn column, Predicate<? super R> none) {
        without.put(column, none);
        return this;
    }

    /** The rows are a tree in pre-order, each with its depth: siblings sort under their parent. */
    public ListOrder<R> tree(ToIntFunction<? super R> depth) {
        this.depth = depth;
        return this;
    }

    /**
     * Sorts list {@code list} by {@code column}, or back to its own order with null; the next {@link
     * #update} orders it, or says it needs its rows loaded whole first.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a column the list doesn't show
     */
    public void sort(long list, @Nullable ListColumn column, boolean descending) throws RpcException {
        if (column != null && !columns.containsKey(column)) {
            throw new RpcException(ErrorCode.INVALID_PARAMS, "this list doesn't sort by " + column);
        }
        this.list = list;
        this.column = column;
        this.descending = descending;
        refused = null;
        naturals = null;
        positions = null;
    }

    /**
     * Brings the order up to list {@code list}'s rows: another list goes back to the own order; a sort
     * asked for orders the rows once they are {@code complete}, or refuses past the cap. Answers
     * whether the session should load the list's next page for the sort.
     */
    public boolean update(long list, List<? extends R> rows, boolean complete) {
        if (list != this.list) {
            this.list = list;
            column = null;
            refused = null;
            naturals = null;
            positions = null;
        }
        loaded = rows.size();
        ListColumn by = column;
        if (by == null || refused != null) {
            return false;
        }
        if (!complete) {
            if (naturals == null && rows.size() >= maxRows) {
                refused = Messages.of("client-sort-too-many", Arg.number("count", maxRows));
                return false;
            }
            return naturals == null;
        }
        // A tree's rows change as its nodes open and close; a flat list's only grow.
        if (naturals == null || naturals.length != rows.size() || depth != null) {
            order(rows, by);
        }
        return false;
    }

    private void order(List<? extends R> rows, ListColumn by) {
        Comparator<? super R> comparator = Objects.requireNonNull(columns.get(by));
        Predicate<? super R> none = without.getOrDefault(by, row -> false);
        if (comparator instanceof Own) {
            order(
                    descending
                            ? flat(rows.size(), Comparator.<Integer>reverseOrder())
                            : flat(rows.size(), Comparator.naturalOrder()));
            return;
        }
        Comparator<Integer> byRow = (a, b) -> {
            boolean noneA = none.test(rows.get(a));
            boolean noneB = none.test(rows.get(b));
            if (noneA || noneB) {
                return Boolean.compare(noneA, noneB);
            }
            int ordering = comparator.compare(rows.get(a), rows.get(b));
            return descending ? -ordering : ordering;
        };
        Comparator<Integer> stable = byRow.thenComparingInt(Integer::intValue);
        order(depth == null ? flat(rows.size(), stable) : tree(rows, depth, stable));
    }

    /** Takes {@code order}, the rows' own indexes by position. */
    private void order(List<Integer> order) {
        int[] byPosition = order.stream().mapToInt(Integer::intValue).toArray();
        int[] byNatural = new int[byPosition.length];
        for (int position = 0; position < byPosition.length; position++) {
            byNatural[byPosition[position]] = position;
        }
        naturals = byPosition;
        positions = byNatural;
    }

    private static List<Integer> flat(int size, Comparator<Integer> order) {
        List<Integer> indexes = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            indexes.add(i);
        }
        indexes.sort(order);
        return indexes;
    }

    /** The rows in pre-order again, each parent's children sorted among themselves. */
    private static <R> List<Integer> tree(
            List<? extends R> rows, ToIntFunction<? super R> depth, Comparator<Integer> order) {
        List<Integer> out = new ArrayList<>(rows.size());
        int at = 0;
        while (at < rows.size()) {
            at = siblings(rows, depth, order, at, depth.applyAsInt(rows.get(at)), out);
        }
        return out;
    }

    /**
     * The siblings at {@code level} from {@code from} on, sorted, each with its subtree after it, into
     * {@code out}; answers the row after them.
     */
    private static <R> int siblings(
            List<? extends R> rows,
            ToIntFunction<? super R> depth,
            Comparator<Integer> order,
            int from,
            int level,
            List<Integer> out) {
        List<Integer> heads = new ArrayList<>();
        List<Integer> ends = new ArrayList<>();
        int at = from;
        while (at < rows.size() && depth.applyAsInt(rows.get(at)) >= level) {
            heads.add(at);
            int end = at + 1;
            while (end < rows.size() && depth.applyAsInt(rows.get(end)) > level) {
                end++;
            }
            ends.add(end);
            at = end;
        }
        List<Integer> sorted = flat(heads.size(), (a, b) -> order.compare(heads.get(a), heads.get(b)));
        for (int i : sorted) {
            int head = heads.get(i);
            out.add(head);
            int child = head + 1;
            while (child < ends.get(i)) {
                child = siblings(rows, depth, order, child, depth.applyAsInt(rows.get(child)), out);
            }
        }
        return at;
    }

    /** The list the order is for. */
    public long list() {
        return list;
    }

    /** The column sorted by, or null in the own order. */
    public @Nullable ListColumn column() {
        return column;
    }

    /** Whether the largest come first. */
    public boolean descending() {
        return descending;
    }

    /** Whether the rows are in a column's order rather than their own. */
    public boolean sorted() {
        return naturals != null;
    }

    /** The row at {@code position} of the order shown, as its own index. */
    public int natural(int position) {
        int[] byPosition = naturals;
        return byPosition == null || position < 0 || position >= byPosition.length ? position : byPosition[position];
    }

    /** Where the row of own index {@code natural} is in the order shown. */
    public int position(int natural) {
        int[] byNatural = positions;
        return byNatural == null || natural < 0 || natural >= byNatural.length ? natural : byNatural[natural];
    }

    /** The rows of {@code rows}, in their own order, at the positions of {@code slice}. */
    public <T extends R> List<T> rows(List<T> rows, Slice slice) {
        if (naturals == null) {
            return slice.of(rows);
        }
        List<T> out = new ArrayList<>(slice.to() - slice.from());
        for (int position = slice.from(); position < slice.to(); position++) {
            out.add(rows.get(natural(position)));
        }
        return List.copyOf(out);
    }

    /** The sort as a view says it, if the list isn't in its own order; {@code total} the rows it has, if known. */
    public Optional<ListSort> view(OptionalLong total) {
        ListColumn by = column;
        if (by == null) {
            return Optional.empty();
        }
        if (naturals != null) {
            return Optional.of(new ListSort(by, descending));
        }
        return Optional.of(new ListSort(
                by, descending, Optional.of(new ListSorting(loaded, total, Optional.ofNullable(refused)))));
    }
}
