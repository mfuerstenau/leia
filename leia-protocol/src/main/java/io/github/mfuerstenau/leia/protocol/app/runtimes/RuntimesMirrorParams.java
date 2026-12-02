package io.github.mfuerstenau.leia.protocol.app.runtimes;

/**
 * Params of {@code useRuntimesMirror} (ADR 0124, ADR 0148).
 *
 * @param session the runtimes window's session
 * @param uri one of the view's mirrors, or a URL of the user's own
 */
public record RuntimesMirrorParams(long session, String uri) {}
