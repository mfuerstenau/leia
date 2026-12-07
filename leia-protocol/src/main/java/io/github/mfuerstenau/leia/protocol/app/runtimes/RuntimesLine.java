package io.github.mfuerstenau.leia.protocol.app.runtimes;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;

/** A line of what the backend made of the new runtimes (ADR 0148). */
public record RuntimesLine(RuntimesLineTone tone, Message text) {}
