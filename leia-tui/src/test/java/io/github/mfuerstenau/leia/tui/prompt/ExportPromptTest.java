package io.github.mfuerstenau.leia.tui.prompt;

import static io.github.mfuerstenau.leia.tui.TestScreens.ctrl;
import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.app.export.ExportWindowState;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.terms.StartExportTermsParams;
import io.github.mfuerstenau.leia.protocol.terms.TermDelimiter;
import io.github.mfuerstenau.leia.protocol.terms.TermExportFormat;
import io.github.mfuerstenau.leia.tui.TestScreens;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The export prompts over their session (ADR 0149): what they draw, and the operations their keys
 * ask for, which the session checks and performs.
 */
class ExportPromptTest {

    @TempDir
    Path dir;

    private static void clear(ExportPlay play) {
        play.press(ctrl('u'));
    }

    private static String render(ExportPrompt prompt) {
        return TestScreens.render(frame -> prompt.render(frame, frame.area()), 100, 10);
    }

    @Test
    void exportsADocumentToAFileOrTheClipboard() {
        ExportPlay play = ExportPlay.document(7, List.of(), true, null, dir);
        assertThat(play.prompt.input()).isEqualTo("doc-7.json");
        assertThat(render(play.prompt)).contains("Export document 7 as JSON").contains("Tab terms and points: on");

        play.press(key(KeyCode.TAB));
        assertThat(render(play.prompt)).contains("Tab terms and points: off");

        assertThat(play.press(ctrl('y'))).isEqualTo(new ExportPrompt.Op.Copy());
        assertThat(play.server.last(Methods.GET_DOCUMENT).params()).isEqualTo(new GetDocumentParams(7));
        assertThat(play.prompt.busy()).isTrue();
        assertThat(render(play.prompt)).contains("Exporting…");
    }

    @Test
    void writesADocumentToTheFileTyped() {
        ExportPlay play = ExportPlay.document(7, List.of(), true, null, dir);

        assertThat(play.press(key(KeyCode.ENTER))).isEqualTo(new ExportPrompt.Op.Write("doc-7.json"));
        assertThat(play.prompt.view().state()).isEqualTo(ExportWindowState.STARTING);
    }

    @Test
    void anIndexThatCantRebuildExportsWithoutTermsAndPoints() {
        ExportPlay play = ExportPlay.document(7, List.of(), false, null, dir);
        assertThat(render(play.prompt)).contains("Terms and points: off").doesNotContain("Tab terms");

        assertThat(play.press(key(KeyCode.TAB))).isEqualTo(new ExportPrompt.Input.Consumed());
        assertThat(play.prompt.view().indexedTerms()).isFalse();
    }

    @Test
    void showsWhyAFileCannotBeWritten() {
        ExportPlay play = ExportPlay.document(1, List.of(), true, null, dir);
        clear(play);
        play.type("out/d.json");

        play.press(key(KeyCode.ENTER));

        assertThat(play.prompt.error()).contains("No such directory: " + dir.resolve("out"));
        assertThat(render(play.prompt)).contains("No such directory");
        // Another file hides it.
        play.type("x");
        assertThat(play.prompt.error()).isNull();
    }

    @Test
    void asksBeforeOverwritingAFile() throws IOException {
        Files.writeString(dir.resolve("d.json"), "old");
        ExportPlay play = ExportPlay.document(1, List.of(), true, null, dir);
        clear(play);
        play.type("d.json");

        play.press(key(KeyCode.ENTER));
        String path = dir.resolve("d.json").toString();
        assertThat(play.prompt.error()).isEqualTo("File exists: " + path + ". ⏎ again overwrites it.");
        assertThat(play.prompt.view().state()).isEqualTo(ExportWindowState.FORM);

        play.press(key(KeyCode.ENTER));
        assertThat(play.prompt.view().state()).isEqualTo(ExportWindowState.STARTING);
    }

    @Test
    void doesNotWriteADocumentIntoAnIndexDirectory() {
        ExportPlay play = ExportPlay.document(1, List.of(dir.toString()), true, null, dir);

        play.press(key(KeyCode.ENTER));

        assertThat(play.prompt.error())
                .contains("Not writing into the index directory " + dir + ": leia never changes an index");
        assertThat(render(play.prompt)).contains("Not writing into the index directory");
    }

    @Test
    void ignoresKeysWhileBusy() {
        ExportPlay play = ExportPlay.terms("body", null, dir);
        play.press(key(KeyCode.ENTER));

        assertThat(play.press(key(KeyCode.ESCAPE))).isEqualTo(new ExportPrompt.Input.Consumed());
        assertThat(render(play.prompt)).contains("Exporting…");
    }

    @Test
    void escClosesThePrompt() {
        ExportPlay play = ExportPlay.terms("body", null, dir);

        assertThat(play.press(key(KeyCode.ESCAPE))).isEqualTo(new ExportPrompt.Input.Close());
    }

    @Test
    void resolvesTheTermsPathAndCyclesTheDelimiter() throws IOException {
        Path home = Files.createDirectories(dir.resolve("home"));
        ExportPlay play = ExportPlay.terms("body", home, dir);
        assertThat(play.prompt.input()).startsWith("terms_body_");
        assertThat(render(play.prompt)).contains("Export the terms of body", "Tab delimiter: tab");
        clear(play);
        play.type("~/t.txt");

        assertThat(play.press(key(KeyCode.TAB)))
                .isEqualTo(new ExportPrompt.Op.Options(TermDelimiter.COMMA, null, null));
        assertThat(render(play.prompt)).contains("Tab delimiter: comma");
        assertThat(play.prompt.input()).as("the line stays as typed").isEqualTo("~/t.txt");
        play.press(key(KeyCode.TAB));
        assertThat(render(play.prompt)).contains("Tab delimiter: space");

        play.press(key(KeyCode.ENTER));
        assertThat(play.server.last(Methods.START_EXPORT_TERMS).params())
                .isEqualTo(new StartExportTermsParams(
                        "body",
                        home.resolve("t.txt").toString(),
                        Optional.of(TermDelimiter.SPACE),
                        Optional.of(false),
                        Optional.of(TermExportFormat.LUKE)));
    }

    @Test
    void ctrlFTogglesTheTermsFormat() {
        ExportPlay play = ExportPlay.terms("body", null, dir);
        assertThat(render(play.prompt)).contains("Ctrl+F format: Luke");

        assertThat(play.press(ctrl('f'))).isEqualTo(new ExportPrompt.Op.Options(null, TermExportFormat.FULL, null));
        assertThat(render(play.prompt)).contains("Ctrl+F format: full");

        play.press(ctrl('f'));
        assertThat(render(play.prompt)).contains("Ctrl+F format: Luke");
    }

    @Test
    void theTermsPromptHasNoCopy() {
        ExportPlay play = ExportPlay.terms("body", null, null);

        assertThat(play.press(ctrl('y'))).isEqualTo(new ExportPrompt.Input.Consumed());
        assertThat(render(play.prompt)).contains("Enter export   Tab delimiter   Ctrl+F format   Esc cancel");
    }

    @Test
    void thePromptHidesOnceTheExportRuns() {
        ExportPlay play = ExportPlay.terms("body", null, dir);
        play.press(key(KeyCode.ENTER));
        assertThat(play.prompt.prompting()).isTrue();

        play.server.last(Methods.START_EXPORT_TERMS).complete(new JobStarted(9));
        play.refresh();

        assertThat(play.prompt.prompting()).isFalse();
        assertThat(play.prompt.view().progressText().map(Message::fallback)).hasValue("Exporting body: 0 terms");
    }
}
