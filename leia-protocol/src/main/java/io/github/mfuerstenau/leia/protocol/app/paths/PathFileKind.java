package io.github.mfuerstenau.leia.protocol.app.paths;

/** The files that a path's completion or a folder's listing offers besides folders (ADR 0147, ADR 0156). */
public enum PathFileKind {
    /** Jars, as {@code --jar} and {@code addJars} take them. */
    JAR,
    /** Every file, as a file to write may be any. */
    ALL
}
