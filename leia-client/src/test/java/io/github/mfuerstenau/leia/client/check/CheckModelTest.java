package io.github.mfuerstenau.leia.client.check;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.check.CheckModel.Request;
import io.github.mfuerstenau.leia.client.check.CheckModel.State;
import io.github.mfuerstenau.leia.client.errors.Errors;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.check.CheckLineTone;
import io.github.mfuerstenau.leia.protocol.app.check.CheckMark;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.check.CheckIndexResult;
import io.github.mfuerstenau.leia.protocol.check.CheckTarget;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetIndex;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetSegment;
import io.github.mfuerstenau.leia.protocol.check.GetCheckIndexResult;
import io.github.mfuerstenau.leia.protocol.check.GetCheckTargetsResult;
import io.github.mfuerstenau.leia.protocol.check.IndexCheck;
import io.github.mfuerstenau.leia.protocol.check.SegmentCheck;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * The check screen's model (ADR 0022, ADR 0093, ADR 0136): the targets and their marks, the level
 * and the threads, the check as a job with an id, its output, and what its outcome says of each
 * target; the cursor, the scroll, the focus and the drawing are the frontend's (ADR 0146).
 */
class CheckModelTest {

    static CheckTargetIndex target(String path, String... segments) {
        return new CheckTargetIndex(
                path,
                false,
                segments.length == 0 ? Optional.empty() : Optional.of("segments_3"),
                Arrays.stream(segments)
                        .map(name -> new CheckTargetSegment(name, 10, OptionalLong.of(2048)))
                        .toList(),
                segments.length == 0 ? Optional.of("no segments* file found") : Optional.empty());
    }

    static IndexCheck checked(String path, boolean clean, List<SegmentCheck> segments) {
        return new IndexCheck(
                path,
                false,
                clean,
                Optional.empty(),
                Optional.of("segments_3"),
                false,
                false,
                3,
                clean ? 0 : 1,
                clean ? 0 : 10,
                true,
                segments,
                Optional.empty(),
                List.of());
    }

    /** An index that a newer Lucene wrote, not clean, whose latest commit lacks {@code notFound}. */
    static IndexCheck checkedWith(boolean toolOutOfDate, List<String> notFound) {
        return new IndexCheck(
                "/data/a",
                false,
                false,
                Optional.empty(),
                Optional.of("segments_3"),
                false,
                toolOutOfDate,
                3,
                0,
                0,
                true,
                List.of(),
                Optional.empty(),
                notFound);
    }

    static SegmentCheck segment(String name, @Nullable String error) {
        return new SegmentCheck(
                name, 10, Optional.of("Lucene103"), true, 4, 2048, false, true, Optional.ofNullable(error));
    }

    /** {@code /data/a} with three segments and {@code /data/b} with one. */
    private static CheckModel loaded() {
        CheckModel model = new CheckModel(true, true, 6);
        assertThat(model.initialRequest()).hasValue(new Request.LoadTargets());
        model.targetsLoaded(
                new GetCheckTargetsResult(List.of(target("/data/a", "_0", "_1", "_2"), target("/data/b", "_0"))));
        return model;
    }

    private static @Nullable List<CheckTarget> only(CheckModel model) {
        return ((Request.Start) model.start().orElseThrow()).only();
    }

    @Test
    void fetchesTheTargetsOnceAndAgainAfterAReopen() {
        CheckModel model = new CheckModel(true, true, 6);

        assertThat(model.initialRequest()).hasValue(new Request.LoadTargets());
        assertThat(model.initialRequest()).isEmpty();
        assertThat(model.listing().map(Message::fallback)).hasValue("Listing the segments…");
        model.targetsFailed(Errors.message(new RpcException(ErrorCode.INTERNAL_ERROR, "boom")));
        assertThat(model.listing().map(Message::fallback))
                .hasValue("Cannot list the segments: boom (INTERNAL_ERROR -32603)");
        assertThat(model.listAgain()).hasValue(new Request.LoadTargets());
        assertThat(model.listAgain()).isEmpty();
        model.targetsLoaded(new GetCheckTargetsResult(List.of(target("/data/a", "_0"))));
        assertThat(model.listing()).isEmpty();
        assertThat(model.indexes()).hasSize(1);

        model.stoppedByReopen();
        assertThat(model.initialRequest()).hasValue(new Request.LoadTargets());
    }

    @Test
    void marksAnIndexOrASegmentAndChecksWhatIsMarked() {
        CheckModel model = loaded();
        assertThat(model.anyMarked()).isFalse();
        assertThat(only(model)).isNull();
        model.cancel();

        model.toggle(0, null);
        CheckTargetIndex a = model.indexes().getFirst();
        assertThat(model.mark(a)).isEqualTo(CheckMark.ALL);
        model.toggle(0, "_1");
        assertThat(model.mark(a)).isEqualTo(CheckMark.SOME);
        assertThat(model.isMarked(a, "_1")).isFalse();
        assertThat(model.anyMarked()).isTrue();
        assertThat(only(model)).isEqualTo(List.of(new CheckTarget("/data/a", Optional.of(List.of("_0", "_2")))));
    }

    @Test
    void anIndexWithEverySegmentMarkedIsCheckedWhole() {
        CheckModel model = loaded();
        model.toggleAll();
        assertThat(only(model))
                .isEqualTo(List.of(
                        new CheckTarget("/data/a", Optional.empty()), new CheckTarget("/data/b", Optional.empty())));
        model.cancel();
        model.toggleAll();
        assertThat(model.anyMarked()).isFalse();
    }

    @Test
    void anIndexWithoutSegmentsIsMarkedWhole() {
        CheckModel model = new CheckModel(true, true, 6);
        model.initialRequest();
        model.targetsLoaded(new GetCheckTargetsResult(List.of(target("/data/c"))));

        model.toggle(0, null);

        assertThat(only(model)).isEqualTo(List.of(new CheckTarget("/data/c", Optional.empty())));
    }

    @Test
    void theMarksSurviveAReloadForWhatIsStillThere() {
        CheckModel model = loaded();
        model.toggle(0, null);
        model.listAgain();
        model.targetsLoaded(new GetCheckTargetsResult(List.of(target("/data/a", "_0", "_2"), target("/data/b", "_0"))));

        assertThat(only(model)).isEqualTo(List.of(new CheckTarget("/data/a", Optional.empty())));
    }

    @Test
    void aSegmentThatIsNotListedTogglesNothing() {
        CheckModel model = loaded();

        model.toggle(1, "_9");

        assertThat(model.anyMarked()).isFalse();
    }

    @Test
    void nothingChangesWhileACheckRuns() {
        CheckModel model = loaded();
        model.start();

        model.toggle(0, null);
        model.toggleAll();
        model.setLevel(2);
        model.setThreads(1);
        assertThat(model.listAgain()).isEmpty();
        assertThat(model.start()).isEmpty();

        assertThat(model.anyMarked()).isFalse();
        assertThat(model.level()).isEqualTo(1);
        assertThat(model.threads()).isEqualTo(6);
    }

    @Test
    void theLevelsAndTheThreadsToChooseFromWhereTheLuceneHasThem() {
        CheckModel model = loaded();
        assertThat(model.level()).isEqualTo(1);
        assertThat(model.threads()).isEqualTo(6);
        assertThat(model.levelChoices()).containsExactly(1, 2, 3);
        assertThat(model.threadChoices()).containsExactly(1, 2, 4, 6);
        model.setLevel(3);
        model.setThreads(2);
        assertThat(model.start()).hasValue(new Request.Start(1, 3, 2, null));

        CheckModel old = new CheckModel(false, false, 6);
        assertThat(old.levelChoices()).isEmpty();
        assertThat(old.threadChoices()).isEmpty();
        assertThat(old.start()).hasValue(new Request.Start(1, null, null, null));
        assertThat(new CheckModel(true, true, 8).threadChoices()).containsExactly(1, 2, 4, 8);
        assertThat(new CheckModel(true, true, 1).threadChoices()).containsExactly(1);
        assertThat(CheckModel.levelName(3).fallback()).isEqualTo("slow");
    }

    @Test
    void theOutputKeepsItsWidestLineAsShownAndStartsAnewWithEachCheck() {
        CheckModel model = loaded();
        model.start();
        model.started(1, 7);
        model.progress(1, new GetCheckIndexResult(0, List.of("ab", "\tx", "äöü"), Optional.empty()));

        assertThat(model.widest()).isEqualTo(5);

        model.progress(1, new GetCheckIndexResult(3, List.of(), Optional.of(new CheckIndexResult(List.of(), 1))));
        model.start();
        assertThat(model.lines()).isEmpty();
        assertThat(model.widest()).isZero();
    }

    @Test
    void anOutputLineReadsAsAnErrorOrAWarning() {
        assertThat(CheckModel.lineTone("  ERROR [x]")).isEqualTo(CheckLineTone.ERROR);
        assertThat(CheckModel.lineTone("test: ... FAILED")).isEqualTo(CheckLineTone.ERROR);
        assertThat(CheckModel.lineTone("  WARNING: y")).isEqualTo(CheckLineTone.WARNING);
        assertThat(CheckModel.lineTone("OK")).isEqualTo(CheckLineTone.PLAIN);
    }

    @Test
    void aCheckIsAJobWhoseRepliesCarryItsId() {
        CheckModel model = loaded();
        model.start();
        assertThat(model.job()).isEmpty();
        assertThat(model.started(1, 7)).isEmpty();
        assertThat(model.job()).hasValueSatisfying(job -> assertThat(job).containsExactly(1, 7));

        model.progress(1, new GetCheckIndexResult(0, List.of("a", "b"), Optional.empty()));
        assertThat(model.lines()).containsExactly("a", "b");
        assertThat(model.fromLine()).isEqualTo(2);
        assertThat(model.statusText().fallback()).isEqualTo("Checking… 2 lines so far.");
        // A reply of another check is dropped.
        model.progress(2, new GetCheckIndexResult(0, List.of("x"), Optional.empty()));
        model.failed(2, Messages.verbatim("nope"));
        assertThat(model.lines()).hasSize(2);

        CheckIndexResult result = new CheckIndexResult(List.of(checked("/data/a", true, List.of())), 1500);
        model.progress(1, new GetCheckIndexResult(2, List.of(), Optional.of(result)));
        assertThat(model.state()).isEqualTo(new State.Done(result));
        assertThat(model.running()).isFalse();
    }

    @Test
    void escStopsTheCheckAndAJobThatStartsLaterIsCancelled() {
        CheckModel model = loaded();
        model.start();

        assertThat(model.cancel()).isEmpty();
        assertThat(model.statusText().fallback()).isEqualTo("Cancelled.");
        assertThat(model.started(1, 7)).hasValue(7);

        model.start();
        model.started(2, 8);
        assertThat(model.cancel()).hasValue(8);
        model.start();
        model.stoppedByReopen();
        assertThat(model.statusText().fallback()).isEqualTo("Stopped: the index was reopened.");
    }

    @Test
    void theOutcomeIsJoinedToTheTargets() {
        CheckModel model = loaded();
        model.start();
        model.started(1, 7);
        IndexCheck a = checked("/data/a", false, List.of(segment("_0", null), segment("_1", "checksum failed")));
        IndexCheck other = checked("/data/z", false, List.of());
        CheckIndexResult result = new CheckIndexResult(List.of(a, other), 2500);
        model.progress(1, new GetCheckIndexResult(0, List.of(), Optional.of(result)));

        CheckTargetIndex target = model.indexes().getFirst();
        assertThat(model.outcome(target)).isEqualTo(a);
        assertThat(model.outcome(target, target.segments().get(1))).isEqualTo(segment("_1", "checksum failed"));
        assertThat(model.outcome(target, target.segments().get(2))).isNull();
        assertThat(model.outcome(model.indexes().get(1))).isNull();
        // An index that was checked but isn't listed, as one that came after the list was fetched.
        assertThat(model.unlisted()).containsExactly(other);
        assertThat(CheckModel.headline(result).fallback()).isEqualTo("BAD: problems in 2 of 2 indexes (took 2.5 s)");
        assertThat(CheckModel.passed(result)).isFalse();
    }

    @Test
    void theUnlistedOutcomeOfASingleCleanIndexIsLeftOut() {
        CheckModel model = new CheckModel(true, true, 6);
        model.start();
        model.started(1, 7);
        CheckIndexResult result = new CheckIndexResult(List.of(checked("/data", true, List.of())), 1000);
        model.progress(1, new GetCheckIndexResult(0, List.of(), Optional.of(result)));

        assertThat(model.unlisted()).isEmpty();
        assertThat(CheckModel.headline(result).fallback()).isEqualTo("OK: no problems found in 1 index (took 1.0 s)");
        assertThat(CheckModel.passed(result)).isTrue();
    }

    @Test
    void saysWhatIsWrongWithAnIndex() {
        IndexCheck broken = checked("/data/a", false, List.of(segment("_1", "checksum failed")));

        assertThat(CheckModel.indexSummary(broken).fallback())
                .isEqualTo("segments_3, 1 of 3 segments broken, 10 documents would be lost");
        assertThat(CheckModel.indexSummary(checked("/data/a", true, List.of())).fallback())
                .isEqualTo("segments_3, 3 segments, no problems");
        assertThat(CheckModel.indexProblems(broken)).isEmpty();
        IndexCheck old = checkedWith(true, List.of("_9"));
        assertThat(CheckModel.indexProblems(old))
                .extracting(Message::key)
                .containsExactly("client-check-too-new", "client-check-not-found");
        assertThat(CheckModel.indexProblems(old).getLast().fallback()).isEqualTo("Not in the latest commit: _9");
        assertThat(CheckModel.outputText("\tat x\u0007")).isEqualTo("    at x");
    }
}
