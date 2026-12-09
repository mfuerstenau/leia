package io.github.mfuerstenau.leia.protocol.app.paths;

/**
 * Params of {@code createDirectory} (ADR 0156).
 *
 * @param parent the folder to create it in, absolute or with {@code ~} for the client's home
 * @param name the new folder's name: one component, no separator
 */
public record CreateDirectoryParams(String parent, String name) {}
