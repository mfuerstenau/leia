package io.github.mfuerstenau.leia.client.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.i18n.ConfigFolder;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.Origin;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The user's languages and the language saved (ADR 0155 §8, §9). */
class LanguageStoreTest {

    @TempDir
    Path tmp;

    private LanguageStore store() {
        return new LanguageStore(
                List.of(
                        new ConfigFolder(tmp.resolve("user"), Origin.USER),
                        new ConfigFolder(tmp.resolve("system"), Origin.SYSTEM)),
                List.of(tmp.resolve("user/language"), tmp.resolve("system/language")),
                tmp.resolve("user/language"));
    }

    @Test
    void nothingIsSavedAtFirst() {
        assertThat(store().saved()).isEmpty();
        assertThat(store().canSave()).isTrue();
    }

    @Test
    void theSavedLanguageIsReadByItsPrimarySubtag() throws IOException {
        write("system/language", "  de_AT  \nignored\n");

        assertThat(store().saved()).hasValue("de");
    }

    @Test
    void aBlankFileSavesNothingAndHidesNoSystemOne() throws IOException {
        write("system/language", "de\n");
        write("user/language", " \n");

        assertThat(store().saved()).isEmpty();
    }

    @Test
    void aSavedLanguageIsReadBack() {
        LanguageStore store = store();
        store.save(new Lang("de"));

        assertThat(store.saved()).hasValue("de");
        assertThat(tmp.resolve("user/language")).content(StandardCharsets.UTF_8).isEqualTo("de\n");
        assertThat(tmp.resolve("user"))
                .isDirectoryNotContaining(path -> path.toString().endsWith(".tmp"));
    }

    @Test
    void clearingDeletesTheUsersOnlySoThatTheSystemsHolds() throws IOException {
        write("system/language", "en\n");
        LanguageStore store = store();
        store.save(new Lang("de"));

        store.clear();

        assertThat(tmp.resolve("user/language")).doesNotExist();
        assertThat(store.saved()).hasValue("en");
        store.clear();
        assertThat(store.saved()).hasValue("en");
    }

    @Test
    void theFoldersAreReadAnewEachTime() throws IOException {
        LanguageStore store = store();
        assertThat(store.locales().languages()).containsExactly(new Lang("de"), Lang.EN);

        write("user/locales/fr/language.ftl", "language-name = Français\n");

        assertThat(store.locales().languages()).containsExactly(new Lang("de"), Lang.EN, new Lang("fr"));
    }

    @Test
    void aBrokenFileIsLoggedOnceThoughTheFoldersAreReadAnew() throws IOException {
        write("user/locales/fr/bad.ftl", "x = { NUMBER($n) }\n");
        List<LogRecord> records = new ArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                records.add(record);
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        };
        Logger logger = Logger.getLogger(LanguageStore.class.getName());
        logger.addHandler(handler);
        try {
            LanguageStore store = store();
            store.locales();
            store.locales();
        } finally {
            logger.removeHandler(handler);
        }

        assertThat(records).singleElement().satisfies(record -> {
            assertThat(record.getLevel()).isEqualTo(Level.WARNING);
            assertThat(record.getMessage())
                    .isEqualTo("Language file left out: " + tmp.resolve("user/locales/fr/bad.ftl") + ":1: FUNCTION");
        });
    }

    @Test
    void withoutAFolderToWriteNothingIsSaved() {
        LanguageStore none = LanguageStore.none();
        none.save(new Lang("de"));
        none.clear();

        assertThat(none.canSave()).isFalse();
        assertThat(none.saved()).isEmpty();
        assertThat(none.locales().languages()).containsExactly(new Lang("de"), Lang.EN);
        assertThat(none.locales().userFiles()).isEmpty();
    }

    @Test
    void aFailedWriteIsNoError() throws IOException {
        // A file where the folder should be: the write fails.
        write("blocked", "");
        LanguageStore store =
                new LanguageStore(List.of(), List.of(tmp.resolve("blocked/language")), tmp.resolve("blocked/language"));

        store.save(new Lang("de"));
        store.clear();

        assertThat(store.saved()).isEmpty();
    }

    private void write(String path, String text) throws IOException {
        Path file = tmp.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }
}
