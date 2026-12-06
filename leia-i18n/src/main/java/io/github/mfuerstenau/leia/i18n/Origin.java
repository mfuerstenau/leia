package io.github.mfuerstenau.leia.i18n;

/** Where a language's file comes from; the user's are read before the system's, and both before leia's. */
public enum Origin {
    /** A config folder of the user's (ADR 0122). */
    USER,
    /** A config folder of the system's, such as {@code /etc/xdg/leia}. */
    SYSTEM,
    /** leia's own, in leia.jar. */
    BUNDLED,
}
