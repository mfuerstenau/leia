package io.github.mfuerstenau.leia.protocol.convert;

/** What a {@link ConvertError} is. */
public enum ConvertErrorKind {
    /** The field {@code field}'s doc values are of two types. */
    DOC_VALUES_DIFFER,
    /** The field {@code field}'s points are of two shapes. */
    POINTS_DIFFER,
    /** The field {@code field}'s vectors are of two formats. */
    VECTORS_DIFFER,
    /** The segments are sorted by two index sorts. */
    INDEX_SORT_DIFFERS,
    /** The {@code fields} each hold soft deletes, where an index has one such field. */
    TWO_SOFT_DELETES_FIELDS,
    /** The {@code fields} are each a parent field of document blocks, where an index has one. */
    TWO_PARENT_FIELDS,
    /** The copy's Lucene has no points, which {@code field} has. */
    POINTS_UNSUPPORTED,
    /** The copy's Lucene has no KNN vectors, which {@code field} has. */
    VECTORS_UNSUPPORTED,
    /** The copy's Lucene has no soft deletes, which {@code field} holds. */
    SOFT_DELETES_UNSUPPORTED,
    /** The copy's Lucene doesn't record a parent field of document blocks, which {@code field} is. */
    PARENT_UNSUPPORTED,
    /** The copy's Lucene has no index sort, which the index has. */
    INDEX_SORT_UNSUPPORTED,
    /** The field {@code field}'s points have {@code dimensions}, more than the copy's Lucene's {@code max}. */
    TOO_MANY_POINT_DIMENSIONS,
    /** The field {@code field}'s vectors have {@code dimensions}, more than the copy's Lucene's {@code max}. */
    TOO_MANY_VECTOR_DIMENSIONS,
    /** Doc values are to be derived from {@code field}, which no segment indexes (ADR 0166). */
    DOC_VALUES_NOT_INDEXED,
    /** Doc values are to be derived from {@code field}, which has doc values already. */
    DOC_VALUES_PRESENT,
    /** Derived doc values are to be written under {@code field}, which the index has. */
    DOC_VALUES_NAME_TAKEN,
    /** Derived doc values are to be written twice under the one field of {@code fields}. */
    DOC_VALUES_TWICE,
    /**
     * The doc values {@code otherValue} (a {@link ConvertDocValuesKind}) can't come from {@code
     * field}'s terms in {@code segment}, which are {@code value} (a {@link ConvertTermEncoding}).
     */
    DOC_VALUES_KIND
}
