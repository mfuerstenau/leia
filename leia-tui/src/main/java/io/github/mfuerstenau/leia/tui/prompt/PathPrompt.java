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
import io.github.mfuerstenau.leia.client.open.OpenModel;
import io.github.mfuerstenau.leia.client.platform.PathCompletion;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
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
 * drawn as a popup. It also shows the {@code Directory} to open with, and why the last open failed.
 */
public final class PathPrompt {

    /** The popup is at most this wide, borders included. */
    private static final int MAX_WIDTH = 100;

    /** What a key did to the prompt. */
    public sealed interface Event {}

    /** Nothing for the caller to do: the key edited the input, or was ignored. */
    public record Nothing() implements Event {}

    /** Enter on a non-blank input: open this path, exactly as typed. */
    public record Submit(String path) implements Event {}

    /** Esc: close the prompt. */
    public record Cancel() implements Event {}

    private final OpenModel model;
    private final LineInput input;
    private final @Nullable Path home;

    /** The drop-down of the directories that the last Tab found, if it found more than one; else null. */
    private @Nullable CompletionList list;

    /** {@code home} is the directory that {@code ~} stands for. */
    public PathPrompt(String input, @Nullable Path home) {
        this.model = new OpenModel(input);
        this.input = new LineInput(input);
        this.home = home;
    }

    /** Up and Down step through {@code recent}, newest first. */
    public PathPrompt withRecent(List<String> recent) {
        model.withRecent(recent);
        return this;
    }

    public PathPrompt withDirectory(DirectoryImpl directory) {
        model.withDirectory(directory);
        return this;
    }

    public PathPrompt withMode(OpenMode mode) {
        model.withMode(mode);
        return this;
    }

    public DirectoryImpl directory() {
        return model.directory();
    }

    public OpenMode mode() {
        return model.mode();
    }

    public String input() {
        return input.text();
    }

    public Optional<String> error() {
        return Optional.ofNullable(model.error());
    }

    public void setBusy() {
        model.setBusy();
        list = null;
    }

    public void setError(String error) {
        model.setError(error);
    }

    /**
     * Shows {@code error}, and that opening without a reader may still show the commits (ADR 0021),
     * unless this open was without one.
     */
    public void setErrorOfferingNoReader(String error) {
        model.setErrorOfferingNoReader(error);
    }

    public Event handleKey(KeyEvent key) {
        if (list != null) {
            Optional<Event> inList = handleListKey(key);
            if (inList.isPresent()) {
                return inList.get();
            }
        }
        boolean ctrl = key.hasCtrl() && key.code() == KeyCode.CHAR;
        switch (key.code()) {
            case ENTER -> {
                Optional<String> path = model.submit();
                if (path.isPresent()) {
                    return new Submit(path.get());
                }
            }
            case ESCAPE -> {
                return new Cancel();
            }
            case UP -> {
                browse(true);
                return new Nothing();
            }
            case DOWN -> {
                browse(false);
                return new Nothing();
            }
            case TAB -> {
                complete();
                return new Nothing();
            }
            default -> {
                if (ctrl && toggle(key.codePoint())) {
                    return new Nothing();
                }
            }
        }
        if (input.handleKey(key, PathCompletion::componentStart) == LineInput.Edit.CHANGED) {
            // The list narrows to what still matches.
            model.setPath(input.text());
            if (list != null && !list.narrow(input.text())) {
                list = null;
            }
        }
        return new Nothing();
    }

    /** What a key does while the list is open; empty if the input handles it. */
    private Optional<Event> handleListKey(KeyEvent key) {
        CompletionList open = list;
        if (open == null) {
            return Optional.empty();
        }
        switch (key.code()) {
            case UP, DOWN, PAGE_UP, PAGE_DOWN -> open.move(key);
            case ENTER, TAB -> {
                input.set(open.chosen());
                model.setPath(input.text());
                model.completed(input.text());
                list = null;
            }
            case ESCAPE -> list = null;
            default -> {
                return Optional.empty();
            }
        }
        return Optional.of(new Nothing());
    }

    /** Completes the input as far as its candidates agree. */
    private void complete() {
        PathCompletion.Completion completion = PathCompletion.complete(input.text(), home);
        list = completion.candidates().size() > 1 ? new CompletionList(completion, home, name -> false) : null;
        model.completed(completion.input());
        input.set(completion.input());
    }

    /** Ctrl+N switches the reader on and off, Ctrl+D the directory; returns whether {@code c} did. */
    private boolean toggle(int c) {
        if (c == 'n') {
            model.toggleMode();
            return true;
        }
        if (c == 'd') {
            model.nextDirectory();
            return true;
        }
        return false;
    }

    /** Steps to an older ({@code older}) or newer recent path, like a shell's history. */
    private void browse(boolean older) {
        if (model.browse(older)) {
            list = null;
        }
        if (!model.path().equals(input.text())) {
            input.set(model.path());
        }
    }

    /** Draws the popup, centered in {@code area}. */
    public void render(Frame frame, Rect area) {
        int width = Math.clamp((long) area.width() - 4, 0, MAX_WIDTH);
        int innerWidth = Math.max(width - 2, 1);
        String error = model.error();
        List<Line> errorLines = error == null ? List.of() : errorLines(error, innerWidth);
        // Input, error, hint, and the top and bottom border; the list takes the rows that are left.
        int fixed = 1 + errorLines.size() + 1 + 2;
        int listRows = list == null ? 0 : list.rows(area.height() - fixed);
        int height = Math.min(fixed + listRows, area.height());
        Rect popup = Panels.centered(area, width, height);
        Panels.clear(frame, popup);
        Span reader = model.mode() == OpenMode.READER
                ? Span.raw("on")
                : Span.styled("off", Palette.current().warning());
        Line bottom = Line.from(
                Span.raw(" ^N reader: "),
                reader,
                Span.raw("   ^D directory: " + directoryLabel(model.directory()) + " "));
        Block block = Panels.box()
                .title(" Open index ")
                .titleBottom(Title.from(bottom).right())
                .build();
        Rect inner = block.inner(popup);
        frame.renderWidget(block, popup);

        List<Rect> parts = Layout.vertical()
                .constraints(Constraint.length(1), Constraint.length(listRows), Constraint.fill(), Constraint.length(1))
                .split(inner);
        Rect inputArea = parts.get(0);
        LineInput.Visible visible = input.visible(inputArea.width());
        frame.renderWidget(Paragraph.from(Line.from(visible.text())), inputArea);
        if (!model.busy()) {
            frame.setCursorPosition(inputArea.x() + visible.cursorColumn(), inputArea.y());
        }
        if (list != null) {
            list.render(frame, parts.get(1));
        }
        if (!errorLines.isEmpty()) {
            frame.renderWidget(Paragraph.from(Text.from(errorLines)), parts.get(2));
        }
        String hint;
        if (model.busy()) {
            hint = "Opening…";
        } else if (list != null) {
            hint = "Enter choose   ↑↓ move   Esc close";
            if (list.scrolls(area.height() - fixed)) {
                hint += "   " + list.position();
            }
        } else if (model.canBrowse()) {
            hint = KeyLegend.withClear(
                    "Enter open   Tab complete   ↑↓ recent   Esc cancel",
                    parts.get(3).width());
        } else {
            hint = KeyLegend.withClear(
                    "Enter open   Tab complete   Esc cancel", parts.get(3).width());
        }
        frame.renderWidget(
                Paragraph.from(Line.from(Span.styled(hint, Palette.current().muted()))), parts.get(3));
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
    private static String directoryLabel(DirectoryImpl directory) {
        return switch (directory) {
            case FS -> "FS (auto)";
            case MMAP -> "MMap";
            case NIO -> "NIO";
        };
    }
}
