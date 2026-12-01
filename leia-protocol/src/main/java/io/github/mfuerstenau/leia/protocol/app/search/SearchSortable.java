package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.search.SortSelector;
import java.util.List;

/**
 * A field the hits can be sorted by: one with doc values other than binary.
 *
 * @param field the field
 * @param docValues its doc values: numeric, sorted numeric, sorted or sorted set
 * @param selectors the selectors its doc values take
 */
public record SearchSortable(String field, DocValuesType docValues, List<SortSelector> selectors) {}
