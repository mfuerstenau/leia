package io.github.mfuerstenau.leia.tui.prompt;

import dev.tamboui.layout.Constraint;
import dev.tamboui.layout.Layout;
import dev.tamboui.layout.Rect;
import dev.tamboui.terminal.Frame;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import dev.tamboui.text.Text;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.widgets.block.Block;
import dev.tamboui.widgets.block.Title;
import dev.tamboui.widgets.paragraph.Paragraph;
import io.github.mfuerstenau.leia.client.platform.PathCompletion;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.open.OpenView;
import io.github.mfuerstenau.leia.protocol.app.open.OpenWindowState;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.KeyLegend;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The open-index prompt: a one-line path editor with directory completion and the recent paths,
 * drawn as a popup. It draws the {@link OpenView} of its session (ADR 0150), which opens the path
 * and steps through the recent paths; its keys become the session's operations. The line, and its
 * completion on this machine (ADR 0147 §6), are the prompt's: it goes to the session with Enter, and
 * with a step through the recent paths. It also shows the {@code Directory} to open with, whether a
 * reader is opened, and why the last open failed, with what can be done about it.
 */
public final class PathPrompt {

    /** The words of the app, in its language. */
    private final Words words;

    /** The popup is at most this wide, borders included. */
    private static final int MAX_WIDTH = 100;

    /** What a key asks the app for. */
    public sealed interface Input {

        /** The prompt took the key; nothing for the app to do. */
        record Consumed() implements Input {}

        /** Esc: close the prompt, which closes its session. */
        record Close() implements Input {}
    }

    /** An operation of the prompt's session. */
    public sealed interface Op extends Input {

        /** Step to an older or newer recent path from {@code typed}, the line as it is. */
        record Browse(boolean older, String typed) implements Op {}

        /** The {@code Directory} and whether a reader is opened, each absolute, a null one unchanged. */
        record Options(
                @Nullable DirectoryImpl directory, @Nullable OpenMode mode) implements Op {}

        /** Open {@code path}, exactly as typed. */
        record Open(String path) implements Op {}
    }

    private final LineInput input;
    private final @Nullable Path home;

    /** The view shown; null before the session's first. */
    private @Nullable OpenView view;

    /** Whether the next view's path goes into the line, even if it is the one shown before: a step's answer. */
    private boolean takePath;

    /** Whether the prompt shows the path being opened before the session's first view: the command line's. */
    private final boolean opening;

    /** The drop-down of the directories that the last Tab found, if it found more than one; else null. */
    private @Nullable CompletionList list;

    /** {@code home} is the directory that {@code ~} stands for in a completion. */
    public PathPrompt(Words words, @Nullable Path home) {
        this(words, home, "", false);
    }

    /**
     * A prompt that shows {@code path} until the session's first view; {@code opening} if it is being
     * opened at once, as the command line's path.
     */
    public PathPrompt(Words words, @Nullable Path home, String path, boolean opening) {
        this.words = words;
        this.home = home;
        this.input = new LineInput(path);
        this.opening = opening;
    }

    /** The session whose view is shown; 0 before the first. */
    public long session() {
        return view == null ? 0 : view.session();
    }

    /** The view shown; null before the session's first. */
    public @Nullable OpenView view() {
        return view;
    }

    /** The line as typed. */
    public String input() {
        return input.text();
    }

    /**
     * Shows {@code next}, unless a newer view of the same session is shown. The line takes the view's
     * path when it changed, or when a step through the recent paths answered.
     */
    public void show(OpenView next) {
        OpenView before = view;
        if (before != null && before.session() == next.session() && before.version() >= next.version()) {
            return;
        }
        view = next;
        if ((takePath || before == null || !next.path().equals(before.path()))
                && !next.path().equals(input.text())) {
            input.set(next.path());
            list = null;
        }
        takePath = false;
        if (next.state() != OpenWindowState.FORM) {
            list = null;
        }
    }

    /** Whether the path is being opened, or the prompt waits for its session's first view. */
    public boolean busy() {
        return view == null ? opening : view.state() != OpenWindowState.FORM;
    }

    /**
     * The view's error, while it is about the line as typed, with what can be done about it; else
     * empty.
     */
    public Optional<String> error() {
        OpenView shown = view;
        if (shown == null || shown.error().isEmpty() || !input.text().equals(shown.path())) {
            return Optional.empty();
        }
        StringBuilder error = new StringBuilder(words.text(shown.error().get()));
        shown.errorCode()
                .map(code -> ErrorHints.sentence(words, code))
                .ifPresent(hint -> error.append('\n').append(hint));
        if (shown.offerNoReader()) {
            error.append('\n')
                    .append(words.t(
                            "tui-open-without-reader", Arg.text("key", "^N"), Arg.text("enter", words.keys("Enter"))));
        }
        return Optional.of(error.toString());
    }

    /** What {@code key} asks for. */
    public Input handleKey(KeyEvent key) {
        OpenView shown = view;
        if (key.code() == KeyCode.ESCAPE && list == null) {
            return new Input.Close();
        }
        if (shown == null || busy()) {
            return new Input.Consumed();
        }
        if (list != null) {
            Optional<Input> inList = handleListKey(key);
            if (inList.isPresent()) {
                return inList.get();
            }
        }
        boolean ctrl = key.hasCtrl() && key.code() == KeyCode.CHAR;
        switch (key.code()) {
            case ENTER -> {
                return input.text().isBlank() ? new Input.Consumed() : new Op.Open(input.text());
            }
            case UP, DOWN -> {
                takePath = true;
                return new Op.Browse(key.code() == KeyCode.UP, input.text());
            }
            case TAB -> {
                complete();
                return new Input.Consumed();
            }
            default -> {
                if (ctrl && key.codePoint() == 'n') {
                    OpenMode mode = shown.mode() == OpenMode.READER ? OpenMode.DIRECTORY_ONLY : OpenMode.READER;
                    return new Op.Options(null, mode);
                }
                if (ctrl && key.codePoint() == 'd') {
                    return new Op.Options(nextDirectory(shown.directory()), null);
                }
            }
        }
        if (input.handleKey(key, PathCompletion::componentStart) == LineInput.Edit.CHANGED
                && list != null
                && !list.narrow(input.text())) {
            // The list narrows to what still matches.
            list = null;
        }
        return new Input.Consumed();
    }

    /** What a key does while the list is open; empty if the line handles it. */
    private Optional<Input> handleListKey(KeyEvent key) {
        CompletionList open = list;
        if (open == null) {
            return Optional.empty();
        }
        switch (key.code()) {
            case UP, DOWN, PAGE_UP, PAGE_DOWN -> open.move(key);
            case ENTER, TAB -> {
                input.set(open.chosen());
                list = null;
            }
            case ESCAPE -> list = null;
            default -> {
                return Optional.empty();
            }
        }
        return Optional.of(new Input.Consumed());
    }

    /** Completes the line as far as its candidates agree. */
    private void complete() {
        PathCompletion.Completion completion = PathCompletion.complete(input.text(), home);
        list = completion.candidates().size() > 1 ? new CompletionList(completion, home, name -> false) : null;
        input.set(completion.input());
    }

    /** The next {@code Directory}: fs, mmap, nio. */
    private static DirectoryImpl nextDirectory(DirectoryImpl directory) {
        return switch (directory) {
            case FS -> DirectoryImpl.MMAP;
            case MMAP -> DirectoryImpl.NIO;
            case NIO -> DirectoryImpl.FS;
        };
    }

    /** Whether Up and Down have a recent path to step to from the line. */
    private boolean canBrowse(OpenView shown) {
        return (shown.canBrowse() && input.text().equals(shown.path()))
                || shown.recent().stream().anyMatch(each -> !each.equals(input.text()));
    }

    /** Draws the popup, centered in {@code area}. */
    public void render(Frame frame, Rect area) {
        OpenView shown = view;
        int width = Math.clamp((long) area.width() - 4, 0, MAX_WIDTH);
        int innerWidth = Math.max(width - 2, 1);
        String error = error().orElse(null);
        List<Line> errorLines = error == null ? List.of() : errorLines(error, innerWidth);
        // The hint is the list's legend, the line's, or what the open is doing; its entries may be
        // wider than the popup in a language, and wrap between them.
        boolean scrolls = list != null && list.scrolls(area.height() - (1 + errorLines.size() + 1 + 2));
        List<String> hintLines = KeyLegend.wrapped(hint(shown, innerWidth, scrolls), innerWidth);
        // Input, error, hint, and the top and bottom border; the list takes the rows that are left.
        int fixed = 1 + errorLines.size() + hintLines.size() + 2;
        int listRows = list == null ? 0 : list.rows(area.height() - fixed);
        int height = Math.min(fixed + listRows, area.height());
        Rect popup = Panels.centered(area, width, height);
        Panels.clear(frame, popup);
        Block.Builder box = Panels.box().title(" " + words.t("common-open-title") + " ");
        if (shown != null) {
            Span reader = shown.mode() == OpenMode.READER
                    ? Span.raw(words.t("tui-open-on"))
                    : Span.styled(words.t("tui-open-off"), Palette.current().warning());
            Line bottom = Line.from(
                    Span.raw(" ^N " + words.t("tui-open-reader") + " "),
                    reader,
                    Span.raw("   ^D " + words.t("tui-open-directory") + " " + directoryLabel(shown.directory()) + " "));
            box = box.titleBottom(Title.from(bottom).right());
        }
        Block block = box.build();
        Rect inner = block.inner(popup);
        frame.renderWidget(block, popup);

        List<Rect> parts = Layout.vertical()
                .constraints(
                        Constraint.length(1),
                        Constraint.length(listRows),
                        Constraint.fill(),
                        Constraint.length(hintLines.size()))
                .split(inner);
        Rect inputArea = parts.get(0);
        LineInput.Visible visible = input.visible(inputArea.width());
        frame.renderWidget(Paragraph.from(Line.from(visible.text())), inputArea);
        boolean busy = busy();
        if (!busy) {
            frame.setCursorPosition(inputArea.x() + visible.cursorColumn(), inputArea.y());
        }
        if (list != null) {
            list.render(frame, parts.get(1));
        }
        if (!errorLines.isEmpty()) {
            frame.renderWidget(Paragraph.from(Text.from(errorLines)), parts.get(2));
        }
        frame.renderWidget(
                Paragraph.from(Text.from(hintLines.stream()
                        .map(line ->
                                Line.from(Span.styled(line, Palette.current().muted())))
                        .toList())),
                parts.get(3));
    }

    /**
     * What the prompt's last line says: what the open does, the list's keys with where it is, or the
     * line's keys, with the one that clears it if they fit {@code width}.
     */
    private String hint(@Nullable OpenView shown, int width, boolean scrolls) {
        if (busy()) {
            return shown == null && !opening ? "" : words.t("common-opening");
        }
        if (list != null) {
            String keys = KeyLegend.joined(
                    KeyLegend.entry(words, "Enter", "tui-key-choose"),
                    KeyLegend.entry(words, "↑↓", "tui-key-move"),
                    KeyLegend.entry(words, "Esc", "tui-key-close"));
            return scrolls ? keys + "   " + list.position() : keys;
        }
        if (shown != null && canBrowse(shown)) {
            return KeyLegend.withClear(
                    words,
                    KeyLegend.joined(
                            KeyLegend.entry(words, "Enter", "tui-key-open"),
                            KeyLegend.entry(words, "Tab", "tui-key-complete"),
                            KeyLegend.entry(words, "↑↓", "tui-key-recent"),
                            KeyLegend.entry(words, "Esc", "tui-key-cancel")),
                    width);
        }
        return KeyLegend.withClear(
                words,
                KeyLegend.joined(
                        KeyLegend.entry(words, "Enter", "tui-key-open"),
                        KeyLegend.entry(words, "Tab", "tui-key-complete"),
                        KeyLegend.entry(words, "Esc", "tui-key-cancel")),
                width);
    }

    /** The error in red, wrapped at {@code width}. */
    private static List<Line> errorLines(String error, int width) {
        List<Line> lines = new ArrayList<>();
        for (String line : error.split("\n", -1)) {
            lines.add(Line.styled(line, Palette.current().error()));
        }
        return Panels.wrap(lines, width);
    }

    /** How the prompt names a {@code Directory}. */
    private String directoryLabel(DirectoryImpl directory) {
        return switch (directory) {
            case FS -> words.t("tui-open-directory-fs");
            case MMAP -> "MMap"; // not words: the Directory's name
            case NIO -> "NIO";
        };
    }
}
