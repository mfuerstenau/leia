package io.github.mfuerstenau.leia.protocol.app.check;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;

/**
 * A level a check can run at (ADR 0022).
 *
 * @param level the level, as {@code setCheckLevel} takes it
 * @param name what it checks: {@code checksums}, {@code integrity} or {@code slow}
 */
public record CheckLevel(int level, Message name) {}
