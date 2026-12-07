package io.github.mfuerstenau.leia.tui.text;

import io.github.mfuerstenau.leia.client.documents.NumberFormat;
import io.github.mfuerstenau.leia.client.values.PointFormat;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.VectorEncoding;
import io.github.mfuerstenau.leia.protocol.index.VectorSimilarity;
import java.util.Locale;

/**
 * A field's index structures in words, the words that the GUI shows too (ADR 0155, {@code
 * common.ftl}): each value of an enum the views carry is {@code common-<family>-<value>}, its name in
 * lower case with dashes.
 */
public final class Structures {

    private Structures() {}

    /** What a field's postings hold, such as {@code positions}; {@code -} if it has none. */
    public static String postings(Words words, IndexOptions options) {
        return options == IndexOptions.NONE ? "-" : words.t("common-postings-" + name(options));
    }

    /** A field's doc values type, such as {@code sorted set}; {@code -} if it has none. */
    public static String docValues(Words words, DocValuesType type) {
        return type == DocValuesType.NONE ? "-" : words.t("common-doc-values-" + name(type));
    }

    /** A vector encoding in words: {@code float} or {@code byte}. */
    public static String vectorEncoding(Words words, VectorEncoding encoding) {
        return words.t("common-vector-encoding-" + name(encoding));
    }

    /** A vector similarity in words, such as {@code cosine}. */
    public static String vectorSimilarity(Words words, VectorSimilarity similarity) {
        return words.t("common-vector-similarity-" + name(similarity));
    }

    /** How a doc values number reads, such as {@code sortable double}. */
    public static String number(Words words, NumberFormat format) {
        return words.t("common-number-" + name(format.docValuesNumber()));
    }

    /** How a point reads, such as {@code lat/lon}. */
    public static String point(Words words, PointFormat format) {
        return words.t("common-point-" + name(format));
    }

    /** The key's part of an enum's value: {@code DOCS_AND_FREQS} is {@code docs-and-freqs}. */
    public static String name(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
