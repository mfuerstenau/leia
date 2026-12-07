package io.github.mfuerstenau.leia.tui.analysis;

import static io.github.mfuerstenau.leia.tui.TestScreens.key;

import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.client.query.AnalyzerSettings;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.tui.FitScenes;
import io.github.mfuerstenau.leia.tui.text.Words;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The analysis screen and its two forms fit 80 by 24 in every bundled language (ADR 0155). */
class AnalysisFitTest {

    private static final String[] DATA = {"title", "body", "standard", "lowercase", "whitespace", "keyword"};

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void theAnalyzerFormFitsInEveryShapeAndRow(String code) {
        FitScenes scenes = new FitScenes(new Lang(code), DATA);
        Words words = scenes.words();

        // The analyzer's choices: the standard one, each preset, and the custom chain (← from standard).
        for (int choice = -1; choice < 12; choice++) {
            AnalyzerForm form = new AnalyzerForm(words, new AnalyzerSettings(), AnalyzerFormTest.components());
            for (int i = 0; i < Math.abs(choice); i++) {
                form.handleKey(key(choice < 0 ? KeyCode.LEFT : KeyCode.RIGHT));
            }
            for (int row = 0; row < 14; row++) {
                String scene = "analyzer choice " + choice + " row " + row;
                scenes.body(scene, frame -> form.render(frame, frame.area()));
                scenes.legend(scene, form.keys());
                form.handleKey(key(KeyCode.DOWN));
            }
        }
        scenes.assertFit();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void theScreenAndItsAutoStopWordsFormFit(String code) {
        FitScenes scenes = new FitScenes(new Lang(code), DATA);
        AnalysisPlay play = new AnalysisPlay(scenes.words(), List.of("title", "body"), null);

        scenes.body("analysis", frame -> play.screen.render(frame, frame.area()));
        scenes.footer("analysis", play.screen.keys());
        play.press(key('/'));
        play.type("the quick brown fox");
        scenes.body("analysis with text", frame -> play.screen.render(frame, frame.area()));
        play.press(key(KeyCode.ESCAPE));
        play.press(key('w'));
        scenes.popup("auto stop words", frame -> play.screen.render(frame, frame.area()));
        play.press(key(KeyCode.ESCAPE));
        play.press(key('e'));
        scenes.popup("analyzer form", frame -> play.screen.render(frame, frame.area()));
        scenes.assertFit();
    }
}
