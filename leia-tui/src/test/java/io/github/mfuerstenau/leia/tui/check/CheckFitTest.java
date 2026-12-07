package io.github.mfuerstenau.leia.tui.check;

import static io.github.mfuerstenau.leia.tui.TestScreens.key;

import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.protocol.check.CheckIndexResult;
import io.github.mfuerstenau.leia.protocol.check.GetCheckTargetsResult;
import io.github.mfuerstenau.leia.tui.FitScenes;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The check screen fits 80 by 24 in every bundled language, in each of its states (ADR 0155). */
class CheckFitTest {

    private static final String[] DATA = {
        "line", "data", "segments", "lucene", "checksum", "failed", "docs", "kib", "the", "directory", "can", "read"
    };

    private static void check(FitScenes scenes, String scene, CheckPlay play) {
        scenes.body(scene, frame -> play.screen.render(frame, frame.area()));
        scenes.footer(scene, play.screen.keys());
    }

    private static CheckPlay loaded(FitScenes scenes, boolean levels, boolean threads) {
        CheckPlay play = new CheckPlay(scenes.words(), levels, threads, 6);
        play.listed(new GetCheckTargetsResult(List.of(
                CheckTest.target("/data/a", false, "_0", "_1", "_2"), CheckTest.target("/data/b", true, "_0"))));
        return play;
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void everyStateOfTheScreenFits(String code) {
        FitScenes scenes = new FitScenes(new Lang(code), DATA);

        CheckPlay listing = new CheckPlay(scenes.words(), true, true, 6);
        check(scenes, "listing", listing);
        listing.listFailed("The directory can't be read");
        check(scenes, "a listing that failed", listing);

        CheckPlay play = loaded(scenes, true, true);
        check(scenes, "targets", play);
        play.press(key(KeyCode.DOWN));
        play.press(key(' '));
        check(scenes, "a segment marked", play);
        play.press(key('l'));
        check(scenes, "other level", play);
        play.press(key('t'));
        check(scenes, "other threads", play);
        play.press(key(KeyCode.ENTER));
        check(scenes, "starting", play);
        play.started(1);
        play.progress(CheckTest.lines(0, 40), null);
        check(scenes, "running", play);
        play.press(key(KeyCode.TAB));
        check(scenes, "running, other focus", play);
        play.progress(
                CheckTest.lines(40, 60),
                new CheckIndexResult(List.of(CheckTest.broken("/data/a"), CheckTest.unreadable("/data/b")), 50));
        check(scenes, "bad outcome", play);

        CheckPlay clean = loaded(scenes, false, false);
        clean.press(key(KeyCode.ENTER));
        clean.started(1);
        clean.progress(CheckTest.lines(0, 5), new CheckIndexResult(List.of(CheckTest.index("/data/a", true)), 50));
        check(scenes, "clean outcome, no levels", clean);

        CheckPlay failing = loaded(scenes, true, true);
        failing.press(key(KeyCode.ENTER));
        failing.startFailed("No index is open");
        check(scenes, "a start that failed", failing);
        scenes.assertFit();
    }
}
