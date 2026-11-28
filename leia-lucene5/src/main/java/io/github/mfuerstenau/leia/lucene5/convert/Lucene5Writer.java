package io.github.mfuerstenau.leia.lucene5.convert;

import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.SegmentSource.FieldSpec;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.runtime.support.FieldUnion;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.NoMergePolicy;
import org.apache.lucene.index.SegmentInfos;
import org.apache.lucene.index.SerialMergeScheduler;
import org.apache.lucene.index.TieredMergePolicy;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.Version;

/**
 * Writes a new Lucene 5 index from the segments of an index of Lucene 2.x to 5.x (ADR 0134): each
 * source segment as a {@link BridgeReader}, given to {@code IndexWriter.addIndexes(CodecReader...)},
 * in Lucene 5's default codec. It opens its {@link IndexWriter} on the target only (AGENTS.md, hard
 * rule 1). Lucene 5 has no points, vectors, soft deletes nor index sort, so a segment with any of
 * them can't be written.
 */
public final class Lucene5Writer implements Writer {

    @Override
    public int major() {
        return Version.LATEST.major;
    }

    @Override
    public String luceneVersion() {
        return Version.LATEST.toString();
    }

    @Override
    public Plan plan(List<SegmentSource> sources) {
        Plan union = FieldUnion.planSources(sources);
        List<String> errors = new ArrayList<>(union.errors());
        String lucene = "Lucene " + luceneVersion();
        for (FieldSpec field : union.fields()) {
            if (field.pointDimensionCount() > 0) {
                errors.add(field.name() + ": points, which " + lucene + " doesn't have");
            }
            if (field.vectors() != null) {
                errors.add(field.name() + ": KNN vectors, which " + lucene + " doesn't have");
            }
            if (field.softDeletes()) {
                errors.add(field.name() + ": soft deletes, which " + lucene + " doesn't have");
            }
            if (field.parent()) {
                errors.add(field.name() + ": a parent field of document blocks, which " + lucene + " doesn't record");
            }
        }
        if (!union.indexSort().isEmpty()) {
            errors.add("an index sort, which " + lucene + " doesn't have");
        }
        return new Plan(union.fields(), List.of(), union.changes(), union.warnings(), List.copyOf(errors));
    }

    @Override
    public Result write(Path target, List<SegmentSource> sources, Options options, Progress progress)
            throws IOException {
        Plan plan = plan(sources);
        if (!plan.errors().isEmpty()) {
            throw new IllegalArgumentException(String.join("; ", plan.errors()));
        }
        requireEmpty(target);
        Files.createDirectories(target);
        Map<String, FieldSpec> schema = new LinkedHashMap<>();
        plan.fields().forEach(field -> schema.put(field.name(), field));
        try (Directory dir = FSDirectory.open(target)) {
            IndexWriterConfig config = new IndexWriterConfig(null)
                    .setOpenMode(IndexWriterConfig.OpenMode.CREATE)
                    .setMergeScheduler(new SerialMergeScheduler())
                    .setMergePolicy(
                            options.segments() == Segments.KEEP ? NoMergePolicy.INSTANCE : new TieredMergePolicy())
                    .setCommitOnClose(false);
            IndexWriter writer = new IndexWriter(dir, config);
            try {
                for (int i = 0; i < sources.size(); i++) {
                    writer.addIndexes(
                            new BridgeReader(sources.get(i), schema, options.norms(), new Tracker(i, progress)));
                }
                if (options.segments() == Segments.ONE) {
                    progress.report(sources.size() - 1, Phase.MERGE, 0);
                    writer.forceMerge(1);
                }
                progress.report(sources.size() - 1, Phase.COMMIT, 0);
                writer.setCommitData(options.userData());
                writer.commit();
                int docs = writer.maxDoc();
                writer.close();
                return new Result(SegmentInfos.readLatestCommit(dir).size(), docs);
            } catch (IOException | RuntimeException | Error e) {
                writer.rollback();
                throw e;
            }
        }
    }

    /** Refuses a target that has files in it. */
    private static void requireEmpty(Path target) throws IOException {
        if (Files.isDirectory(target)) {
            try (Stream<Path> files = Files.list(target)) {
                if (files.findAny().isPresent()) {
                    throw new IllegalArgumentException(target + " isn't empty");
                }
            }
        } else if (Files.exists(target)) {
            throw new IllegalArgumentException(target + " isn't a directory");
        }
    }
}
