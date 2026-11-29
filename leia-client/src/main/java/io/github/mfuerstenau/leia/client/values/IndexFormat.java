package io.github.mfuerstenau.leia.client.values;

import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.VectorEncoding;
import io.github.mfuerstenau.leia.protocol.index.VectorSimilarity;
import java.nio.file.Path;

/**
 * How a field's index structures, and the paths of an index, are named in any frontend (ADR 0136):
 * the postings, doc values and vectors of a field, as the overview, the documents and the search
 * show them.
 */
public final class IndexFormat {

    private IndexFormat() {}

    /** {@code path} below {@code root}, or {@code path} itself if it isn't below it; {@code .} for {@code root} itself. */
    public static String relative(String root, String path) {
        try {
            Path rootPath = Path.of(root);
            Path indexPath = Path.of(path);
            if (!indexPath.startsWith(rootPath)) {
                return path;
            }
            String rest = rootPath.relativize(indexPath).toString();
            return rest.isEmpty() ? "." : rest;
        } catch (IllegalArgumentException e) {
            return path;
        }
    }

    /**
     * Whether {@code field} has postings: its statistics say so, or, for an index written by Lucene
     * 3.x or before, which has none, its index options (ADR 0045).
     */
    public static boolean hasPostings(IndexField field) {
        return field.terms().isPresent() || field.indexOptions() != IndexOptions.NONE;
    }

    /**
     * A field's vectors as the overview's Vector column shows them (ADR 0040): dimensions, encoding
     * and similarity, such as {@code 8d f32 cos}; {@code -} if it has none.
     */
    public static String vector(IndexField field) {
        if (field.vectorDimension() == 0) {
            return "-";
        }
        String encoding = field.vectorEncoding()
                .map(e -> switch (e) {
                    case FLOAT32 -> " f32";
                    case BYTE -> " byte";
                })
                .orElse("");
        String similarity = field.vectorSimilarity()
                .map(sim -> switch (sim) {
                    case EUCLIDEAN -> " euc";
                    case DOT_PRODUCT -> " dot";
                    case COSINE -> " cos";
                    case MAXIMUM_INNER_PRODUCT -> " mip";
                })
                .orElse("");
        return field.vectorDimension() + "d" + encoding + similarity;
    }

    /** A vector similarity in words, such as {@code cosine}. */
    public static String vectorSimilarity(VectorSimilarity similarity) {
        return switch (similarity) {
            case EUCLIDEAN -> "euclidean";
            case DOT_PRODUCT -> "dot product";
            case COSINE -> "cosine";
            case MAXIMUM_INNER_PRODUCT -> "maximum inner product";
        };
    }

    /** A vector encoding in words: {@code float} or {@code byte}. */
    public static String vectorEncoding(VectorEncoding encoding) {
        return switch (encoding) {
            case FLOAT32 -> "float";
            case BYTE -> "byte";
        };
    }

    /** What a field's postings hold, such as {@code positions}; {@code -} if it has none. */
    public static String postings(IndexOptions options) {
        return switch (options) {
            case NONE -> "-";
            case DOCS -> "docs";
            case DOCS_AND_FREQS -> "freqs";
            case DOCS_AND_FREQS_AND_POSITIONS -> "positions";
            case DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS -> "offsets";
            case DOCS_AND_CUSTOM_FREQS -> "custom freqs";
        };
    }

    /** {@code N} norms, {@code V} term vectors, {@code P} payloads; {@code -} where absent. */
    public static String flags(IndexField field) {
        return (field.hasNorms() ? "N" : "-")
                + (field.hasTermVectors() ? "V" : "-")
                + (field.hasPayloads() ? "P" : "-");
    }

    /** A field's doc values type, such as {@code sorted set}; {@code -} if it has none. */
    public static String docValues(DocValuesType type) {
        return switch (type) {
            case NONE -> "-";
            case NUMERIC -> "numeric";
            case BINARY -> "binary";
            case SORTED -> "sorted";
            case SORTED_NUMERIC -> "sorted numeric";
            case SORTED_SET -> "sorted set";
        };
    }
}
