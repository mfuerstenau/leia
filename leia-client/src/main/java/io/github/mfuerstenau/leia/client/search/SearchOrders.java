package io.github.mfuerstenau.leia.client.search;

import io.github.mfuerstenau.leia.client.session.ListOrder;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.search.SearchList;
import io.github.mfuerstenau.leia.protocol.app.session.ListColumn;
import io.github.mfuerstenau.leia.protocol.search.Hit;
import io.github.mfuerstenau.leia.protocol.search.SortValue;
import io.github.mfuerstenau.leia.protocol.search.StartSearchParams;
import io.github.mfuerstenau.leia.protocol.search.StoredScanHit;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The orders of the search screen's lists (ADR 0170), each sorted whole in the client: the hits,
 * loaded whole first as far as a search goes, and the regex scan's, sorted again as they come. Apart
 * from the search's own sort (SE-3), which Lucene does. Another search is another list, which goes
 * back to its own order.
 */
final class SearchOrders {

    final ListOrder<Hit> hits = new ListOrder<Hit>(Map.of(
                    ListColumn.RANK, ListOrder.<Hit>own(),
                    ListColumn.DOC, Comparator.comparingInt(Hit::docId),
                    ListColumn.SCORE, (a, b) -> Float.compare(a.score(), b.score()),
                    ListColumn.SORT_VALUES, Comparator.comparing(SearchOrders::sortKey, SearchOrders::compareSortKeys),
                    ListColumn.MATCHES, Comparator.comparing(SearchOrders::matches, String.CASE_INSENSITIVE_ORDER)))
            .without(ListColumn.SCORE, hit -> Float.isNaN(hit.score()))
            .without(ListColumn.SORT_VALUES, hit -> hit.sortValues().isEmpty())
            .without(ListColumn.MATCHES, hit -> matches(hit).isEmpty());

    final ListOrder<StoredScanHit> scan = new ListOrder<>(Map.of(
            ListColumn.DOC, Comparator.comparingInt(StoredScanHit::docId),
            ListColumn.FIELD, Comparator.comparing(StoredScanHit::field),
            ListColumn.VALUE, Comparator.comparing(hit -> hit.snippet().text(), String.CASE_INSENSITIVE_ORDER)));

    /** A hit's first value of the search's sort: a number, or else a term. */
    private static Object sortKey(Hit hit) {
        SortValue first = hit.sortValues().getFirst();
        if (first.number().isPresent()) {
            try {
                return new BigDecimal(first.number().get());
            } catch (NumberFormatException e) {
                return first.number().get();
            }
        }
        return first.term().map(term -> term.value()).orElse("");
    }

    /** Numbers before terms, each in their own order. */
    private static int compareSortKeys(Object a, Object b) {
        if (a instanceof BigDecimal x && b instanceof BigDecimal y) {
            return x.compareTo(y);
        }
        if (a instanceof BigDecimal) {
            return -1;
        }
        if (b instanceof BigDecimal) {
            return 1;
        }
        return a.toString().compareTo(b.toString());
    }

    /** What a hit matched as text: its first highlight's passage, else its first stored value. */
    private static String matches(Hit hit) {
        for (var highlight : hit.highlights()) {
            if (!highlight.passages().isEmpty()) {
                return highlight.passages().getFirst().snippet().text();
            }
        }
        for (var field : hit.fields()) {
            if (!field.values().isEmpty()) {
                return field.values().getFirst().value();
            }
        }
        return "";
    }

    /**
     * Sorts {@code list}, or back to its own order.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a column the list doesn't show, or the recall
     *     check's rows, which the frontend sorts
     */
    void sort(SearchModel model, SearchList list, @Nullable ListColumn by, boolean descending) throws RpcException {
        switch (list) {
            case HITS -> {
                SearchModel.Submitted submitted = model.submitted();
                hits.sort(submitted == null ? -1 : submitted.list(), by, descending);
            }
            case SCAN -> scan.sort(model.scanId(), by, descending);
            case RECALL ->
                throw new RpcException(
                        ErrorCode.INVALID_PARAMS, "the recall check's rows come whole; the frontend sorts them");
        }
    }

    /** The order {@code list} is shown in. */
    @Nullable
    ListOrder<?> of(SearchList list) {
        return switch (list) {
            case HITS -> hits;
            case SCAN -> scan;
            case RECALL -> null;
        };
    }

    /** Brings both orders up to the model's lists; answers whether the hits need a page more, for a sort. */
    boolean update(SearchModel model) {
        boolean more = false;
        SearchModel.Submitted submitted = model.submitted();
        var list = model.hitList().orElse(null);
        if (submitted != null && list != null) {
            more = hits.update(
                    submitted.list(),
                    list.hits(),
                    !list.more() || list.error() != null || list.hits().size() >= StartSearchParams.MAX_WINDOW);
        }
        var stored = model.scan();
        if (stored != null) {
            // The scan's hits sort as they come.
            scan.update(model.scanId(), stored.hits(), true);
        }
        return more;
    }
}
