package io.github.mfuerstenau.leia.protocol.convert;

import java.util.List;

/**
 * What a copy by a runtime would be (ADR 0134).
 *
 * @param target the runtime that would write it
 * @param segments the segments of the open index
 * @param documents the documents the copy would have: the live ones, soft-deleted ones included
 * @param deletedDocuments the deleted documents, which the copy drops
 * @param norms what becomes of the norms by default: {@code RECOMPUTE} for an index created before
 *     Lucene 7 copied to Lucene 7 or later, else {@code COPY}
 * @param changes what fields lose to fit one schema
 * @param warnings what isn't carried over
 * @param errors why the copy can't be written; empty if it can
 * @param derivable the fields the copy can derive doc values from, in field order (ADR 0166)
 * @param docValues the doc values the copy derives, as asked
 */
public record ConvertPlan(
        ConvertTarget target,
        int segments,
        int documents,
        int deletedDocuments,
        ConvertNorms norms,
        List<ConvertChange> changes,
        List<ConvertWarning> warnings,
        List<ConvertError> errors,
        List<ConvertDerivable> derivable,
        List<ConvertDocValues> docValues) {

    public ConvertPlan {
        changes = List.copyOf(changes);
        warnings = List.copyOf(warnings);
        errors = List.copyOf(errors);
        derivable = List.copyOf(derivable);
        docValues = List.copyOf(docValues);
    }

    /** A plan without fields to derive doc values from. */
    public ConvertPlan(
            ConvertTarget target,
            int segments,
            int documents,
            int deletedDocuments,
            ConvertNorms norms,
            List<ConvertChange> changes,
            List<ConvertWarning> warnings,
            List<ConvertError> errors) {
        this(target, segments, documents, deletedDocuments, norms, changes, warnings, errors, List.of(), List.of());
    }
}
