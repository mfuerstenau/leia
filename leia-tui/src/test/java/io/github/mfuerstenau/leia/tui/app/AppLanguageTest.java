package io.github.mfuerstenau.leia.tui.app;

import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LangChoice;
import io.github.mfuerstenau.leia.i18n.LocaleLoader;
import io.github.mfuerstenau.leia.i18n.Locales;
import io.github.mfuerstenau.leia.protocol.version.JavaRuntime;
import io.github.mfuerstenau.leia.protocol.version.VersionResult;
import io.github.mfuerstenau.leia.tui.TestScreens;
import org.junit.jupiter.api.Test;

/** The language that {@code Main} chose (ADR 0155 §9), as the start screen and the About tab name it. */
class AppLanguageTest {

    private static final VersionResult VERSION =
            new VersionResult("leia-server", "1", "abc", "t", new JavaRuntime("25", "v", "/h"));

    private static final Locales LOCALES = LocaleLoader.bundled();

    private static App app(LangChoice choice) {
        return new App(VERSION, null).withLanguage(choice, LOCALES.tr(choice.lang()));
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
                .contains("Language", "Deutsch (de, --lang)");
        assertThat(about(app(new LangChoice(Lang.EN, LangChoice.Source.DEFAULT, null))))
                .contains("Language", "English (en)");
        assertThat(about(app(new LangChoice(Lang.EN, LangChoice.Source.SAVED, "xx"))))
                .contains("Language", "English (en): xx of the language saved is unknown");
    }
}
