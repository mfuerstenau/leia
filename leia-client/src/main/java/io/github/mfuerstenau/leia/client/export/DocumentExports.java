package io.github.mfuerstenau.leia.client.export;

import io.github.mfuerstenau.leia.client.values.IndexFormat;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexCommitStats;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * What a document export needs of the open index (ADR 0030, ADR 0137, ADR 0149): its schema and the
 * index directory the document is in, from the index's statistics. The stateless {@code
 * startDocumentExport} and the export window's session share it.
 */
public final class DocumentExports {

    private DocumentExports() {}

    /**
     * The export of document {@code docId} of the index opened as {@code index}, with these {@code
     * stats}, to {@code target}.
     *
     * @param termVectors whether the index has term vectors to fetch (ADR 0044)
     * @param indexedTerms whether to rebuild the indexed terms and points
     */
    public static DocumentExporter.Request request(
            GetIndexStatsResult stats,
            int docId,
            boolean termVectors,
            boolean indexedTerms,
            String index,
            DocumentExporter.Target target) {
        Map<String, IndexField> fields =
                stats.fields().stream().collect(Collectors.toMap(IndexField::name, Function.identity(), (a, _) -> a));
        return new DocumentExporter.Request(
                docId,
                termVectors,
                indexedTerms,
                name -> Optional.ofNullable(fields.get(name)),
                index,
                indexDirectory(stats, docId),
                target);
    }

    /** Why there is no document {@code docId} in an index with these {@code stats}; null if there is one. */
    public static @Nullable String noDocument(GetIndexStatsResult stats, int docId) {
        return docId < 0 || docId >= stats.maxDoc()
                ? "No document " + docId + ": the index has documents 0 to " + (stats.maxDoc() - 1)
                : null;
    }

    /** The index directory {@code docId} is in, as the screens name it; null with only one. */
    static @Nullable String indexDirectory(GetIndexStatsResult stats, int docId) {
        List<IndexCommitStats> indexes = stats.indexes();
        if (indexes.size() < 2) {
            return null;
        }
        IndexCommitStats in = indexes.getFirst();
        for (IndexCommitStats index : indexes) {
            if (index.docBase() <= docId) {
                in = index;
            }
        }
        return IndexFormat.relative(stats.path(), in.path());
    }
}
