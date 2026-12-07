package io.github.mfuerstenau.leia.tui.prompt;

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
import dev.tamboui.widgets.block.Title;
import dev.tamboui.widgets.paragraph.Paragraph;
import io.github.mfuerstenau.leia.client.platform.PathCompletion;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.export.ExportKind;
import io.github.mfuerstenau.leia.protocol.app.export.ExportView;
import io.github.mfuerstenau.leia.protocol.app.export.ExportWindowState;
import io.github.mfuerstenau.leia.protocol.terms.TermDelimiter;
import io.github.mfuerstenau.leia.protocol.terms.TermExportFormat;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.KeyLegend;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The export prompts: of the terms screen (ADR 0022), for the file that the terms of a field are
 * written to, the delimiter and the format, and of the documents screen (ADR 0030), for the file
 * that a document is written to as JSON, or the clipboard, and whether its indexed terms and points
 * are rebuilt. It draws the {@link ExportView} of its session (ADR 0149), which checks the file and
 * runs the export; its keys become the session's operations. The line is the prompt's, and goes to
 * the session with Enter. The prompt shows while the export is asked for and starting; the session
 * goes on while it runs.
 */
public final class ExportPrompt {

    /** The words of the app, in its language. */
    private final Words words;

    public ExportPrompt(Words words) {
        this.words = words;
    }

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

        /** The options, each absolute, a null one unchanged. */
        record Options(
                @Nullable TermDelimiter delimiter,
                @Nullable TermExportFormat format,
                @Nullable Boolean indexedTerms) implements Op {}

        /** Export to {@code file}, as typed. */
        record Write(String file) implements Op {}

        /** Copy the document to the clipboard. */
        record Copy() implements Op {}
    }

    private final LineInput input = new LineInput("");

    /** The view shown; null before the session's first. */
    private @Nullable ExportView view;

    /** The view's file that the line was last set to. */
    private @Nullable String shownFile;

    /** The session whose view is shown; 0 before the first. */
    public long session() {
        return view == null ? 0 : view.session();
    }

    /** The view shown; null before the session's first. */
    public @Nullable ExportView view() {
        return view;
    }

    /** The line as typed. */
    public String input() {
        return input.text();
    }

    /**
     * Shows {@code next}, unless a newer view of the same session is shown. The line takes the view's
     * file when it changed: the default, at first.
     */
    public void show(ExportView next) {
        ExportView before = view;
        if (before != null && before.session() == next.session() && before.version() >= next.version()) {
            return;
        }
        view = next;
        if (!next.file().equals(shownFile)) {
            shownFile = next.file();
            input.set(next.file());
        }
    }

    /** Whether the prompt is shown: until the export runs, or ends without having run. */
    public boolean prompting() {
        return view == null || view.state() == ExportWindowState.FORM || view.state() == ExportWindowState.STARTING;
    }

    /** Whether the prompt waits for its session: for its first view, or the export to start. */
    public boolean busy() {
        return view == null || view.busy();
    }

    /** The view's error, while it is about the file as typed; else null. */
    public @Nullable String error() {
        ExportView shown = view;
        if (shown == null || shown.error().isEmpty()) {
            return null;
        }
        if (shown.state() == ExportWindowState.FORM && !input.text().equals(shown.file())) {
            return null;
        }
        String error = words.text(shown.error().get());
        return shown.overwriteQuestion() && shown.state() == ExportWindowState.FORM
                ? words.t("tui-export-overwrite", Arg.text("error", error), Arg.text("key", "⏎"))
                : error;
    }

    /** What {@code key} asks for. */
    public Input handleKey(KeyEvent key) {
        ExportView shown = view;
        if (shown == null || shown.busy() || shown.state() != ExportWindowState.FORM) {
            return new Input.Consumed();
        }
        boolean terms = shown.kind() == ExportKind.TERMS;
        switch (key.code()) {
            case ESCAPE -> {
                return new Input.Close();
            }
            case ENTER -> {
                if (!input.text().isBlank()) {
                    return new Op.Write(input.text());
                }
            }
            case TAB -> {
                if (terms) {
                    return new Op.Options(next(shown.delimiter().orElse(TermDelimiter.TAB)), null, null);
                }
                return shown.rebuilds() ? new Op.Options(null, null, !shown.indexedTerms()) : new Input.Consumed();
            }
            case CHAR -> {
                if (key.hasCtrl() && key.codePoint() == 'y') {
                    return terms ? new Input.Consumed() : new Op.Copy();
                }
                if (key.hasCtrl() && key.codePoint() == 'f') {
                    if (!terms) {
                        return new Input.Consumed();
                    }
                    TermExportFormat format = shown.format().orElse(TermExportFormat.LUKE);
                    return new Op.Options(
                            null,
                            format == TermExportFormat.LUKE ? TermExportFormat.FULL : TermExportFormat.LUKE,
                            null);
                }
            }
            default -> {}
        }
        input.handleKey(key, PathCompletion::componentStart);
        return new Input.Consumed();
    }

    /** The delimiter after {@code delimiter}: tab, comma, space. */
    private static TermDelimiter next(TermDelimiter delimiter) {
        return switch (delimiter) {
            case TAB -> TermDelimiter.COMMA;
            case COMMA -> TermDelimiter.SPACE;
            case SPACE -> TermDelimiter.TAB;
        };
    }

    /** A delimiter of the terms in words. */
    private String delimiterName(TermDelimiter delimiter) {
        return words.t(
                switch (delimiter) {
                    case TAB -> "common-export-delimiter-tab";
                    case COMMA -> "common-export-delimiter-comma";
                    case SPACE -> "common-export-delimiter-space";
                });
    }

    /** Draws the popup, centered in {@code area}. */
    public void render(Frame frame, Rect area) {
        int width = Math.clamp((long) area.width() - 4, 0, MAX_WIDTH);
        int innerWidth = Math.max(width - 2, 1);
        ExportView shown = view;
        String error = error();
        boolean question = shown != null && shown.overwriteQuestion() && error != null;
        List<Line> errorLines = error == null ? List.of() : errorLines(error, question, innerWidth);
        String title = " " + words.t("common-export-title") + " ";
        String choice = " ";
        String cancel = KeyLegend.entry(words, "Esc", "tui-key-cancel");
        String export = KeyLegend.entry(words, "Enter", "tui-key-export");
        String keys = cancel;
        if (shown != null && shown.kind() == ExportKind.TERMS) {
            title = " "
                    + words.t(
                            "common-export-title-terms",
                            Arg.text("field", shown.field().orElse(""))) + " ";
            String format = shown.format().orElse(TermExportFormat.LUKE) == TermExportFormat.FULL
                    ? words.t("common-export-format-full")
                    : words.t("common-export-format-luke");
            choice = " "
                    + words.t(
                            "tui-export-terms-choice",
                            Arg.text("delimiter-key", words.keys("Tab")),
                            Arg.text(
                                    "delimiter", delimiterName(shown.delimiter().orElse(TermDelimiter.TAB))),
                            Arg.text("format-key", words.keys("Ctrl+F")),
                            Arg.text("format", format))
                    + " ";
            keys = KeyLegend.joined(
                    export,
                    KeyLegend.entry(words, "Tab", "tui-key-delimiter"),
                    KeyLegend.entry(words, "Ctrl+F", "tui-key-format"),
                    cancel);
        } else if (shown != null) {
            title = " "
                    + words.t(
                            "common-export-title-document",
                            Arg.text("doc", String.valueOf(shown.docId().orElse(0))))
                    + " ";
            String indexedTerms = shown.indexedTerms() ? words.t("tui-open-on") : words.t("tui-open-off");
            choice = shown.rebuilds()
                    ? " "
                            + words.t(
                                    "tui-export-terms-and-points",
                                    Arg.text("key", words.keys("Tab")),
                                    Arg.text("state", indexedTerms))
                            + " "
                    : " " + words.t("tui-export-terms-and-points-off") + " ";
            String copy = KeyLegend.entry(words, "Ctrl+Y", "tui-key-copy");
            keys = shown.rebuilds()
                    ? KeyLegend.joined(export, copy, KeyLegend.entry(words, "Tab", "tui-key-terms-and-points"), cancel)
                    : KeyLegend.joined(export, copy, cancel);
        }
        String hint = busy() ? words.t("tui-export-exporting") : KeyLegend.withClear(words, keys, innerWidth);
        // A language's legend may be wider than the popup: it wraps between its entries.
        List<String> hintLines = KeyLegend.wrapped(hint, innerWidth);
        // Input, error, hint, and the top and bottom border.
        int height = Math.min(1 + errorLines.size() + hintLines.size() + 2, area.height());
        Rect popup = Panels.centered(area, width, height);
        Panels.clear(frame, popup);
        Block block = Panels.box()
                .title(title)
                .titleBottom(Title.from(Line.from(choice)).right())
                .build();
        Rect inner = block.inner(popup);
        frame.renderWidget(block, popup);

        List<Rect> parts = Layout.vertical()
                .constraints(Constraint.length(1), Constraint.fill(), Constraint.length(hintLines.size()))
                .split(inner);
        Rect inputArea = parts.get(0);
        LineInput.Visible visible = input.visible(inputArea.width());
        frame.renderWidget(Paragraph.from(Line.from(visible.text())), inputArea);
        if (!busy()) {
            frame.setCursorPosition(inputArea.x() + visible.cursorColumn(), inputArea.y());
        }
        if (!errorLines.isEmpty()) {
            frame.renderWidget(Paragraph.from(Text.from(errorLines)), parts.get(1));
        }
        frame.renderWidget(
                Paragraph.from(Text.from(hintLines.stream()
                        .map(line ->
                                Line.from(Span.styled(line, Palette.current().muted())))
                        .toList())),
                parts.get(2));
    }

    /** The error in red, or the question whether to overwrite in yellow, wrapped at {@code width}. */
    private static List<Line> errorLines(String error, boolean question, int width) {
        Style style = question ? Palette.current().warning() : Palette.current().error();
        return Panels.wrap(List.of(Line.styled(error, style)), width);
    }
}
