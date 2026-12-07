/**
 * The records of {@code getLanguages} and {@code setLanguage} (ADR 0155 §8, §9): the languages leia
 * has, the user's own files for a frontend that doesn't read the config folders, the broken files,
 * and the language saved; and {@code Message}, leia's words in a view, which the frontend renders in
 * its language (ADR 0155 §6).
 */
@NullMarked
package io.github.mfuerstenau.leia.protocol.app.i18n;

import org.jspecify.annotations.NullMarked;
