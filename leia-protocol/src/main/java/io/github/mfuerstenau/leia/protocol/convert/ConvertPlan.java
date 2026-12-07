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
 * @param errors why the copy can't be written, in the runtime's words; empty if it can
 */
public record ConvertPlan(
        ConvertTarget target,
        int segments,
        int documents,
        int deletedDocuments,
        ConvertNorms norms,
        List<ConvertChange> changes,
        List<ConvertWarning> warnings,
        List<String> errors) {}
