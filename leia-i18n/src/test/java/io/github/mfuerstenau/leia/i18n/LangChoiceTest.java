package io.github.mfuerstenau.leia.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The language chosen: --lang, then LEIA_LANG, then the saved one, then English (ADR 0155 §9). */
class LangChoiceTest {

    private static final Locales LOCALES = LocaleLoader.bundled();
    private static final Lang DE = new Lang("de");

    @Test
    void theFlagThenTheEnvironmentThenTheSavedOne() {
        assertThat(LangChoice.resolve(LOCALES, "de", "en", "en"))
                .isEqualTo(new LangChoice(DE, LangChoice.Source.FLAG, null));
        assertThat(LangChoice.resolve(LOCALES, null, "de", "en"))
                .isEqualTo(new LangChoice(DE, LangChoice.Source.ENV, null));
        assertThat(LangChoice.resolve(LOCALES, null, null, "de"))
                .isEqualTo(new LangChoice(DE, LangChoice.Source.SAVED, null));
        assertThat(LangChoice.resolve(LOCALES, null, null, null))
                .isEqualTo(new LangChoice(Lang.EN, LangChoice.Source.DEFAULT, null));
    }

    @Test
    void aBlankValueIsUnset() {
        assertThat(LangChoice.resolve(LOCALES, " ", "", "de"))
                .isEqualTo(new LangChoice(DE, LangChoice.Source.SAVED, null));
    }

    @Test
    void anUnknownCodeGivesEnglishAndStopsThere() {
        assertThat(LangChoice.resolve(LOCALES, "fr", "de", "de"))
                .isEqualTo(new LangChoice(Lang.EN, LangChoice.Source.FLAG, "fr"));
        assertThat(LangChoice.resolve(LOCALES, null, "klingon-x", "de"))
                .isEqualTo(new LangChoice(Lang.EN, LangChoice.Source.ENV, "klingon-x"));
    }

    @Test
    void aCodeIsMatchedByItsPrimarySubtag() {
        assertThat(LOCALES.parse("de-AT")).contains(DE);
        assertThat(LOCALES.parse("de_CH")).contains(DE);
        assertThat(LOCALES.parse(" DE ")).contains(DE);
        assertThat(LOCALES.parse("fr")).isEmpty();
        assertThat(LOCALES.parse("")).isEmpty();
        assertThat(Lang.primary("pt-BR")).isEqualTo("pt");
    }

    @Test
    void theBundledLanguagesWithTheirNames() {
        assertThat(LOCALES.languages()).containsExactly(DE, Lang.EN);
        assertThat(LOCALES.nativeName(DE)).isEqualTo("Deutsch");
        assertThat(LOCALES.nativeName(Lang.EN)).isEqualTo("English");
    }
}
