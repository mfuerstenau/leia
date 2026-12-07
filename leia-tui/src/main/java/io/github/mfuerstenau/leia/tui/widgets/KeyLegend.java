package io.github.mfuerstenau.leia.tui.widgets;

import dev.tamboui.style.Style;
import dev.tamboui.text.CharWidth;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The key legend of the footer, wrapped to the terminal's width. A screen's legend is its {@link
 * Keys}, grouped (ADR 0120); a prompt's or a window's is a list of entries such as {@code q quit},
 * joined by three spaces. Either breaks between entries only, never inside one.
 */
public final class KeyLegend {

    private static final String GAP = "   ";
    private static final Pattern GAPS = Pattern.compile(" {3}");

    /** The entry of a text input's legend that says how to empty it; always the last one. */
    public static String clear(Words words) {
        return entry(words, "Ctrl+U", "tui-key-clear");
    }

    /** A legend's entry: its keys in the language's names, then what they do, {@code tui-key-<id>}. */
    public static String entry(Words words, String keys, String does) {
        return words.keys(keys) + " " + words.t(does);
    }

    /** A prompt's legend: {@code entries} joined by three spaces, after a space. */
    public static String legend(String... entries) {
        return " " + String.join(GAP, entries);
    }

    /** A one-line hint: {@code entries} joined by three spaces. */
    public static String joined(String... entries) {
        return String.join(GAP, entries);
    }

    private KeyLegend() {}

    /**
     * {@code keys} without a last entry {@link #clear} that would need one more line of {@code
     * width} columns than the rest does; otherwise {@code keys} itself.
     */
    public static String fitted(Words words, String keys, int width) {
        String clear = clear(words);
        String stripped = keys.stripTrailing();
        if (!stripped.endsWith(GAP + clear)) {
            return keys;
        }
        String without = stripped.substring(0, stripped.length() - GAP.length() - clear.length());
        return layout(keys, width).size() > layout(without, width).size() ? without : keys;
    }

    /**
     * A popup's one-line {@code hint} with {@link #clear} after it, if the result still fits {@code
     * width} columns; else {@code hint}.
     */
    public static String withClear(Words words, String hint, int width) {
        String with = hint + GAP + clear(words);
        return CharWidth.of(with) <= width ? with : hint;
    }

    /**
     * {@code keys} on as many lines of {@code width} columns as it needs, each line starting with a
     * space. An entry wider than a line gets a line of its own, cut by the terminal.
     */
    public static List<Line> lines(Words words, String keys, int width) {
        return layout(fitted(words, keys, width), width);
    }

    private static List<Line> layout(String keys, int width) {
        return layout(keys, width, " ").stream().map(Line::from).toList();
    }

    /**
     * {@code keys} wrapped between entries into lines of {@code width} columns at most, as a popup's
     * legend needs them: unlike the footer's lines, they start with the first entry. An entry wider
     * than a line gets one of its own.
     */
    public static List<String> wrapped(String keys, int width) {
        return layout(keys, width, "");
    }

    private static List<String> layout(String keys, int width, String lead) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        int lineWidth = 0;
        for (String entry : GAPS.split(keys.strip(), -1)) {
            String key = entry.strip();
            if (key.isEmpty()) {
                continue;
            }
            int keyWidth = CharWidth.of(key);
            if (!line.isEmpty() && lineWidth + GAP.length() + keyWidth > width) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (line.isEmpty()) {
                line.append(lead).append(key);
                lineWidth = lead.length() + keyWidth;
            } else {
                line.append(GAP).append(key);
                lineWidth += GAP.length() + keyWidth;
            }
        }
        lines.add(line.toString());
        return lines;
    }

    /**
     * The footer entries of {@code keys} as {@link #lines(Words, String, int)} wraps a legend: each key in
     * bold, which reads under every theme, and a muted {@code │} between two groups. A line that
     * breaks at a group starts with it, without the bar.
     */
    public static List<Line> lines(Keys keys, int width) {
        List<Line> lines = new ArrayList<>();
        List<Span> line = new ArrayList<>();
        int lineWidth = 0;
        Style bold = Palette.current().label();
        for (Keys.Section section : keys.footer()) {
            boolean first = true;
            for (Keys.Key key : section.keys()) {
                String gap = first ? Keys.GROUP_GAP : Keys.GAP;
                int keyWidth = CharWidth.of(key.text());
                if (!line.isEmpty() && lineWidth + CharWidth.of(gap) + keyWidth > width) {
                    lines.add(Line.from(line));
                    line = new ArrayList<>();
                }
                if (line.isEmpty()) {
                    line.add(Span.raw(" "));
                    lineWidth = 1;
                } else if (first) {
                    line.add(Span.raw("  "));
                    line.add(Span.styled("│", Palette.current().muted()));
                    line.add(Span.raw("  "));
                    lineWidth += CharWidth.of(gap);
                } else {
                    line.add(Span.raw(gap));
                    lineWidth += gap.length();
                }
                line.add(Span.styled(key.key(), bold));
                line.add(Span.raw(" " + key.does()));
                lineWidth += keyWidth;
                first = false;
            }
        }
        lines.add(line.isEmpty() ? Line.from("") : Line.from(line));
        return lines;
    }
}
