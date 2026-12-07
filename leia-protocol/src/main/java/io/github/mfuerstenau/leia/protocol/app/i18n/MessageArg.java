package io.github.mfuerstenau.leia.protocol.app.i18n;

/**
 * An argument of a {@link Message}: {@code { $name }} in its text (ADR 0155 §6).
 *
 * @param name the variable's name, without {@code $}
 * @param kind how the frontend shows it, and selects a variant by it
 * @param value the value as a string: an integer for {@code NUMBER}, {@code SIZE} and {@code DATE},
 *     a key for {@code KEY}
 */
public record MessageArg(String name, MessageArgKind kind, String value) {}
