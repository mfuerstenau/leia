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

    private final LineInput input;
    private final @Nullable Path home;

    /** The drop-down of the directories that the last Tab found, if it found more than one; else null. */
    private @Nullable CompletionList list;

    /** Why the last open failed, or null. */
    private @Nullable String error;

    /** Set while the path is being opened. */
    private boolean busy;

    /** The recently opened paths, newest first (ADR 0020). */
    private List<String> recent = List.of();

    /**
     * While Up and Down step through {@link #recent}: the input before the first Up, and the
     * position among the recent paths other than that input. Null otherwise.
     */
    private @Nullable Browsing browsing;

    /** The {@code Directory} to open with; Ctrl+D cycles it. */
    private DirectoryImpl directory = DirectoryImpl.FS;

    /** How to open the path; Ctrl+N switches between with and without a reader (ADR 0021). */
    private OpenMode mode = OpenMode.READER;

    private record Browsing(String typed, int position) {}

    /** {@code home} is the directory that {@code ~} stands for. */
    public PathPrompt(String input, @Nullable Path home) {
        this.input = new LineInput(input);
        this.home = home;
    }

    /** Up and Down step through {@code recent}, newest first. */
    public PathPrompt withRecent(List<String> recent) {
        this.recent = List.copyOf(recent);
        return this;
    }

    public PathPrompt withDirectory(DirectoryImpl directory) {
        this.directory = directory;
        return this;
    }

    public PathPrompt withMode(OpenMode mode) {
        this.mode = mode;
        return this;
    }

    public DirectoryImpl directory() {
        return directory;
    }

    public OpenMode mode() {
        return mode;
    }

    public String input() {
        return input.text();
    }

    public Optional<String> error() {
        return Optional.ofNullable(error);
    }

    public void setBusy() {
        busy = true;
        error = null;
        list = null;
    }

    public void setError(String error) {
        busy = false;
        this.error = error;
    }

    /**
     * Shows {@code error}, and that opening without a reader may still show the commits (ADR 0021),
     * unless this open was without one.
     */
    public void setErrorOfferingNoReader(String error) {
        if (mode == OpenMode.READER) {
            setError(error + "\n^N and Enter open it without a reader.");
        } else {
            setError(error);
        }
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
                if (!input.text().isBlank()) {
                    return new Submit(input.text());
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
            // The error describes the input before the edit, and the list narrows to what still
            // matches. The next Up starts from the edited input.
            error = null;
            if (list != null && !list.narrow(input.text())) {
                list = null;
            }
            browsing = null;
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
                list = null;
                error = null;
                browsing = null;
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
        browsing = null;
        PathCompletion.Completion completion = PathCompletion.complete(input.text(), home);
        list = completion.candidates().size() > 1 ? new CompletionList(completion, home, name -> false) : null;
        if (!completion.input().equals(input.text())) {
            error = null;
        }
        input.set(completion.input());
    }

    /** Ctrl+N switches the reader on and off, Ctrl+D the directory; returns whether {@code c} did. */
    private boolean toggle(int c) {
        if (c == 'n') {
            mode = mode == OpenMode.READER ? OpenMode.DIRECTORY_ONLY : OpenMode.READER;
            return true;
        }
        if (c == 'd') {
            directory = switch (directory) {
                case FS -> DirectoryImpl.MMAP;
                case MMAP -> DirectoryImpl.NIO;
                case NIO -> DirectoryImpl.FS;
            };
            return true;
        }
        return false;
    }

    /**
     * Steps to an older ({@code older}) or newer recent path, like a shell's history. The path that
     * was in the input before the first Up is skipped, and Down past the newest brings it back.
     */
    private void browse(boolean older) {
        String typed = browsing == null ? input.text() : browsing.typed();
        @Nullable Integer position = browsing == null ? null : browsing.position();
        List<String> entries =
                recent.stream().filter(path -> !path.equals(typed)).toList();
        @Nullable Integer next = next(older, position, entries.size());
        if (position != null || next != null) {
            String text = next == null ? typed : entries.get(next);
            if (!text.equals(input.text())) {
                error = null;
                list = null;
            }
            input.set(text);
        }
        browsing = next == null ? null : new Browsing(typed, next);
    }

    /** The position after {@code position} in {@code size} entries, or before it; null for the input. */
    private static @Nullable Integer next(boolean older, @Nullable Integer position, int size) {
        if (!older) {
            return position == null || position == 0 ? null : position - 1;
        }
        if (position != null) {
            return Math.min(position + 1, size - 1);
        }
        return size == 0 ? null : 0;
    }

    /** Draws the popup, centered in {@code area}. */
    public void render(Frame frame, Rect area) {
        int width = Math.clamp((long) area.width() - 4, 0, MAX_WIDTH);
        int innerWidth = Math.max(width - 2, 1);
        List<Line> errorLines = error == null ? List.of() : errorLines(error, innerWidth);
        // Input, error, hint, and the top and bottom border; the list takes the rows that are left.
        int fixed = 1 + errorLines.size() + 1 + 2;
        int listRows = list == null ? 0 : list.rows(area.height() - fixed);
        int height = Math.min(fixed + listRows, area.height());
        Rect popup = Panels.centered(area, width, height);
        Panels.clear(frame, popup);
        Span reader = mode == OpenMode.READER
                ? Span.raw("on")
                : Span.styled("off", Palette.current().warning());
        Line bottom = Line.from(
                Span.raw(" ^N reader: "), reader, Span.raw("   ^D directory: " + directoryLabel(directory) + " "));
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
        if (!busy) {
            frame.setCursorPosition(inputArea.x() + visible.cursorColumn(), inputArea.y());
        }
        if (list != null) {
            list.render(frame, parts.get(1));
        }
        if (!errorLines.isEmpty()) {
            frame.renderWidget(Paragraph.from(Text.from(errorLines)), parts.get(2));
        }
        String hint;
        if (busy) {
            hint = "Opening…";
        } else if (list != null) {
            hint = "Enter choose   ↑↓ move   Esc close";
            if (list.scrolls(area.height() - fixed)) {
                hint += "   " + list.position();
            }
        } else if (browsing != null || recent.stream().anyMatch(path -> !path.equals(input.text()))) {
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
