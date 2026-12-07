package io.github.mfuerstenau.leia.tui.runtimes;

import static io.github.mfuerstenau.leia.tui.TestScreens.key;

import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.client.runtimes.FakeRepository;
import io.github.mfuerstenau.leia.client.runtimes.Mirror;
import io.github.mfuerstenau.leia.client.runtimes.Mirrors;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeInstall;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesWindowState;
import io.github.mfuerstenau.leia.protocol.jars.LoadRuntimesResult;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeFolder;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeState;
import io.github.mfuerstenau.leia.tui.FitScenes;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The window of {@code D} fits 80 by 24 in every bundled language, in each of its states (ADR 0155). */
@Timeout(120)
class RuntimesFitTest {

    private static final String[] DATA = {"lucene", "maven", "central", "jar", "local"};

    private static final List<RuntimeFolder> STATES = List.of(
            new RuntimeFolder("lucene10", List.of(9, 10), RuntimeState.LOADED, "10.3.1", null),
            new RuntimeFolder("lucene9", List.of(8), RuntimeState.MISSING, null, null),
            new RuntimeFolder("lucene7", List.of(6, 7), RuntimeState.RESTART, null, null),
            new RuntimeFolder("lucene5", List.of(4, 5), RuntimeState.MISSING, null, null),
            new RuntimeFolder("lucene3", List.of(2, 3), RuntimeState.REFUSED, null, "its API is 0"));

    @TempDir
    Path tmp;

    private static void check(FitScenes scenes, String scene, RuntimesPlay play) {
        scenes.body(scene, frame -> play.window.render(frame, frame.area()));
    }

    private static List<RuntimeFolder> everyMissing() {
        return RuntimeCatalog.KNOWN.stream()
                .map(known -> new RuntimeFolder(known.folder(), known.indexMajors(), RuntimeState.MISSING, null, null))
                .toList();
    }

    private void emptyFolder(Path runtimes, String folder) throws IOException {
        Path dir = runtimes.resolve(folder);
        if (Files.exists(dir)) {
            try (Stream<Path> files = Files.walk(dir)) {
                for (Path file :
                        files.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    Files.delete(file);
                }
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void everyStateOfTheWindowFits(String code) throws Exception {
        FitScenes scenes = new FitScenes(new Lang(code), DATA);
        try (FakeRepository repository = new FakeRepository()) {
            Path runtimes = tmp.resolve("runtimes-" + code);
            Mirror eu = Mirrors.builtIn().get(3);
            RuntimeInstall install = new RuntimeInstall(
                    runtimes,
                    List.of(new Mirror(repository.base(), "Local", Mirror.Origin.OPTION), eu),
                    RuntimesFitTest.class.getClassLoader());
            RuntimeInstall.Plan all = install.plan(RuntimeCatalog.KNOWN);
            install.install(all, Set.copyOf(RuntimeCatalog.KNOWN), new RuntimeInstall.Listener() {}, () -> false);
            emptyFolder(runtimes, "lucene9");
            emptyFolder(runtimes, "lucene5");

            try (RuntimesPlay waiting = new RuntimesPlay(scenes.words(), install, List.of())) {
                check(scenes, "reading", waiting);
            }
            try (RuntimesPlay empty = new RuntimesPlay(scenes.words(), install, List.of())) {
                empty.states(List.of());
                check(scenes, "nothing missing", empty);
            }
            try (RuntimesPlay play = new RuntimesPlay(
                    scenes.words(), install, List.of("mirrors:3: not an absolute https URL", "mirrors:7: no host"))) {
                play.states(STATES);
                check(scenes, "plan", play);
                for (int row = 0; row < 6; row++) {
                    play.press(key(KeyCode.DOWN));
                    check(scenes, "plan, row " + row, play);
                }
                play.press(key(' '));
                check(scenes, "plan, a present runtime toggled", play);
                play.press(key('a'));
                check(scenes, "plan, a section checked", play);
                play.press(key('m'));
                scenes.popup("mirrors", frame -> play.window.render(frame, frame.area()));
                play.press(key('u'));
                scenes.popup("own mirror URL", frame -> play.window.render(frame, frame.area()));
                play.press(key(KeyCode.ESCAPE));
                play.press(key(KeyCode.ESCAPE));
            }
            try (RuntimesPlay play = new RuntimesPlay(scenes.words(), install, List.of())) {
                play.states(everyMissing());
                check(scenes, "everything missing", play);
                play.press(key(KeyCode.ENTER));
                check(scenes, "nothing checked", play);
                play.press(key(' '));
                play.press(key(KeyCode.ENTER));
                play.until(RuntimesWindowState.LOADING);
                check(scenes, "loading", play);
                play.loaded(new LoadRuntimesResult(
                        List.of("lucene9"),
                        List.of(
                                new RuntimeFolder("lucene10", List.of(9, 10), RuntimeState.RESTART, null, null),
                                new RuntimeFolder("lucene9", List.of(8), RuntimeState.LOADED, "9.12.3", null))));
                check(scenes, "done", play);
            }
        }
        scenes.assertFit();
    }
}
