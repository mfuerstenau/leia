package io.github.mfuerstenau.leia.tui.documents;

import static io.github.mfuerstenau.leia.tui.TestScreens.key;

import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.tui.FitScenes;
import io.github.mfuerstenau.leia.tui.widgets.Keys;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The documents screen fits 80 by 24 in every bundled language, with each of its prompts (ADR 0155). */
class DocumentsFitTest {

    private static final String[] DATA = {"id", "body", "rank", "extra", "doc", "red", "blue", "second", "string"};

    private static DocumentsPlay play(FitScenes scenes) {
        return new DocumentsPlay(
                scenes.words(),
                List.of(
                        DocumentsTest.schema("id", 0),
                        DocumentsTest.schema("body", 1, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS, true),
                        DocumentsTest.schema("rank", 2),
                        DocumentsTest.schema("extra", 3)),
                5);
    }

    private static void check(FitScenes scenes, String scene, DocumentsPlay play) {
        scenes.body(scene, frame -> play.documents.render(frame, frame.area()));
        scenes.footer(scene, play.keys());
    }

    /** Every key of the legend that a character names. */
    private static List<Character> characters(Keys keys) {
        List<Character> characters = new ArrayList<>();
        for (Keys.Section section : keys.sections()) {
            for (Keys.Key key : section.keys()) {
                if (key.key().length() == 1 && !characters.contains(key.key().charAt(0))) {
                    characters.add(key.key().charAt(0));
                }
            }
        }
        return characters;
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void theScreenFitsOnEachFieldAndWithEachKeysPrompt(String code) {
        FitScenes scenes = new FitScenes(new Lang(code), DATA);
        DocumentsPlay play = play(scenes);
        check(scenes, "no document yet", play);
        play.loaded(DocumentsTest.document(0));
        check(scenes, "document", play);
        for (int field = 1; field < 4; field++) {
            play.handleKey(key(KeyCode.DOWN));
            check(scenes, "field " + field, play);
        }
        play.loaded(DocumentsTest.document(1, true));
        check(scenes, "a deleted document", play);

        // Each key of the legend, then Esc: the prompts, the seek line and the help.
        for (char c : characters(play.keys())) {
            DocumentsPlay each = play(scenes);
            each.loaded(DocumentsTest.document(0));
            scenes.body("before " + c, frame -> each.documents.render(frame, frame.area()));
            each.handleKey(key(c));
            scenes.popup("key " + c, frame -> each.documents.render(frame, frame.area()));
            scenes.footer("key " + c, each.keys());
            each.handleKey(key(KeyCode.ESCAPE));
        }
        scenes.assertFit();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void theViewerFitsAsItStepsThroughTheDocuments(String code) {
        FitScenes scenes = new FitScenes(new Lang(code), DATA);
        DocumentsPlay play = play(scenes)
                .withSegments(List.of(
                        new DocumentsModel.SegmentStart(0, "_0", 0, 2, 2),
                        new DocumentsModel.SegmentStart(0, "_1", 2, 3, 3)));
        play.loaded(DocumentsTest.document(0));
        play.handleKey(key(KeyCode.DOWN));
        play.handleKey(key('v'));
        check(scenes, "the viewer", play);
        play.handleKey(key('P'));
        play.handleKey(key(KeyCode.RIGHT));
        play.handleKey(key(KeyCode.RIGHT));
        play.loaded(DocumentsTest.document(1, true));
        check(scenes, "the viewer on the next, deleted document of a pinned segment", play);
        play.handleKey(key(KeyCode.RIGHT));
        play.handleKey(key(KeyCode.RIGHT));
        check(scenes, "the viewer at the end of the pinned segment", play);
        play.handleKey(key('P'));
        play.handleKey(key(KeyCode.RIGHT));
        play.loaded(DocumentsTest.document(2, false, List.of(DocumentsTest.string("doc-2")), List.of(), null));
        check(scenes, "the viewer on a document with nothing in its field", play);
        play.handleKey(key('i'));
        scenes.popup("the go-to prompt over the viewer", frame -> play.documents.render(frame, frame.area()));
        scenes.assertFit();
    }
}
