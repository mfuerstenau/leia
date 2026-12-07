package io.github.mfuerstenau.leia.tui.app;

import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.i18n.ConfigFolder;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LangChoice;
import io.github.mfuerstenau.leia.i18n.LocaleLoader;
import io.github.mfuerstenau.leia.i18n.Locales;
import io.github.mfuerstenau.leia.i18n.Origin;
import io.github.mfuerstenau.leia.protocol.version.JavaRuntime;
import io.github.mfuerstenau.leia.protocol.version.VersionResult;
import io.github.mfuerstenau.leia.tui.TestScreens;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The language that {@code Main} chose (ADR 0155 §9), as the start screen and the About tab name it. */
class AppLanguageTest {

    private static final VersionResult VERSION =
            new VersionResult("leia-server", "1", "abc", "t", new JavaRuntime("25", "v", "/h"));

    private static final Locales LOCALES = LocaleLoader.bundled();

    private static final Lang FR = new Lang("fr");

    @TempDir
    Path tmp;

    private static App app(LangChoice choice) {
        return new App(VERSION, null).withLanguage(choice, LOCALES.tr(choice.lang()), LOCALES.languages());
    }

    private static String about(App app) {
        app.handleKey(key('?'));
        app.handleKey(key(KeyCode.TAB));
        return TestScreens.render(app::render, 160, 60);
    }

    @Test
    void anUnknownCodeIsNamedOnTheStartScreenOnce() {
        App app = app(new LangChoice(Lang.EN, LangChoice.Source.ENV, "fr"));

        assertThat(TestScreens.render(app::render, 160, 30))
                .contains("Language fr of LEIA_LANG unknown: English instead");
        app.handleKey(key('z'));
        assertThat(TestScreens.render(app::render, 160, 30)).doesNotContain("Language fr");
    }

    @Test
    void aKnownCodeIsNoNotice() {
        App app = app(new LangChoice(new Lang("de"), LangChoice.Source.FLAG, null));

        assertThat(TestScreens.render(app::render, 160, 30)).doesNotContain("unknown");
    }

    @Test
    void theAboutTabNamesTheLanguageAndWhatChoseIt() {
        assertThat(about(app(new LangChoice(new Lang("de"), LangChoice.Source.FLAG, null))))
                .contains("Sprache", "Deutsch (de, --lang)");
        assertThat(about(app(new LangChoice(Lang.EN, LangChoice.Source.DEFAULT, null))))
                .contains("Language", "English (en)");
        assertThat(about(app(new LangChoice(Lang.EN, LangChoice.Source.SAVED, "xx"))))
                .contains("Language", "English (en): xx of the language saved is unknown");
    }

    /**
     * The user's folder: French, with two words of its own and a file left out, and German with one
     * message of the user's (ADR 0155 §8).
     */
    private Locales users() throws IOException {
        write("locales/fr/language.ftl", "language-name = Français\nlanguage-plural-one = i = 0,1\n");
        write("locales/fr/tui.ftl", "tui-key-quit = quitter\n");
        write("locales/fr/broken.ftl", "tui-key-open = { NUMBER($n) }\n");
        write("locales/de/mine.ftl", "tui-key-quit = schließen\n");
        return LocaleLoader.load(List.of(new ConfigFolder(tmp, Origin.USER)));
    }

    private static App app(Locales locales, LangChoice choice) {
        return new App(VERSION, null)
                .withLanguage(choice, locales.tr(choice.lang()), locales.languages(), locales.broken());
    }

    @Test
    void aUsersLanguageShowsItsOwnWordsAndEnglishForTheRest() throws IOException {
        App app = app(users(), new LangChoice(FR, LangChoice.Source.FLAG, null));
        app.handleKey(key('z'));

        assertThat(TestScreens.render(app::render, 100, 30)).contains("q quitter", "No index open");
        assertThat(about(app)).contains("Language", "Français (fr, --lang)");
    }

    @Test
    void aUsersMessageOverridesItsOwnAndTheRestStaysGerman() throws IOException {
        App app = app(users(), new LangChoice(new Lang("de"), LangChoice.Source.SAVED, null));
        app.handleKey(key('z'));

        assertThat(TestScreens.render(app::render, 100, 30)).contains("q schließen", "Kein Index geöffnet");
    }

    @Test
    void aFileLeftOutIsNamedOnTheStartScreenOnce() throws IOException {
        App app = app(users(), new LangChoice(Lang.EN, LangChoice.Source.DEFAULT, null));

        assertThat(TestScreens.render(app::render, 160, 30))
                .contains("Language file left out: fr/broken.ftl:1, a function call");
        app.handleKey(key('z'));
        assertThat(TestScreens.render(app::render, 160, 30)).doesNotContain("left out");
    }

    @Test
    void severalFilesLeftOutAreCountedAndAnUnknownCodeIsNamedFirst() throws IOException {
        write("locales/German/a.ftl", "x = y\n");
        Locales locales = users();

        assertThat(TestScreens.render(
                        app(locales, new LangChoice(Lang.EN, LangChoice.Source.DEFAULT, null))::render, 160, 30))
                .contains("Language file left out: German/, no language code (+1 more)");
        assertThat(TestScreens.render(
                        app(locales, new LangChoice(Lang.EN, LangChoice.Source.ENV, "it"))::render, 160, 30))
                .contains("Language it of LEIA_LANG unknown: English instead");
    }

    @Test
    void nCyclesThroughTheUsersLanguagesToo() throws IOException {
        App app = app(users(), new LangChoice(Lang.EN, LangChoice.Source.DEFAULT, null));

        // In the order of their codes: de, en, fr.
        assertThat(app.handleKey(key('N'))).contains(new Action.SaveLanguage("fr"));
        assertThat(TestScreens.render(app::render, 100, 30)).contains("Language: Français");
        assertThat(app.handleKey(key('N'))).contains(new Action.SaveLanguage("de"));
        assertThat(app.handleKey(key('N'))).contains(new Action.SaveLanguage("en"));
    }

    private void write(String path, String text) throws IOException {
        Path file = tmp.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    @Test
    void nOnTheStartScreenCyclesTheLanguagesAndSavesTheOneSwitchedTo() {
        App app = app(new LangChoice(Lang.EN, LangChoice.Source.DEFAULT, null));
        assertThat(TestScreens.render(app::render, 100, 30)).contains("q quit");

        assertThat(app.handleKey(key('N'))).contains(new Action.SaveLanguage("de"));
        assertThat(app.tr().lang()).isEqualTo(new Lang("de"));
        assertThat(TestScreens.render(app::render, 100, 30)).contains("Sprache: Deutsch");
        app.handleKey(key('z'));
        assertThat(TestScreens.render(app::render, 100, 30)).contains("q beenden", "Kein Index geöffnet");
        assertThat(about(app)).contains("Sprache", "Deutsch (de, der gespeicherten Sprache)");

        app.handleKey(key(KeyCode.ESCAPE));
        assertThat(app.handleKey(key('N'))).contains(new Action.SaveLanguage("en"));
        assertThat(TestScreens.render(app::render, 100, 30)).contains("Language: English");
        app.handleKey(key('z'));
        assertThat(TestScreens.render(app::render, 100, 30)).contains("q quit", "No index open");
    }
}
