package io.github.mfuerstenau.leia.protocol.app.i18n;

import java.util.OptionalInt;

/**
 * A file, or a folder, of a language that was left out whole (ADR 0155 §8).
 *
 * @param path where it is
 * @param code the language's code, its folder's name
 * @param origin where it was found
 * @param line the line, from 1, where the entry starts in which the problem is; none for {@code
 *     UNREADABLE} and {@code BAD_CODE}
 * @param problem why it was left out
 */
public record BrokenLocaleFile(
        String path, String code, LocaleOrigin origin, OptionalInt line, LocaleProblem problem) {}
