package io.github.mfuerstenau.leia.tui.prompt;

import static io.github.mfuerstenau.leia.tui.TestScreens.ctrl;
import static io.github.mfuerstenau.leia.tui.TestScreens.key;

import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.tui.FitScenes;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The open prompt and the export prompt fit 80 by 24 in every bundled language, in each state (ADR 0155). */
class PromptsFitTest {

    private static final String[] DATA = {
        "json", "terms", "doc", "data", "idx", "classpath", "no", "such", "file", "directory"
    };

    @TempDir
    Path dir;

    private static void check(FitScenes scenes, String scene, OpenPlay play) {
        scenes.body(scene, frame -> play.prompt.render(frame, frame.area()));
    }

    private static void check(FitScenes scenes, String scene, ExportPlay play) {
        scenes.body(scene, frame -> play.prompt.render(frame, frame.area()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void theOpenPromptFitsInEachState(String code) {
        FitScenes scenes = new FitScenes(new Lang(code), DATA);
        List<String> recent = List.of("/data/idx", "/data/other");

        OpenPlay play = OpenPlay.of(scenes.words(), "/data/idx", recent, DirectoryImpl.FS, OpenMode.READER);
        check(scenes, "path", play);
        play.press(key(KeyCode.UP));
        check(scenes, "recent path", play);
        play.press(ctrl('d'));
        check(scenes, "other directory", play);
        play.press(ctrl('n'));
        check(scenes, "without a reader", play);
        play.press(key(KeyCode.ENTER));
        check(scenes, "opening", play);

        for (ErrorCode error : List.of(
                ErrorCode.INDEX_NOT_FOUND, ErrorCode.CORRUPT_INDEX, ErrorCode.MISSING_CODEC, ErrorCode.NOT_AN_INDEX)) {
            OpenPlay failed = OpenPlay.of(scenes.words(), "/data/idx", recent, DirectoryImpl.FS, OpenMode.READER);
            failed.press(key(KeyCode.ENTER));
            failed.failOpen(error, "No such file or directory: /data/idx");
            check(scenes, "error " + error, failed);
        }
        scenes.assertFit();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void theOpenPromptListsTheFoldersThatMatch(String code) throws IOException {
        FitScenes scenes = new FitScenes(new Lang(code), DATA);
        for (String name : List.of("alpha", "alps", "beta")) {
            Files.createDirectory(dir.resolve(name));
        }
        OpenPlay play = OpenPlay.of(scenes.words(), dir.toString() + "/", List.of(), DirectoryImpl.FS, OpenMode.READER);

        play.press(key(KeyCode.TAB));
        check(scenes, "folders", play);
        scenes.assertFit();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void theExportPromptFitsInEachState(String code) throws IOException {
        FitScenes scenes = new FitScenes(new Lang(code), DATA);

        ExportPlay document = ExportPlay.document(scenes.words(), 7, List.of(), true, null, dir);
        check(scenes, "document", document);
        document.press(key(KeyCode.TAB));
        check(scenes, "document without terms and points", document);
        document.press(ctrl('y'));
        check(scenes, "copying", document);

        ExportPlay plain = ExportPlay.document(scenes.words(), 7, List.of(), false, null, dir);
        check(scenes, "document of an index that can't rebuild", plain);

        ExportPlay missing = ExportPlay.document(scenes.words(), 1, List.of(), true, null, dir);
        missing.press(ctrl('u'));
        missing.type("out/d.json");
        missing.press(key(KeyCode.ENTER));
        check(scenes, "no such directory", missing);

        Files.writeString(dir.resolve("d.json"), "old");
        ExportPlay overwrite = ExportPlay.document(scenes.words(), 1, List.of(), true, null, dir);
        overwrite.press(ctrl('u'));
        overwrite.type("d.json");
        overwrite.press(key(KeyCode.ENTER));
        check(scenes, "overwrite question", overwrite);

        ExportPlay inIndex = ExportPlay.document(scenes.words(), 1, List.of(dir.toString()), true, null, dir);
        inIndex.press(key(KeyCode.ENTER));
        check(scenes, "into an index directory", inIndex);

        ExportPlay terms = ExportPlay.terms(scenes.words(), "body", null, dir);
        check(scenes, "terms", terms);
        terms.press(key(KeyCode.TAB));
        check(scenes, "terms, other delimiter", terms);
        terms.press(ctrl('f'));
        check(scenes, "terms, other format", terms);
        terms.press(key(KeyCode.ENTER));
        check(scenes, "exporting", terms);
        scenes.assertFit();
    }
}
