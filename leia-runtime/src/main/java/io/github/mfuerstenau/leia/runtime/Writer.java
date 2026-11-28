package io.github.mfuerstenau.leia.runtime;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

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
     * @param warnings what isn't carried over, in words
     * @param errors why it can't be written; empty if it can
     */
    record Plan(
            List<SegmentSource.FieldSpec> fields,
            List<SegmentSource.SortSpec> indexSort,
            List<Change> changes,
            List<String> warnings,
            List<String> errors) {}

    /** A change to a field to fit the schema, such as {@code positions dropped in _2}. */
    record Change(String field, String change) {}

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
