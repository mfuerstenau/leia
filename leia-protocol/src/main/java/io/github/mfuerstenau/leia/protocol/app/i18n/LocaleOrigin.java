package io.github.mfuerstenau.leia.protocol.app.i18n;

/** Where a language's files come from (ADR 0155 §8). */
public enum LocaleOrigin {
    /** {@code locales/} in a user config folder. */
    USER,
    /** {@code locales/} in a system config folder, which an administrator writes. */
    SYSTEM,
    /** leia's own, in {@code leia.jar} and {@code leia-gui}. */
    BUNDLED
}
