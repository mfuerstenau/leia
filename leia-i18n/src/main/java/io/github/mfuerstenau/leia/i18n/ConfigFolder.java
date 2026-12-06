package io.github.mfuerstenau.leia.i18n;

import java.nio.file.Path;

/**
 * A config folder whose {@code locales/} may hold languages, such as {@code ~/.config/leia} (ADR 0122).
 *
 * @param path the config folder, not its {@code locales/}
 * @param origin whether it is the user's or the system's
 */
public record ConfigFolder(Path path, Origin origin) {}
