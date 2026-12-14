package io.github.mfuerstenau.leia.lucene10.convert;

import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.SegmentSource.FieldSpec;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.runtime.support.FieldUnion;
import io.github.mfuerstenau.leia.runtime.support.WriteTracker;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.apache.lucene.codecs.KnnVectorsFormat;
import org.apache.lucene.index.CodecReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.NoMergePolicy;
import org.apache.lucene.index.SegmentInfos;
import org.apache.lucene.index.SerialMergeScheduler;
import org.apache.lucene.index.SortingCodecReader;
import org.apache.lucene.index.TieredMergePolicy;
import org.apache.lucene.search.Sort;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.Version;

/**
 * Writes a new Lucene 10 index from the segments of any runtime's index (ADR 0134): each source
 * segment as a {@link BridgeReader}, given to {@link IndexWriter#addIndexes(CodecReader...)}, in
 * Lucene 10's default codec. The only {@link IndexWriter} of leia (AGENTS.md, hard rule 1): it is
 * opened on the target only, which is new or empty.
 */
public final class Lucene10Writer implements Writer {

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
        List<Warning> warnings = new ArrayList<>(union.warnings());
        List<PlanError> errors = new ArrayList<>(union.errors());
        for (FieldSpec field : union.fields()) {
            if (field.vectors() != null) {
                int max = KnnVectorsFormat.DEFAULT_MAX_DIMENSIONS;
                if (field.vectors().dimension() > max) {
                    errors.add(PlanError.tooManyDimensions(
                            PlanErrorKind.TOO_MANY_VECTOR_DIMENSIONS,
                            field.name(),
                            field.vectors().dimension(),
                            max));
                }
                warnings.add(new Warning(WarningKind.HNSW_REBUILT, field.name()));
            }
        }
        return new Plan(union.fields(), union.indexSort(), union.changes(), List.copyOf(warnings), List.copyOf(errors));
    }

    @Override
    public Result write(Path target, List<SegmentSource> sources, Options options, Progress progress)
            throws IOException {
        Plan plan = plan(sources);
        if (!plan.errors().isEmpty()) {
            throw new IllegalArgumentException("The plan has errors: " + plan.errors());
        }
        requireEmpty(target);
        Files.createDirectories(target);
        Map<String, FieldSpec> schema = new LinkedHashMap<>();
        plan.fields().forEach(field -> schema.put(field.name(), field));
        Sort sort = Specs.sort(plan.indexSort());
        try (Directory dir = FSDirectory.open(target)) {
            IndexWriter writer = new IndexWriter(dir, config(plan, sort, options));
            try {
                for (int i = 0; i < sources.size(); i++) {
                    SegmentSource source = sources.get(i);
                    WriteTracker tracker = new WriteTracker(i, progress);
                    boolean sorted = !source.indexSort().isEmpty();
                    CodecReader reader =
                            new BridgeReader(source, schema, sorted ? sort : null, options.norms(), tracker);
                    if (sort != null && !sorted) {
                        reader = SortingCodecReader.wrap(reader, sort);
                    }
                    writer.addIndexes(reader);
                }
                if (options.segments() == Segments.ONE) {
                    progress.report(sources.size() - 1, Phase.MERGE, 0);
                    writer.forceMerge(1);
                }
                progress.report(sources.size() - 1, Phase.COMMIT, 0);
                writer.setLiveCommitData(options.userData().entrySet());
                writer.commit();
                int docs = writer.getDocStats().maxDoc;
                writer.close();
                return new Result(SegmentInfos.readLatestCommit(dir).size(), docs);
            } catch (IOException | RuntimeException | Error e) {
                writer.rollback();
                throw e;
            }
        }
    }

    private static IndexWriterConfig config(Plan plan, @org.jspecify.annotations.Nullable Sort sort, Options options) {
        IndexWriterConfig config = new IndexWriterConfig()
                .setOpenMode(IndexWriterConfig.OpenMode.CREATE)
                .setMergeScheduler(new SerialMergeScheduler())
                .setMergePolicy(options.segments() == Segments.KEEP ? NoMergePolicy.INSTANCE : new TieredMergePolicy())
                .setCommitOnClose(false);
        if (sort != null) {
            config.setIndexSort(sort);
        }
        plan.fields().stream()
                .filter(FieldSpec::softDeletes)
                .findFirst()
                .ifPresent(field -> config.setSoftDeletesField(field.name()));
        plan.fields().stream()
                .filter(FieldSpec::parent)
                .findFirst()
                .ifPresent(field -> config.setParentField(field.name()));
        return config;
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
