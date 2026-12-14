package io.github.mfuerstenau.leia.tui.convert;

import static io.github.mfuerstenau.leia.tui.TestScreens.ctrl;
import static io.github.mfuerstenau.leia.tui.TestScreens.key;

import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPhase;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.tui.FitScenes;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The converter's window fits 80 by 24 in every bundled language, in each of its states (ADR 0155). */
class ConvertFitTest {

    private static final String[] DATA = {"body", "lucene", "index", "rank", "price", "tag"};

    private static void check(FitScenes scenes, String scene, ConvertPlay play) {
        scenes.body(scene, frame -> play.window.render(frame, frame.area()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void everyStateOfTheWindowFits(String code) {
        FitScenes scenes = new FitScenes(new Lang(code), DATA);

        ConvertPlay none = new ConvertPlay(scenes.words(), null, null);
        check(scenes, "looking for runtimes", none);
        none.targets(List.of());
        check(scenes, "no target", none);

        ConvertPlay play = new ConvertPlay(scenes.words(), null, Path.of("/work"));
        play.targets(ConvertWindowTest.TARGETS);
        check(scenes, "planning", play);
        play.planned(ConvertWindowTest.plan(ConvertWindowTest.LUCENE10, List.of()));
        check(scenes, "plan", play);
        play.press(ctrl('s'));
        play.press(ctrl('n'));
        check(scenes, "plan, one segment, norms copied", play);
        play.press(ctrl('t'));
        play.planned(ConvertWindowTest.plan(ConvertWindowTest.LUCENE9, List.of(ConvertWindowTest.TWO_TYPES)));
        check(scenes, "plan with an error", play);

        ConvertPlay deriving = new ConvertPlay(scenes.words(), null, Path.of("/work"));
        deriving.targets(ConvertWindowTest.TARGETS);
        deriving.planned(ConvertWindowTest.planDeriving(ConvertWindowTest.LUCENE10, List.of()));
        deriving.press(ctrl('v'));
        check(scenes, "doc values to derive", deriving);
        deriving.press(key(' '));
        deriving.press(key(KeyCode.DOWN));
        deriving.press(key(' '));
        deriving.press(key(KeyCode.ENTER));
        check(scenes, "doc values, a name typed", deriving);
        deriving.press(key(KeyCode.ESCAPE));
        deriving.press(key(KeyCode.ESCAPE));
        deriving.planned(ConvertWindowTest.planDeriving(
                ConvertWindowTest.LUCENE10, deriving.window.view().docValues()));
        check(scenes, "plan with doc values", deriving);
        ConvertPlay nothing = new ConvertPlay(scenes.words(), null, Path.of("/work"));
        nothing.targets(ConvertWindowTest.TARGETS);
        nothing.planned(ConvertWindowTest.plan(ConvertWindowTest.LUCENE10, List.of()));
        nothing.press(ctrl('v'));
        check(scenes, "no doc values to derive", nothing);

        ConvertPlay running = new ConvertPlay(scenes.words(), null, Path.of("/work"));
        running.targets(ConvertWindowTest.TARGETS);
        running.planned(ConvertWindowTest.plan(ConvertWindowTest.LUCENE10, List.of()));
        running.press(key(KeyCode.ENTER));
        check(scenes, "starting", running);
        running.started(7);
        running.progress(new GetConvertResult(1, 2, Optional.of(ConvertPhase.POSTINGS), 2048, Optional.empty()));
        check(scenes, "copying", running);
        running.progress(new GetConvertResult(
                1,
                2,
                Optional.of(ConvertPhase.COMMIT),
                0,
                Optional.of(new ConvertResult("/data/index-lucene9", "9.12.3", 2, 10, List.of()))));
        check(scenes, "done", running);

        ConvertPlay failing = new ConvertPlay(scenes.words(), null, Path.of("/work"));
        failing.targets(ConvertWindowTest.TARGETS);
        failing.planned(ConvertWindowTest.plan(ConvertWindowTest.LUCENE10, List.of()));
        failing.press(key(KeyCode.ENTER));
        failing.startFailed("The folder isn't empty: /data/index-lucene10");
        check(scenes, "a start that failed", failing);
        scenes.assertFit();
    }
}
