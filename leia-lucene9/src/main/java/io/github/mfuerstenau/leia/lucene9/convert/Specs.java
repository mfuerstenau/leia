package io.github.mfuerstenau.leia.lucene9.convert;

import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource.FieldSpec;
import io.github.mfuerstenau.leia.runtime.SegmentSource.Selector;
import io.github.mfuerstenau.leia.runtime.SegmentSource.SortSpec;
import java.util.HashMap;
import java.util.List;
import org.apache.lucene.index.DocValuesType;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.IndexOptions;
import org.apache.lucene.index.VectorEncoding;
import org.apache.lucene.index.VectorSimilarityFunction;
import org.apache.lucene.search.Sort;
import org.apache.lucene.search.SortField;
import org.apache.lucene.search.SortedNumericSelector;
import org.apache.lucene.search.SortedNumericSortField;
import org.apache.lucene.search.SortedSetSelector;
import org.apache.lucene.search.SortedSetSortField;
import org.jspecify.annotations.Nullable;

/** The runtime interface's fields and sort as Lucene 9's (ADR 0134). */
final class Specs {

    private Specs() {}

    /** {@code spec} as a {@link FieldInfo}, without attributes: the new codec sets its own. */
    static FieldInfo fieldInfo(FieldSpec spec) {
        IndexOptions options = indexOptions(spec.indexOptions());
        boolean indexed = options != IndexOptions.NONE;
        boolean positions = options.compareTo(IndexOptions.DOCS_AND_FREQS_AND_POSITIONS) >= 0;
        RuntimeIndex.VectorFormat vectors = spec.vectors();
        return new FieldInfo(
                spec.name(),
                spec.number(),
                indexed && spec.hasTermVectors(),
                indexed && !spec.hasNorms(),
                positions && spec.hasPayloads(),
                options,
                docValuesType(spec.docValuesType()),
                -1,
                new HashMap<>(),
                spec.pointDimensionCount(),
                spec.pointIndexDimensionCount(),
                spec.pointNumBytes(),
                vectors == null ? 0 : vectors.dimension(),
                vectors == null ? VectorEncoding.FLOAT32 : encoding(vectors.encoding()),
                vectors == null ? VectorSimilarityFunction.EUCLIDEAN : similarity(vectors.similarity()),
                spec.softDeletes(),
                spec.parent());
    }

    static IndexOptions indexOptions(RuntimeIndex.IndexOptions options) {
        return switch (options) {
            case NONE -> IndexOptions.NONE;
            case DOCS -> IndexOptions.DOCS;
            case DOCS_AND_FREQS -> IndexOptions.DOCS_AND_FREQS;
            case DOCS_AND_FREQS_AND_POSITIONS -> IndexOptions.DOCS_AND_FREQS_AND_POSITIONS;
            case DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS -> IndexOptions.DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS;
        };
    }

    static DocValuesType docValuesType(RuntimeIndex.DocValuesType type) {
        return switch (type) {
            case NONE -> DocValuesType.NONE;
            case NUMERIC -> DocValuesType.NUMERIC;
            case BINARY -> DocValuesType.BINARY;
            case SORTED -> DocValuesType.SORTED;
            case SORTED_NUMERIC -> DocValuesType.SORTED_NUMERIC;
            case SORTED_SET -> DocValuesType.SORTED_SET;
        };
    }

    static VectorEncoding encoding(RuntimeIndex.VectorEncoding encoding) {
        return switch (encoding) {
            case BYTE -> VectorEncoding.BYTE;
            case FLOAT32 -> VectorEncoding.FLOAT32;
        };
    }

    static VectorSimilarityFunction similarity(RuntimeIndex.VectorSimilarity similarity) {
        return switch (similarity) {
            case EUCLIDEAN -> VectorSimilarityFunction.EUCLIDEAN;
            case DOT_PRODUCT -> VectorSimilarityFunction.DOT_PRODUCT;
            case COSINE -> VectorSimilarityFunction.COSINE;
            case MAXIMUM_INNER_PRODUCT -> VectorSimilarityFunction.MAXIMUM_INNER_PRODUCT;
        };
    }

    /** {@code sort} as a {@link Sort}; empty if it is empty. */
    static @Nullable Sort sort(List<SortSpec> sort) {
        if (sort.isEmpty()) {
            return null;
        }
        return new Sort(sort.stream().map(Specs::sortField).toArray(SortField[]::new));
    }

    private static SortField sortField(SortSpec spec) {
        SortField.Type type = switch (spec.type()) {
            case STRING -> SortField.Type.STRING;
            case INT -> SortField.Type.INT;
            case LONG -> SortField.Type.LONG;
            case FLOAT -> SortField.Type.FLOAT;
            case DOUBLE -> SortField.Type.DOUBLE;
        };
        SortField field;
        if (spec.selector() == Selector.NONE) {
            field = new SortField(spec.field(), type, spec.reverse());
        } else if (type == SortField.Type.STRING) {
            SortedSetSelector.Type selector = switch (spec.selector()) {
                case MAX -> SortedSetSelector.Type.MAX;
                case MIDDLE_MIN -> SortedSetSelector.Type.MIDDLE_MIN;
                case MIDDLE_MAX -> SortedSetSelector.Type.MIDDLE_MAX;
                case NONE, MIN -> SortedSetSelector.Type.MIN;
            };
            field = new SortedSetSortField(spec.field(), spec.reverse(), selector);
        } else {
            field = new SortedNumericSortField(
                    spec.field(),
                    type,
                    spec.reverse(),
                    spec.selector() == Selector.MAX ? SortedNumericSelector.Type.MAX : SortedNumericSelector.Type.MIN);
        }
        Object missing = missing(type, spec);
        if (missing != null) {
            field.setMissingValue(missing);
        }
        return field;
    }

    /** The missing value of {@code spec} as a sort field of {@code type} takes it; empty for the default. */
    private static @Nullable Object missing(SortField.Type type, SortSpec spec) {
        Number missing = spec.missing();
        return switch (type) {
            case STRING -> spec.missingLast() ? SortField.STRING_LAST : null;
            case INT -> missing == null ? null : missing.intValue();
            case LONG -> missing == null ? null : missing.longValue();
            case FLOAT -> missing == null ? null : missing.floatValue();
            case DOUBLE -> missing == null ? null : missing.doubleValue();
            default -> missing;
        };
    }
}
