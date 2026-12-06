package io.github.mfuerstenau.leia.protocol.app.i18n;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code setLanguage}.
 *
 * @param code the language to save, matched by its primary subtag, so that {@code de-AT} saves {@code
 *     de}; none clears the user's saved language
 */
public record SetLanguageParams(Optional<String> code) {

    /** The language {@code code}, or none to clear it. */
    public SetLanguageParams(@Nullable String code) {
        this(Optional.ofNullable(code));
    }
}
