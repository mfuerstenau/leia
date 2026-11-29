package io.github.mfuerstenau.leia.client.convert;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.convert.ConvertModel.Request;
import io.github.mfuerstenau.leia.client.convert.ConvertModel.State;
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
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The model of the converter's window (ADR 0134, ADR 0136): the runtimes that can write a copy, the
 * plan of the one chosen, the folder and the options, and the job; the line editor, Tab's list and
 * the drawing are the frontend's.
 */
class ConvertModelTest {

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
                List.of(new ConvertChange("body", "positions dropped")),
                List.of(),
                errors);
    }

    private static ConvertModel planned() {
        ConvertModel model = new ConvertModel("/data/index", Path.of("/home/u"), Path.of("/work"));
        assertThat(model.planned(new PlanConvertResult(TARGETS, Optional.empty())))
                .hasValue(new Request.Plan("lucene10"));
        assertThat(model.busy()).isTrue();
        assertThat(model.planned(new PlanConvertResult(TARGETS, Optional.of(plan(LUCENE10, List.of())))))
                .isEmpty();
        return model;
    }

    private static StartConvertParams start(ConvertModel model) {
        return ((Request.Start) model.start().orElseThrow()).params();
    }

    @Test
    void theDefaultFolderIsBesideTheIndexNamedAfterTheRuntime() {
        assertThat(ConvertModel.defaultFolder("/data/index", "lucene10")).isEqualTo("/data/index-lucene10");
        assertThat(ConvertModel.defaultFolder("/data/index/", "lucene9")).isEqualTo("/data/index-lucene9");
        assertThat(planned().folder()).isEqualTo("/data/index-lucene10");
    }

    @Test
    void startsWithThePlansNormsAndTheChoices() {
        ConvertModel model = planned();
        assertThat(model.state()).isEqualTo(State.FORM);
        assertThat(model.norms()).isEqualTo(ConvertNorms.RECOMPUTE);
        assertThat(model.startable()).isTrue();

        model.toggleSegments();
        model.toggleNorms();

        assertThat(start(model))
                .isEqualTo(new StartConvertParams(
                        "/data/index-lucene10",
                        "lucene10",
                        Optional.of(ConvertSegments.ONE),
                        Optional.of(ConvertNorms.COPY)));
        assertThat(model.state()).isEqualTo(State.STARTING);
        assertThat(model.busy()).isTrue();
        assertThat(model.start()).isEmpty();
    }

    @Test
    void theNextRuntimeAsksForItsPlanAndMovesTheDefaultFolder() {
        ConvertModel model = planned();

        assertThat(model.nextTarget()).hasValue(new Request.Plan("lucene9"));
        assertThat(model.folder()).isEqualTo("/data/index-lucene9");
        assertThat(model.plan()).isNull();
        assertThat(model.startable()).isFalse();
        // A plan for another runtime than the chosen one is not taken.
        assertThat(model.planned(new PlanConvertResult(TARGETS, Optional.of(plan(LUCENE10, List.of())))))
                .hasValue(new Request.Plan("lucene9"));
        model.planned(new PlanConvertResult(TARGETS, Optional.of(plan(LUCENE9, List.of("rank: two types")))));
        assertThat(model.startable()).isFalse();
        assertThat(model.start()).isEmpty();
    }

    @Test
    void aTypedFolderStaysAndIsResolvedAgainstHomeAndTheWorkingDirectory() {
        ConvertModel model = planned();
        model.setFolder("~/copy");
        model.nextTarget();
        model.planned(new PlanConvertResult(TARGETS, Optional.of(plan(LUCENE9, List.of()))));

        assertThat(model.folder()).isEqualTo("~/copy");
        assertThat(start(model).path()).isEqualTo("/home/u/copy");

        ConvertModel relative = planned();
        relative.setFolder("../copies/new");
        assertThat(start(relative).path()).isEqualTo("/copies/new");

        ConvertModel blank = planned();
        blank.setFolder("  ");
        assertThat(blank.start()).isEmpty();
    }

    @Test
    void followsTheJobAndStopsIt() {
        ConvertModel model = planned();
        model.start();
        model.started(7);

        assertThat(model.job()).hasValue(7L);
        model.progress(new GetConvertResult(1, 2, Optional.of(ConvertPhase.POSTINGS), 2048, Optional.empty()));
        assertThat(model.progressAt()).isNotNull();

        assertThat(model.cancel()).hasValue(new Request.Cancel(7));
        assertThat(model.state()).isEqualTo(State.CANCELLED);
        assertThat(model.job()).isEmpty();
        assertThat(model.cancel()).isEmpty();
    }

    @Test
    void keepsWhatWasWritten() {
        ConvertModel model = planned();
        model.start();
        model.started(7);
        ConvertResult written = new ConvertResult("/data/index-lucene10", "10.6.0", 2, 10, List.of());

        model.progress(new GetConvertResult(1, 2, Optional.of(ConvertPhase.COMMIT), 0, Optional.of(written)));

        assertThat(model.state()).isEqualTo(State.DONE);
        assertThat(model.result()).isEqualTo(written);
        assertThat(model.busy()).isFalse();
    }

    @Test
    void aFailedStartGoesBackToTheFormAndAFailedCopyBackOnRequest() {
        ConvertModel model = planned();
        model.start();
        model.failed("The folder isn't empty");
        assertThat(model.state()).isEqualTo(State.FORM);
        assertThat(model.error()).isEqualTo("The folder isn't empty");
        // Typing clears it.
        model.setFolder("/elsewhere");
        assertThat(model.error()).isNull();

        model.start();
        model.started(7);
        model.failed("disk full");
        assertThat(model.state()).isEqualTo(State.FAILED);
        model.back();
        assertThat(model.state()).isEqualTo(State.FORM);
    }

    @Test
    void withoutATargetItSaysHowToGetOne() {
        ConvertModel model = new ConvertModel("/data/index", null, null);

        assertThat(model.planned(new PlanConvertResult(List.of(), Optional.empty())))
                .isEmpty();

        assertThat(model.error()).contains("No runtime that writes is loaded");
        assertThat(model.busy()).isFalse();
    }
}
