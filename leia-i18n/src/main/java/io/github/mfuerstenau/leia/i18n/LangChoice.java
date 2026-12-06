package io.github.mfuerstenau.leia.i18n;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The language chosen, and by what (ADR 0155 §9).
 *
 * @param lang the language
 * @param source what chose it
 * @param unknown the code that {@link #source} named but no language has, so that the frontend warns
 *     once; {@link #lang} is then English
 */
public record LangChoice(Lang lang, Source source, @Nullable String unknown) {

    /** What chose the language. */
    public enum Source {
        /** {@code --lang}. */
        FLAG,
        /** The environment variable {@code LEIA_LANG}. */
        ENV,
        /** The saved {@code language} of the config folder. */
        SAVED,
        /** Nothing: English. */
        DEFAULT,
    }

    /**
     * The first of the three that is set and not blank chooses. A code no language has gives English
     * and stops there, rather than falling through to the next. The OS locale is never read.
     */
    public static LangChoice resolve(
            Locales locales, @Nullable String flag, @Nullable String env, @Nullable String saved) {
        @Nullable String[] values = {flag, env, saved};
        Source[] sources = {Source.FLAG, Source.ENV, Source.SAVED};
        for (int i = 0; i < values.length; i++) {
            String value = values[i];
            if (value != null && !value.isBlank()) {
                Optional<Lang> lang = locales.parse(value);
                return lang.isPresent()
                        ? new LangChoice(lang.get(), sources[i], null)
                        : new LangChoice(Lang.EN, sources[i], value.strip());
            }
        }
        return new LangChoice(Lang.EN, Source.DEFAULT, null);
    }
}
