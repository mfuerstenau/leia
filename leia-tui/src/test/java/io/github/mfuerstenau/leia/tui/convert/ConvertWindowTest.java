package io.github.mfuerstenau.leia.tui.convert;

import static io.github.mfuerstenau.leia.tui.TestScreens.ctrl;
import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.client.convert.ConvertModel;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPhase;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertSegments;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.StartConvertParams;
import io.github.mfuerstenau.leia.tui.TestScreens;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConvertWindowTest {

    @TempDir
    Path tmp;

    private static final ConvertTarget LUCENE10 = new ConvertTarget("lucene10", "10.6.0", 10);
    private static final ConvertTarget LUCENE9 = new ConvertTarget("lucene9", "9.12.3", 9);
    private static final List<ConvertTarget> TARGETS = List.of(LUCENE10, LUCENE9);

    private static ConvertPlan plan(ConvertTarget target, List<String> errors) {
        return new ConvertPlan(
                target,
                2,
                10,
                1,
                ConvertNorms.RECOMPUTE,
                List.of(new ConvertChange("body", "positions dropped in _1 (only freqs in _0)")),
                List.of("1 deleted documents are dropped"),
                errors);
    }

    private static ConvertWindow planned() {
        ConvertWindow window = new ConvertWindow("/data/index", null, Path.of("/work"));
        assertThat(window.planned(new PlanConvertResult(TARGETS, Optional.empty())))
                .contains("lucene10");
        assertThat(window.planned(new PlanConvertResult(TARGETS, Optional.of(plan(LUCENE10, List.of())))))
                .isEmpty();
        return window;
    }

    private static String screen(ConvertWindow window) {
        return TestScreens.render(frame -> window.render(frame, frame.area()), 100, 30);
    }

    @Test
    void theDefaultFolderIsBesideTheIndexNamedAfterTheRuntime() {
        assertThat(ConvertModel.defaultFolder("/data/index", "lucene10")).isEqualTo("/data/index-lucene10");
        assertThat(ConvertModel.defaultFolder("/data/index/", "lucene9")).isEqualTo("/data/index-lucene9");
    }

    @Test
    void showsThePlanAndStartsTheCopyWithTheChoices() {
        ConvertWindow window = planned();

        assertThat(screen(window))
                .contains(
                        "/data/index-lucene10",
                        "Lucene 10.6.0 (lucene10)",
                        "10 documents in 2 segments; 1 deleted one dropped",
                        "body: positions dropped in _1",
                        "computed anew");

        window.handleKey(ctrl('s'));
        window.handleKey(ctrl('n'));
        ConvertWindow.Event start = window.handleKey(key(KeyCode.ENTER));

        assertThat(start)
                .isEqualTo(new ConvertWindow.Start(new StartConvertParams(
                        "/data/index-lucene10",
                        "lucene10",
                        Optional.of(ConvertSegments.ONE),
                        Optional.of(ConvertNorms.COPY))));
        assertThat(window.busy()).isTrue();
    }

    @Test
    void theNextRuntimeAsksForItsPlanAndMovesTheDefaultFolder() {
        ConvertWindow window = planned();

        ConvertWindow.Event next = window.handleKey(ctrl('t'));

        assertThat(next).isEqualTo(new ConvertWindow.Plan("lucene9"));
        assertThat(screen(window)).contains("/data/index-lucene9", "Planning the copy");
        // A plan with errors can't be started.
        window.planned(new PlanConvertResult(TARGETS, Optional.of(plan(LUCENE9, List.of("rank: two types")))));
        assertThat(window.handleKey(key(KeyCode.ENTER))).isEqualTo(new ConvertWindow.Nothing());
        assertThat(screen(window)).contains("rank: two types").doesNotContain("Enter write");
    }

    @Test
    void followsTheJobAndStopsItOnEsc() {
        ConvertWindow window = planned();
        window.handleKey(key(KeyCode.ENTER));
        window.started(7);

        assertThat(window.job()).contains(7L);
        window.progress(new GetConvertResult(1, 2, Optional.of(ConvertPhase.POSTINGS), 2048, Optional.empty()));
        assertThat(screen(window)).contains("Copying segment 2 of 2: terms and postings, 2048 items");

        assertThat(window.handleKey(key(KeyCode.ESCAPE))).isEqualTo(new ConvertWindow.Cancel(7));
        assertThat(window.job()).isEmpty();
        assertThat(screen(window)).contains("nothing of the copy is left");
    }

    @Test
    void saysWhereTheCopyWent() {
        ConvertWindow window = planned();
        window.handleKey(key(KeyCode.ENTER));
        window.started(7);

        window.progress(new GetConvertResult(
                1,
                2,
                Optional.of(ConvertPhase.COMMIT),
                0,
                Optional.of(new ConvertResult("/data/index-lucene10", "10.6.0", 2, 10, List.of()))));

        assertThat(window.busy()).isFalse();
        assertThat(screen(window))
                .contains(
                        "Wrote 10 documents in 2 segments with Lucene 10.6.0 to /data/index-lucene10",
                        "Enter open the copy   Esc close");
        assertThat(window.handleKey(key(KeyCode.ENTER))).isEqualTo(new ConvertWindow.Open("/data/index-lucene10"));
        assertThat(window.handleKey(key(KeyCode.ESCAPE))).isEqualTo(new ConvertWindow.Close());
    }

    @Test
    void aStartThatFailsGoesBackToTheForm() {
        ConvertWindow window = planned();
        window.handleKey(key(KeyCode.ENTER));

        window.failed("The folder isn't empty: /data/index-lucene10");

        assertThat(window.busy()).isFalse();
        assertThat(screen(window)).contains("The folder isn't empty", "Enter write");
    }

    private static void type(ConvertWindow window, String text) {
        text.chars().forEach(c -> window.handleKey(key((char) c)));
    }

    private static StartConvertParams startParams(ConvertWindow.Event event) {
        assertThat(event).isInstanceOf(ConvertWindow.Start.class);
        return ((ConvertWindow.Start) event).params();
    }

    @Test
    void theFolderIsTypedWithTheKeysOfAShell() {
        ConvertWindow window = planned();

        // Ctrl+W deletes the last component, Ctrl+U the whole line.
        window.handleKey(ctrl('w'));
        assertThat(screen(window)).contains("Into       /data/").doesNotContain("index-lucene10");
        window.handleKey(ctrl('u'));
        type(window, "copies/new");
        window.handleKey(ctrl('a'));
        type(window, "../");

        assertThat(screen(window)).contains("Into       ../copies/new", "Type the folder");
        assertThat(startParams(window.handleKey(key(KeyCode.ENTER))).path()).isEqualTo("/copies/new");
    }

    @Test
    void aTypedFolderStaysWhenTheRuntimeChanges() {
        ConvertWindow window = new ConvertWindow("/data/index", Path.of("/home/u"), Path.of("/work"));
        window.planned(new PlanConvertResult(TARGETS, Optional.empty()));
        window.handleKey(ctrl('u'));
        type(window, "~/copy");

        window.handleKey(ctrl('t'));
        window.planned(new PlanConvertResult(TARGETS, Optional.of(plan(LUCENE9, List.of()))));

        assertThat(screen(window)).contains("Into       ~/copy");
        assertThat(startParams(window.handleKey(key(KeyCode.ENTER))).path()).isEqualTo("/home/u/copy");
    }

    @Test
    void tabListsTheFoldersThatMatchAndEnterChoosesOne() throws IOException {
        Files.createDirectories(tmp.resolve("copies-a"));
        Files.createDirectories(tmp.resolve("copies-b"));
        ConvertWindow window = planned();
        window.handleKey(ctrl('u'));
        type(window, tmp + "/co");

        window.handleKey(key(KeyCode.TAB));
        assertThat(screen(window)).contains("copies-a", "copies-b", "Enter choose");
        window.handleKey(key(KeyCode.DOWN));
        // Enter takes the name from the list; it doesn't start the copy.
        assertThat(window.handleKey(key(KeyCode.ENTER))).isEqualTo(new ConvertWindow.Nothing());
        type(window, "new");

        assertThat(startParams(window.handleKey(key(KeyCode.ENTER))).path())
                .isEqualTo(tmp.resolve("copies-b/new").toString());
    }

    @Test
    void escClosesTheListBeforeTheWindow() throws IOException {
        Files.createDirectories(tmp.resolve("copies-a"));
        Files.createDirectories(tmp.resolve("copies-b"));
        ConvertWindow window = planned();
        window.handleKey(ctrl('u'));
        type(window, tmp + "/co");
        window.handleKey(key(KeyCode.TAB));

        assertThat(window.handleKey(key(KeyCode.ESCAPE))).isEqualTo(new ConvertWindow.Nothing());
        assertThat(screen(window)).doesNotContain("copies-b");
        assertThat(window.handleKey(key(KeyCode.ESCAPE))).isEqualTo(new ConvertWindow.Close());
    }

    @Test
    void withoutATargetItSaysHowToGetOne() {
        ConvertWindow window = new ConvertWindow("/data/index", null, null);

        assertThat(window.planned(new PlanConvertResult(List.of(), Optional.empty())))
                .isEmpty();

        assertThat(screen(window)).contains("No runtime that writes is loaded");
        assertThat(window.busy()).isFalse();
    }
}
