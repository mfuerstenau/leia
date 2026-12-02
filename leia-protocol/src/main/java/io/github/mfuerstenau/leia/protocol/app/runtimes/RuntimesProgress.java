package io.github.mfuerstenau.leia.protocol.app.runtimes;

import java.util.List;

/**
 * How far the install of the runtimes window is (ADR 0148).
 *
 * @param cancelled whether it was cancelled, and ends by itself
 * @param jarCount the jars it downloads or copies
 * @param total the bytes of those jars
 * @param done the bytes downloaded or copied so far
 * @param runtimes each runtime, with its jars
 */
public record RuntimesProgress(
        boolean cancelled, int jarCount, long total, long done, List<InstallRuntimeProgress> runtimes) {}
