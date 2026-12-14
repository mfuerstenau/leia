package io.github.mfuerstenau.leia.client.convert;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.convert.ConvertModel.Request;
import io.github.mfuerstenau.leia.client.convert.ConvertModel.State;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChangeKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDerivable;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertError;
import io.github.mfuerstenau.leia.protocol.convert.ConvertErrorKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPart;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPhase;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertSegments;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTermEncoding;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTermValues;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.StartConvertParams;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/**
 * The model of the converter's window (ADR 0134, ADR 0136, ADR 0147): the runtimes that can write a
 * copy, the plan of the one chosen, the folder and the options, and the job; the line editor, Tab's
 * list and the drawing are the frontend's, which sends the folder with the operations.
 */
class ConvertModelTest {

    static final ConvertTarget LUCENE10 = new ConvertTarget("lucene10", "10.6.0", 10);
    static final ConvertTarget LUCENE9 = new ConvertTarget("lucene9", "9.12.3", 9);
    static final List<ConvertTarget> TARGETS = List.of(LUCENE10, LUCENE9);

    /** Doc values of two types in field {@code rank}, which no copy can write. */
    static final ConvertError TWO_TYPES = new ConvertError(
            ConvertErrorKind.DOC_VALUES_DIFFER,
            Optional.of("rank"),
            List.of(),
            Optional.of("_0"),
            Optional.of("_1"),
            Optional.of("NUMERIC"),
            Optional.of("SORTED"),
            OptionalInt.empty(),
            OptionalInt.empty());

    static ConvertPlan plan(ConvertTarget target, List<ConvertError> errors) {
        return new ConvertPlan(
                target,
                2,
                10,
                1,
                ConvertNorms.RECOMPUTE,
                List.of(new ConvertChange(
                        "body",
                        ConvertChangeKind.POSTINGS,
                        "_0",
                        "_1",
                        List.of(ConvertPart.POSITIONS),
                        IndexOptions.DOCS_AND_FREQS)),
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

    private static StartConvertParams start(ConvertModel model, String folder) {
        return ((Request.Start) model.start(folder).orElseThrow()).params();
    }

    /** A copy started as job 7. */
    private static ConvertModel running() {
        ConvertModel model = planned();
        model.start("/data/index-lucene10");
        assertThat(model.started(7)).isEmpty();
        return model;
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
        assertThat(model.normsChoosable()).isTrue();
        assertThat(model.startable()).isTrue();

        model.setOptions(ConvertSegments.ONE, ConvertNorms.COPY);

        assertThat(start(model, "/data/index-lucene10"))
                .isEqualTo(new StartConvertParams(
                        "/data/index-lucene10",
                        "lucene10",
                        Optional.of(ConvertSegments.ONE),
                        Optional.of(ConvertNorms.COPY)));
        assertThat(model.state()).isEqualTo(State.STARTING);
        assertThat(model.busy()).isTrue();
        assertThat(model.start("/data/index-lucene10")).isEmpty();
    }

    @Test
    void theNormsAreThePlansUntilItIsIn() {
        ConvertModel model = new ConvertModel("/data/index", null, null);
        model.planned(new PlanConvertResult(TARGETS, Optional.empty()));

        model.setOptions(ConvertSegments.ONE, ConvertNorms.RECOMPUTE);

        assertThat(model.segments()).isEqualTo(ConvertSegments.ONE);
        assertThat(model.normsChoosable()).isFalse();
        assertThat(model.norms()).as("not taken before the plan").isEqualTo(ConvertNorms.COPY);
        model.planned(new PlanConvertResult(TARGETS, Optional.of(plan(LUCENE10, List.of()))));
        model.setOptions(ConvertSegments.KEEP, null);
        assertThat(model.norms()).isEqualTo(ConvertNorms.RECOMPUTE);
    }

    @Test
    void anotherRuntimeAsksForItsPlanAndMovesTheDefaultFolder() {
        ConvertModel model = planned();

        assertThat(model.isTarget("lucene9")).isTrue();
        assertThat(model.isTarget("lucene7")).isFalse();
        assertThat(model.chooseTarget("lucene9", "/data/index-lucene10")).hasValue(new Request.Plan("lucene9"));
        assertThat(model.target()).isEqualTo(LUCENE9);
        assertThat(model.folder()).isEqualTo("/data/index-lucene9");
        assertThat(model.plan()).isNull();
        assertThat(model.startable()).isFalse();
        // A plan for another runtime than the chosen one is not taken.
        assertThat(model.planned(new PlanConvertResult(TARGETS, Optional.of(plan(LUCENE10, List.of())))))
                .hasValue(new Request.Plan("lucene9"));
        model.planned(new PlanConvertResult(TARGETS, Optional.of(plan(LUCENE9, List.of(TWO_TYPES)))));
        assertThat(model.startable()).isFalse();
        assertThat(model.start("/data/index-lucene9")).isEmpty();
        assertThat(model.chooseTarget("lucene9", "/data/index-lucene9"))
                .as("the runtime chosen already")
                .isEmpty();
    }

    @Test
    void aTypedFolderStaysAndIsResolvedAgainstHomeAndTheWorkingDirectory() {
        ConvertModel model = planned();
        model.chooseTarget("lucene9", "~/copy");
        model.planned(new PlanConvertResult(TARGETS, Optional.of(plan(LUCENE9, List.of()))));

        assertThat(model.folder()).isEqualTo("~/copy");
        assertThat(start(model, "~/copy").path()).isEqualTo("/home/u/copy");

        assertThat(start(planned(), "../copies/new").path()).isEqualTo("/copies/new");

        ConvertModel blank = planned();
        assertThat(blank.start("  ")).isEmpty();
        assertThat(blank.folder()).as("the folder sent is kept").isEqualTo("  ");
        assertThat(blank.state()).isEqualTo(State.FORM);
    }

    @Test
    void followsTheJobAndStopsIt() {
        ConvertModel model = running();

        assertThat(model.job()).hasValue(7L);
        model.progress(7, new GetConvertResult(1, 2, Optional.of(ConvertPhase.POSTINGS), 2048, Optional.empty()));
        assertThat(model.progressAt()).isNotNull();
        model.progress(6, new GetConvertResult(0, 2, Optional.empty(), 0, Optional.empty()));
        assertThat(model.progressAt().segment())
                .as("another job's poll is dropped")
                .isEqualTo(1);

        assertThat(model.cancel()).hasValue(new Request.Cancel(7));
        assertThat(model.state()).isEqualTo(State.STOPPED);
        assertThat(model.stopped()).isEqualTo(ConvertModel.STOPPED);
        assertThat(model.job()).isEmpty();
        assertThat(model.cancel()).isEmpty();
    }

    @Test
    void keepsWhatWasWritten() {
        ConvertModel model = running();
        ConvertResult written = new ConvertResult("/data/index-lucene10", "10.6.0", 2, 10, List.of());

        model.progress(7, new GetConvertResult(1, 2, Optional.of(ConvertPhase.COMMIT), 0, Optional.of(written)));

        assertThat(model.state()).isEqualTo(State.DONE);
        assertThat(model.result()).isEqualTo(written);
        assertThat(model.busy()).isFalse();
    }

    @Test
    void aFailedStartGoesBackToTheFormAndAFailedCopyBackOnRequest() {
        ConvertModel model = planned();
        model.start("/data/full");
        model.startFailed(Messages.verbatim("The folder isn't empty"));
        assertThat(model.state()).isEqualTo(State.FORM);
        assertThat(model.startError()).isEqualTo(Messages.verbatim("The folder isn't empty"));
        assertThat(model.error()).isNull();
        assertThat(model.folder()).isEqualTo("/data/full");

        model.start("/elsewhere");
        assertThat(model.startError()).isNull();
        model.started(7);
        model.copyFailed(6, Messages.verbatim("another job's"));
        assertThat(model.state()).isEqualTo(State.RUNNING);
        model.copyFailed(7, Messages.verbatim("disk full"));
        assertThat(model.state()).isEqualTo(State.FAILED);
        assertThat(model.error()).isEqualTo(Messages.verbatim("disk full"));
        model.back();
        assertThat(model.state()).isEqualTo(State.FORM);
        assertThat(model.error()).isNull();
    }

    @Test
    void aJobThatStartsWhenTheCopyNoLongerWaitsIsCancelled() {
        ConvertModel model = planned();
        model.start("/data/index-lucene10");
        model.reopened();

        assertThat(model.started(9)).hasValue(new Request.Cancel(9));
        assertThat(model.state()).isEqualTo(State.STOPPED);
    }

    @Test
    void aReopenStopsTheCopyOrPlansAgain() {
        ConvertModel copying = running();
        assertThat(copying.reopened()).isEmpty();
        assertThat(copying.state()).isEqualTo(State.STOPPED);
        assertThat(copying.stopped()).isEqualTo(ConvertModel.REOPENED);
        assertThat(copying.job()).isEmpty();

        ConvertModel form = planned();
        form.setOptions(ConvertSegments.ONE, ConvertNorms.COPY);
        assertThat(form.reopened()).hasValue(new Request.Plan("lucene10"));
        assertThat(form.plan()).isNull();
        assertThat(form.segments()).isEqualTo(ConvertSegments.ONE);
        assertThat(form.state()).isEqualTo(State.FORM);

        ConvertModel loading = new ConvertModel("/data/index", null, null);
        assertThat(loading.reopened()).as("its targets are on the way").isEmpty();
    }

    @Test
    void withoutATargetItSaysHowToGetOne() {
        ConvertModel model = new ConvertModel("/data/index", null, null);

        assertThat(model.planned(new PlanConvertResult(List.of(), Optional.empty())))
                .isEmpty();

        assertThat(model.error()).isEqualTo(ConvertModel.NO_TARGET);
        assertThat(model.busy()).isFalse();
        assertThat(model.reopened()).isEmpty();
    }

    @Test
    void aFailedPlanSaysWhyAndAnotherRuntimeTriesAgain() {
        ConvertModel model = new ConvertModel("/data/index", null, null);
        model.planned(new PlanConvertResult(TARGETS, Optional.empty()));

        model.planFailed(Messages.verbatim("cannot read"));

        assertThat(model.state()).isEqualTo(State.FORM);
        assertThat(model.error()).isEqualTo(Messages.verbatim("cannot read"));
        assertThat(model.busy()).isFalse();
        assertThat(model.chooseTarget("lucene9", "/data/index-lucene10")).hasValue(new Request.Plan("lucene9"));
        assertThat(model.error()).isNull();
    }

    static final List<ConvertDerivable> DERIVABLE = List.of(
            new ConvertDerivable("id", ConvertTermEncoding.TEXT, ConvertTermValues.SINGLE),
            new ConvertDerivable("price", ConvertTermEncoding.TRIE_INT, ConvertTermValues.UNKNOWN));

    /** The plan of {@code target} that derives {@code docValues}. */
    static ConvertPlan planDeriving(ConvertTarget target, List<ConvertDocValues> docValues) {
        ConvertPlan plain = plan(target, List.of());
        return new ConvertPlan(
                target,
                plain.segments(),
                plain.documents(),
                plain.deletedDocuments(),
                plain.norms(),
                plain.changes(),
                plain.warnings(),
                plain.errors(),
                DERIVABLE,
                docValues);
    }

    @Test
    void docValuesToDeriveArePlannedAnewAndGoIntoTheCopy() {
        ConvertModel model = planned();
        List<ConvertDocValues> docValues = List.of(
                new ConvertDocValues("id", ConvertDocValuesKind.SORTED),
                new ConvertDocValues("price", ConvertDocValuesKind.INT, "price_dv"));
        model.planned(new PlanConvertResult(TARGETS, Optional.of(planDeriving(LUCENE10, List.of()))));
        assertThat(model.derivable()).isEqualTo(DERIVABLE);

        assertThat(model.setDocValues(docValues)).hasValue(new Request.Plan("lucene10", docValues));
        assertThat(model.docValues()).isEqualTo(docValues);
        assertThat(model.plan()).isNull();
        assertThat(model.derivable()).as("kept while the plan is asked for").isEqualTo(DERIVABLE);
        assertThat(model.startable()).isFalse();
        assertThat(model.setDocValues(docValues)).as("chosen already").isEmpty();

        assertThat(model.planned(new PlanConvertResult(TARGETS, Optional.of(planDeriving(LUCENE10, List.of())))))
                .as("a plan for the doc values before is dropped")
                .isEmpty();
        assertThat(model.plan()).isNull();
        model.planned(new PlanConvertResult(TARGETS, Optional.of(planDeriving(LUCENE10, docValues))));
        assertThat(model.plan()).isNotNull();

        assertThat(start(model, "/data/index-lucene10").docValues()).isEqualTo(docValues);
    }

    @Test
    void anotherRuntimeIsPlannedWithTheDocValuesChosen() {
        ConvertModel model = planned();
        List<ConvertDocValues> docValues = List.of(new ConvertDocValues("id", ConvertDocValuesKind.SORTED));
        model.setDocValues(docValues);

        assertThat(model.chooseTarget("lucene9", "/data/index-lucene10"))
                .hasValue(new Request.Plan("lucene9", docValues));
    }
}
