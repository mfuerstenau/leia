package io.github.mfuerstenau.leia.protocol.index;

import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertError;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarning;
import java.util.List;

/**
 * Where the schema of one index directory differs between its segments (ADR 0160), as the
 * converter's plan would unify it (ADR 0134 §4), without a target; all empty if they agree.
 *
 * @param path the index directory, as {@code getIndexStats} names it
 * @param changes the postings parts and norms that some segments have and others lack
 * @param warnings the segments that aren't sorted by the index sort ({@code UNSORTED_SEGMENT})
 * @param errors what differs beyond unifying: doc values of two types, points or vectors of two
 *     shapes, two index sorts, two soft-deletes or parent fields
 */
public record IndexSchemaDifferences(
        String path, List<ConvertChange> changes, List<ConvertWarning> warnings, List<ConvertError> errors) {

    public IndexSchemaDifferences {
        changes = List.copyOf(changes);
        warnings = List.copyOf(warnings);
        errors = List.copyOf(errors);
    }
}
