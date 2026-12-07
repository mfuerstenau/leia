package io.github.mfuerstenau.leia.tui.analysis;

import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.protocol.analysis.AutoStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.FieldStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.StartAutoStopWordsParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisStopWords;
import io.github.mfuerstenau.leia.tui.TestScreens;
import io.github.mfuerstenau.leia.tui.text.Words;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/** The auto stop words popup (ADR 0039). */
class AutoStopWordsFormTest {

    private static String render(AutoStopWordsForm form) {
        return TestScreens.render(frame -> form.render(frame, frame.area()), 100, 30);
    }

    /** No search yet, and no words. */
    private static final AnalysisStopWords NONE = new AnalysisStopWords(false, 0, Optional.empty(), Optional.empty());

    /** A popup for the fields {@code body} and {@code title}, with the search as {@code search}. */
    private static AutoStopWordsForm form(AnalysisStopWords search) {
        return new AutoStopWordsForm(Words.english(), List.of("body", "title"), search, null);
    }

    @Test
    void picksTheThresholdAndTheFields() {
        var form = form(NONE);
        assertThat(render(form)).contains("% of the documents", "More than (%)", "40", "every indexed field");

        // The value: digits replace it once it would go over 100.
        form.handleKey(key(KeyCode.DOWN));
        form.handleKey(key(KeyCode.BACKSPACE));
        form.handleKey(key(KeyCode.BACKSPACE));
        form.handleKey(key('2'));
        form.handleKey(key('5'));
        // The second field.
        form.handleKey(key(KeyCode.DOWN));
        form.handleKey(key(KeyCode.DOWN));
        form.handleKey(key(' '));
        assertThat(form.params())
                .isEqualTo(
                        new StartAutoStopWordsParams(List.of("title"), OptionalInt.empty(), OptionalDouble.of(0.25)));

        // A document frequency instead.
        form.handleKey(key(KeyCode.HOME));
        form.handleKey(key(' '));
        form.handleKey(key(KeyCode.DOWN));
        form.handleKey(key('7'));
        assertThat(form.params())
                .isEqualTo(new StartAutoStopWordsParams(List.of("title"), OptionalInt.of(17), OptionalDouble.empty()));
        form.handleKey(key('a'));
        assertThat(form.params().fields()).containsExactly("body", "title");
        form.handleKey(key('n'));
        assertThat(form.params().fields()).isEmpty();
    }

    @Test
    void showsAndListsTheWordsFoundAndDropsThem() {
        var form = form(NONE);
        var start = form.handleKey(key(KeyCode.ENTER));
        assertThat(start).isInstanceOf(AutoStopWordsForm.Event.Start.class);
        form.show(new AnalysisStopWords(true, 0, Optional.empty(), Optional.empty()));
        // Enter does nothing more while it runs, and Esc stops it.
        assertThat(form.handleKey(key(KeyCode.ENTER))).isEqualTo(new AutoStopWordsForm.Event.None());
        assertThat(form.handleKey(key(KeyCode.ESCAPE))).isEqualTo(new AutoStopWordsForm.Event.Stop());
        form.show(new AnalysisStopWords(true, 5000, Optional.empty(), Optional.empty()));
        assertThat(render(form)).contains("5,000 terms scanned");
        var found = new AutoStopWords(2, List.of(new FieldStopWords("body", List.of("a", "the"))));
        form.show(new AnalysisStopWords(false, 10, Optional.of(found), Optional.empty()));
        assertThat(render(form)).contains("2 words", "more than 2 documents");

        form.handleKey(key(KeyCode.END));
        form.handleKey(key(KeyCode.UP));
        form.handleKey(key('v'));
        assertThat(render(form)).contains("a, the");

        assertThat(form.handleKey(key('d'))).isEqualTo(new AutoStopWordsForm.Event.Clear());
        form.show(NONE);
        assertThat(render(form)).doesNotContain("2 words");
        assertThat(form.handleKey(key('d'))).as("none to drop").isEqualTo(new AutoStopWordsForm.Event.None());
        assertThat(form.handleKey(key(KeyCode.ESCAPE))).isEqualTo(new AutoStopWordsForm.Event.Close());
    }

    @Test
    void choosesTheFieldsOfTheWordsFoundBefore() {
        var found = new AutoStopWords(2, List.of(new FieldStopWords("title", List.of())));
        var form = form(new AnalysisStopWords(false, 1, Optional.of(found), Optional.empty()));

        assertThat(form.params().fields()).containsExactly("title");
    }

    @Test
    void anIndexThatCantSaysWhyAndStartsNothing() {
        var form = new AutoStopWordsForm(
                Words.english(), List.of(), NONE, "Auto stop words: needs an index opened with a reader");

        assertThat(form.handleKey(key(KeyCode.ENTER))).isEqualTo(new AutoStopWordsForm.Event.None());
        assertThat(render(form)).contains("Auto stop words: needs an index opened with a reader");
    }
}
