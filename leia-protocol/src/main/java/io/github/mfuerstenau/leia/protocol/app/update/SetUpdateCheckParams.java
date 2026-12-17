package io.github.mfuerstenau.leia.protocol.app.update;

/**
 * Params of {@code setUpdateCheck}.
 *
 * @param enabled whether leia looks for a newer release at each start from now on
 */
public record SetUpdateCheckParams(boolean enabled) {}
