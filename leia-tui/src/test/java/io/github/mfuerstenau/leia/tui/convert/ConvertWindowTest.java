package io.github.mfuerstenau.leia.tui.convert;

import static io.github.mfuerstenau.leia.tui.TestScreens.ctrl;
import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.protocol.Methods;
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
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarning;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarningKind;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertParams;
import io.github.mfuerstenau.leia.protocol.convert.StartConvertParams;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The window of {@code W} (ADR 0134, ADR 0147) over its session: what it draws, and what its keys ask the session for. */
class ConvertWindowTest {

    @TempDir
    Path tmp;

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
                        "_1",
                        "_0",
                        List.of(ConvertPart.POSITIONS),
                        IndexOptions.DOCS_AND_FREQS)),
                List.of(new ConvertWarning(ConvertWarningKind.DELETED_DROPPED, Optional.empty(), OptionalInt.of(1))),
                errors);
    }

    private static ConvertPlay planned(Path home) {
        ConvertPlay play = new ConvertPlay(home, Path.of("/work"));
        play.targets(TARGETS);
        play.planned(plan(LUCENE10, List.of()));
        return play;
    }

    private static ConvertPlay planned() {
        return planned(null);
    }

    private static void type(ConvertPlay play, String text) {
        text.chars().forEach(c -> play.press(key((char) c)));
    }

    @Test
    void showsThePlanAndStartsTheCopyWithTheChoices() {
        ConvertPlay play = planned();

        assertThat(play.render())
                .contains(
                        "/data/index-lucene10",
                        "Lucene 10.6.0 (lucene10)",
                        "10 documents in 2 segments; 1 deleted one dropped",
                        "body: positions dropped in _1",
                        "computed anew");

        play.press(ctrl('s'));
        play.press(ctrl('n'));
        assertThat(play.render()).contains("merged into one", "copied");
        assertThat(play.press(key(KeyCode.ENTER))).isEqualTo(new ConvertWindow.Op.Write("/data/index-lucene10"));

        assertThat(play.starting())
                .isEqualTo(new StartConvertParams(
                        "/data/index-lucene10",
                        "lucene10",
                        Optional.of(ConvertSegments.ONE),
                        Optional.of(ConvertNorms.COPY)));
        assertThat(play.window.busy()).isTrue();
        assertThat(play.render()).contains("Starting…");
    }

    @Test
    void theNextRuntimeAsksForItsPlanAndMovesTheDefaultFolder() {
        ConvertPlay play = planned();

        assertThat(play.press(ctrl('t'))).isEqualTo(new ConvertWindow.Op.Choose("lucene9", "/data/index-lucene10"));

        assertThat(play.render()).contains("/data/index-lucene9", "Planning the copy");
        // A plan with errors can't be started.
        play.planned(plan(LUCENE9, List.of(TWO_TYPES)));
        assertThat(play.press(key(KeyCode.ENTER))).isEqualTo(new ConvertWindow.Input.Consumed());
        assertThat(play.render())
                .contains("rank: doc values NUMERIC in _0 but SORTED in _1")
                .doesNotContain("Enter write");
    }

    @Test
    void followsTheJobAndStopsItOnEsc() {
        ConvertPlay play = planned();
        play.press(key(KeyCode.ENTER));
        play.started(7);

        play.progress(new GetConvertResult(1, 2, Optional.of(ConvertPhase.POSTINGS), 2048, Optional.empty()));
        assertThat(play.render()).contains("Copying segment 2 of 2: terms and postings, 2,048 items");

        assertThat(play.press(key(KeyCode.ESCAPE))).isEqualTo(new ConvertWindow.Op.Stop());
        assertThat(play.server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(7));
        assertThat(play.render()).contains("nothing of the copy is left");
        assertThat(play.press(key(KeyCode.ESCAPE))).isEqualTo(new ConvertWindow.Input.Close());
    }

    @Test
    void saysWhereTheCopyWent() {
        ConvertPlay play = planned();
        play.press(key(KeyCode.ENTER));
        play.started(7);

        play.progress(new GetConvertResult(
                1,
                2,
                Optional.of(ConvertPhase.COMMIT),
                0,
                Optional.of(new ConvertResult("/data/index-lucene10", "10.6.0", 2, 10, List.of()))));

        assertThat(play.window.busy()).isFalse();
        assertThat(play.render())
                .contains(
                        "Wrote 10 documents in 2 segments with Lucene 10.6.0 to /data/index-lucene10",
                        "Enter open the copy   Esc close");
        assertThat(play.press(key(KeyCode.ENTER))).isEqualTo(new ConvertWindow.Input.Open("/data/index-lucene10"));
        assertThat(play.press(key(KeyCode.ESCAPE))).isEqualTo(new ConvertWindow.Input.Close());
    }

    @Test
    void aStartThatFailsGoesBackToTheFormUntilTheFolderIsAnother() {
        ConvertPlay play = planned();
        play.press(key(KeyCode.ENTER));

        play.startFailed("The folder isn't empty: /data/index-lucene10");

        assertThat(play.window.busy()).isFalse();
        assertThat(play.render()).contains("The folder isn't empty", "Enter write");
        type(play, "x");
        assertThat(play.render()).doesNotContain("The folder isn't empty");
        play.press(key(KeyCode.BACKSPACE));
        assertThat(play.render()).as("the folder it was about").contains("The folder isn't empty");
    }

    @Test
    void theFolderIsTypedWithTheKeysOfAShell() {
        ConvertPlay play = planned();

        // Ctrl+W deletes the last component, Ctrl+U the whole line.
        play.press(ctrl('w'));
        assertThat(play.render()).contains("Into       /data/").doesNotContain("index-lucene10");
        play.press(ctrl('u'));
        type(play, "copies/new");
        play.press(ctrl('a'));
        type(play, "../");

        assertThat(play.render()).contains("Into       ../copies/new", "Type the folder");
        play.press(key(KeyCode.ENTER));
        assertThat(play.starting().path()).isEqualTo(Path.of("/copies/new").toString());
    }

    @Test
    void aTypedFolderStaysWhenTheRuntimeChangesOrAViewComes() {
        ConvertPlay play = new ConvertPlay(Path.of("/home/u"), Path.of("/work"));
        play.targets(TARGETS);
        play.press(ctrl('u'));
        type(play, "~/cop");
        // The plan arrives while the line is typed: the line stays.
        play.planned(plan(LUCENE10, List.of()));
        type(play, "y");

        play.press(ctrl('t'));
        play.planned(plan(LUCENE9, List.of()));

        assertThat(play.render()).contains("Into       ~/copy", "(lucene9)");
        play.press(key(KeyCode.ENTER));
        assertThat(play.starting().path()).isEqualTo(Path.of("/home/u/copy").toString());
    }

    @Test
    void tabListsTheFoldersThatMatchAndEnterChoosesOne() throws IOException {
        Files.createDirectories(tmp.resolve("copies-a"));
        Files.createDirectories(tmp.resolve("copies-b"));
        ConvertPlay play = planned();
        play.press(ctrl('u'));
        type(play, tmp + "/co");

        play.press(key(KeyCode.TAB));
        assertThat(play.render()).contains("copies-a", "copies-b", "Enter choose");
        play.press(key(KeyCode.DOWN));
        // Enter takes the name from the list; it doesn't start the copy.
        assertThat(play.press(key(KeyCode.ENTER))).isEqualTo(new ConvertWindow.Input.Consumed());
        type(play, "new");

        play.press(key(KeyCode.ENTER));
        assertThat(play.starting().path()).isEqualTo(tmp.resolve("copies-b/new").toString());
    }

    @Test
    void escClosesTheListBeforeTheWindow() throws IOException {
        Files.createDirectories(tmp.resolve("copies-a"));
        Files.createDirectories(tmp.resolve("copies-b"));
        ConvertPlay play = planned();
        play.press(ctrl('u'));
        type(play, tmp + "/co");
        play.press(key(KeyCode.TAB));

        assertThat(play.press(key(KeyCode.ESCAPE))).isEqualTo(new ConvertWindow.Input.Consumed());
        assertThat(play.render()).doesNotContain("copies-b");
        assertThat(play.press(key(KeyCode.ESCAPE))).isEqualTo(new ConvertWindow.Input.Close());
    }

    @Test
    void withoutATargetItSaysHowToGetOne() {
        ConvertPlay play = new ConvertPlay(null, null);
        assertThat(play.render()).contains("Looking for the runtimes");

        play.targets(List.of());

        assertThat(play.render()).contains("No runtime that writes is loaded");
        // The TUI adds its key, which the view's text leaves to the frontend.
        assertThat(play.render()).contains("D on the start screen installs");
        assertThat(play.window.busy()).isFalse();
    }

    static final List<ConvertDerivable> DERIVABLE = List.of(
            new ConvertDerivable("id", ConvertTermEncoding.TEXT, ConvertTermValues.SINGLE),
            new ConvertDerivable("price", ConvertTermEncoding.TRIE_INT, ConvertTermValues.UNKNOWN),
            new ConvertDerivable("tag", ConvertTermEncoding.TEXT, ConvertTermValues.SEVERAL));

    /** The plan of {@code target} whose fields {@link #DERIVABLE} can have doc values derived, deriving {@code docValues}. */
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
    void ctrlVChoosesTheDocValuesToDeriveAndTheCopyIsPlannedAndWrittenWithThem() {
        ConvertPlay play = new ConvertPlay(null, Path.of("/work"));
        play.targets(TARGETS);
        play.planned(planDeriving(LUCENE10, List.of()));
        assertThat(play.render()).contains("Doc values none derived   Ctrl+V");

        assertThat(play.press(ctrl('v'))).isEqualTo(new ConvertWindow.Input.Consumed());
        assertThat(play.render())
                .contains("Doc values to derive from terms", "id", "text, one per doc", "trie ints", "several per doc");
        play.press(key(' '));
        play.press(key(KeyCode.DOWN));
        play.press(key(KeyCode.RIGHT));
        play.press(key(KeyCode.RIGHT));
        play.press(key(KeyCode.LEFT));
        play.press(key(KeyCode.ENTER));
        assertThat(play.render()).contains("Write as", "Type a field name");
        "price_dv".chars().forEach(c -> play.press(key((char) c)));
        play.press(key(KeyCode.ENTER));
        play.press(key(KeyCode.DOWN));
        play.press(key(' '));
        play.press(key(KeyCode.DELETE));
        assertThat(play.render()).contains("SORTED", "INT     → price_dv");
        assertThat(play.server.pending(Methods.PLAN_CONVERT))
                .as("nothing asked while the list is open")
                .isEmpty();

        List<ConvertDocValues> chosen = List.of(
                new ConvertDocValues("id", ConvertDocValuesKind.SORTED),
                new ConvertDocValues("price", ConvertDocValuesKind.INT, "price_dv"));
        assertThat(play.press(key(KeyCode.ESCAPE))).isEqualTo(new ConvertWindow.Op.DocValues(chosen));
        assertThat(play.server.last(Methods.PLAN_CONVERT).params())
                .isEqualTo(new PlanConvertParams("lucene10", chosen));
        play.planned(planDeriving(LUCENE10, chosen));
        assertThat(play.render())
                .contains(
                        "Doc values 2 fields derived from terms",
                        "id: SORTED doc values from its terms",
                        "price: NUMERIC ints doc values from its terms, as price_dv");

        play.press(ctrl('v'));
        assertThat(play.press(key(KeyCode.ESCAPE)))
                .as("unchanged, nothing to plan")
                .isEqualTo(new ConvertWindow.Input.Consumed());
        play.press(key(KeyCode.ENTER));
        assertThat(play.starting().docValues()).isEqualTo(chosen);
    }

    @Test
    void ctrlVSaysWhenNoFieldCanHaveDocValuesDerived() {
        ConvertPlay play = planned();

        play.press(ctrl('v'));

        assertThat(play.render()).contains("No field without doc values has terms");
        play.press(key(KeyCode.ESCAPE));
        assertThat(play.render()).contains("10 documents in 2 segments");
    }
}
