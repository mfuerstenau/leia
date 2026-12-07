package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.i18n.LanguageStore;
import io.github.mfuerstenau.leia.i18n.ConfigFolder;
import io.github.mfuerstenau.leia.i18n.Origin;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.i18n.BrokenLocaleFile;
import io.github.mfuerstenau.leia.protocol.app.i18n.GetLanguagesParams;
import io.github.mfuerstenau.leia.protocol.app.i18n.GetLanguagesResult;
import io.github.mfuerstenau.leia.protocol.app.i18n.LanguageInfo;
import io.github.mfuerstenau.leia.protocol.app.i18n.LocaleOrigin;
import io.github.mfuerstenau.leia.protocol.app.i18n.LocaleProblem;
import io.github.mfuerstenau.leia.protocol.app.i18n.SetLanguageParams;
import io.github.mfuerstenau.leia.protocol.app.i18n.UserLocaleFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** {@code getLanguages} and {@code setLanguage} (ADR 0155 §8, §9). */
class LanguagesHandlerTest {

    private static final LanguageInfo DE = new LanguageInfo("de", "Deutsch", List.of(LocaleOrigin.BUNDLED));
    private static final LanguageInfo EN = new LanguageInfo("en", "English", List.of(LocaleOrigin.BUNDLED));

    @TempDir
    Path tmp;

    private AppBackend app;

    @AfterEach
    void close() {
        if (app != null) {
            app.close();
        }
    }

    private AppBackend app(LanguageStore languages) {
        app = AppBackend.start(
                LanguagesHandlerTest::noServer, new AppBackend.Services(History.inMemory()).withLanguages(languages));
        return app;
    }

    private AppBackend app() {
        return app(new LanguageStore(
                List.of(
                        new ConfigFolder(tmp.resolve("user"), Origin.USER),
                        new ConfigFolder(tmp.resolve("system"), Origin.SYSTEM)),
                List.of(tmp.resolve("user/language"), tmp.resolve("system/language")),
                tmp.resolve("user/language")));
    }

    /** No server: the languages are the client's alone. */
    private static <P, R> CompletableFuture<R> noServer(RpcMethod<P, R> method, P params) {
        return CompletableFuture.failedFuture(new AssertionError("No server call: " + method.name()));
    }

    private static <R> R get(CompletableFuture<R> future) throws Exception {
        return future.get(10, TimeUnit.SECONDS);
    }

    @Test
    void withoutTheUsersFoldersTheBundledLanguagesAlone() throws Exception {
        GetLanguagesResult result =
                get(app(LanguageStore.none()).call(AppMethods.GET_LANGUAGES, new GetLanguagesParams()));

        assertThat(result)
                .isEqualTo(new GetLanguagesResult(List.of(DE, EN), List.of(), List.of(), Optional.empty(), false));
    }

    @Test
    void theUsersAndTheSystemsFilesWithTheirOrigins() throws Exception {
        Path override = write("user/locales/de/mine.ftl", "key-ctrl = STRG\n");
        Path french = write("system/locales/fr/language.ftl", "language-name = Français\n");

        GetLanguagesResult result = get(app().call(AppMethods.GET_LANGUAGES, new GetLanguagesParams()));

        assertThat(result.languages())
                .containsExactly(
                        new LanguageInfo("de", "Deutsch", List.of(LocaleOrigin.USER, LocaleOrigin.BUNDLED)),
                        EN,
                        new LanguageInfo("fr", "Français", List.of(LocaleOrigin.SYSTEM)));
        assertThat(result.userFiles())
                .containsExactly(
                        new UserLocaleFile("de", LocaleOrigin.USER, override.toString(), "key-ctrl = STRG\n"),
                        new UserLocaleFile("fr", LocaleOrigin.SYSTEM, french.toString(), "language-name = Français\n"));
        assertThat(result.broken()).isEmpty();
        assertThat(result.canSave()).isTrue();
    }

    @Test
    void theBrokenFilesWithTheirLinesIfTheyHaveOne() throws Exception {
        Path bad = write("user/locales/de/bad.ftl", "key-shift = SHIFT\nkey-ctrl = { NUMBER(1) }\n");
        Path folder = Files.createDirectories(tmp.resolve("user/locales/German"));

        GetLanguagesResult result = get(app().call(AppMethods.GET_LANGUAGES, new GetLanguagesParams()));

        assertThat(result.broken())
                .containsExactlyInAnyOrder(
                        new BrokenLocaleFile(
                                bad.toString(), "de", LocaleOrigin.USER, OptionalInt.of(2), LocaleProblem.FUNCTION),
                        new BrokenLocaleFile(
                                folder.toString(),
                                "German",
                                LocaleOrigin.USER,
                                OptionalInt.empty(),
                                LocaleProblem.BAD_CODE));
        assertThat(result.languages()).containsExactly(DE, EN);
    }

    @Test
    void aLanguageIsSavedByItsPrimarySubtagAndCleared() throws Exception {
        AppBackend app = app();

        GetLanguagesResult saved = get(app.call(AppMethods.SET_LANGUAGE, new SetLanguageParams("de-AT")));

        assertThat(saved.saved()).hasValue("de");
        assertThat(tmp.resolve("user/language")).content(StandardCharsets.UTF_8).isEqualTo("de\n");
        assertThat(get(app.call(AppMethods.GET_LANGUAGES, new GetLanguagesParams()))
                        .saved())
                .hasValue("de");

        write("system/language", "en\n");
        GetLanguagesResult cleared = get(app.call(AppMethods.SET_LANGUAGE, new SetLanguageParams((String) null)));

        assertThat(tmp.resolve("user/language")).doesNotExist();
        assertThat(cleared.saved()).as("the administrator's default").hasValue("en");
    }

    @Test
    void aLanguageOfTheUsersOwnCanBeSaved() throws Exception {
        write("user/locales/fr/language.ftl", "language-name = Français\n");

        assertThat(get(app().call(AppMethods.SET_LANGUAGE, new SetLanguageParams("fr")))
                        .saved())
                .hasValue("fr");
    }

    @Test
    void aCodeThatIsNoLanguageIsRefused() {
        AppBackend app = app();

        for (String code : List.of("xx", "", "  ")) {
            ExecutionException failed = org.junit.jupiter.api.Assertions.assertThrows(
                    ExecutionException.class,
                    () -> app.call(AppMethods.SET_LANGUAGE, new SetLanguageParams(code))
                            .get(10, TimeUnit.SECONDS));
            assertThat(failed.getCause()).isInstanceOf(RpcException.class);
            RpcException refused = (RpcException) failed.getCause();
            assertThat(refused.code()).isEqualTo(ErrorCode.INVALID_PARAMS);
            assertThat(refused.getMessage()).contains("de, en");
        }
        assertThat(tmp.resolve("user/language")).doesNotExist();
    }

    private Path write(String path, String text) throws IOException {
        Path file = tmp.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return file;
    }
}
