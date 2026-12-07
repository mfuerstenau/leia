package io.github.mfuerstenau.leia.client.values;

import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import java.nio.file.Path;

/**
 * How a field's index structures are coded, and the paths of an index named, in any frontend (ADR
 * 0136): the vectors and the flags of a field as the overview's columns show them. Their words are
 * each frontend's, from {@code common.ftl} (ADR 0155).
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

    /** {@code N} norms, {@code V} term vectors, {@code P} payloads; {@code -} where absent. */
    public static String flags(IndexField field) {
        return (field.hasNorms() ? "N" : "-")
                + (field.hasTermVectors() ? "V" : "-")
                + (field.hasPayloads() ? "P" : "-");
    }
}
