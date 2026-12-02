package io.github.mfuerstenau.leia.protocol.app.runtimes;

import java.util.Optional;

/** A mirror to retry a failed download from, and why the jar failed from it, if it did (ADR 0148). */
public record RuntimesRetryMirror(MirrorInfo mirror, Optional<String> failure) {}
