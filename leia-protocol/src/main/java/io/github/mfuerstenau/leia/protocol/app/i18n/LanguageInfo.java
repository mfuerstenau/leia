package io.github.mfuerstenau.leia.protocol.app.i18n;

import java.util.List;

/**
 * A language leia has.
 *
 * @param code its code, such as {@code de}
 * @param nativeName its name in itself, {@code language-name} of its files; its code without one
 * @param origins where its files come from, in the order user, system, bundled
 */
public record LanguageInfo(String code, String nativeName, List<LocaleOrigin> origins) {}
