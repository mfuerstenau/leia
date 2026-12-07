package io.github.mfuerstenau.leia.tui.check;

import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.style.Style;
import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.protocol.app.check.CheckLineTone;
import io.github.mfuerstenau.leia.protocol.check.CheckIndexResult;
import io.github.mfuerstenau.leia.protocol.check.CheckTarget;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetIndex;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetSegment;
import io.github.mfuerstenau.leia.protocol.check.GetCheckTargetsResult;
import io.github.mfuerstenau.leia.protocol.check.IndexCheck;
import io.github.mfuerstenau.leia.protocol.check.SegmentCheck;
import io.github.mfuerstenau.leia.protocol.check.StartCheckIndexParams;
import io.github.mfuerstenau.leia.tui.TestScreens;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * The check screen over its session (ADR 0146): its keys become the session's operations, and it
 * draws the view: the targets with their marks and outcome, the status, and the output's window. The
 * check's ids, polls and cancels are the session's, and {@code CheckSessionTest} tests them.
 */
class CheckTest {

    private static IndexCheck index(String path, boolean clean) {
        return new IndexCheck(
                path,
                false,
                clean,
                Optional.empty(),
                Optional.of("segments_2"),
                false,
                false,
                2,
                0,
                0,
                true,
                List.of(),
                Optional.empty(),
                List.of());
    }

    private static IndexCheck broken(String path) {
        return new IndexCheck(
                path,
                false,
                false,
                Optional.empty(),
                Optional.of("segments_2"),
                false,
                false,
                2,
                1,
                3,
                true,
                List.of(new SegmentCheck(
                        "_1", 3, Optional.of("Lucene103"), true, 4, 2048, false, true, Optional.of("checksum failed"))),
                Optional.empty(),
                List.of());
    }

    private static IndexCheck unreadable(String path) {
        return new IndexCheck(
                path,
                true,
                false,
                Optional.of("no segments* file found"),
                Optional.empty(),
                false,
                false,
                2,
                0,
                0,
                true,
                List.of(),
                Optional.empty(),
                List.of());
    }

    private static List<String> lines(int from, int to) {
        return IntStream.range(from, to).mapToObj(i -> "line " + i).toList();
    }

    private static CheckTargetIndex target(String path, boolean skipped, String... segments) {
        return new CheckTargetIndex(
                path,
                skipped,
                segments.length == 0 ? Optional.empty() : Optional.of("segments_3"),
                Arrays.stream(segments)
                        .map(name -> new CheckTargetSegment(name, 10, OptionalLong.of(2048)))
                        .toList(),
                segments.length == 0 ? Optional.of("no segments* file found") : Optional.empty());
    }

    /** The check screen of a Lucene with levels if {@code levels} and threads if {@code threads}, on 6 processors. */
    private static CheckPlay play(boolean levels, boolean threads) {
        return new CheckPlay(levels, threads, 6);
    }

    /** Two indexes, {@code /data/a} with three segments and the skipped {@code /data/b} with one. */
    private static CheckPlay loaded() {
        CheckPlay play = play(true, true);
        play.listed(new GetCheckTargetsResult(
                List.of(target("/data/a", false, "_0", "_1", "_2"), target("/data/b", true, "_0"))));
        return play;
    }

    /** The check screen with nothing listed to mark, which leaves the output most of the screen. */
    private static CheckPlay unlisted() {
        CheckPlay play = play(true, false);
        play.listed(new GetCheckTargetsResult(List.of()));
        return play;
    }

    /** Enter, and the check started: what it was asked to check. */
    private static StartCheckIndexParams start(CheckPlay play) {
        assertThat(play.press(key(KeyCode.ENTER))).contains(new Check.Op.Run());
        return play.started(1);
    }

    private static @Nullable List<CheckTarget> only(CheckPlay play) {
        return start(play).only().orElse(null);
    }

    /** Lucene 3.6 has no levels (ADR 0045): no l, and the check starts without one. */
    @Test
    void aCheckWithoutLevelsHasNoL() {
        CheckPlay play = play(false, false);
        assertThat(play.screen.keys().text()).isEqualTo(" ⏎ check all   Space mark   a mark all   r list again");
        assertThat(TestScreens.allKeys(play.screen.keys())).doesNotContain("l level");
        assertThat(play.press(key('l'))).contains(new Check.Input.Unsupported("Level"));
        assertThat(start(play)).isEqualTo(new StartCheckIndexParams());
    }

    @Test
    void enterStartsACheckAtTheChosenLevel() {
        CheckPlay play = play(true, false);
        assertThat(play.press(key('l'))).contains(new Check.Op.SetLevel(2));
        assertThat(play.press(key(KeyCode.ENTER))).contains(new Check.Op.Run());
        assertThat(play.screen.running()).isTrue();
        // No second check while one runs, and the level stays.
        assertThat(play.press(key(KeyCode.ENTER))).contains(new Check.Input.Consumed());
        assertThat(play.press(key('l'))).contains(new Check.Input.Consumed());
        // The app's Esc cancels it.
        assertThat(play.screen.keys().text()).isBlank();

        assertThat(play.started(7)).isEqualTo(new StartCheckIndexParams(2));
    }

    @Test
    void theLevelCycles() {
        CheckPlay play = play(true, false);
        assertThat(TestScreens.allKeys(play.screen.keys())).contains("l level");
        String[] names = {"integrity", "slow", "checksums"};
        int[] levels = {2, 3, 1};
        for (int i = 0; i < levels.length; i++) {
            play.press(key('l'));
            assertThat(play.render(80, 20)).contains("Check (level " + levels[i] + ", " + names[i] + ")");
        }
    }

    @Test
    void collectsTheLinesUntilTheOutcome() {
        CheckPlay play = play(true, false);
        start(play);
        play.progress(lines(0, 3), null);
        assertThat(play.screen.view().lineCount()).isEqualTo(3);
        play.progress(lines(3, 5), new CheckIndexResult(List.of(index("/data", true)), 1200));

        assertThat(play.screen.running()).isFalse();
        assertThat(play.render(60, 12)).contains("OK: no problems found in 1 index (took 1.2 s)", "line 4");
    }

    @Test
    void showsWhatIsBrokenPerIndex() {
        CheckPlay play = play(true, false);
        start(play);
        play.progress(
                List.of(),
                new CheckIndexResult(List.of(index("/data/a", true), broken("/data/b"), unreadable("/data/c")), 50));

        assertThat(play.render(100, 20))
                .contains(
                        "BAD: problems in 2 of 3 indexes (took 0.1 s)",
                        "✓ a: segments_2, 2 segments, no problems",
                        "✗ b: segments_2, 1 of 2 segments broken, 3 documents would be lost",
                        "    _1 (3 docs, 2.0 KiB): checksum failed",
                        "✗ c (skipped when opened): could not be checked",
                        "    no segments* file found");
    }

    @Test
    void theOutputFollowsItsEndUntilScrolledUp() {
        CheckPlay play = unlisted();
        start(play);
        play.progress(lines(0, 50), null);
        // 20 rows: the summary takes 3, the output 15 inside its borders.
        assertThat(play.render(60, 20)).contains("line 49", "lines 36–50 of 50");

        assertThat(play.press(key(KeyCode.PAGE_UP))).contains(new Check.Op.ScrollOutput(20, false));
        play.progress(lines(50, 60), null);
        assertThat(play.render(60, 20)).contains("lines 21–35 of 60", "line 20", "line 34");

        assertThat(play.press(key(KeyCode.END))).contains(new Check.Op.ScrollOutput(45, true));
        play.progress(lines(60, 61), null);
        assertThat(play.render(60, 20)).contains("line 60", "lines 47–61 of 61");
    }

    @Test
    void pageUpFromTheEndGoesToTheTopOfAShortOutput() {
        CheckPlay play = unlisted();
        start(play);
        play.progress(lines(0, 20), new CheckIndexResult(List.of(), 1));
        assertThat(play.render(60, 20)).contains("lines 6–20 of 20");

        assertThat(play.press(key(KeyCode.PAGE_UP))).contains(new Check.Op.ScrollOutput(0, false));

        assertThat(play.render(60, 20)).contains("lines 1–15 of 20");
    }

    /** The TUI draws frames while an operation waits for its answer: a scroll shows at once, and stays. */
    @Test
    void aScrollShowsBeforeItsAnswerAndStaysWhenItComes() {
        CheckPlay play = unlisted();
        start(play);
        play.progress(lines(0, 20), new CheckIndexResult(List.of(), 1));
        play.render(60, 20);

        Check.Op up = (Check.Op) play.screen.handleKey(key(KeyCode.PAGE_UP)).orElseThrow();
        assertThat(play.render(60, 20)).as("before the answer").contains("lines 1–15 of 20");
        play.apply(up);

        assertThat(play.render(60, 20)).contains("lines 1–15 of 20");
        Check.Op end = (Check.Op) play.screen.handleKey(key(KeyCode.END)).orElseThrow();
        assertThat(play.render(60, 20)).contains("lines 6–20 of 20");
        play.apply(end);
        assertThat(play.screen.view().follow()).isTrue();
    }

    @Test
    void aScrollThatStaysPutAsksNothing() {
        CheckPlay play = unlisted();
        start(play);
        play.progress(lines(0, 5), null);
        play.render(60, 20);

        assertThat(play.press(key(KeyCode.DOWN))).contains(new Check.Input.Consumed());
    }

    @Test
    void theOutputShowsLinesFarFromItsStartThroughItsWindow() {
        CheckPlay play = unlisted();
        start(play);
        play.progress(lines(0, 1000), null);
        play.render(60, 20);

        play.press(key(KeyCode.HOME));
        assertThat(play.render(60, 20)).contains("line 0", "lines 1–15 of 1,000");
        assertThat(play.screen.view().offset()).isZero();
        play.press(key('G'));
        assertThat(play.render(60, 20)).contains("line 999");
    }

    @Test
    void leftAndRightScrollWideOutput() {
        CheckPlay play = unlisted();
        start(play);
        play.progress(List.of("x".repeat(60) + "END"), null);
        assertThat(play.render(40, 12)).doesNotContain("END");

        for (int i = 0; i < 5; i++) {
            assertThat(play.press(key(KeyCode.RIGHT))).contains(new Check.Input.Consumed());
        }
        // No further than the end of the widest line.
        assertThat(play.render(40, 12)).contains("xEND┃");
        play.press(key(KeyCode.LEFT));
        assertThat(play.render(40, 12)).doesNotContain("END");
    }

    @Test
    void tabMovesTheScrollingToTheSummary() {
        CheckPlay play = unlisted();
        start(play);
        play.progress(lines(0, 50), null);
        play.render(60, 20);
        play.press(key(KeyCode.TAB));
        play.press(key(KeyCode.PAGE_UP));
        // The output still shows its end.
        assertThat(play.render(60, 20)).contains("lines 36–50 of 50");
    }

    @Test
    void cancellingOrReopeningStopsARunningCheck() {
        CheckPlay play = play(true, false);
        start(play);
        play.apply(new Check.Op.Cancel());
        assertThat(play.screen.running()).isFalse();
        assertThat(play.render(60, 10)).contains("Cancelled.");

        play.press(key(KeyCode.ENTER));
        play.reopened();
        assertThat(play.render(60, 10)).contains("Stopped: the index was reopened.");
    }

    @Test
    void showsWhyTheCheckFailed() {
        CheckPlay play = play(true, false);
        play.press(key(KeyCode.ENTER));
        play.startFailed("No index is open");

        assertThat(play.screen.running()).isFalse();
        assertThat(play.render(80, 10)).contains("The check failed: No index is open");
    }

    @Test
    void errorsAreRedAndWarningsYellow() {
        assertThat(Check.outputStyle(CheckLineTone.ERROR)).isEqualTo(Style.EMPTY.red());
        assertThat(Check.outputStyle(CheckLineTone.WARNING)).isEqualTo(Style.EMPTY.yellow());
        assertThat(Check.outputStyle(CheckLineTone.PLAIN)).isEqualTo(Style.EMPTY);
    }

    @Test
    void theTargetsAreListedAndListedAgainOnRequest() {
        CheckPlay play = play(true, true);
        assertThat(play.render(80, 40)).contains("Listing the segments…");
        play.listFailed("boom");
        assertThat(play.render(80, 40))
                .contains("Cannot list the segments: boom")
                .contains("(r tries again)");

        assertThat(play.press(key('r'))).contains(new Check.Op.ListAgain());
        play.listed(new GetCheckTargetsResult(List.of(target("/data/a", false, "_0"))));
        assertThat(play.render(80, 40)).contains("[ ] a  segments_3, 1 segment", "[ ] _0  10 docs, 2.0 KiB");
    }

    @Test
    void nothingMarkedChecksEverything() {
        CheckPlay play = loaded();
        assertThat(play.screen.keys().text()).contains("⏎ check all");
        assertThat(only(play)).isNull();
    }

    @Test
    void spaceMarksAnIndexOrASegmentAndTheIndexShowsHowMuchIsMarked() {
        CheckPlay play = loaded();
        // On the first index row: all of it.
        assertThat(play.press(key(' '))).contains(new Check.Op.Toggle(0, null));
        assertThat(play.screen.keys().text()).contains("⏎ check marked");
        assertThat(play.render(80, 40)).contains("[x] a", "    [x] _0", "    [x] _2", "[ ] b");

        // On a segment: unmarking it leaves the others, so the index is partly marked.
        play.press(key('j'));
        play.press(key('j'));
        assertThat(play.press(key(' '))).contains(new Check.Op.Toggle(0, "_1"));
        assertThat(play.render(80, 40)).contains("[-] a", "    [x] _0", "    [ ] _1", "    [x] _2");
        assertThat(only(play)).isEqualTo(List.of(new CheckTarget("/data/a", Optional.of(List.of("_0", "_2")))));
    }

    @Test
    void anIndexWithEverySegmentMarkedIsMarkedWhole() {
        CheckPlay play = loaded();
        // Down to a's segments, and mark each.
        for (int i = 0; i < 3; i++) {
            play.press(key('j'));
            play.press(key(' '));
        }
        assertThat(play.render(80, 40)).contains("[x] a");
        // b's only segment.
        play.press(key('j'));
        play.press(key('j'));
        play.press(key(' '));
        assertThat(play.render(80, 40)).contains("[x] b");
        assertThat(only(play))
                .isEqualTo(List.of(
                        new CheckTarget("/data/a", Optional.empty()), new CheckTarget("/data/b", Optional.empty())));
    }

    @Test
    void spaceOnAMarkedIndexClearsItAndAMarksOrClearsEverything() {
        CheckPlay play = loaded();
        play.press(key(' '));
        assertThat(play.render(80, 40)).contains("[x] a");
        play.press(key(' '));
        assertThat(play.render(80, 40)).contains("[ ] a").doesNotContain("[x]");

        assertThat(play.press(key('a'))).contains(new Check.Op.ToggleAll());
        assertThat(play.render(80, 40)).contains("[x] a", "[x] b");
        play.press(key('a'));
        assertThat(play.render(80, 40)).contains("[ ] a", "[ ] b").doesNotContain("[x]");
    }

    @Test
    void anIndexWithoutSegmentsIsMarkedWhole() {
        CheckPlay play = play(true, true);
        play.listed(new GetCheckTargetsResult(List.of(target("/data/c", true))));
        assertThat(play.render(100, 40)).contains("[ ] c (skipped when opened): no segments* file found");
        play.press(key(' '));
        assertThat(only(play)).isEqualTo(List.of(new CheckTarget("/data/c", Optional.empty())));
    }

    @Test
    void marksCantChangeWhileACheckRuns() {
        CheckPlay play = loaded();
        start(play);
        play.press(key(KeyCode.TAB));
        assertThat(play.press(key(' '))).contains(new Check.Input.Consumed());
        assertThat(play.press(key('a'))).contains(new Check.Input.Consumed());
        assertThat(play.screen.view().marked()).isFalse();
    }

    @Test
    void theThreadsCycleUpToTheProcessorsAndStartWithAllOfThem() {
        CheckPlay play = loaded();
        assertThat(TestScreens.allKeys(play.screen.keys())).contains("t threads");
        assertThat(play.render(100, 40)).contains("· 6 threads)");
        for (int threads : new int[] {1, 2, 4, 6, 1}) {
            assertThat(play.press(key('t'))).contains(new Check.Op.SetThreads(threads));
            assertThat(play.render(100, 40)).contains("· " + TextFormat.count(threads, "thread") + ")");
        }
        assertThat(play.render(100, 40)).contains("Check (level 1, checksums · 1 thread)");
        assertThat(start(play))
                .isEqualTo(new StartCheckIndexParams(OptionalInt.of(1), OptionalInt.of(1), Optional.empty()));
        // The title follows the keys after a check, as it does before one.
        play.apply(new Check.Op.Cancel());
        play.press(key('t'));
        assertThat(play.render(100, 40)).contains("· 2 threads)");
        play.press(key('l'));
        assertThat(play.render(100, 40)).contains("Check (level 2, integrity · 2 threads)");
    }

    @Test
    void aCheckWithoutThreadsHasNoT() {
        CheckPlay play = play(true, false);
        assertThat(TestScreens.allKeys(play.screen.keys())).doesNotContain("t threads");
        assertThat(play.press(key('t'))).contains(new Check.Input.Unsupported("Threads"));
        assertThat(start(play))
                .isEqualTo(new StartCheckIndexParams(OptionalInt.of(1), OptionalInt.empty(), Optional.empty()));
    }

    @Test
    void theOutcomeShowsPerIndexAndSegmentInTheList() {
        CheckPlay play = loaded();
        // _0 and _1 of a.
        play.press(key('j'));
        play.press(key(' '));
        play.press(key('j'));
        play.press(key(' '));
        start(play);
        IndexCheck a = new IndexCheck(
                "/data/a",
                false,
                false,
                Optional.empty(),
                Optional.of("segments_3"),
                false,
                false,
                3,
                1,
                10,
                true,
                List.of(
                        new SegmentCheck(
                                "_0", 10, Optional.of("Lucene103"), true, 4, 2048, false, true, Optional.empty()),
                        new SegmentCheck(
                                "_1",
                                10,
                                Optional.of("Lucene103"),
                                true,
                                4,
                                2048,
                                false,
                                true,
                                Optional.of("checksum failed"))),
                Optional.of(List.of("_0", "_1", "_9")),
                List.of("_9"));
        play.progress(List.of(), new CheckIndexResult(List.of(a), 50));

        String screen = play.render(100, 40);
        assertThat(screen)
                .contains(
                        "BAD: problems in 1 of 1 index (took 0.1 s)",
                        "[-] ✗ a  segments_3, 3 segments",
                        "    Not in the latest commit: _9",
                        "    [x] ✓ _0  10 docs, 2.0 KiB",
                        "    [x] ✗ _1  10 docs, 2.0 KiB",
                        "        checksum failed",
                        "    [ ] _2  10 docs, 2.0 KiB",
                        "[ ] b (skipped when opened)");
        // The segment that wasn't checked has neither sign.
        assertThat(screen).doesNotContain("✓ _2", "✗ _2", "✓ b", "✗ b");
    }

    @Test
    void aCheckStartedBeforeTheTargetsAreListedStillRuns() {
        CheckPlay play = play(true, true);
        assertThat(start(play))
                .isEqualTo(new StartCheckIndexParams(OptionalInt.of(1), OptionalInt.of(6), Optional.empty()));
        // The outcome shows as before, with no list to join it to.
        play.progress(List.of(), new CheckIndexResult(List.of(broken("/data/b")), 50));
        assertThat(play.render(100, 40))
                .contains("BAD: problems in 1 of 1 index", "    _1 (3 docs, 2.0 KiB): checksum failed");
    }

    @Test
    void theCursorStaysInViewInALongList() {
        CheckPlay play = play(true, true);
        String[] names = IntStream.range(0, 30).mapToObj(i -> "_" + i).toArray(String[]::new);
        play.listed(new GetCheckTargetsResult(List.of(target("/data/a", false, names))));
        play.render(80, 40);
        play.press(key('G'));
        assertThat(play.render(80, 40)).contains("[ ] _29");
        play.press(key('g'));
        assertThat(play.render(80, 40)).contains("[ ] a").doesNotContain("_29");
    }

    @Test
    void theCursorStaysOnTheRowsWhenTheyGetFewer() {
        CheckPlay play = loaded();
        play.press(key('G'));
        play.press(key('r'));
        play.listed(new GetCheckTargetsResult(List.of(target("/data/a", false, "_0"))));

        assertThat(play.press(key(' '))).contains(new Check.Op.Toggle(0, "_0"));
    }
}
