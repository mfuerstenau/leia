package io.github.mfuerstenau.leia.client.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.i18n.LanguageTemplate.Outcome;
import io.github.mfuerstenau.leia.client.i18n.LanguageTemplate.Problem;
import io.github.mfuerstenau.leia.i18n.ConfigFolder;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LocaleLoader;
import io.github.mfuerstenau.leia.i18n.Locales;
import io.github.mfuerstenau.leia.i18n.Origin;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The template of a new language, the bundled English written to translate from (ADR 0155 §8). */
class LanguageTemplateTest {

    private static final Lang FR = new Lang("fr");

    @TempDir
    Path tmp;

    @Test
    void writesEnglishsFilesIntoTheNewLanguagesFolderNamedByItsCode() {
        Path config = tmp.resolve("config/leia");

        Outcome outcome = LanguageTemplate.write(config, "fr");

        Path folder = config.resolve("locales/fr");
        assertThat(outcome)
                .isEqualTo(new Outcome.Written(
                        folder,
                        List.of(
                                folder.resolve("common.ftl"),
                                folder.resolve("tui.ftl"),
                                folder.resolve("gui.ftl"),
                                folder.resolve("client.ftl"),
                                folder.resolve("keys.ftl"),
                                folder.resolve("language.ftl"))));
        Locales locales = LocaleLoader.load(List.of(new ConfigFolder(config, Origin.USER)));
        assertThat(locales.broken()).isEmpty();
        assertThat(locales.languages()).contains(FR);
        assertThat(locales.nativeName(FR)).isEqualTo("fr");
        assertThat(locales.origins(FR)).containsExactly(Origin.USER);
        assertThat(locales.tr(FR).t("common-language"))
                .isEqualTo(locales.tr(Lang.EN).t("common-language"));
        assertThat(locales.tr(FR).count(1204553)).isEqualTo("1,204,553");
        assertThat(folder.resolve("tui.ftl"))
                .hasContent(LocaleLoader.bundledTexts("en").get("tui"));
        assertThat(folder.resolve("language.ftl"))
                .content()
                .contains("language-name = fr\n")
                .doesNotContain("English")
                .contains("language-plural-one = ");
    }

    @Test
    void anEmptyFolderIsFilled() throws IOException {
        Path config = tmp.resolve("config");
        Files.createDirectories(config.resolve("locales/fr"));
        Files.writeString(config.resolve("locales/fr/notes.txt"), "mine");

        assertThat(LanguageTemplate.write(config, "fr")).isInstanceOf(Outcome.Written.class);
        assertThat(config.resolve("locales/fr/notes.txt")).hasContent("mine");
    }

    @Test
    void aBundledLanguageIsRefusedSinceAnOverrideHoldsOnlyTheMessagesChanged() {
        assertThat(LanguageTemplate.write(tmp, "en")).isEqualTo(new Outcome.Refused(Problem.BUNDLED, "en"));
        assertThat(LanguageTemplate.write(tmp, "de")).isEqualTo(new Outcome.Refused(Problem.BUNDLED, "de"));
        assertThat(tmp.resolve("locales")).doesNotExist();
    }

    @Test
    void aCodeThatNamesNoFolderOfALanguageIsRefused() {
        for (String code : List.of("FR", "fr-CA", "f", "fran", "", "../x")) {
            assertThat(LanguageTemplate.write(tmp, code))
                    .as(code)
                    .isEqualTo(new Outcome.Refused(Problem.BAD_CODE, code));
        }
        assertThat(tmp.resolve("locales")).doesNotExist();
    }

    @Test
    void aFolderWithFilesOfTheLanguageIsLeftAlone() throws IOException {
        Path mine = tmp.resolve("locales/fr/tui.ftl");
        Files.createDirectories(mine.getParent());
        Files.writeString(mine, "tui-x = mine\n");

        assertThat(LanguageTemplate.write(tmp, "fr"))
                .isEqualTo(new Outcome.Refused(
                        Problem.NOT_EMPTY, tmp.resolve("locales/fr").toString()));
        assertThat(mine).hasContent("tui-x = mine\n");
        try (var files = Files.list(mine.getParent())) {
            assertThat(files).containsExactly(mine);
        }
    }

    @Test
    void withoutAConfigFolderToWriteIntoNothingIsWritten() {
        assertThat(LanguageTemplate.write(null, "fr")).isEqualTo(new Outcome.Refused(Problem.NO_FOLDER, "fr"));
    }

    @Test
    void aFailedWriteLeavesNothingBehind() throws IOException {
        // A file where the folder should be: the write fails, and nothing of it is left.
        Path config = tmp.resolve("config");
        Files.createDirectories(config);
        Files.writeString(config.resolve("locales"), "not a folder");

        Outcome outcome = LanguageTemplate.write(config, "fr");

        assertThat(outcome)
                .isInstanceOfSatisfying(
                        Outcome.Refused.class,
                        refused -> assertThat(refused.problem()).isEqualTo(Problem.FAILED));
        assertThat(config.resolve("locales")).isRegularFile().hasContent("not a folder");
    }
}
