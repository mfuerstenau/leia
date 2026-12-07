package io.github.mfuerstenau.leia.protocol.app.i18n;

import java.util.List;
import java.util.Optional;

/**
 * Result of {@code getLanguages} and of {@code setLanguage}. It names no language in use: each
 * frontend chooses its own from {@code --lang}, {@code LEIA_LANG} and {@code saved} (ADR 0155 §9).
 *
 * @param languages the languages, bundled or the user's, by code
 * @param userFiles the user's files that parsed, then the system's, each folder's by name: the order
 *     in which a message of an earlier file wins
 * @param broken the files left out, the user's first, then the system's, each by path
 * @param saved the language saved last, read from the first config folder that has one, the system's
 *     included, by its primary subtag; none if none is saved
 * @param canSave whether a user config folder can hold the saved language
 */
public record GetLanguagesResult(
        List<LanguageInfo> languages,
        List<UserLocaleFile> userFiles,
        List<BrokenLocaleFile> broken,
        Optional<String> saved,
        boolean canSave) {}
