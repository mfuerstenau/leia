package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.search.SortMissing;
import io.github.mfuerstenau.leia.protocol.search.SortSelector;
import io.github.mfuerstenau.leia.protocol.search.SortType;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * A sort level of the search screen: what it sorts by and, for a field, how to read it.
 *
 * @param target what it sorts by
 * @param field the field, for {@code FIELD}; one of the view's sortable fields
 * @param sortType how a field's values are read
 * @param reverse whether the order is reversed: the worst score or the highest value first
 * @param selector which of a document's values a multi-valued field sorts by
 * @param missing where documents without a value go
 */
public record SearchSortLevel(
        SearchSortTarget target,
        Optional<String> field,
        SortType sortType,
        boolean reverse,
        SortSelector selector,
        SortMissing missing) {

    /** With {@code field}, or none if null. */
    public SearchSortLevel(
            SearchSortTarget target,
            @Nullable String field,
            SortType sortType,
            boolean reverse,
            SortSelector selector,
            SortMissing missing) {
        this(target, Optional.ofNullable(field), sortType, reverse, selector, missing);
    }
}
