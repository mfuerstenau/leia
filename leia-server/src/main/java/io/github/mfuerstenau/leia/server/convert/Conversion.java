package io.github.mfuerstenau.leia.server.convert;

import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChangeKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDerivable;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertError;
import io.github.mfuerstenau.leia.protocol.convert.ConvertErrorKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPart;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarning;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarningKind;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.runtime.Copy;
import io.github.mfuerstenau.leia.runtime.LuceneRuntime;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.server.job.ScanProgress;
import io.github.mfuerstenau.leia.server.runtime.OpenRuntime;
import io.github.mfuerstenau.leia.server.runtime.Runtimes;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * What the converter's handlers share (ADR 0134): the open index as source segments, the runtimes
 * that can write a copy of it, and the plan of one.
 */
final class Conversion {

    private Conversion() {}

    /**
     * The open index, read for a copy.
     *
     * @param newestMajor the major version of its newest segment, which a target must reach
     * @param createdMajor the major version that created it, which says how its norms are encoded
     * @param documents the documents a copy has: the live ones, soft-deleted ones included
     */
    record Source(
            OpenRuntime open,
            List<SegmentSource> segments,
            int newestMajor,
            int createdMajor,
            int documents,
            int deletedDocuments,
            Map<String, String> userData) {}

    /** A runtime that can write, and its folder in {@code runtimes/}. */
    record Target(String folder, LuceneRuntime runtime, Writer writer) {

        ConvertTarget describe() {
            return new ConvertTarget(folder, writer.luceneVersion(), writer.major());
        }
    }

    /**
     * The open index as source segments.
     *
     * @throws RpcException {@code NOT_SUPPORTED} if its runtime can't read segments for a copy, or the
     *     open path has several indexes
     */
    static Source source(OpenRuntime open) throws RpcException {
        RuntimeIndex index = open.index();
        Copy copy = index.copy().orElseThrow(open::notSupported);
        if (index.directories().size() > 1) {
            throw new RpcException(
                    ErrorCode.NOT_SUPPORTED,
                    "Not supported for a path with several indexes: open one index folder to convert it");
        }
        try {
            RuntimeIndex.Stats stats = index.stats();
            RuntimeIndex.IndexStats commit = stats.indexes().getFirst();
            List<SegmentSource> segments = new ArrayList<>();
            for (int i = 0; i < copy.segments(); i++) {
                segments.add(copy.segment(i));
            }
            int newest = commit.segmentVersions().stream()
                    .mapToInt(Conversion::major)
                    .max()
                    .orElse(commit.createdMajor());
            return new Source(
                    open,
                    List.copyOf(segments),
                    newest,
                    commit.createdMajor(),
                    stats.numDocs(),
                    stats.maxDoc() - stats.numDocs(),
                    commit.userData());
        } catch (IOException e) {
            throw new RpcException(ErrorCode.INDEX_NOT_READABLE, "Cannot read the index: " + e.getMessage(), e);
        } catch (LinkageError e) {
            throw notSupported(open, e);
        }
    }

    /** The major of a version such as {@code 3.6.2} or {@code 2.x}; 0 if it isn't one. */
    private static int major(String version) {
        try {
            return Integer.parseInt(version.substring(0, Math.max(version.indexOf('.'), 0)));
        } catch (NumberFormatException _) {
            return 0;
        }
    }

    /** A class of a server's Lucene that lacks what a copy needs (ADR 0090). */
    static RpcException notSupported(OpenRuntime open, LinkageError e) {
        return new RpcException(
                ErrorCode.NOT_SUPPORTED,
                "Not supported with Lucene " + open.runtime().luceneVersion() + ": " + e,
                e);
    }

    /** The runtimes that can write a copy of {@code source}, newest first. */
    static List<Target> targets(Runtimes runtimes, Source source) {
        return writers(runtimes).stream()
                .filter(target -> target.writer().major() >= source.newestMajor())
                .toList();
    }

    /** Every loaded runtime of leia's own that can write, newest first; no server's. */
    private static List<Target> writers(Runtimes runtimes) {
        List<Target> targets = new ArrayList<>();
        for (RuntimeCatalog.Known known : RuntimeCatalog.KNOWN) {
            Optional<LuceneRuntime> runtime =
                    runtimes.leiasForMajor(known.indexMajors().getFirst());
            if (runtime.isPresent()) {
                runtime.get()
                        .writer()
                        .ifPresent(writer -> targets.add(new Target(known.folder(), runtime.get(), writer)));
            }
        }
        return List.copyOf(targets);
    }

    /**
     * The runtime of folder {@code folder}, which must be one of {@link #targets}.
     *
     * @throws RpcException {@code MISSING_RUNTIME} if it isn't loaded or can't write, {@code
     *     INVALID_PARAMS} if its Lucene is older than the newest segment
     */
    static Target target(Runtimes runtimes, Source source, String folder) throws RpcException {
        Target target = writers(runtimes).stream()
                .filter(candidate -> candidate.folder().equals(folder))
                .findFirst()
                .orElseThrow(() -> new RpcException(
                        ErrorCode.MISSING_RUNTIME,
                        "No runtime " + folder + " that writes is loaded: the copy needs one of "
                                + writers(runtimes).stream().map(Target::folder).toList()));
        if (target.writer().major() < source.newestMajor()) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "Invalid params: Lucene " + target.writer().luceneVersion()
                            + " is older than the index's newest segment, of Lucene " + source.newestMajor()
                            + ".x");
        }
        return target;
    }

    /** The norms by default: recomputed for an index created before Lucene 7, copied to Lucene 7 or later. */
    static Writer.Norms defaultNorms(Source source, Target target) {
        return source.createdMajor() < 7 && target.writer().major() >= 7 ? Writer.Norms.RECOMPUTE : Writer.Norms.COPY;
    }

    /**
     * The plan of a copy of {@code source} by {@code target} that derives the doc values of {@code
     * requests} (ADR 0166): the writer plans the segments with them, unless they have errors.
     */
    static ConvertPlan plan(Source source, Target target, List<ConvertDocValues> requests) throws RpcException {
        Writer.Plan plan;
        List<ConvertDerivable> derivable;
        DocValuesDerivation.Checked checked;
        try {
            derivable = DocValuesDerivation.derivable(source.segments());
            checked = DocValuesDerivation.check(
                    source.segments(), requests, target.writer().major());
            List<SegmentSource> segments = checked.errors().isEmpty()
                    ? DocValuesDerivation.derive(
                            source.segments(), requests, new DerivingSegment.Tally(), ScanProgress.NONE)
                    : source.segments();
            plan = target.writer().plan(segments);
        } catch (IOException e) {
            throw new RpcException(ErrorCode.INDEX_NOT_READABLE, "Cannot read the index: " + e.getMessage(), e);
        } catch (LinkageError e) {
            throw notSupported(source.open(), e);
        }
        Writer.Norms norms = defaultNorms(source, target);
        List<ConvertWarning> warnings = new ArrayList<>(warnings(source, plan, norms));
        warnings.addAll(checked.warnings());
        List<ConvertError> errors =
                new ArrayList<>(plan.errors().stream().map(Conversion::error).toList());
        errors.addAll(checked.errors());
        return new ConvertPlan(
                target.describe(),
                source.segments().size(),
                source.documents(),
                source.deletedDocuments(),
                ConvertNorms.valueOf(norms.name()),
                plan.changes().stream().map(Conversion::change).toList(),
                warnings,
                errors,
                derivable,
                requests);
    }

    /** A change to a field, as the protocol has it. */
    static ConvertChange change(Writer.Change change) {
        return new ConvertChange(
                change.field(),
                ConvertChangeKind.valueOf(change.kind().name()),
                change.segment(),
                change.other(),
                change.dropped().stream()
                        .map(part -> ConvertPart.valueOf(part.name()))
                        .toList(),
                IndexOptions.valueOf(change.kept().name()));
    }

    /** Why a copy can't be written, as the protocol has it. */
    static ConvertError error(Writer.PlanError error) {
        return new ConvertError(
                ConvertErrorKind.valueOf(error.kind().name()),
                Optional.ofNullable(error.field()),
                error.fields(),
                Optional.ofNullable(error.segment()),
                Optional.ofNullable(error.other()),
                Optional.ofNullable(error.value()),
                Optional.ofNullable(error.otherValue()),
                error.dimensions() > 0 ? OptionalInt.of(error.dimensions()) : OptionalInt.empty(),
                error.max() > 0 ? OptionalInt.of(error.max()) : OptionalInt.empty());
    }

    /** What isn't carried over: what any copy of the index loses, and the writer's warnings. */
    static List<ConvertWarning> warnings(Source source, Writer.Plan plan, Writer.Norms norms) {
        List<ConvertWarning> warnings = new ArrayList<>();
        if (source.deletedDocuments() > 0) {
            warnings.add(new ConvertWarning(
                    ConvertWarningKind.DELETED_DROPPED, Optional.empty(), OptionalInt.of(source.deletedDocuments())));
        }
        if (norms == Writer.Norms.RECOMPUTE) {
            warnings.add(new ConvertWarning(ConvertWarningKind.NORMS_RECOMPUTED));
        }
        if (source.createdMajor() < 6) {
            warnings.add(new ConvertWarning(ConvertWarningKind.TRIE_NUMERICS));
        }
        warnings.add(new ConvertWarning(ConvertWarningKind.PER_FIELD_FORMATS));
        for (Writer.Warning warning : plan.warnings()) {
            warnings.add(warning(warning));
        }
        return List.copyOf(warnings);
    }

    /** A writer's warning, as the protocol has it. */
    static ConvertWarning warning(Writer.Warning warning) {
        return new ConvertWarning(
                switch (warning.kind()) {
                    case UNSORTED_SEGMENT -> ConvertWarningKind.UNSORTED_SEGMENT;
                    case HNSW_REBUILT -> ConvertWarningKind.HNSW_REBUILT;
                },
                Optional.of(warning.subject()),
                OptionalInt.empty());
    }
}
