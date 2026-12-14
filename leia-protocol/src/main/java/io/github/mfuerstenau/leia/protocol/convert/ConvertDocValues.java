package io.github.mfuerstenau.leia.protocol.convert;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Doc values that a copy derives from an indexed field's terms, as Lucene's {@code FieldCache} read
 * them (ADR 0166).
 *
 * @param field the indexed field whose terms they come from
 * @param kind what they are
 * @param into the field to write them under, which the index must not have; absent for {@code field}
 *     itself
 */
public record ConvertDocValues(String field, ConvertDocValuesKind kind, Optional<String> into) {

    /** Under {@code into}, or under {@code field} itself if null. */
    public ConvertDocValues(String field, ConvertDocValuesKind kind, @Nullable String into) {
        this(field, kind, Optional.ofNullable(into));
    }

    /** Under {@code field} itself. */
    public ConvertDocValues(String field, ConvertDocValuesKind kind) {
        this(field, kind, Optional.empty());
    }

    /** The field they are written under: {@code into}, else {@code field}. */
    public String written() {
        return into.orElse(field);
    }
}
