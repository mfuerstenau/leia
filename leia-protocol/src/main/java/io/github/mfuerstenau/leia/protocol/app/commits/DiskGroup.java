package io.github.mfuerstenau.leia.protocol.app.commits;

/**
 * What a group of a commit's files holds (CO-5), told by the files' extensions. A compound file's parts
 * can't be told apart, so its bytes are {@link #COMPOUND}'s.
 */
public enum DiskGroup {
    /** The terms and their postings: {@code .tim}, {@code .doc}, {@code .pos}, …, and before Lucene 4 {@code .tis}, {@code .frq}, {@code .prx}. */
    POSTINGS,
    /** {@code .dvd}, {@code .dvm}, {@code .dvs}, {@code .dvp}, and Lucene 4.0's {@code _dv.cfs}. */
    DOC_VALUES,
    /** {@code .fdt}, {@code .fdx}, {@code .fdm}. */
    STORED_FIELDS,
    /** {@code .nvd}, {@code .nvm}, and before Lucene 4.2 {@code .nrm}, {@code _nrm.cfs} and separate norms. */
    NORMS,
    /** {@code .kdd}, {@code .kdi}, {@code .kdm}, and before Lucene 8.6 {@code .dim}, {@code .dii}. */
    POINTS,
    /** KNN vectors and their graphs: {@code .vec}, {@code .vex}, {@code .vem}, … */
    VECTORS,
    /** {@code .tvd}, {@code .tvx}, {@code .tvm}, and before Lucene 4.2 {@code .tvf}. */
    TERM_VECTORS,
    /** {@code .liv}, and before Lucene 4 {@code .del}. */
    DELETIONS,
    /** Compound files, {@code .cfs} and {@code .cfe}, and Lucene 3's doc store {@code .cfx}. */
    COMPOUND,
    /** {@code segments_N}, {@code .si}, {@code .fnm}, and extensions leia doesn't know. */
    OTHER
}
