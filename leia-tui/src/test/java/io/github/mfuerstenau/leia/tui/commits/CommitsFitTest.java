package io.github.mfuerstenau.leia.tui.commits;

import static io.github.mfuerstenau.leia.tui.TestScreens.key;

import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.tui.event.KeyModifiers;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.tui.FitScenes;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The commits screen fits 80 by 24 in every bundled language, in each of its states (ADR 0155). */
class CommitsFitTest {

    private static final String[] DATA = {
        "segments",
        "lucene",
        "writer",
        "demo",
        "source",
        "flush",
        "timestamp",
        "body",
        "category",
        "embedding",
        "id",
        "stored",
        "cfs",
        "fdt",
        "hnsw",
        "vectors",
        "format",
        "per",
        "field",
        "dv",
        "fst",
        "index",
        "data",
        "the",
        "directory",
        "can",
        "read",
        // The disk usage's files, whose extensions begin words.
        "tim",
        "vec",
        "liv",
        // The unit of the larger sizes, which German's "gibt" begins with.
        "GiB"
    };

    private static void check(FitScenes scenes, String scene, CommitsPlay play) {
        scenes.body(scene, frame -> play.screen.render(frame, frame.area()));
        scenes.footer(scene, play.screen.keys());
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void everyStateOfTheScreenFits(String code) {
        FitScenes scenes = new FitScenes(new Lang(code), DATA);

        CommitsPlay loading = new CommitsPlay(scenes.words(), List.of("index"), true);
        check(scenes, "listing", loading);
        loading.listFailed(0, "The directory can't be read");
        check(scenes, "a listing that failed", loading);

        CommitsPlay play = new CommitsPlay(scenes.words(), List.of("index"), true);
        play.listed(0, CommitsTest.list(CommitsTest.commit(4, true), CommitsTest.commit(3, false)));
        check(scenes, "reading the commit", play);
        play.read(0, CommitsTest.details(4, true));
        check(scenes, "commit", play);
        play.press(key(KeyCode.ENTER));
        check(scenes, "segments", play);
        play.press(key(KeyCode.DOWN));
        check(scenes, "segment", play);
        play.press(key(KeyCode.TAB));
        check(scenes, "segment, other focus", play);
        play.press(key(KeyCode.ESCAPE));
        play.press(key(KeyCode.DOWN));
        check(scenes, "other commit", play);

        CommitsPlay many = new CommitsPlay(scenes.words(), List.of("index"), true);
        many.listed(0, CommitsTest.list(CommitsTest.commit(4, true)));
        many.read(0, CommitsTest.manySegments(4, 60));
        many.press(key(KeyCode.ENTER));
        check(scenes, "more segments than the bar has cells", many);

        CommitsPlay hinted = new CommitsPlay(scenes.words(), List.of("index"), true);
        hinted.listed(0, CommitsTest.list(CommitsTest.commit(4, true)));
        hinted.read(0, CommitsTest.mergeHints(4));
        check(scenes, "merge hints", hinted);
        hinted.press(key(KeyCode.ENTER));
        hinted.press(key(KeyCode.DOWN));
        check(scenes, "a segment's merge hint", hinted);

        CommitsPlay disk = new CommitsPlay(scenes.words(), List.of("index"), true);
        disk.listed(0, CommitsTest.list(CommitsTest.commit(4, true)));
        disk.read(0, CommitsTest.diskUsage(4));
        disk.press(KeyEvent.ofKey(KeyCode.TAB, KeyModifiers.SHIFT));
        disk.press(key('G'));
        CommitsTest.scrollUp(disk, CommitsTest.DISK_USAGE_FILES);
        check(scenes, "disk usage", disk);
        disk.press(key(KeyCode.TAB));
        disk.press(key(KeyCode.ENTER));
        disk.press(key(KeyCode.DOWN));
        disk.press(key(KeyCode.TAB));
        disk.press(key('G'));
        CommitsTest.scrollUp(disk, CommitsTest.DISK_USAGE_SEGMENT_FILES);
        check(scenes, "a segment's disk usage", disk);

        CommitsPlay several = new CommitsPlay(scenes.words(), List.of("index", "other"), true);
        several.listed(0, CommitsTest.list(CommitsTest.commit(4, true)));
        several.read(0, CommitsTest.details(4, true));
        check(scenes, "several index directories", several);

        CommitsPlay withoutReader = new CommitsPlay(scenes.words(), List.of("index"), false);
        withoutReader.listed(0, CommitsTest.list(CommitsTest.commit(4, true)));
        withoutReader.read(0, CommitsTest.details(4, true));
        check(scenes, "without a reader", withoutReader);
        scenes.assertFit();
    }
}
