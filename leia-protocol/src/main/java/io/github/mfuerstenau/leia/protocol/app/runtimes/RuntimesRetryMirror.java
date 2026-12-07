package io.github.mfuerstenau.leia.protocol.app.runtimes;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.Optional;

/** A mirror to retry a failed download from, and why the jar failed from it, if it did (ADR 0148). */
public record RuntimesRetryMirror(MirrorInfo mirror, Optional<Message> failure) {}
