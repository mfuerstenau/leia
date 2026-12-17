package io.github.mfuerstenau.leia.tui.app;

import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LangChoice;
import io.github.mfuerstenau.leia.i18n.LocaleLoader;
import io.github.mfuerstenau.leia.i18n.Locales;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateCheckChoice;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateCheckResult;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateInfo;
import io.github.mfuerstenau.leia.protocol.version.JavaRuntime;
import io.github.mfuerstenau.leia.protocol.version.VersionResult;
import io.github.mfuerstenau.leia.tui.TestScreens;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The question whether to check for updates at start, {@code U}, and a newer release found (ADR 0171). */
class AppUpdateCheckTest {

    private static final VersionResult VERSION =
            new VersionResult("leia-server", "1.2.2", "abc", "t", new JavaRuntime("25", "v", "/h"));

    private static final Locales LOCALES = LocaleLoader.bundled();

    private static final UpdateInfo NEWER = new UpdateInfo("1.3.0", "https://example.org/1.3.0");

    private static App app(Lang lang) {
        return new App(VERSION, null)
                .withLanguage(
                        new LangChoice(lang, LangChoice.Source.DEFAULT, null), LOCALES.tr(lang), LOCALES.languages());
    }

    private static UpdateCheckResult unset() {
        return new UpdateCheckResult(UpdateCheckChoice.UNSET, true, (UpdateInfo) null);
    }

    @Test
    void asksOnceWhenNothingIsChosen() {
        App app = app(Lang.EN);
        app.updateCheckLoaded(unset(), true);

        assertThat(TestScreens.render(app::render, 80, 24))
                .contains("Check for a newer leia at each start?", "y  check at start", "n  don't check");
        assertThat(app.handleKey(key('y'))).contains(new Action.SetUpdateCheck(true));
        assertThat(app.updateQuestionShown()).isFalse();
        assertThat(TestScreens.render(app::render, 80, 24)).doesNotContain("Check for a newer leia");
    }

    @Test
    void noIsSavedToo() {
        App app = app(Lang.EN);
        app.updateCheckLoaded(unset(), true);

        assertThat(app.handleKey(key('n'))).contains(new Action.SetUpdateCheck(false));
        assertThat(app.updateQuestionShown()).isFalse();
    }

    @Test
    void escapeSavesNothing() {
        App app = app(Lang.EN);
        app.updateCheckLoaded(unset(), true);

        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(app.updateQuestionShown()).isFalse();
    }

    @Test
    void otherKeysWaitForTheAnswer() {
        App app = app(Lang.EN);
        app.updateCheckLoaded(unset(), true);

        assertThat(app.handleKey(key('o'))).isEmpty();
        assertThat(app.updateQuestionShown()).isTrue();
    }

    @Test
    void asksNotWhenChosenOrWhenNothingCanBeSaved() {
        App chosen = app(Lang.EN);
        chosen.updateCheckLoaded(new UpdateCheckResult(UpdateCheckChoice.OFF, true, (UpdateInfo) null), true);
        App unsaved = app(Lang.EN);
        unsaved.updateCheckLoaded(new UpdateCheckResult(UpdateCheckChoice.UNSET, false, (UpdateInfo) null), true);
        App saved = app(Lang.EN);
        saved.updateCheckLoaded(unset(), false);

        assertThat(chosen.updateQuestionShown()).isFalse();
        assertThat(unsaved.updateQuestionShown()).isFalse();
        assertThat(saved.updateQuestionShown()).isFalse();
    }

    @Test
    void uTurnsItOnAndOff() {
        App app = app(Lang.EN);
        app.updateCheckLoaded(new UpdateCheckResult(UpdateCheckChoice.OFF, true, (UpdateInfo) null), true);

        assertThat(app.handleKey(key('U'))).contains(new Action.SetUpdateCheck(true));
        assertThat(TestScreens.render(app::render, 80, 24)).contains("Update check at start: on");
        assertThat(app.handleKey(key('U'))).contains(new Action.SetUpdateCheck(false));
        assertThat(TestScreens.render(app::render, 80, 24)).contains("Update check at start: off");
    }

    @Test
    void aNewerReleaseShowsQuietlyOnTheStartScreenAndInAbout() {
        App app = app(Lang.EN);
        app.updateCheckLoaded(new UpdateCheckResult(UpdateCheckChoice.ON, true, Optional.empty()), true);
        app.updateFound(NEWER);

        assertThat(TestScreens.render(app::render, 120, 30))
                .contains("Newer release: leia 1.3.0, https://example.org/1.3.0");
        app.handleKey(key('?'));
        app.handleKey(key(KeyCode.TAB));
        assertThat(TestScreens.render(app::render, 160, 60))
                .contains("checked at start (U); newer: leia 1.3.0, https://example.org/1.3.0");
    }

    @Test
    void theQuestionFitsInGerman() {
        App app = app(new Lang("de"));
        app.updateCheckLoaded(unset(), true);

        String screen = TestScreens.render(app::render, 80, 24);
        assertThat(screen).contains("Bei jedem Start nach neuerer", "y  beim Start prüfen", "nächstes Mal fragen");
    }
}
