package io.github.mfuerstenau.leia.protocol.app.paths;

/**
 * A directory, or a file of the kind asked for, whose name the last component of a typed path
 * begins (ADR 0147).
 *
 * @param name its name
 * @param directory whether it is a directory
 * @param text what a list shows and inserts: a directory with its separator
 */
public record PathCandidate(String name, boolean directory, String text) {}
