package io.github.mfuerstenau.leia.protocol.app.runtimes;

/** How many runtimes, files and bytes the checked rows come to (ADR 0148). */
public record RuntimesTotal(int runtimes, int files, long bytes) {}
