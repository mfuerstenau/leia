package io.github.mfuerstenau.leia.protocol.convert;

import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import java.util.List;

/**
 * A change to a field to make the segments one schema (ADR 0134 §4), such as the positions dropped
 * in {@code _2}, since {@code _0} has freqs only; the client words it (ADR 0155 §7).
 *
 * @param field the field
 * @param kind what is dropped: parts of the postings, or the norms
 * @param segment the segment that loses it
 * @param other the segment that the schema follows: the one with the fewest parts of the postings,
 *     or one that omits the norms
 * @param dropped the parts of the postings dropped, in this order: freqs, positions, offsets,
 *     payloads; empty for the norms
 * @param kept the postings the field keeps, as {@code other} has them: {@code DOCS}, {@code
 *     DOCS_AND_FREQS} or {@code DOCS_AND_FREQS_AND_POSITIONS}; {@code NONE} for the norms
 */
public record ConvertChange(
        String field,
        ConvertChangeKind kind,
        String segment,
        String other,
        List<ConvertPart> dropped,
        IndexOptions kept) {

    public ConvertChange {
        dropped = List.copyOf(dropped);
    }
}
