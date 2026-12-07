package io.github.mfuerstenau.leia.tui.widgets;

import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.style.Modifier;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import java.util.List;
import org.junit.jupiter.api.Test;

class KeyLegendTest {

    private static List<String> lines(String keys, int width) {
        return KeyLegend.lines(Words.english(), keys, width).stream()
                .map(Line::rawContent)
                .toList();
    }

    @Test
    void aLegendThatFitsStaysOnOneLine() {
        assertThat(lines(" q quit   o open   X jars", 40)).containsExactly(" q quit   o open   X jars");
        assertThat(lines(" q quit   o open   X jars", 25)).containsExactly(" q quit   o open   X jars");
    }

    @Test
    void breaksBetweenEntriesOnly() {
        assertThat(lines(" q quit   o open   X jars", 24)).containsExactly(" q quit   o open", " X jars");
        assertThat(lines(" q quit   ⏎ expand / points / open doc   ↑↓", 20))
                .containsExactly(" q quit", " ⏎ expand / points / open doc", " ↑↓");
    }

    @Test
    void everyLineStartsWithASpace() {
        assertThat(lines("/ query   m mode   t count", 12)).containsExactly(" / query", " m mode", " t count");
    }

    @Test
    void anEmptyLegendIsOneEmptyLine() {
        assertThat(lines("", 10)).containsExactly("");
        assertThat(lines(" ", 10)).containsExactly("");
    }

    @Test
    void theClearKeyIsKeptOnlyWhereItAddsNoLine() {
        String keys = " ⏎ search   Esc done   Ctrl+U clear";

        assertThat(KeyLegend.fitted(Words.english(), keys, 40)).isEqualTo(keys);
        assertThat(lines(keys, 40)).containsExactly(keys);

        // At 30 columns it would start a second line, so it goes.
        assertThat(KeyLegend.fitted(Words.english(), keys, 30)).isEqualTo(" ⏎ search   Esc done");
        assertThat(lines(keys, 30)).containsExactly(" ⏎ search   Esc done");

        // Without it, or not last, a legend stays as it is.
        assertThat(KeyLegend.fitted(Words.english(), " ⏎ search   Esc done", 5)).isEqualTo(" ⏎ search   Esc done");
        assertThat(KeyLegend.fitted(Words.english(), " Ctrl+U clear   Esc done", 5))
                .isEqualTo(" Ctrl+U clear   Esc done");
    }

    @Test
    void theClearKeyStaysWhenTheLegendWrapsAnyway() {
        // Two lines with it, two without: it shares the last line.
        assertThat(lines(" q quit   o open   X jars   Ctrl+U clear", 24))
                .containsExactly(" q quit   o open", " X jars   Ctrl+U clear");
    }

    @Test
    void aPopupHintTakesTheClearKeyOnlyIfItFits() {
        assertThat(KeyLegend.withClear(Words.english(), "Enter open   Esc cancel", 40))
                .isEqualTo("Enter open   Esc cancel   Ctrl+U clear");
        assertThat(KeyLegend.withClear(Words.english(), "Enter open   Esc cancel", 38))
                .isEqualTo("Enter open   Esc cancel   Ctrl+U clear");
        assertThat(KeyLegend.withClear(Words.english(), "Enter open   Esc cancel", 37))
                .isEqualTo("Enter open   Esc cancel");
    }

    private static final Keys KEYS = Keys.builder(Words.english())
            .key(Keys.Group.MOVE, "←→", "tui-key-doc")
            .key(Keys.Group.MOVE, "i", "tui-key-go-to-doc")
            .more(Keys.Group.MOVE, "P", "tui-key-pin-segment")
            .key(Keys.Group.SORT, "s/S", "tui-key-sort")
            .key(Keys.Group.APP, "?", "tui-key-keys")
            .build();

    private static List<String> lines(Keys keys, int width) {
        return KeyLegend.lines(keys, width).stream().map(Line::rawContent).toList();
    }

    @Test
    void groupsAreSeparatedByABarAndOnlyTheFooterKeysShow() {
        assertThat(lines(KEYS, 80)).containsExactly(" ←→ doc   i go to doc  │  s/S sort  │  ? keys");
        assertThat(KEYS.text()).isEqualTo(" ←→ doc   i go to doc  │  s/S sort  │  ? keys");
    }

    @Test
    void theKeysAreBoldAndTheBarIsMuted() {
        Line line = KeyLegend.lines(KEYS, 80).getFirst();
        Span key = line.spans().stream()
                .filter(span -> span.content().equals("s/S"))
                .findFirst()
                .orElseThrow();
        assertThat(key.style().addModifiers()).contains(Modifier.BOLD);
        Span bar = line.spans().stream()
                .filter(span -> span.content().equals("│"))
                .findFirst()
                .orElseThrow();
        assertThat(bar.style()).isEqualTo(Palette.current().muted());
        assertThat(line.spans().stream().filter(span -> span.content().equals(" doc")))
                .allSatisfy(span -> assertThat(span.style().addModifiers()).doesNotContain(Modifier.BOLD));
    }

    @Test
    void aLineThatBreaksAtAGroupStartsWithoutTheBar() {
        assertThat(lines(KEYS, 25)).containsExactly(" ←→ doc   i go to doc", " s/S sort  │  ? keys");
        assertThat(lines(KEYS, 12)).containsExactly(" ←→ doc", " i go to doc", " s/S sort", " ? keys");
    }

    @Test
    void aPopupsLegendWrapsBetweenEntriesAndStartsWithTheFirst() {
        String keys = KeyLegend.joined("Enter open", "Tab complete", "Esc cancel");

        assertThat(KeyLegend.wrapped(keys, 80)).containsExactly("Enter open   Tab complete   Esc cancel");
        assertThat(KeyLegend.wrapped(keys, 25)).containsExactly("Enter open   Tab complete", "Esc cancel");
        assertThat(KeyLegend.wrapped(keys, 8)).containsExactly("Enter open", "Tab complete", "Esc cancel");
        assertThat(KeyLegend.wrapped("", 8)).containsExactly("");
    }

    @Test
    void noKeysAreOneEmptyLine() {
        assertThat(lines(Keys.NONE, 10)).containsExactly("");
    }
}
