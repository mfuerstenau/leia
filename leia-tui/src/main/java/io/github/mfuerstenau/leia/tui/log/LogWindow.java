package io.github.mfuerstenau.leia.tui.log;

import dev.tamboui.layout.Constraint;
import dev.tamboui.layout.Layout;
import dev.tamboui.layout.Rect;
import dev.tamboui.style.Style;
import dev.tamboui.terminal.Frame;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import dev.tamboui.text.Text;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.widgets.block.Block;
import dev.tamboui.widgets.paragraph.Paragraph;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.log.LogCopy;
import io.github.mfuerstenau.leia.protocol.app.log.LogLevel;
import io.github.mfuerstenau.leia.protocol.app.log.LogLine;
import io.github.mfuerstenau.leia.protocol.app.log.LogView;
import io.github.mfuerstenau.leia.tui.Osc52;
import io.github.mfuerstenau.leia.tui.text.Structures;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.KeyLegend;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The log window (ADR 0087), opened with {@code L} on any screen: it draws the {@link LogView} of its
 * session (ADR 0151), the records from a level on, newest at the bottom, which it follows as they
 * come. {@code -} and {@code +} choose the level, which leia logs at from then on. It keeps the scroll,
 * the column and the drawing; the session moves the window of lines it carries to the scroll.
 */
public final class LogWindow {

    /** The words of the app, in its language. */
    private final Words words;

    public LogWindow(Words words) {
        this.words = words;
    }

    /** How many lines the view carries on either side of its anchor: more than a screen shows. */
    public static final int WINDOW = 200;

    /** How far ← and → scroll sideways. */
    private static final int COLUMN_STEP = 20;

    /** The levels, least verbose first, which {@code -} and {@code +} step through. */
    private static final List<LogLevel> LEVELS = List.of(LogLevel.values());

    /** What a key asks of the app. */
    public sealed interface Input {

        /** The window took the key; nothing for the app to do. */
        record Consumed() implements Input {}

        /** Close the window, which closes its session. */
        record Close() implements Input {}
    }

    /** An operation of the session. */
    public sealed interface Op extends Input {

        /** Show the records from {@code level} on. */
        record SetLevel(LogLevel level) implements Op {}

        /** Move the window of lines to the top line {@code top}, or to the end, which it then follows. */
        record Scroll(int top, boolean follow) implements Op {}

        /** The records shown, for the clipboard. */
        record Copy() implements Op {}
    }

    /** The view shown; null before the session's first. */
    private @Nullable LogView view;

    /** The first line shown, unless the window follows the end. */
    private int scroll;

    /**
     * Whether the window shows the last line as records arrive: the window's own, since a frame drawn
     * before a scroll's answer has come must not take the old view's word for it.
     */
    private boolean follow = true;

    /** The first column shown, for lines wider than the window. */
    private int column;

    /** How many lines the last frame showed, for paging and following. */
    private int rows = 1;

    /** What the last copy did, until the next key. */
    private @Nullable String message;

    /** The session's id; 0 before its first view. */
    public long session() {
        return view == null ? 0 : view.session();
    }

    /** The view shown; null before the session's first. */
    public @Nullable LogView view() {
        return view;
    }

    /** Shows {@code next}, unless a newer view of the same session is shown, and says what a copy in it holds. */
    public void show(LogView next) {
        LogView before = view;
        if (before != null && before.session() == next.session() && before.version() >= next.version()) {
            return;
        }
        view = next;
        next.copy().ifPresent(copy -> message = copied(words, copy));
    }

    private static String copied(Words words, LogCopy copy) {
        if (copy.records() == 0) {
            return words.t("tui-log-nothing-to-copy");
        }
        int length = TextFormat.utf8Length(copy.text());
        return words.t(
                "tui-log-copied",
                Arg.number("records", copy.records()),
                Arg.size("size", length),
                Arg.text("large", length > Osc52.LARGE_COPY ? "yes" : "no")); // not words: variants
    }

    public Input handleKey(KeyEvent key) {
        message = null;
        LogView shown = view;
        switch (key.code()) {
            case ESCAPE -> {
                return new Input.Close();
            }
            case RIGHT -> column += COLUMN_STEP;
            case LEFT -> column = Math.max(column - COLUMN_STEP, 0);
            case DOWN, UP, PAGE_DOWN, PAGE_UP, HOME, END -> {
                return shown == null ? new Input.Consumed() : scroll(key, shown);
            }
            case CHAR -> {
                if (shown == null) {
                    return new Input.Consumed();
                }
                switch (key.codePoint()) {
                    case 'j', 'k', 'g', 'G' -> {
                        return scroll(key, shown);
                    }
                    case '-' -> {
                        return level(shown, 1);
                    }
                    case '+', '=' -> {
                        return level(shown, -1);
                    }
                    case 'y' -> {
                        if (shown.lineCount() == 0) {
                            message = words.t("tui-log-nothing-to-copy");
                            return new Input.Consumed();
                        }
                        return new Op.Copy();
                    }
                    default -> {}
                }
            }
            default -> {}
        }
        return new Input.Consumed();
    }

    /** One level more verbose for {@code by} 1, one less for -1, within the levels. */
    private static Input level(LogView shown, int by) {
        int at = LEVELS.indexOf(shown.level());
        LogLevel next = LEVELS.get(Math.clamp((long) at + by, 0, LEVELS.size() - 1));
        return next == shown.level() ? new Input.Consumed() : new Op.SetLevel(next);
    }

    /** Scrolls up and down through the session, which moves the window of lines; at the end, it follows it. */
    private Input scroll(KeyEvent key, LogView shown) {
        int last = lastScroll(shown);
        int from = follow ? last : Math.min(scroll, last);
        int to = switch (key.code()) {
            case DOWN -> from + 1;
            case UP -> from - 1;
            case PAGE_DOWN -> from + rows;
            case PAGE_UP -> from - rows;
            case HOME -> 0;
            case END -> last;
            case CHAR ->
                switch (key.codePoint()) {
                    case 'j' -> from + 1;
                    case 'k' -> from - 1;
                    case 'g' -> 0;
                    case 'G' -> last;
                    default -> from;
                };
            default -> from;
        };
        scroll = Math.clamp(to, 0, last);
        boolean following = scroll >= last;
        if (scroll == from && following == follow) {
            return new Input.Consumed();
        }
        follow = following;
        return new Op.Scroll(scroll, following);
    }

    /** The scroll that shows the last line at the bottom. */
    private int lastScroll(LogView shown) {
        return Math.max(shown.lineCount() - rows, 0);
    }

    /** SEVERE in red, WARNING in yellow, and FINE and below dim. */
    static Style style(LogLevel level) {
        return switch (level) {
            case SEVERE -> Palette.current().error();
            case WARNING -> Palette.current().warning();
            case INFO, CONFIG -> Style.EMPTY;
            case FINE, FINER, FINEST -> Palette.current().muted();
        };
    }

    /** The window's title, for the lines that the last frame showed. */
    static String title(Words words, LogView shown, int scroll, int rows) {
        return " "
                + words.t(
                        "tui-log-title-level",
                        Arg.key("level", levelKey(shown.level())),
                        Arg.number("lines", shown.lineCount()),
                        Arg.number("from", scroll + 1L),
                        Arg.number("to", Math.min(scroll + rows, shown.lineCount())),
                        Arg.number("dropped", shown.dropped()),
                        Arg.text("logging", shown.logged() != shown.level() ? "yes" : "no"), // not words: variants
                        Arg.key("logged", levelKey(shown.logged())))
                + " ";
    }

    /** The level's {@code common-log-level-*} key. */
    private static String levelKey(LogLevel level) {
        return "common-log-level-" + Structures.name(level);
    }

    /** The keys of the footer. */
    private String keys() {
        return KeyLegend.legend(
                KeyLegend.entry(words, "↑↓←→", "tui-key-scroll"),
                KeyLegend.entry(words, "g/G", "tui-key-start-end"),
                KeyLegend.entry(words, "-/+", "tui-key-level"),
                KeyLegend.entry(words, "y", "tui-key-copy"),
                KeyLegend.entry(words, "Esc", "tui-key-close"));
    }

    /** Draws the window over most of {@code area}. */
    public void render(Frame frame, Rect area) {
        int width = Math.max(area.width() - 4, 0);
        int height = Math.max(area.height() - 2, 0);
        Rect window = Panels.centered(area, width, height);
        Panels.clear(frame, window);
        Block probe = Panels.box().build();
        Rect inner = probe.inner(window);
        if (inner.width() <= 0 || inner.height() <= 0) {
            frame.renderWidget(probe, window);
            return;
        }
        List<Line> footer = new ArrayList<>();
        Optional.ofNullable(message)
                .ifPresent(text -> footer.add(
                        Line.from(Span.styled(" " + text, Palette.current().muted()))));
        footer.addAll(KeyLegend.lines(words, keys(), inner.width()));
        int footerCap = Math.max(inner.height() / 3, 1);
        int footerHeight = Math.min(footer.size(), footerCap);
        List<Rect> parts = Layout.vertical()
                .constraints(Constraint.fill(), Constraint.length(footerHeight))
                .split(inner);
        Rect list = parts.get(0);
        rows = Math.max(list.height(), 1);

        LogView shown = view;
        List<Line> lines = new ArrayList<>();
        String title = " " + words.t("common-place-log") + " ";
        if (shown == null) {
            lines.add(Line.from(
                    Span.styled(words.t("tui-log-reading"), Palette.current().muted())));
        } else {
            int last = lastScroll(shown);
            scroll = follow ? last : Math.min(scroll, last);
            // TamboUI's Paragraph doesn't scroll sideways, so the lines are cut here.
            column = Math.clamp(column, 0, Math.max(shown.widest() - list.width(), 0));
            title = title(words, shown, scroll, rows);
            if (shown.lineCount() == 0) {
                lines.add(Line.from(Span.styled(
                        words.t("tui-log-empty", Arg.key("level", levelKey(shown.level()))),
                        Palette.current().muted())));
            }
            for (int at = scroll; at < Math.min(scroll + rows, shown.lineCount()); at++) {
                int index = at - shown.offset();
                if (index < 0 || index >= shown.lines().size()) {
                    // Outside the window the view carries, until the scroll's answer comes.
                    lines.add(Line.from(""));
                    continue;
                }
                LogLine line = shown.lines().get(index);
                lines.add(Line.styled(fromColumn(line.text(), column), style(line.level())));
            }
        }
        frame.renderWidget(Panels.box().title(title).build(), window);
        frame.renderWidget(Paragraph.from(Text.from(lines)), list);
        frame.renderWidget(Paragraph.from(Text.from(footer)), parts.get(1));
    }

    private static int codePoints(String text) {
        return text.codePointCount(0, text.length());
    }

    /** {@code text} from its code point {@code column} on. */
    private static String fromColumn(String text, int column) {
        return column >= codePoints(text) ? "" : text.substring(text.offsetByCodePoints(0, column));
    }
}
