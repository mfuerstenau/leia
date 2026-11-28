package io.github.mfuerstenau.leia.lucene5.convert;

import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource.FieldSpec;
import java.util.HashMap;
import org.apache.lucene.index.DocValuesType;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.IndexOptions;

/** The runtime interface's fields as Lucene 5's (ADR 0134), which has no points, vectors nor soft deletes. */
final class Specs {

    private Specs() {}

    /** {@code spec} as a {@link FieldInfo}, without attributes: the new codec sets its own. */
    static FieldInfo fieldInfo(FieldSpec spec) {
        IndexOptions options = indexOptions(spec.indexOptions());
        boolean indexed = options != IndexOptions.NONE;
        boolean positions = options.compareTo(IndexOptions.DOCS_AND_FREQS_AND_POSITIONS) >= 0;
        return new FieldInfo(
                spec.name(),
                spec.number(),
                indexed && spec.hasTermVectors(),
                indexed && !spec.hasNorms(),
                positions && spec.hasPayloads(),
                options,
                docValuesType(spec.docValuesType()),
                -1,
                new HashMap<>());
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
}
