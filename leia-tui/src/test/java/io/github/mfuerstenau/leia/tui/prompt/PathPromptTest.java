package io.github.mfuerstenau.leia.tui.prompt;

import static io.github.mfuerstenau.leia.tui.TestScreens.alt;
import static io.github.mfuerstenau.leia.tui.TestScreens.altGr;
import static io.github.mfuerstenau.leia.tui.TestScreens.ctrl;
import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.tui.event.KeyModifiers;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.tui.TestScreens;
import io.github.mfuerstenau.leia.tui.text.Words;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The open prompt (ADR 0020, ADR 0021, ADR 0150), over its session: the line and its completion are
 * the prompt's, the recent paths, the options and the open are the session's.
 */
class PathPromptTest {

    @TempDir
    Path tmp;

    private static void typed(PathPrompt prompt, String text) {
        text.codePoints().forEach(c -> prompt.handleKey(KeyEvent.ofChar(c)));
    }

    private static String render(PathPrompt prompt, int width, int height) {
        return TestScreens.render(frame -> prompt.render(frame, frame.area()), width, height);
    }

    private static String render(OpenPlay play, int width, int height) {
        return render(play.prompt, width, height);
    }

    @Test
    void editsAtTheCursor() {
        PathPrompt prompt = OpenPlay.of("/data/idx").prompt;

        prompt.handleKey(key(KeyCode.LEFT));
        prompt.handleKey(key(KeyCode.LEFT));
        typed(prompt, "é");
        prompt.handleKey(key(KeyCode.BACKSPACE));
        prompt.handleKey(key(KeyCode.BACKSPACE));
        typed(prompt, "ü");
        prompt.handleKey(key(KeyCode.DELETE));

        assertThat(prompt.input()).isEqualTo("/data/üx");
        prompt.handleKey(key(KeyCode.HOME));
        prompt.handleKey(key(KeyCode.DELETE));
        prompt.handleKey(key(KeyCode.END));
        typed(prompt, "y");
        assertThat(prompt.input()).isEqualTo("data/üxy");
    }

    @Test
    void theHintNamesTheClearKeyWhenThePopupIsWideEnough() {
        OpenPlay play = OpenPlay.of("/data");

        assertThat(render(play, 80, 12)).contains("Esc cancel   Ctrl+U clear");
        assertThat(render(play, 40, 12)).contains("Enter open").doesNotContain("Ctrl+U");
    }

    @Test
    void controlKeysDeleteByComponentAndLine() {
        PathPrompt prompt = OpenPlay.of("/data/indexes/products/").prompt;

        prompt.handleKey(ctrl('w'));
        assertThat(prompt.input()).isEqualTo("/data/indexes/");
        prompt.handleKey(ctrl('w'));
        assertThat(prompt.input()).isEqualTo("/data/");
        prompt.handleKey(ctrl('a'));
        prompt.handleKey(ctrl('k'));
        assertThat(prompt.input()).isEmpty();

        prompt = OpenPlay.of("/data/index").prompt;
        prompt.handleKey(key(KeyCode.LEFT));
        prompt.handleKey(ctrl('u'));
        assertThat(prompt.input()).isEmpty();
    }

    @Test
    void enterOpensUnlessBlankAndEscCloses() {
        PathPrompt prompt = OpenPlay.of("  ").prompt;
        assertThat(prompt.handleKey(key(KeyCode.ENTER))).isEqualTo(new PathPrompt.Input.Consumed());

        typed(prompt, "x");
        assertThat(prompt.handleKey(key(KeyCode.ENTER))).isEqualTo(new PathPrompt.Op.Open("  x"));
        assertThat(prompt.handleKey(key(KeyCode.ESCAPE))).isEqualTo(new PathPrompt.Input.Close());
    }

    @Test
    void opensThePathAsTyped() {
        OpenPlay play = OpenPlay.of("/data/idx", List.of(), DirectoryImpl.NIO, OpenMode.READER);

        play.press(key(KeyCode.ENTER));

        assertThat(play.server.last(Methods.OPEN_INDEX).params())
                .isEqualTo(new OpenIndexParams(
                        "/data/idx", java.util.Optional.of(DirectoryImpl.NIO), java.util.Optional.of(OpenMode.READER)));
    }

    @Test
    void controlCharactersAreNotTyped() {
        PathPrompt prompt = OpenPlay.of("").prompt;

        prompt.handleKey(ctrl('x'));
        prompt.handleKey(alt('b'));
        prompt.handleKey(KeyEvent.ofChar('B', KeyModifiers.SHIFT));

        assertThat(prompt.input()).isEqualTo("B");
    }

    @Test
    void typesBackslashesThatWindowsReportsWithAltGr() {
        PathPrompt prompt = OpenPlay.of("").prompt;

        for (char c : "C:\\data\\idx".toCharArray()) {
            prompt.handleKey(c == '\\' ? altGr(c) : key(c));
        }

        assertThat(prompt.input()).isEqualTo("C:\\data\\idx");
    }

    @Test
    void theErrorShowsWhileTheLineIsItsPath() {
        OpenPlay play = OpenPlay.of("/x");
        play.press(key(KeyCode.ENTER));
        play.failOpen(ErrorCode.INDEX_NOT_FOUND, "No such file or directory: /x");
        assertThat(play.prompt.error()).hasValue("No such file or directory: /x (INDEX_NOT_FOUND -32000)");

        play.press(key(KeyCode.LEFT));
        assertThat(play.prompt.error()).isPresent();
        play.type("y");
        assertThat(play.prompt.error()).isEmpty();
        play.press(key(KeyCode.BACKSPACE));
        assertThat(play.prompt.error()).as("the path again").isPresent();
    }

    @Test
    void tabCompletesAndShowsCandidates() throws IOException {
        for (String dir : List.of("alpha", "alps")) {
            Files.createDirectory(tmp.resolve(dir));
        }
        String base = tmp + File.separator;
        OpenPlay play = OpenPlay.of(base + "a");

        play.press(key(KeyCode.TAB));

        assertThat(play.prompt.input()).isEqualTo(base + "alp");
        assertThat(render(play, 80, 12)).contains("alpha" + File.separator, "alps" + File.separator);
        play.type("h");
        assertThat(play.prompt.input()).isEqualTo(base + "alph");
        assertThat(render(play, 80, 12)).doesNotContain("alps" + File.separator);
    }

    /** A prompt on {@code tmp} with {@code count} directories named d01, d02, …, after a Tab. */
    private OpenPlay promptWithDirectories(int count) throws IOException {
        for (int i = 1; i <= count; i++) {
            Files.createDirectories(tmp.resolve(String.format("d%02d", i)));
        }
        OpenPlay play = OpenPlay.of(tmp + File.separator + "d", List.of("/recent/a", "/recent/b"));
        play.press(key(KeyCode.TAB));
        return play;
    }

    private static String sep(String name) {
        return name + File.separator;
    }

    @Test
    void upAndDownMoveInTheListNotThroughTheRecentPaths() throws IOException {
        OpenPlay play = promptWithDirectories(3);
        String typed = play.prompt.input();

        play.press(key(KeyCode.DOWN));
        play.press(key(KeyCode.DOWN));
        play.press(key(KeyCode.UP));
        assertThat(play.prompt.input()).isEqualTo(typed);
        play.press(key(KeyCode.ENTER));
        assertThat(play.prompt.input()).isEqualTo(tmp + File.separator + sep("d02"));

        play = promptWithDirectories(3);
        play.press(key(KeyCode.ESCAPE));
        play.press(key(KeyCode.UP));
        assertThat(play.prompt.input()).isEqualTo("/recent/a");
    }

    @Test
    void enterAndTabChooseInsteadOfOpening() throws IOException {
        OpenPlay play = promptWithDirectories(3);

        assertThat(play.press(key(KeyCode.ENTER))).isEqualTo(new PathPrompt.Input.Consumed());
        String chosen = play.prompt.input();
        assertThat(chosen).isEqualTo(tmp + File.separator + sep("d01"));
        assertThat(render(play, 80, 12)).doesNotContain(sep("d02"));
        assertThat(play.prompt.handleKey(key(KeyCode.ENTER))).isEqualTo(new PathPrompt.Op.Open(chosen));

        play = promptWithDirectories(3);
        play.press(key(KeyCode.DOWN));
        play.press(key(KeyCode.TAB));
        assertThat(play.prompt.input()).isEqualTo(tmp + File.separator + sep("d02"));
    }

    @Test
    void escClosesTheListAndASecondEscCloses() throws IOException {
        OpenPlay play = promptWithDirectories(3);

        assertThat(play.press(key(KeyCode.ESCAPE))).isEqualTo(new PathPrompt.Input.Consumed());
        assertThat(render(play, 80, 12)).doesNotContain(sep("d02"));
        assertThat(play.press(key(KeyCode.ESCAPE))).isEqualTo(new PathPrompt.Input.Close());
    }

    @Test
    void typingNarrowsTheListAndClosesItAtOneMatchOrAnotherDirectory() throws IOException {
        OpenPlay play = promptWithDirectories(12);
        assertThat(render(play, 80, 14)).contains(sep("d01"), sep("d08")).doesNotContain(sep("d10"));

        play.type("1");
        assertThat(render(play, 80, 14)).contains(sep("d10"), sep("d12")).doesNotContain(sep("d01"));
        play.type("2");
        assertThat(render(play, 80, 14)).as("one match left").doesNotContain(sep("d12"), "Enter choose");

        play = promptWithDirectories(12);
        play.press(key(KeyCode.BACKSPACE));
        assertThat(render(play, 80, 14)).as("d is a prefix of all").contains(sep("d01"));
        for (int i = 0; i < 2; i++) {
            play.press(key(KeyCode.BACKSPACE));
        }
        assertThat(render(play, 80, 14)).as("typing past the directory").doesNotContain(sep("d01"), "Enter choose");
    }

    @Test
    void theListScrollsToTheLastNameAndTheHintCountsThem() throws IOException {
        OpenPlay play = promptWithDirectories(30);
        assertThat(render(play, 80, 20)).contains("1/30", sep("d08")).doesNotContain(sep("d09"));

        for (int i = 0; i < 3; i++) {
            play.press(key(KeyCode.PAGE_DOWN));
        }

        String screen = render(play, 80, 20);
        assertThat(screen).contains("30/30", sep("d30")).doesNotContain(sep("d01"));
    }

    @Test
    void theListShrinksInAShortWindow() throws IOException {
        OpenPlay play = promptWithDirectories(30);

        String screen = render(play, 80, 7);

        assertThat(screen)
                .contains("Open index", "Enter choose", "1/30", sep("d01"))
                .doesNotContain(sep("d04"));
        for (int i = 0; i < 29; i++) {
            play.press(key(KeyCode.DOWN));
        }
        assertThat(render(play, 80, 7)).contains("30/30", sep("d30"));
    }

    @Test
    void theHintOfTheListFits() throws IOException {
        OpenPlay play = promptWithDirectories(3);

        assertThat(render(play, 60, 12)).contains("Enter choose   ↑↓ move   Esc close");
    }

    @Test
    void showsTheErrorAndScrollsLongInput() {
        OpenPlay play = OpenPlay.of("/" + "x".repeat(100) + "/end");
        play.press(key(KeyCode.ENTER));
        play.failOpen(ErrorCode.INDEX_NOT_FOUND, "No such file or directory");

        String screen = render(play, 60, 12);

        assertThat(screen).contains("Open index", "xxx/end", "INDEX_NOT_FOUND", "Esc cancel");
    }

    @Test
    void upAndDownStepThroughTheRecentPathsButSkipTheInput() {
        OpenPlay play = OpenPlay.of("/b", List.of("/a", "/b", "/c"));
        play.press(key(KeyCode.ENTER));
        play.failOpen(ErrorCode.NOT_AN_INDEX, "Not a Lucene index");
        assertThat(play.prompt.error()).isPresent();

        play.press(key(KeyCode.UP));
        assertThat(play.prompt.input()).isEqualTo("/a");
        assertThat(play.prompt.error()).isEmpty();
        play.press(key(KeyCode.UP));
        assertThat(play.prompt.input()).isEqualTo("/c");
        play.press(key(KeyCode.UP));
        assertThat(play.prompt.input()).as("the oldest stays").isEqualTo("/c");
        play.press(key(KeyCode.DOWN));
        assertThat(play.prompt.input()).isEqualTo("/a");
        play.press(key(KeyCode.DOWN));
        assertThat(play.prompt.input()).as("back to the input").isEqualTo("/b");
        play.press(key(KeyCode.DOWN));
        assertThat(play.prompt.input()).isEqualTo("/b");
        play.press(key(KeyCode.UP));
        assertThat(play.prompt.input()).isEqualTo("/a");
    }

    @Test
    void anEditStartsOverFromTheEditedInput() {
        OpenPlay play = OpenPlay.of("", List.of("/a", "/b"));

        play.press(key(KeyCode.UP));
        play.press(key(KeyCode.UP));
        play.type("x");
        assertThat(play.prompt.input()).isEqualTo("/bx");
        play.press(key(KeyCode.UP));
        assertThat(play.prompt.input()).isEqualTo("/a");
        play.press(key(KeyCode.DOWN));
        assertThat(play.prompt.input()).isEqualTo("/bx");
    }

    @Test
    void aStepToThePathShownBeforeTakesIt() {
        OpenPlay play = OpenPlay.of("/a", List.of("/a"));
        play.type("x");

        play.press(key(KeyCode.UP));

        assertThat(play.prompt.input()).isEqualTo("/a");
    }

    @Test
    void upWithoutRecentPathsKeepsTheInput() {
        OpenPlay play = OpenPlay.of("/x", List.of("/x"));

        play.press(key(KeyCode.UP));
        play.press(key(KeyCode.DOWN));

        assertThat(play.prompt.input()).isEqualTo("/x");
        assertThat(render(play, 80, 8)).doesNotContain("recent");
    }

    @Test
    void ctrlDCyclesTheDirectory() {
        OpenPlay play = OpenPlay.of("/x", List.of(), DirectoryImpl.MMAP, OpenMode.READER);
        assertThat(render(play, 80, 8)).contains("^D directory: MMap");

        play.press(ctrl('d'));
        assertThat(Objects.requireNonNull(play.prompt.view()).directory()).isEqualTo(DirectoryImpl.NIO);
        assertThat(render(play, 80, 8)).contains("^D directory: NIO");
        play.press(ctrl('d'));
        assertThat(Objects.requireNonNull(play.prompt.view()).directory()).isEqualTo(DirectoryImpl.FS);
        assertThat(render(play, 80, 8)).contains("^D directory: FS (auto)");
        assertThat(play.prompt.input()).isEqualTo("/x");
    }

    @Test
    void anOptionKeepsTheLineAsTyped() {
        OpenPlay play = OpenPlay.of("/x");
        play.type("yz");

        play.press(ctrl('n'));

        assertThat(play.prompt.input()).isEqualTo("/xyz");
    }

    @Test
    void theHintFitsWithTheRecentPaths() {
        OpenPlay play = OpenPlay.of("/x", List.of("/a"));

        assertThat(render(play, 60, 8)).contains("↑↓ recent   Esc cancel");
    }

    @Test
    void thePopupFitsAWordWrappedError() {
        OpenPlay play = OpenPlay.of("/x");
        play.press(key(KeyCode.ENTER));
        // Word wrapping leaves gaps at line ends, so this needs more lines than its width alone
        // suggests.
        play.failOpen(ErrorCode.NOT_AN_INDEX, "abcdefghij ".repeat(12) + "LAST");

        String screen = render(play, 40, 30);

        assertThat(screen).contains("│LAST", "│Enter open");
    }

    @Test
    void ctrlNSwitchesTheReaderOffAndOn() {
        OpenPlay play = OpenPlay.of("/data/idx");
        assertThat(Objects.requireNonNull(play.prompt.view()).mode()).isEqualTo(OpenMode.READER);
        assertThat(render(play, 70, 7)).contains("^N reader: on");

        play.press(ctrl('n'));
        assertThat(Objects.requireNonNull(play.prompt.view()).mode()).isEqualTo(OpenMode.DIRECTORY_ONLY);
        assertThat(render(play, 70, 7)).contains("^N reader: off");
        play.press(ctrl('n'));
        assertThat(Objects.requireNonNull(play.prompt.view()).mode()).isEqualTo(OpenMode.READER);
    }

    @Test
    void offersNoReaderOnlyWhenOpeningWithOne() {
        OpenPlay play = OpenPlay.of("/data/idx");
        play.press(key(KeyCode.ENTER));
        play.failOpen(ErrorCode.CORRUPT_INDEX, "Corrupt index");
        assertThat(play.prompt.error())
                .hasValue("Corrupt index (CORRUPT_INDEX -32003)\n^N and Enter open it without a reader.");

        play = OpenPlay.of("/data/idx", List.of(), DirectoryImpl.FS, OpenMode.DIRECTORY_ONLY);
        play.press(key(KeyCode.ENTER));
        play.failOpen(ErrorCode.CORRUPT_INDEX, "Not readable");
        assertThat(play.prompt.error()).hasValue("Not readable (CORRUPT_INDEX -32003)");
    }

    @Test
    void saysWhatToDoAboutAMissingCodecOnALineOfItsOwn() {
        OpenPlay play = OpenPlay.of("/data/idx");
        play.press(key(KeyCode.ENTER));

        play.failOpen(ErrorCode.MISSING_CODEC, "No codec Foo");

        assertThat(play.prompt.error())
                .hasValue("No codec Foo (MISSING_CODEC -32014)\n"
                        + "Add a jar that has it with X, or start leia with --jar; for an Elasticsearch or"
                        + " OpenSearch index, start leia with --server and its installation.\n"
                        + "^N and Enter open it without a reader.");
    }

    @Test
    void showsTheCursorUnlessOpening() {
        OpenPlay play = OpenPlay.of("/x");

        var buffer = TestScreens.buffer(
                frame -> {
                    play.prompt.render(frame, frame.area());
                    assertThat(frame.cursorPosition()).isPresent();
                },
                40,
                8);
        assertThat(TestScreens.text(buffer)).contains("/x");

        play.press(key(KeyCode.ENTER));
        TestScreens.buffer(
                frame -> {
                    play.prompt.render(frame, frame.area());
                    assertThat(frame.cursorPosition()).isEmpty();
                },
                40,
                8);
        assertThat(render(play, 40, 8)).contains("Opening…");
        assertThat(play.press(key('a'))).isEqualTo(new PathPrompt.Input.Consumed());
    }

    @Test
    void theCommandLinesPathShowsBeingOpenedBeforeTheFirstView() {
        PathPrompt prompt = new PathPrompt(Words.english(), null, "/cli/index", true);

        assertThat(prompt.busy()).isTrue();
        assertThat(render(prompt, 60, 8)).contains("/cli/index", "Opening…");
        assertThat(render(new PathPrompt(Words.english(), null), 60, 8)).doesNotContain("Opening…");
    }
}
