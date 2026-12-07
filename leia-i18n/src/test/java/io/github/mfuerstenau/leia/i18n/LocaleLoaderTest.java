package io.github.mfuerstenau.leia.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The user's and the system's languages and overrides, in the config folders (ADR 0155 §8). */
class LocaleLoaderTest {

    private static final Lang DE = new Lang("de");
    private static final Lang FR = new Lang("fr");

    @TempDir
    Path tmp;

    @Test
    void aUserFileOverridesOneMessageAndTheRestStays() throws IOException {
        Path user = write("user/locales/de/mine.ftl", "key-ctrl = STRG\n");
        Locales locales = LocaleLoader.load(List.of(new ConfigFolder(tmp.resolve("user"), Origin.USER)));
        assertThat(locales.broken()).isEmpty();
        assertThat(locales.tr(DE).keys("Ctrl+Shift+A")).isEqualTo("STRG+Umschalt+A");
        assertThat(locales.userFiles())
                .containsExactly(new LocaleFile("de", Origin.USER, user.toString(), "key-ctrl = STRG\n"));
    }

    @Test
    void aUserLanguageWithAndWithoutItsName() throws IOException {
        write("user/locales/fr/language.ftl", "language-name = Français\nlanguage-plural-one = i = 0,1\n");
        write("user/locales/fr/keys.ftl", "key-ctrl = Ctrl-fr\n");
        write("user/locales/it/keys.ftl", "key-ctrl = Ctrl-it\n");
        Locales locales = LocaleLoader.load(List.of(new ConfigFolder(tmp.resolve("user"), Origin.USER)));
        assertThat(locales.languages()).containsExactly(DE, Lang.EN, FR, new Lang("it"));
        assertThat(locales.nativeName(FR)).isEqualTo("Français");
        assertThat(locales.nativeName(new Lang("it"))).isEqualTo("it");
        assertThat(locales.origins(FR)).containsExactly(Origin.USER);
        Tr fr = locales.tr(FR);
        assertThat(fr.keys("Ctrl+Shift")).isEqualTo("Ctrl-fr+Shift");
        assertThat(fr.count(1204553)).isEqualTo("1,204,553");
        assertThat(locales.plural(FR).category(0)).isEqualTo("one");
        assertThat(locales.plural(new Lang("it")).category(1)).isEqualTo("other");
    }

    @Test
    void aBrokenFileIsLeftOutWhole() throws IOException {
        Path bad = write("user/locales/de/bad.ftl", "key-shift = SHIFT\nkey-ctrl = { NUMBER(1) }\n");
        write("user/locales/fr/bad.ftl", "key-ctrl = {\n");
        Locales locales = LocaleLoader.load(List.of(new ConfigFolder(tmp.resolve("user"), Origin.USER)));
        assertThat(locales.broken())
                .containsExactly(
                        new BrokenFile(bad.toString(), "de", Origin.USER, 2, Reason.FUNCTION),
                        new BrokenFile(
                                tmp.resolve("user/locales/fr/bad.ftl").toString(),
                                "fr",
                                Origin.USER,
                                1,
                                Reason.SYNTAX));
        assertThat(locales.tr(DE).keys("Shift")).isEqualTo("Umschalt");
        assertThat(locales.parse("fr")).isEmpty();
        assertThat(locales.userFiles()).isEmpty();
    }

    @Test
    void theUsersFoldersBeforeTheSystemsBeforeTheBundled() throws IOException {
        write("user/locales/de/a.ftl", "key-ctrl = USER\n");
        write("system/locales/de/a.ftl", "key-ctrl = SYSTEM\nkey-alt = SYSTEM-ALT\n");
        Locales locales = LocaleLoader.load(List.of(
                new ConfigFolder(tmp.resolve("user"), Origin.USER),
                new ConfigFolder(tmp.resolve("system"), Origin.SYSTEM)));
        assertThat(locales.tr(DE).keys("Ctrl+Alt+Shift")).isEqualTo("USER+SYSTEM-ALT+Umschalt");
        assertThat(locales.origins(DE)).containsExactly(Origin.USER, Origin.SYSTEM, Origin.BUNDLED);
        assertThat(locales.origins(Lang.EN)).containsExactly(Origin.BUNDLED);
    }

    @Test
    void aFolderThatIsNoLanguageCodeAndAFileThatIsNoUtf8() throws IOException {
        write("user/locales/German/a.ftl", "key-ctrl = X\n");
        Path latin1 = tmp.resolve("user/locales/de/latin1.ftl");
        Files.createDirectories(latin1.getParent());
        Files.write(latin1, "key-ctrl = Grüße\n".getBytes(StandardCharsets.ISO_8859_1));
        Files.writeString(tmp.resolve("user/locales/de/notes.txt"), "not a resource");
        Locales locales = LocaleLoader.load(List.of(
                new ConfigFolder(tmp.resolve("user"), Origin.USER),
                new ConfigFolder(tmp.resolve("missing"), Origin.SYSTEM)));
        assertThat(locales.broken())
                .containsExactly(
                        new BrokenFile(
                                tmp.resolve("user/locales/German").toString(),
                                "German",
                                Origin.USER,
                                0,
                                Reason.BAD_CODE),
                        new BrokenFile(latin1.toString(), "de", Origin.USER, 0, Reason.UNREADABLE));
        assertThat(locales.tr(DE).keys("Ctrl")).isEqualTo("Strg");
    }

    @Test
    void theBundledLanguagesAlone() {
        Locales locales = LocaleLoader.bundled();
        assertThat(locales.languages()).containsExactly(DE, Lang.EN);
        assertThat(locales.userFiles()).isEmpty();
        assertThat(locales.origins(new Lang("fr"))).isEmpty();
    }

    @Test
    void theBundledTextsOfALanguageAreItsFilesByArea() {
        java.util.Map<String, String> texts = LocaleLoader.bundledTexts("en");
        assertThat(texts.keySet()).containsExactly("common", "tui", "gui", "client", "keys", "language");
        assertThat(texts.get("language")).contains("language-name = English");
        List<LocaleFile> files = texts.entrySet().stream()
                .map(e -> new LocaleFile("fr", Origin.USER, e.getKey() + ".ftl", e.getValue()))
                .toList();
        Locales locales = Locales.of(files);
        assertThat(locales.broken()).isEmpty();
        assertThat(locales.tr(FR).keys("Ctrl")).isEqualTo("Ctrl");
        assertThat(LocaleLoader.bundledCodes()).containsExactly("en", "de");
    }

    @Test
    void onlyABundledLanguageHasBundledTexts() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> LocaleLoader.bundledTexts("fr"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private Path write(String path, String text) throws IOException {
        Path file = tmp.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
        return file;
    }
}
