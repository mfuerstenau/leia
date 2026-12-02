package io.github.mfuerstenau.leia.protocol.app.runtimes;

/** A line of what the backend made of the new runtimes (ADR 0148). */
public record RuntimesLine(RuntimesLineTone tone, String text) {}
