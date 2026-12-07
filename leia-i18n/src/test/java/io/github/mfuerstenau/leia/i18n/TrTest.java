package io.github.mfuerstenau.leia.i18n;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The translator: lookup, the fallback to {@code en} and the message's own fallback (ADR 0155 §4, §6). */
class TrTest {

    private static final Lang DE = new Lang("de");
    private static final Locales LOCALES = Locales.of(List.of(
            new LocaleFile("en", Origin.BUNDLED, "en.ftl", """
                    a = A
                    b = B
                    files = { $count ->
                        [one] one file
                       *[other] { $count } files
                    }
                    only-attributes =
                        .title = Title
                    """), new LocaleFile("de", Origin.BUNDLED, "de.ftl", """
                    language-group-separator = .
                    language-plural-one = i = 1
                    a = De-A
                    """)));

    @Test
    void theChosenLanguageFirstThenEnglish() {
        Tr de = LOCALES.tr(DE);
        assertThat(de.t("a")).isEqualTo("De-A");
        assertThat(de.t("b")).isEqualTo("B");
        assertThat(de.t("files", Arg.number("count", 1204553))).isEqualTo("1.204.553 files");
        assertThat(de.t("only-attributes.title")).isEqualTo("Title");
    }

    @Test
    void theLanguagesNameInItselfElseItsCode() {
        Locales bundled = LocaleLoader.bundled();
        assertThat(bundled.tr(DE).languageName()).isEqualTo("Deutsch");
        assertThat(bundled.tr(Lang.EN).languageName()).isEqualTo("English");
        // Not English's name: a language without one of its own shows by its code.
        assertThat(LOCALES.tr(DE).languageName()).isEqualTo("de");
    }

    @Test
    void aKeyMissingInEnglishFailsAnAssertion() {
        Tr de = LOCALES.tr(DE);
        assertThatThrownBy(() -> de.t("nothere")).isInstanceOf(AssertionError.class);
        assertThatThrownBy(() -> de.t("only-attributes")).isInstanceOf(AssertionError.class);
    }

    @Test
    void hasLooksInEnglishToo() {
        Tr de = LOCALES.tr(DE);
        assertThat(de.has("a")).isTrue();
        assertThat(de.has("b")).isTrue();
        assertThat(de.has("only-attributes.title")).isTrue();
        assertThat(de.has("only-attributes")).isFalse();
        assertThat(de.has("nothere")).isFalse();
    }

    @Test
    void aNoticeFallsBackToEnglishThenToItsFallbackAndNeverThrows() {
        Tr de = LOCALES.tr(DE);
        assertThat(de.notice("a", List.of(), "fallback")).isEqualTo("De-A");
        assertThat(de.notice("b", List.of(), "fallback")).isEqualTo("B");
        assertThat(de.notice("nothere", List.of(), "fallback")).isEqualTo("fallback");
        assertThat(de.notice("only-attributes", List.of(), "fallback")).isEqualTo("fallback");
        assertThat(de.notice("", List.of(), "fallback")).isEqualTo("fallback");
        assertThat(de.notice("a..b", List.of(), "fallback")).isEqualTo("fallback");
        assertThat(de.notice("files", List.of(new Arg("count", ArgKind.NUMBER, "many")), "fallback"))
                .isEqualTo("many files");
        assertThat(de.notice("files", List.of(new Arg("count", ArgKind.KEY, "files")), "fallback"))
                .isEqualTo("{$count} files files");
    }

    @Test
    void withLangGivesAnotherTranslator() {
        Tr de = LOCALES.tr(DE);
        Tr en = de.withLang(Lang.EN);
        assertThat(en.lang()).isEqualTo(Lang.EN);
        assertThat(de.lang()).isEqualTo(DE);
        assertThat(en.t("a")).isEqualTo("A");
        assertThat(en.count(1204553)).isEqualTo("1,204,553");
        assertThat(de.count(1204553)).isEqualTo("1.204.553");
    }

    @Test
    void theArgumentsFactories() {
        assertThat(Arg.text("a", "x")).isEqualTo(new Arg("a", ArgKind.TEXT, "x"));
        assertThat(Arg.number("a", -3)).isEqualTo(new Arg("a", ArgKind.NUMBER, "-3"));
        assertThat(Arg.size("a", 1024)).isEqualTo(new Arg("a", ArgKind.SIZE, "1024"));
        assertThat(Arg.date("a", 0)).isEqualTo(new Arg("a", ArgKind.DATE, "0"));
        assertThat(Arg.key("a", "b")).isEqualTo(new Arg("a", ArgKind.KEY, "b"));
    }
}
