package io.github.mfuerstenau.leia.protocol.app.open;

/**
 * Params of {@code openIndexPath} (ADR 0150).
 *
 * @param session the open window's session
 * @param path the path to open, exactly as typed: a leading {@code ~} is the client's home, and a
 *     relative path is resolved against the server's working directory
 */
public record OpenPathParams(long session, String path) {}
