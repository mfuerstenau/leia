package io.github.mfuerstenau.leia.protocol.app.overview;

import io.github.mfuerstenau.leia.protocol.terms.TopTerm;
import java.util.List;

/**
 * The top terms of the selected field, once its scan is done.
 *
 * @param field the field, as an index into the view's {@code stats.fields()}
 * @param uniqueTerms the field's terms
 * @param terms its terms of the highest document frequency, at most the view's {@code topN}
 * @param selected the selected one of {@code terms}; 0 if there are none
 */
public record OverviewTopTerms(int field, long uniqueTerms, List<TopTerm> terms, int selected) {}
