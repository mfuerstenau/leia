package io.github.mfuerstenau.leia.tui;

import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.terminal.Frame;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LocaleLoader;
import io.github.mfuerstenau.leia.i18n.Locales;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.widgets.KeyLegend;
import io.github.mfuerstenau.leia.tui.widgets.Keys;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * The scenes of one language that a fit test checks at 80 by 24, with what each cuts (ADR 0155, the
 * TUI's fit in every language). A screen draws into the body, which the tab line above it and about
 * three lines of footer below leave of the 24 rows; the legend of the footer wraps into at most a
 * third of the 24 rows.
 */
public final class FitScenes {

    /** The terminal's width. */
    public static final int WIDTH = 80;

    /** The terminal's height. */
    public static final int HEIGHT = 24;

    /** What a screen is drawn into: the terminal without its tab line and three lines of footer. */
    public static final int BODY = HEIGHT - 1 - 3;

    /** What the footer takes at most. */
    public static final int FOOTER_CAP = HEIGHT / 3;

    private static final Locales LOCALES = LocaleLoader.bundled();

    private final Lang lang;
    private final String[] data;
    private final List<String> failures = new ArrayList<>();
    private @Nullable String base;

    /** The scenes of {@code lang}, whose data holds the words of {@code data}. */
    public FitScenes(Lang lang, String... data) {
        this.lang = lang;
        this.data = data;
    }

    /** The words of {@code lang}, for the screens a test makes. */
    public static Words words(Lang lang) {
        return Words.of(LOCALES.tr(lang));
    }

    /** The words of this language. */
    public Words words() {
        return words(lang);
    }

    /** The language of the scenes. */
    public Lang lang() {
        return lang;
    }

    /** Draws a screen, window or popup with {@code draw} into the body, and checks it. */
    public void body(String scene, Consumer<Frame> draw) {
        base = TestScreens.render(draw, WIDTH, BODY);
        screen(scene, base);
    }

    /**
     * Draws a popup over the screen that {@link #body} drew last, and checks it: what the popup
     * covers of that screen is no cut.
     */
    public void popup(String scene, Consumer<Frame> draw) {
        String text = TestScreens.render(draw, WIDTH, BODY);
        for (Fit.Cut cut : Fit.cuts(text, base, lang, data)) {
            failures.add(scene + ": " + cut);
        }
    }

    /** Checks a whole terminal's text, {@code WIDTH} by {@code HEIGHT}. */
    public void screen(String scene, String text) {
        for (Fit.Cut cut : Fit.cuts(text, lang, data)) {
            failures.add(scene + ": " + cut);
        }
    }

    /** Checks the footer that {@code keys} makes. */
    public void footer(String scene, Keys keys) {
        int lines = Fit.footerLines(keys, WIDTH);
        if (lines > FOOTER_CAP) {
            failures.add(scene + ": the footer needs " + lines + " lines of " + FOOTER_CAP);
        }
        int widest = Fit.widestFooterEntry(keys);
        if (widest > WIDTH) {
            failures.add(scene + ": a footer entry is " + widest + " columns wide");
        }
    }

    /** Checks the legend of a prompt or form, a string of entries, as the footer wraps it. */
    public void legend(String scene, String keys) {
        List<dev.tamboui.text.Line> lines = KeyLegend.lines(words(), keys, WIDTH);
        if (lines.size() > FOOTER_CAP) {
            failures.add(scene + ": the legend needs " + lines.size() + " lines of " + FOOTER_CAP);
        }
        for (dev.tamboui.text.Line line : lines) {
            if (line.width() > WIDTH) {
                failures.add(scene + ": a legend entry is " + line.width() + " columns wide");
            }
        }
    }

    /** Fails with every cut the scenes found. */
    public void assertFit() {
        assertThat(failures)
                .as("what %s cuts at %dx%d", lang.code(), WIDTH, HEIGHT)
                .isEmpty();
    }
}
