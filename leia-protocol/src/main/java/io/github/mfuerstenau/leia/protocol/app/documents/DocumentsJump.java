package io.github.mfuerstenau.leia.protocol.app.documents;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;

/**
 * Where a jump from the documents screen leads from its selection (ADR 0052, ADR 0120, ADR 0141 §5),
 * or why it leads nowhere. A frontend makes the jump itself, since the other screen is its own: a
 * jump with {@code does} goes to its target, one with {@code unsupported} or {@code note} says that.
 * Of its target, only the components its kind needs are there.
 *
 * @param kind where it goes
 * @param does what it does, as the {@code g} menu lists it, if it goes somewhere
 * @param unsupported what the index lacks the feature for, such as {@code Terms} (ADR 0044)
 * @param note why it goes nowhere from the selection, such as that the field has no terms
 * @param field the field it is of: {@code TERMS}, {@code SEARCH}, {@code ANALYSIS} and {@code NEAREST}
 * @param row which of the field's rows the terms screen shows: {@code TERMS}
 * @param term the term to show the terms from, the term hit's in its field: {@code TERMS}
 * @param docId the document: {@code TERMS} for a graph node, {@code ANALYSIS}, {@code SIMILAR},
 *     {@code NEAREST} and {@code EXPLAIN}
 * @param text the text to analyze: {@code ANALYSIS}
 * @param number how the doc values' numbers are written in {@code values}: {@code SEARCH}
 * @param hex whether the doc values' bytes are written as hex in {@code values}: {@code SEARCH}
 * @param values the doc values to search for: {@code SEARCH}
 * @param index the position of the segment's index directory: {@code COMMIT}
 * @param segment the segment: {@code COMMIT}
 */
public record DocumentsJump(
        DocumentsJumpKind kind,
        Optional<Message> does,
        Optional<Message> unsupported,
        Optional<Message> note,
        Optional<String> field,
        Optional<TermsRowKind> row,
        Optional<BytesValue> term,
        OptionalInt docId,
        Optional<String> text,
        Optional<DocValuesNumber> number,
        boolean hex,
        List<String> values,
        OptionalInt index,
        Optional<String> segment) {

    /** A jump that goes nowhere: {@code unsupported} names the feature the index lacks, or {@code note} says why. */
    public static DocumentsJump refused(DocumentsJumpKind kind, @Nullable Message unsupported, @Nullable Message note) {
        return new DocumentsJump(
                kind,
                Optional.empty(),
                Optional.ofNullable(unsupported),
                Optional.ofNullable(note),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                OptionalInt.empty(),
                Optional.empty(),
                Optional.empty(),
                false,
                List.of(),
                OptionalInt.empty(),
                Optional.empty());
    }
}
