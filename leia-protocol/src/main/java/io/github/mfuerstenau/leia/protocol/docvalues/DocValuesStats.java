package io.github.mfuerstenau.leia.protocol.docvalues;

import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import java.util.List;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * A field's doc values counted over the live documents (ADR 0167).
 *
 * @param field the field
 * @param type its doc values type
 * @param documents the live documents with a value
 * @param several of those, the ones with more than one value
 * @param values the values of the live documents, a document's duplicates counted once
 * @param distinct the distinct values that live documents have
 * @param distinctCut whether there were too many distinct values of a numeric or binary field to count
 *     them all, so that {@code distinct} and the top values count only the first of them
 * @param top the values that most documents have, of a sorted or binary field, ties in byte order
 * @param topNumbers the values that most documents have, of a numeric field, ties smaller first
 * @param min the smallest value of a numeric field, raw; absent otherwise
 * @param max the largest value of a numeric field, raw; absent otherwise
 * @param shortest the shortest value of a binary field, in bytes; absent otherwise
 * @param longest the longest value of a binary field, in bytes; absent otherwise
 */
public record DocValuesStats(
        String field,
        DocValuesType type,
        long documents,
        long several,
        long values,
        long distinct,
        boolean distinctCut,
        List<DocValueCount> top,
        List<DocValueNumberCount> topNumbers,
        OptionalLong min,
        OptionalLong max,
        OptionalInt shortest,
        OptionalInt longest) {}
