package io.github.mfuerstenau.leia.tui.app;

import dev.tamboui.layout.Rect;
import dev.tamboui.terminal.Frame;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import dev.tamboui.text.Text;
import dev.tamboui.widgets.paragraph.Paragraph;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import java.util.ArrayList;
import java.util.List;

/**
 * The question on the first start, whether leia looks for a newer release at each start (ADR 0171):
 * {@code y} and {@code n} save the answer, Esc asks again next time.
 */
final class UpdateQuestion {

    /** The widest the window gets, borders included. */
    private static final int MAX_WIDTH = 60;

    private final Words words;

    UpdateQuestion(Words words) {
        this.words = words;
    }

    List<Line> lines() {
        List<Line> lines = new ArrayList<>();
        lines.add(Line.from(words.t("tui-update-question")));
        lines.add(Line.empty());
        lines.add(key("y", words.t("tui-update-yes")));
        lines.add(key("n", words.t("tui-update-no")));
        lines.add(key("Esc", words.t("tui-update-later"))); // not words: the key's name
        return lines;
    }

    private static Line key(String key, String does) {
        return Line.from(Span.styled(key, Palette.current().label()), Span.raw("  " + does));
    }

    /** Draws the question in the middle of {@code area}, a column of room inside its borders. */
    void render(Frame frame, Rect area) {
        int width = Math.min(MAX_WIDTH, area.width());
        if (width <= 4) {
            return;
        }
        List<Line> wrapped = Panels.wrap(lines(), width - 4);
        int height = Math.min(wrapped.size() + 2, area.height());
        if (height <= 2) {
            return;
        }
        Rect window = Panels.centered(area, width, height);
        Panels.clear(frame, window);
        frame.renderWidget(Panels.box(" " + words.t("tui-update-title") + " "), window);
        Rect inner = new Rect(window.x() + 2, window.y() + 1, width - 4, height - 2);
        frame.renderWidget(Paragraph.from(Text.from(wrapped)), inner);
    }
}
