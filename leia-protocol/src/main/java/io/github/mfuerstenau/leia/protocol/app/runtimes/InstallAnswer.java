package io.github.mfuerstenau.leia.protocol.app.runtimes;

/** What to do after a jar's download failed (ADR 0124). */
public enum InstallAnswer {
    /** Download the jar again, from the mirror given, and the jars after it too. */
    RETRY,
    /** The jar's runtime fails; the install goes on with the next runtime. */
    SKIP,
    /** The jar's runtime fails, and the runtimes not begun yet are cancelled. */
    ABORT
}
