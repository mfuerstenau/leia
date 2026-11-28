package io.github.mfuerstenau.leia.tui.convert;

import static io.github.mfuerstenau.leia.tui.TestScreens.ctrl;
import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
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
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ConvertWindowTest {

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
        assertThat(ConvertWindow.defaultFolder("/data/index", "lucene10")).isEqualTo("/data/index-lucene10");
        assertThat(ConvertWindow.defaultFolder("/data/index/", "lucene9")).isEqualTo("/data/index-lucene9");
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
                .contains("Wrote 10 documents in 2 segments with Lucene 10.6.0 to /data/index-lucene10");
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

    @Test
    void withoutATargetItSaysHowToGetOne() {
        ConvertWindow window = new ConvertWindow("/data/index", null, null);

        assertThat(window.planned(new PlanConvertResult(List.of(), Optional.empty())))
                .isEmpty();

        assertThat(screen(window)).contains("No runtime that writes is loaded");
        assertThat(window.busy()).isFalse();
    }
}
