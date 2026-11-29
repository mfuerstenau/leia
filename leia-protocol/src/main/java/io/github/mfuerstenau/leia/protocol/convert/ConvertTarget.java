package io.github.mfuerstenau.leia.protocol.convert;

/**
 * A runtime that can write a copy of the open index (ADR 0134): one whose Lucene is no older than
 * the newest segment of the index.
 *
 * @param runtime its folder in {@code runtimes/}, such as {@code lucene10}
 * @param luceneVersion the version of its Lucene, such as {@code 10.6.0}
 * @param major the major version the copy is created with
 */
public record ConvertTarget(String runtime, String luceneVersion, int major) {}
