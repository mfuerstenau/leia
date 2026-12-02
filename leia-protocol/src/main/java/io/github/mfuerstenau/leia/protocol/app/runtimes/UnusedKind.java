package io.github.mfuerstenau.leia.protocol.app.runtimes;

/** What an unused file of {@code runtimes/} is (ADR 0133). */
public enum UnusedKind {
    /** A jar that the runtime's lists don't name. */
    JAR,
    /** An unfinished download. */
    PART,
    /** A folder that no runtime of this leia is called. */
    FOLDER
}
