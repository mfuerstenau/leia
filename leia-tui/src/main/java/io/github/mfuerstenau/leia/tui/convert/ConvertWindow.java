package io.github.mfuerstenau.leia.tui.convert;

import dev.tamboui.layout.Constraint;
import dev.tamboui.layout.Layout;
import dev.tamboui.layout.Rect;
import dev.tamboui.style.Style;
import dev.tamboui.terminal.Frame;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import dev.tamboui.text.Text;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.widgets.block.Block;
import dev.tamboui.widgets.paragraph.Paragraph;
import io.github.mfuerstenau.leia.client.platform.PathCompletion;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertView;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertWindowState;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertSegments;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.tui.prompt.CompletionList;
import io.github.mfuerstenau.leia.tui.prompt.LineInput;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.KeyLegend;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The window of {@code W} on the overview (ADR 0134, ADR 0147): a copy of the open index, written once
 * by a newer runtime into a new folder. It draws the {@link ConvertView} of its session, which asks
 * the server for the runtimes that can write one and the plan of the one chosen, and follows the
 * job; its keys become the session's operations. The folder is typed as in the open prompt, with the
 * keys of a shell and Tab's list of the names that match; the line is the window's, and goes to the
 * session with the operations that need it.
 */
public final class ConvertWindow {

    /** The words of the app, in its language. */
    private final Words words;

    /** The popup is at most this wide, borders included. */
    private static final int MAX_WIDTH = 100;

    /** The columns of the label, as {@link Panels#labelLine} pads it. */
    private static final int LABEL_WIDTH = 11;

    /** What a key asks the app for. */
    public sealed interface Input {

        /** The window took the key; nothing for the app to do. */
        record Consumed() implements Input {}

        /** Close the window, which closes its session. */
        record Close() implements Input {}

        /** Open the copy, written to {@code path}, in place of the index. */
        record Open(String path) implements Input {}
    }

    /** An operation of the window's session. */
    public sealed interface Op extends Input {

        /** Choose {@code runtime}, with the folder as the window shows it. */
        record Choose(String runtime, String folder) implements Op {}

        /** The segments, and the norms or null for the plan's. */
        record Options(ConvertSegments segments, @Nullable ConvertNorms norms) implements Op {}

        /** The doc values to derive from terms (ADR 0166), which replans. */
        record DocValues(List<ConvertDocValues> docValues) implements Op {}

        /** Write the copy into {@code folder}. */
        record Write(String folder) implements Op {}

        /** Stop the running copy. */
        record Stop() implements Op {}

        /** From a failed copy back to the form. */
        record Back() implements Op {}
    }

    private final @Nullable Path home;
    private final LineInput input = new LineInput("");

    /** The view shown; null before the session's first. */
    private @Nullable ConvertView view;

    /** The view's folder that the line was last set to. */
    private @Nullable String shownFolder;

    /** The names that Tab found, while more than one matched; or null. */
    private @Nullable CompletionList list;

    /** The list of Ctrl+V, the doc values to derive, while it is open; or null. */
    private @Nullable DocValuesPicker picker;

    /** @param home what {@code ~} stands for in Tab's completion */
    public ConvertWindow(Words words, @Nullable Path home) {
        this.words = words;
        this.home = home;
    }

    /** The session whose view is shown; 0 before the first. */
    public long session() {
        return view == null ? 0 : view.session();
    }

    /** The view shown; null before the session's first. */
    public @Nullable ConvertView view() {
        return view;
    }

    /**
     * Shows {@code next}, unless a newer view of the same session is shown. The line takes the
     * view's folder when it changed: a default that followed the runtime, say.
     */
    public void show(ConvertView next) {
        ConvertView before = view;
        if (before != null && before.session() == next.session() && before.version() >= next.version()) {
            return;
        }
        view = next;
        if (!next.folder().equals(shownFolder)) {
            shownFolder = next.folder();
            input.set(next.folder());
            list = null;
        }
        if (next.state() != ConvertWindowState.FORM) {
            list = null;
            picker = null;
        }
    }

    /** Whether the window waits for the server: for its session, the runtimes, a plan, the start or the copy. */
    public boolean busy() {
        return view == null || view.busy();
    }

    /** What {@code key} asks for. */
    public Input handleKey(KeyEvent key) {
        ConvertView shown = view;
        if (shown == null) {
            return new Input.Consumed();
        }
        return switch (shown.state()) {
            case LOADING, STOPPED ->
                key.code() == KeyCode.ENTER || key.code() == KeyCode.ESCAPE ? new Input.Close() : new Input.Consumed();
            case DONE -> {
                if (key.code() == KeyCode.ENTER) {
                    yield shown.result()
                            .<Input>map(result -> new Input.Open(result.path()))
                            .orElse(new Input.Close());
                }
                yield key.code() == KeyCode.ESCAPE ? new Input.Close() : new Input.Consumed();
            }
            case STARTING -> new Input.Consumed();
            case RUNNING -> key.code() == KeyCode.ESCAPE ? new Op.Stop() : new Input.Consumed();
            case FAILED -> {
                if (key.code() == KeyCode.ESCAPE) {
                    yield new Input.Close();
                }
                yield key.code() == KeyCode.ENTER ? new Op.Back() : new Input.Consumed();
            }
            case FORM -> formKey(shown, key);
        };
    }

    private Input formKey(ConvertView shown, KeyEvent key) {
        DocValuesPicker choosing = picker;
        if (choosing != null) {
            if (!choosing.handleKey(key)) {
                return new Input.Consumed();
            }
            picker = null;
            return choosing.changed() ? new Op.DocValues(choosing.chosen()) : new Input.Consumed();
        }
        if (listKey(key)) {
            return new Input.Consumed();
        }
        switch (key.code()) {
            case ESCAPE -> {
                return new Input.Close();
            }
            case ENTER -> {
                if (!shown.startable() || input.text().isBlank()) {
                    return new Input.Consumed();
                }
                list = null;
                return new Op.Write(input.text());
            }
            case TAB -> {
                complete();
                return new Input.Consumed();
            }
            case CHAR -> {
                if (key.hasCtrl()) {
                    Optional<Input> choice = ctrlKey(shown, key.codePoint());
                    if (choice.isPresent()) {
                        return choice.get();
                    }
                }
            }
            default -> {}
        }
        if (input.handleKey(key, PathCompletion::componentStart) == LineInput.Edit.CHANGED) {
            CompletionList open = list;
            if (open != null && !open.narrow(input.text())) {
                list = null;
            }
        }
        return new Input.Consumed();
    }

    /** What a key does while Tab's list is open: returns whether the list took it. */
    private boolean listKey(KeyEvent key) {
        CompletionList open = list;
        if (open == null) {
            return false;
        }
        switch (key.code()) {
            case UP, DOWN, PAGE_UP, PAGE_DOWN -> open.move(key);
            case ENTER, TAB -> {
                input.set(open.chosen());
                list = null;
            }
            case ESCAPE -> list = null;
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Completes the folder as far as the names agree, and lists them if more than one matched. */
    private void complete() {
        PathCompletion.Completion completion = PathCompletion.complete(input.text(), home);
        list = completion.candidates().size() > 1 ? new CompletionList(completion, home, name -> false) : null;
        input.set(completion.input());
    }

    /**
     * Ctrl+T the next runtime, Ctrl+S the segments, Ctrl+N the norms, Ctrl+V the doc values to
     * derive; empty for the other Ctrl keys, which edit the folder.
     */
    private Optional<Input> ctrlKey(ConvertView shown, int c) {
        return switch (c) {
            case 'v' -> {
                list = null;
                picker = new DocValuesPicker(words, shown.derivable(), shown.docValues());
                yield Optional.of(new Input.Consumed());
            }
            case 't' ->
                Optional.of(nextTarget(shown)
                        .<Input>map(next -> new Op.Choose(next.runtime(), input.text()))
                        .orElse(new Input.Consumed()));
            case 's' ->
                Optional.of(new Op.Options(
                        shown.segments() == ConvertSegments.KEEP ? ConvertSegments.ONE : ConvertSegments.KEEP,
                        shown.normsChoosable() ? shown.norms() : null));
            case 'n' ->
                Optional.of(
                        shown.normsChoosable()
                                ? new Op.Options(
                                        shown.segments(),
                                        shown.norms() == ConvertNorms.COPY ? ConvertNorms.RECOMPUTE : ConvertNorms.COPY)
                                : new Input.Consumed());
            default -> Optional.empty();
        };
    }

    /** The runtime after the one chosen; empty with fewer than two. */
    private static Optional<ConvertTarget> nextTarget(ConvertView shown) {
        List<ConvertTarget> targets = shown.targets();
        if (targets.size() < 2 || shown.target().isEmpty()) {
            return Optional.empty();
        }
        int at = targets.indexOf(shown.target().get());
        return Optional.of(targets.get((at + 1) % targets.size()));
    }

    /**
     * Draws the window, centered in {@code area}. In the form, the folder's input comes first, with
     * the cursor and Tab's list under it.
     */
    public void render(Frame frame, Rect area) {
        int width = Math.clamp((long) area.width() - 4, 0, MAX_WIDTH);
        int innerWidth = Math.max(width - 2, 1);
        DocValuesPicker choosing = picker;
        ConvertWindowState state = view == null ? ConvertWindowState.LOADING : view.state();
        boolean form = state == ConvertWindowState.FORM || state == ConvertWindowState.STARTING;
        if (choosing != null && form) {
            renderPicker(frame, area, choosing, width, innerWidth);
            return;
        }
        List<Line> lines = Panels.wrap(lines(innerWidth), innerWidth);
        int inputRows = form ? 1 : 0;
        CompletionList open = form ? list : null;
        int listRows = open == null ? 0 : open.rows(area.height() - 2 - inputRows - lines.size());
        int height = Math.min(inputRows + listRows + lines.size() + 2, area.height());
        Rect popup = Panels.centered(area, width, height);
        Panels.clear(frame, popup);
        Block block =
                Panels.box().title(" " + words.t("tui-convert-title") + " ").build();
        Rect inner = block.inner(popup);
        frame.renderWidget(block, popup);
        List<Rect> parts = Layout.vertical()
                .constraints(Constraint.length(inputRows), Constraint.length(listRows), Constraint.fill())
                .split(inner);
        if (form) {
            renderInput(frame, parts.get(0), state == ConvertWindowState.FORM);
        }
        if (open != null) {
            open.render(frame, parts.get(1));
        }
        frame.renderWidget(Paragraph.from(Text.from(lines)), parts.get(2));
    }

    /** The list of Ctrl+V in place of the form, with the name being typed above it. */
    private void renderPicker(Frame frame, Rect area, DocValuesPicker choosing, int width, int innerWidth) {
        LineInput name = choosing.name();
        int inputRows = name == null ? 0 : 1;
        int rows = Math.max(area.height() - 2 - inputRows, 1);
        List<Line> lines = choosing.lines(innerWidth, rows);
        int height = Math.min(inputRows + lines.size() + 2, area.height());
        Rect popup = Panels.centered(area, width, height);
        Panels.clear(frame, popup);
        Block block =
                Panels.box().title(" " + words.t("tui-convert-title") + " ").build();
        Rect inner = block.inner(popup);
        frame.renderWidget(block, popup);
        List<Rect> parts = Layout.vertical()
                .constraints(Constraint.length(inputRows), Constraint.fill())
                .split(inner);
        if (name != null) {
            renderInput(frame, parts.get(0), name, words.t("tui-convert-dv-name"), true);
        }
        frame.renderWidget(Paragraph.from(Text.from(lines)), parts.get(1));
    }

    /** The folder's input after its label, with the cursor while it can be edited. */
    private void renderInput(Frame frame, Rect row, boolean editable) {
        renderInput(frame, row, input, words.t("common-convert-into"), editable);
    }

    /** {@code line} after {@code label}, with the cursor while it can be edited. */
    private static void renderInput(Frame frame, Rect row, LineInput line, String label, boolean editable) {
        int columns = Math.max(row.width() - LABEL_WIDTH, 1);
        LineInput.Visible visible = line.visible(columns);
        frame.renderWidget(Paragraph.from(Panels.labelLine(label, visible.text())), row);
        if (editable && row.width() > LABEL_WIDTH) {
            frame.setCursorPosition(row.x() + LABEL_WIDTH + visible.cursorColumn(), row.y());
        }
    }

    /** What the window shows, before wrapping; in the form, what comes after the folder's input. */
    List<Line> lines(int width) {
        List<Line> lines = new ArrayList<>();
        Palette palette = Palette.current();
        ConvertView shown = view;
        if (shown == null) {
            lines.add(Line.styled(words.t("common-convert-looking"), palette.muted()));
            return lines;
        }
        switch (shown.state()) {
            case LOADING -> lines.add(Line.styled(words.t("common-convert-looking"), palette.muted()));
            case FORM, STARTING -> form(shown, lines, palette, width);
            case RUNNING -> {
                lines.add(Line.from(words.text(shown.progressText()).orElse("")));
                lines.add(Line.empty());
                lines.add(hint(words.t("tui-convert-stop-hint", Arg.text("key", words.keys("Esc")))));
            }
            case STOPPED -> {
                lines.add(Line.styled(
                        words.text(shown.stoppedText()).orElse(words.t("tui-convert-stopped")), palette.warning()));
                lines.add(Line.empty());
                lines.add(hint(KeyLegend.entry(words, "Esc", "tui-key-close")));
            }
            case DONE -> {
                Optional<ConvertResult> done = shown.result();
                words.text(shown.writtenText()).ifPresent(text -> lines.add(Line.styled(text, palette.success())));
                lines.add(Line.empty());
                String close = KeyLegend.entry(words, "Esc", "tui-key-close");
                lines.add(hint(
                        done.isPresent()
                                ? KeyLegend.joined(KeyLegend.entry(words, "Enter", "tui-key-open-the-copy"), close)
                                : close));
            }
            case FAILED -> {
                lines.add(Line.styled(
                        words.text(shown.error()).orElse(words.t("common-convert-failed")), palette.error()));
                lines.add(Line.empty());
                lines.add(hint(KeyLegend.joined(
                        KeyLegend.entry(words, "Enter", "tui-key-back"),
                        KeyLegend.entry(words, "Esc", "tui-key-close"))));
            }
        }
        return lines;
    }

    private void form(ConvertView shown, List<Line> lines, Palette palette, int width) {
        List<ConvertTarget> targets = shown.targets();
        String runtime = shown.target()
                .map(target -> words.t(
                                "common-convert-target",
                                Arg.text("version", target.luceneVersion()),
                                Arg.text("runtime", target.runtime()))
                        + (targets.size() > 1
                                ? "   "
                                        + words.t(
                                                "tui-convert-next-target",
                                                Arg.text("key", words.keys("Ctrl+T")),
                                                Arg.number("count", targets.size()))
                                : ""))
                .orElse("–");
        lines.add(Panels.labelLine(words.t("common-column-lucene"), runtime));
        lines.add(Panels.labelLine(
                words.t("common-column-segments"),
                words.t(
                                shown.segments() == ConvertSegments.KEEP
                                        ? "tui-convert-segments-keep"
                                        : "tui-convert-segments-one")
                        + "   " + words.keys("Ctrl+S")));
        lines.add(Panels.labelLine(
                words.t("common-convert-norms"),
                words.text(shown.normsText()) + (shown.normsChoosable() ? "   " + words.keys("Ctrl+N") : "")));
        lines.add(Panels.labelLine(
                words.t("tui-convert-doc-values"),
                words.t(
                                "tui-convert-doc-values-count",
                                Arg.number("count", shown.docValues().size())) + "   " + words.keys("Ctrl+V")));
        for (Message docValues : shown.docValuesText()) {
            lines.add(Line.from(Span.styled("· ", palette.muted()), Span.raw(words.text(docValues))));
        }
        lines.add(Line.empty());
        Optional<ConvertPlan> plan = shown.plan();
        if (plan.isEmpty() && shown.target().isPresent() && shown.error().isEmpty()) {
            lines.add(Line.styled(words.t("common-convert-planning"), palette.muted()));
        }
        words.text(shown.planSummary()).ifPresent(summary -> lines.add(Line.from(summary)));
        for (Message change : shown.changes()) {
            lines.add(Line.styled(words.text(change), palette.warning()));
        }
        for (Message warning : shown.warnings()) {
            lines.add(Line.from(Span.styled("· ", palette.muted()), Span.raw(words.text(warning))));
        }
        for (Message planError : shown.errors()) {
            lines.add(Line.styled(words.text(planError), palette.error()));
        }
        // Without a target, the TUI's way to install the runtimes: the view's text has no keys.
        words.text(shown.error())
                .ifPresent(error -> lines.add(Line.styled(
                        targets.isEmpty()
                                ? words.t(
                                        "tui-convert-no-targets",
                                        Arg.text("error", error),
                                        Arg.text("key", words.keys("D")))
                                : error,
                        palette.error())));
        // The start's error is about the folder it was sent: once the line is another, it goes.
        if (input.text().equals(shown.folder())) {
            words.text(shown.startError()).ifPresent(error -> lines.add(Line.styled(error, palette.error())));
        }
        lines.add(Line.empty());
        String keys;
        if (shown.state() == ConvertWindowState.STARTING) {
            keys = words.t("common-starting");
        } else if (list != null) {
            keys = KeyLegend.joined(
                    KeyLegend.entry(words, "Enter", "tui-key-choose"),
                    KeyLegend.entry(words, "↑↓", "tui-key-move"),
                    KeyLegend.entry(words, "Esc", "tui-key-close"));
        } else {
            List<String> entries = new ArrayList<>();
            entries.add(words.t("tui-convert-type-folder"));
            if (shown.startable()) {
                entries.add(KeyLegend.entry(words, "Enter", "tui-key-write"));
            }
            entries.add(KeyLegend.entry(words, "Tab", "tui-key-complete"));
            entries.add(KeyLegend.entry(words, "Esc", "tui-key-cancel"));
            keys = KeyLegend.withClear(words, KeyLegend.joined(entries.toArray(String[]::new)), width);
        }
        lines.add(hint(keys));
    }

    private static Line hint(String text) {
        Style muted = Palette.current().muted();
        return Line.styled(text, muted);
    }

    @Override
    public String toString() {
        ConvertView shown = view;
        return String.format(
                Locale.ROOT,
                "ConvertWindow[%s, %s]", // not words: a debug string
                shown == null ? "starting" : shown.state(), // not words: a debug string
                shown == null ? "" : shown.index());
    }
}
