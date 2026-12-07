package io.github.mfuerstenau.leia.runtime;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Writes a new index from the segments of another runtime's index, once, in its own Lucene (ADR
 * 0134): each {@link SegmentSource} becomes a {@code CodecReader} of its Lucene, which {@code
 * IndexWriter.addIndexes} rewrites in its default codec. It is the one place leia opens an {@code
 * IndexWriter} (AGENTS.md, hard rule 1), and only on {@code target}, never on a source.
 */
public interface Writer {

    /** How many documents or terms a phase goes through between two reports of its progress. */
    int PROGRESS_INTERVAL = 1024;

    /** The major version of the Lucene it writes, which becomes the new index's created version. */
    int major();

    /** The version of its Lucene, such as {@code 10.6.0}. */
    String luceneVersion();

    /**
     * What a {@link #write} of {@code sources} would do: their fields made one schema, the changes that
     * takes, and what isn't carried over. Cheap: it reads the field infos, not the data.
     */
    Plan plan(List<SegmentSource> sources) throws IOException;

    /**
     * Writes {@code sources} into {@code target} and commits once at the end. Deleted documents are
     * dropped; the others keep their order.
     *
     * @param target a directory that doesn't exist or is empty; its parent exists. The caller removes
     *     what is in it if this throws.
     * @param progress gets where the write is; it throws to stop it, and that exception, or one that
     *     wraps it, ends the write
     * @throws IllegalArgumentException if {@link #plan} has errors for {@code sources}, or {@code
     *     target} has files in it
     */
    Result write(Path target, List<SegmentSource> sources, Options options, Progress progress) throws IOException;

    /** How the segments of the source become those of the new index. */
    enum Segments {
        /** A segment for each source segment, in the same order. */
        KEEP,
        /** One segment, merged at the end. */
        ONE
    }

    /** What becomes of the norms. */
    enum Norms {
        /** As the source stored them. */
        COPY,
        /**
         * Computed as the Lucene of the new index computes them by default, from the field's length in
         * the document: the sum of the freqs of its terms, overlapping tokens included. For a source
         * before Lucene 7, whose norms are encoded differently.
         */
        RECOMPUTE
    }

    /**
     * How to write.
     *
     * @param userData the commit's user data, such as the source's
     */
    record Options(Segments segments, Norms norms, Map<String, String> userData) {}

    /**
     * What a write would do.
     *
     * @param fields the one schema the segments are written with, by field number
     * @param indexSort the sort of the new index; empty if unsorted
     * @param changes what a segment loses to fit the schema, field by field
     * @param warnings what of the writer's own isn't carried over
     * @param errors why it can't be written; empty if it can
     */
    record Plan(
            List<SegmentSource.FieldSpec> fields,
            List<SegmentSource.SortSpec> indexSort,
            List<Change> changes,
            List<Warning> warnings,
            List<PlanError> errors) {}

    /**
     * Why a write can't be done; the client words it (ADR 0155 §7). Its texts are Lucene's words or
     * notation, never sentences.
     *
     * @param kind what it is
     * @param field the field it is about; {@code null} for the index sort and the {@code TWO_*}
     *     kinds
     * @param fields the fields of a {@code TWO_*} kind; else empty
     * @param segment the first segment of a {@code *_DIFFER} or {@code *_DIFFERS} kind; else {@code
     *     null}
     * @param other the segment that differs from {@code segment}; else {@code null}
     * @param value what {@code segment} has: a doc values type such as {@code SORTED}, the points'
     *     dimensions × bytes such as {@code 2×4} (with {@code /1} when fewer are indexed), the vectors'
     *     dimension, encoding and similarity, or the index sort in Lucene's notation; else {@code null}
     * @param otherValue what {@code other} has, alike; else {@code null}
     * @param dimensions the dimensions of a {@code TOO_MANY_*} kind; else 0
     * @param max the most dimensions the writer's Lucene takes, for a {@code TOO_MANY_*} kind; else 0
     */
    record PlanError(
            PlanErrorKind kind,
            @Nullable String field,
            List<String> fields,
            @Nullable String segment,
            @Nullable String other,
            @Nullable String value,
            @Nullable String otherValue,
            int dimensions,
            int max) {

        public PlanError {
            fields = List.copyOf(fields);
        }

        /** The field has {@code value} in {@code segment} but {@code otherValue} in {@code other}. */
        public static PlanError differ(
                PlanErrorKind kind, String field, String value, String segment, String otherValue, String other) {
            return new PlanError(kind, field, List.of(), segment, other, value, otherValue, 0, 0);
        }

        /** The index is sorted by {@code value} in {@code segment} but by {@code otherValue} in {@code other}. */
        public static PlanError indexSortDiffers(String value, String segment, String otherValue, String other) {
            return new PlanError(
                    PlanErrorKind.INDEX_SORT_DIFFERS, null, List.of(), segment, other, value, otherValue, 0, 0);
        }

        /** More than one of {@code fields} has what only one field may have. */
        public static PlanError twoFields(PlanErrorKind kind, List<String> fields) {
            return new PlanError(kind, null, fields, null, null, null, null, 0, 0);
        }

        /** The writer's Lucene has nothing for what {@code field} has; {@code null} for the index sort. */
        public static PlanError unsupported(PlanErrorKind kind, @Nullable String field) {
            return new PlanError(kind, field, List.of(), null, null, null, null, 0, 0);
        }

        /** {@code field} has {@code dimensions}, more than the writer's Lucene's {@code max}. */
        public static PlanError tooManyDimensions(PlanErrorKind kind, String field, int dimensions, int max) {
            return new PlanError(kind, field, List.of(), null, null, null, null, dimensions, max);
        }
    }

    /** What a {@link PlanError} is. */
    enum PlanErrorKind {
        /** The field's doc values are of two types. */
        DOC_VALUES_DIFFER,
        /** The field's points are of two shapes. */
        POINTS_DIFFER,
        /** The field's vectors are of two formats. */
        VECTORS_DIFFER,
        /** The segments are sorted by two index sorts. */
        INDEX_SORT_DIFFERS,
        /** Two fields hold soft deletes. */
        TWO_SOFT_DELETES_FIELDS,
        /** Two fields are parent fields of document blocks. */
        TWO_PARENT_FIELDS,
        /** The writer's Lucene has no points. */
        POINTS_UNSUPPORTED,
        /** The writer's Lucene has no KNN vectors. */
        VECTORS_UNSUPPORTED,
        /** The writer's Lucene has no soft deletes. */
        SOFT_DELETES_UNSUPPORTED,
        /** The writer's Lucene doesn't record a parent field of document blocks. */
        PARENT_UNSUPPORTED,
        /** The writer's Lucene has no index sort. */
        INDEX_SORT_UNSUPPORTED,
        /** The field's points have more dimensions than the writer's Lucene takes. */
        TOO_MANY_POINT_DIMENSIONS,
        /** The field's vectors have more dimensions than the writer's Lucene takes. */
        TOO_MANY_VECTOR_DIMENSIONS
    }

    /**
     * A change to a field to fit the schema, such as the positions dropped in {@code _2}, since {@code
     * _1} has freqs only; the client words it (ADR 0155 §7).
     *
     * @param field the field
     * @param kind what is dropped: parts of the postings, or the norms
     * @param segment the segment that loses it
     * @param other the segment that the schema follows: the one with the fewest parts of the
     *     postings, or one that omits the norms
     * @param dropped the parts of the postings dropped, in this order: freqs, positions, offsets,
     *     payloads; empty for the norms
     * @param kept the postings the field keeps, as {@code other} has them; {@code NONE} for the norms
     */
    record Change(
            String field,
            ChangeKind kind,
            String segment,
            String other,
            List<Part> dropped,
            RuntimeIndex.IndexOptions kept) {

        public Change {
            dropped = List.copyOf(dropped);
        }

        /** {@code segment} loses the parts {@code dropped} of the postings, since {@code other} has {@code kept}. */
        public static Change postings(
                String field, String segment, String other, List<Part> dropped, RuntimeIndex.IndexOptions kept) {
            return new Change(field, ChangeKind.POSTINGS, segment, other, dropped, kept);
        }

        /** {@code segment} loses its norms, since {@code other} omits them. */
        public static Change norms(String field, String segment, String other) {
            return new Change(field, ChangeKind.NORMS, segment, other, List.of(), RuntimeIndex.IndexOptions.NONE);
        }
    }

    /** What a {@link Change} drops. */
    enum ChangeKind {
        /** Parts of the postings. */
        POSTINGS,
        /** The norms. */
        NORMS
    }

    /** A part of the postings that a {@link Change} drops. */
    enum Part {
        FREQS,
        POSITIONS,
        OFFSETS,
        PAYLOADS
    }

    /**
     * What a write doesn't carry over, of the writer's own; the client words it (ADR 0155 §7).
     *
     * @param kind what it is
     * @param subject what it is about: the segment, or the field
     */
    record Warning(WarningKind kind, String subject) {}

    /** What a {@link Warning} is. */
    enum WarningKind {
        /** The segment {@code subject} isn't sorted by the index sort, and is sorted on write. */
        UNSORTED_SEGMENT,
        /** The HNSW graph of the field {@code subject} is built anew, with the writer's defaults. */
        HNSW_REBUILT
    }

    /** What a write goes through, segment by segment. */
    enum Phase {
        NORMS,
        POSTINGS,
        DOC_VALUES,
        POINTS,
        VECTORS,
        STORED_FIELDS,
        TERM_VECTORS,
        /** The merge into one segment, for {@link Segments#ONE}. */
        MERGE,
        COMMIT
    }

    /** Takes the progress of a write. */
    @FunctionalInterface
    interface Progress {

        /**
         * The write is at source segment {@code segment}, in {@code phase}, and has gone through {@code
         * done} documents or terms of it.
         */
        void report(int segment, Phase phase, long done);
    }

    /**
     * A written index.
     *
     * @param segments the segments it has
     * @param docs its documents: the source's live ones, soft-deleted ones included, which keep their
     *     soft-deletes field
     */
    record Result(int segments, int docs) {}
}
