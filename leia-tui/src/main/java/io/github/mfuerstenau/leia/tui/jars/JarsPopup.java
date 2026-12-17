package io.github.mfuerstenau.leia.tui.jars;

import dev.tamboui.layout.Constraint;
import dev.tamboui.layout.Layout;
import dev.tamboui.layout.Rect;
import dev.tamboui.style.Style;
import dev.tamboui.terminal.Frame;
import dev.tamboui.text.CharWidth;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import dev.tamboui.text.Text;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.widgets.block.Block;
import dev.tamboui.widgets.paragraph.Paragraph;
import io.github.mfuerstenau.leia.client.platform.DefaultJars;
import io.github.mfuerstenau.leia.client.platform.PathCompletion;
import io.github.mfuerstenau.leia.client.platform.RuntimesDirs;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.jars.AddJarsResult;
import io.github.mfuerstenau.leia.protocol.jars.JarComponents;
import io.github.mfuerstenau.leia.tui.prompt.CompletionList;
import io.github.mfuerstenau.leia.tui.prompt.LineInput;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.KeyLegend;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import java.io.File;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The jars popup (ADR 0024): lists the loaded jars, the default folder and the folder of runtimes
 * (ADR 0044, ADR 0073), and adds more jars while leia runs. The backend loads them; the popup only asks for a path.
 */
public final class JarsPopup {

    /** The words of the app, in its language. */
    private final Words words;

    /** The popup is at most this wide, borders included. */
    private static final int MAX_WIDTH = 100;

    /** What a key did to the popup. */
    public sealed interface Event {}

    /** Nothing for the caller to do. */
    public record Nothing() implements Event {}

    /** Enter on a non-blank input: add the jar or directory at this path, exactly as typed. */
    public record Submit(String path) implements Event {}

    /** Esc: close the popup. */
    public record Close() implements Event {}

    private final DefaultJars defaultJars;
    private final RuntimesDirs runtimeFolders;

    /** The directory that {@code ~} stands for. */
    private final @Nullable Path home;

    /** The loaded jars; null until they are fetched, or if they couldn't be. */
    private @Nullable List<String> jars;

    /** Why the jars couldn't be listed; null otherwise. */
    private @Nullable String jarsError;

    private final LineInput input = new LineInput("");

    /** The drop-down of the names that the last Tab found, if it found more than one; else null. */
    private @Nullable CompletionList list;

    /** What the last addition did; null before one, or if it failed. */
    private @Nullable AddJarsResult added;

    /** Why the last addition failed; null otherwise. */
    private @Nullable String addError;

    /** Set while the jars are being added: then the popup takes no key. */
    private boolean busy;

    /** The first jar shown. */
    private int scroll;

    /** How far the list could scroll when it was last drawn. */
    private int maxScroll;

    /** How many jars the list showed when it was last drawn. */
    private int page = 1;

    public JarsPopup(Words words, DefaultJars defaultJars, RuntimesDirs runtimeFolders, @Nullable Path home) {
        this.words = words;
        this.defaultJars = defaultJars;
        this.runtimeFolders = runtimeFolders;
        this.home = home;
    }

    public String input() {
        return input.text();
    }

    /** Whether the popup waits for the jars to be listed or added. */
    public boolean waiting() {
        return busy || (jars == null && jarsError == null);
    }

    public void jarsLoaded(List<String> loaded) {
        jars = new ArrayList<>(loaded);
        jarsError = null;
    }

    public void jarsFailed(String error) {
        jars = null;
        jarsError = error;
    }

    public void setBusy() {
        busy = true;
        added = null;
        addError = null;
        list = null;
    }

    /** Shows what the addition did, lists the new jars and empties the input. */
    public void added(AddJarsResult result) {
        busy = false;
        if (jars != null) {
            jars.addAll(result.jars());
            // The new jars are last; the next draw clamps this to the end of the list.
            scroll = Integer.MAX_VALUE;
        }
        input.set("");
        added = result;
        addError = null;
    }

    /** Shows why the jars couldn't be added; the input can be edited again. */
    public void addFailed(String error) {
        busy = false;
        added = null;
        addError = error;
    }

    public Event handleKey(KeyEvent key) {
        // The Rust TUI blocked while it added the jars, so no key came in between.
        if (busy) {
            return new Nothing();
        }
        if (list != null && handleListKey(key)) {
            return new Nothing();
        }
        switch (key.code()) {
            case ENTER -> {
                if (!input.text().isBlank()) {
                    return new Submit(input.text());
                }
            }
            case ESCAPE -> {
                return new Close();
            }
            case UP -> scrollTo(shownScroll() - 1);
            case DOWN -> scrollTo(shownScroll() + 1);
            case PAGE_UP -> scrollTo(shownScroll() - page);
            case PAGE_DOWN -> scrollTo(shownScroll() + page);
            case TAB -> {
                PathCompletion.Completion completion =
                        PathCompletion.completeWithFiles(input.text(), home, DefaultJars::isJarName);
                list = completion.candidates().size() > 1
                        ? new CompletionList(completion, home, DefaultJars::isJarName)
                        : null;
                if (!completion.input().equals(input.text())) {
                    clearOutcome();
                }
                input.set(completion.input());
            }
            default -> {
                if (input.handleKey(key, PathCompletion::componentStart) == LineInput.Edit.CHANGED) {
                    // The outcome describes the input before the edit, and the list narrows to
                    // what still matches.
                    clearOutcome();
                    if (list != null && !list.narrow(input.text())) {
                        list = null;
                    }
                }
            }
        }
        return new Nothing();
    }

    /** What a key does while the list is open; returns false if the popup handles it. */
    private boolean handleListKey(KeyEvent key) {
        CompletionList open = list;
        if (open == null) {
            return false;
        }
        switch (key.code()) {
            case UP, DOWN, PAGE_UP, PAGE_DOWN -> open.move(key);
            case ENTER, TAB -> {
                input.set(open.chosen());
                list = null;
                clearOutcome();
            }
            case ESCAPE -> list = null;
            default -> {
                return false;
            }
        }
        return true;
    }

    private void clearOutcome() {
        added = null;
        addError = null;
    }

    /** The first jar that the last draw showed. */
    private int shownScroll() {
        return Math.min(scroll, maxScroll);
    }

    private void scrollTo(int to) {
        scroll = Math.clamp(to, 0, maxScroll);
    }

    /** Draws the popup, centered in {@code area}. */
    public void render(Frame frame, Rect area) {
        int width = Math.clamp((long) area.width() - 4, 0, MAX_WIDTH);
        int innerWidth = Math.max(width - 2, 1);
        List<Line> outcome = outcome(innerWidth);
        Line header = header();
        List<Line> jarLines = jarLines();
        // Default folder, runtimes, header, input, outcome, hint, and the top and bottom border. The
        // list of names takes the rows that are left, ahead of the jars.
        int fixedWithoutList = 1 + 1 + 1 + 1 + outcome.size() + 1 + 2;
        int listRows = list == null ? 0 : list.rows(area.height() - fixedWithoutList);
        int fixed = fixedWithoutList + listRows;
        int height = Math.min(fixed + jarLines.size(), area.height());
        int listHeight = Math.clamp((long) height - fixed, 0, jarLines.size());
        Rect popup = Panels.centered(area, width, height);
        Panels.clear(frame, popup);
        Block block = Panels.box(" " + words.t("common-place-jars") + " ");
        Rect inner = block.inner(popup);
        frame.renderWidget(block, popup);

        List<Rect> parts = Layout.vertical()
                .constraints(
                        Constraint.length(1),
                        Constraint.length(1),
                        Constraint.length(1),
                        Constraint.length(listHeight),
                        Constraint.length(1),
                        Constraint.length(listRows),
                        Constraint.fill(),
                        Constraint.length(1))
                .split(inner);
        frame.renderWidget(Paragraph.from(defaultLine()), parts.get(0));
        frame.renderWidget(Paragraph.from(runtimesLine()), parts.get(1));
        frame.renderWidget(Paragraph.from(header), parts.get(2));
        page = Math.max(listHeight, 1);
        maxScroll = Math.max(jarLines.size() - listHeight, 0);
        scroll = shownScroll();
        List<Line> shown = jarLines.subList(scroll, scroll + listHeight);
        frame.renderWidget(Paragraph.builder().text(Text.from(shown)).build(), parts.get(3));

        Rect inputRow = parts.get(4);
        String inputLabel = words.t("tui-jars-add") + " ";
        int label = Math.min(CharWidth.of(inputLabel), inputRow.width());
        Rect inputArea = new Rect(inputRow.x() + label, inputRow.y(), inputRow.width() - label, 1);
        frame.renderWidget(Paragraph.from(Line.from(inputLabel)), inputRow);
        LineInput.Visible visible = input.visible(inputArea.width());
        frame.renderWidget(Paragraph.from(Line.from(visible.text())), inputArea);
        if (!busy) {
            frame.setCursorPosition(inputArea.x() + visible.cursorColumn(), inputArea.y());
        }
        if (list != null) {
            list.render(frame, parts.get(5));
        }
        if (!outcome.isEmpty()) {
            frame.renderWidget(Paragraph.from(Text.from(outcome)), parts.get(6));
        }
        String hint;
        if (busy) {
            hint = words.t("tui-jars-loading");
        } else if (list != null) {
            hint = KeyLegend.joined(
                    KeyLegend.entry(words, "Enter", "tui-key-choose"),
                    KeyLegend.entry(words, "↑↓", "tui-key-move"),
                    KeyLegend.entry(words, "Esc", "tui-key-close"));
            if (list.scrolls(area.height() - fixedWithoutList)) {
                hint += "   " + list.position();
            }
        } else if (maxScroll > 0) {
            hint = KeyLegend.withClear(
                    words,
                    KeyLegend.joined(
                            KeyLegend.entry(words, "Enter", "tui-key-add"),
                            KeyLegend.entry(words, "Tab", "tui-key-complete"),
                            KeyLegend.entry(words, "↑↓", "tui-key-scroll"),
                            KeyLegend.entry(words, "Esc", "tui-key-close")),
                    parts.get(7).width());
        } else {
            hint = KeyLegend.withClear(
                    words,
                    KeyLegend.joined(
                            KeyLegend.entry(words, "Enter", "tui-key-add"),
                            KeyLegend.entry(words, "Tab", "tui-key-complete"),
                            KeyLegend.entry(words, "Esc", "tui-key-close")),
                    parts.get(7).width());
        }
        frame.renderWidget(
                Paragraph.from(Line.from(Span.styled(hint, Palette.current().muted()))), parts.get(7));
    }

    private Line defaultLine() {
        Path dir = defaultJars.dir();
        if (dir == null) {
            return Line.from(
                    Span.raw(words.t("tui-jars-default-folder") + " "),
                    Span.styled(
                            words.t("tui-jars-default-folder-none"),
                            Palette.current().muted()));
        }
        String note = switch (defaultJars.state()) {
            case LOADED -> "";
            case NO_JARS -> "  " + words.t("tui-jars-default-folder-empty");
            case SKIPPED -> "  " + words.t("tui-jars-default-folder-skipped");
        };
        return Line.from(
                Span.raw(words.t("tui-jars-default-folder") + " "),
                Span.raw(shorten(dir)),
                Span.styled(note, Palette.current().muted()));
    }

    private Line runtimesLine() {
        Optional<Path> dir = runtimeFolders.dir();
        if (dir.isEmpty()) {
            return Line.from(
                    Span.raw(words.t("tui-jars-runtimes") + " "),
                    Span.styled(
                            words.t("tui-jars-runtimes-none"), Palette.current().muted()));
        }
        String note = runtimeFolders.exists() ? "" : "  " + words.t("tui-jars-runtimes-missing");
        return Line.from(
                Span.raw(words.t("tui-jars-runtimes") + " "),
                Span.raw(shorten(dir.get())),
                Span.styled(note, Palette.current().muted()));
    }

    /** The line above the list. */
    private Line header() {
        if (jarsError != null) {
            return Line.styled(
                    words.t("tui-jars-cannot-list", Arg.text("error", jarsError)),
                    Palette.current().error());
        }
        if (jars == null) {
            return Line.from(words.t("tui-jars-listing"));
        }
        if (jars.isEmpty()) {
            return Line.from(words.t("tui-jars-none"));
        }
        return Line.from(words.t("tui-jars-loaded", Arg.text("jars", words.counted("common-count-jars", jars.size()))));
    }

    /** A line for each jar: its file name, then where it is. */
    private List<Line> jarLines() {
        if (jars == null) {
            return List.of();
        }
        Optional<Path> defaultDir = defaultJars.loadedDir();
        List<Line> lines = new ArrayList<>();
        for (String jar : jars) {
            String name = jar;
            String place = "";
            try {
                Path path = Path.of(jar);
                if (path.getFileName() != null) {
                    name = path.getFileName().toString();
                }
                Path parent = path.getParent();
                Optional<String> runtime = runtimeFolders.folderOf(path);
                if (runtime.isPresent()) {
                    place = runtime.get();
                } else if (parent != null) {
                    place = defaultDir.isPresent() && defaultDir.get().equals(parent)
                            ? words.t("tui-jars-default-folder-place")
                            : shorten(parent);
                }
            } catch (InvalidPathException _) {
                // Shown as it came.
            }
            lines.add(Line.from(
                    Span.raw("  " + name + "  "),
                    Span.styled(place, Palette.current().muted())));
        }
        return List.copyOf(lines);
    }

    /** {@code path} with the home directory as {@code ~}. */
    private String shorten(Path path) {
        if (home != null && path.startsWith(home)) {
            Path rest = home.relativize(path);
            return rest.toString().isEmpty() ? "~" : "~" + File.separator + rest;
        }
        return path.toString();
    }

    /** What the last addition did, or why it failed, wrapped at {@code width}; no line before one. */
    private List<Line> outcome(int width) {
        if (addError != null) {
            return Panels.wrap(List.of(Line.styled(addError, Palette.current().error())), width);
        }
        return added != null ? Panels.wrap(outcomeLines(words, added), width) : List.of();
    }

    /** What an addition did: how many jars were loaded, then the names they added by kind. */
    static List<Line> outcomeLines(Words words, AddJarsResult result) {
        int already = result.alreadyLoaded().size();
        Style warning = Palette.current().warning();
        if (result.jars().isEmpty()) {
            String text = words.t("tui-jars-all-loaded-already", Arg.number("count", already));
            return List.of(Line.styled(text, warning));
        }
        String summary = words.t(
                "tui-jars-added",
                Arg.text(
                        "jars", words.counted("common-count-jars", result.jars().size())),
                Arg.number("already", already));
        JarComponents components = result.added();
        List<String> presets = components.analyzers().stream()
                .map(className -> className.substring(className.lastIndexOf('.') + 1))
                .toList();
        List<Map.Entry<String, List<String>>> kinds = List.of(
                Map.entry("tui-count-presets", presets),
                Map.entry("tui-count-char-filters", components.charFilters()),
                Map.entry("tui-count-tokenizers", components.tokenizers()),
                Map.entry("tui-count-token-filters", components.tokenFilters()),
                Map.entry("tui-count-codecs", components.codecs()),
                Map.entry("tui-count-postings-formats", components.postingsFormats()),
                Map.entry("tui-count-doc-values-formats", components.docValuesFormats()),
                Map.entry("tui-count-knn-vectors-formats", components.knnVectorsFormats()));
        List<Line> details = new ArrayList<>();
        for (Map.Entry<String, List<String>> kind : kinds) {
            List<String> names = kind.getValue();
            if (!names.isEmpty()) {
                details.add(
                        Line.from("  " + words.counted(kind.getKey(), names.size()) + ": " + String.join(", ", names)));
            }
        }
        if (details.isEmpty()) {
            summary += words.t(
                    "tui-jars-added-nothing-new",
                    Arg.number("count", result.jars().size()));
            return List.of(Line.styled(summary, warning));
        }
        List<Line> lines = new ArrayList<>();
        lines.add(Line.styled(summary + ":", Palette.current().success()));
        lines.addAll(details);
        return List.copyOf(lines);
    }
}
