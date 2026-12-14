package io.github.mfuerstenau.leia.protocol.convert;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Why a copy can't be written (ADR 0134); the client words it, with the Lucene of the copy's runtime
 * where it names one (ADR 0155 §7). Its texts are Lucene's words or notation, never sentences.
 *
 * @param kind what it is
 * @param field the field it is about; absent for the index sort and the {@code TWO_*} kinds
 * @param fields the fields of a {@code TWO_*} kind, the one field of {@code DOC_VALUES_TWICE}; empty
 *     for the others
 * @param segment the first segment of a {@code *_DIFFER} or {@code *_DIFFERS} kind, the segment of
 *     {@code DOC_VALUES_KIND}; absent for the others
 * @param other the segment that differs from {@code segment}; absent for the others
 * @param value what {@code segment} has: a doc values type such as {@code SORTED}, the points'
 *     dimensions × bytes per dimension such as {@code 2×4} (with {@code /1} when fewer are indexed),
 *     the vectors' dimension, encoding and similarity such as {@code 128 FLOAT32 COSINE}, or the
 *     index sort in Lucene's notation such as {@code <long: "id">!}, the terms' {@link
 *     ConvertTermEncoding} of {@code DOC_VALUES_KIND}; absent for the others
 * @param otherValue what {@code other} has, alike, the {@link ConvertDocValuesKind} asked for of
 *     {@code DOC_VALUES_KIND}; absent for the others
 * @param dimensions the dimensions of a {@code TOO_MANY_*} kind; absent for the others
 * @param max the most dimensions the copy's Lucene takes, for a {@code TOO_MANY_*} kind; absent for
 *     the others
 */
public record ConvertError(
        ConvertErrorKind kind,
        Optional<String> field,
        List<String> fields,
        Optional<String> segment,
        Optional<String> other,
        Optional<String> value,
        Optional<String> otherValue,
        OptionalInt dimensions,
        OptionalInt max) {

    public ConvertError {
        fields = List.copyOf(fields);
    }
}
