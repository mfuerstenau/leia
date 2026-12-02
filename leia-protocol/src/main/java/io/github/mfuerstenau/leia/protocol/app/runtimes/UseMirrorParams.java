package io.github.mfuerstenau.leia.protocol.app.runtimes;

/**
 * Params of {@code useMirror} (ADR 0124).
 *
 * @param uri the mirror to try first from now on: one of {@code planRuntimes}'s mirrors, or another
 *     {@code https} URL of a mirror of Maven Central
 */
public record UseMirrorParams(String uri) {}
