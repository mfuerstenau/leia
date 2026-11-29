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
import io.github.mfuerstenau.leia.client.export.ExportModel;
import io.github.mfuerstenau.leia.client.platform.PathCompletion;
import io.github.mfuerstenau.leia.protocol.terms.TermExportFormat;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.KeyLegend;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The export prompts: of the terms screen (ADR 0022), for the file that the terms of a field are
 * written to and the delimiter, and of the documents screen (ADR 0030), for the file that a
 * document is written to as JSON and whether its indexed terms and points are rebuilt. What is
 * exported, and the check of the file, is leia-client's {@link ExportModel} (ADR 0136); this class
 * keeps the line editor, the keys and the drawing.
 */
public final class ExportPrompt {

    /** The popup is at most this wide, borders included. */
    private static final int MAX_WIDTH = 100;

    /** What a key did to the prompt. */
    public sealed interface Event {}

    /** Nothing for the caller to do. */
    public record Nothing() implements Event {}

    /** Start the export. */
    public record Submit(ExportModel.Request request) implements Event {}

    /** Esc: close the prompt. */
    public record Cancel() implements Event {}

    private final ExportModel model;
    private final LineInput input;

    private ExportPrompt(ExportModel model) {
        this.model = model;
        this.input = new LineInput(model.file());
    }

    /** The prompt for the terms of {@code field}, prefilled with {@code terms_<field>_<UTC time>.out}. */
    public static ExportPrompt terms(String field, @Nullable Path home, @Nullable Path cwd) {
        return new ExportPrompt(ExportModel.terms(field, home, cwd));
    }

    /**
     * The prompt for document {@code docId}, prefilled with {@code doc-<id>.json}, with its indexed
     * terms rebuilt if the index {@code rebuilds} them; otherwise they stay off (ADR 0044). It never
     * writes into {@code indexDirs}.
     */
    public static ExportPrompt document(
            int docId, List<String> indexDirs, boolean rebuilds, @Nullable Path home, @Nullable Path cwd) {
        return new ExportPrompt(ExportModel.document(docId, indexDirs, rebuilds, home, cwd));
    }

    public String input() {
        return input.text();
    }

    public Optional<String> error() {
        return Optional.ofNullable(model.error());
    }

    public boolean busy() {
        return model.busy();
    }

    public void setBusy() {
        model.setBusy();
    }

    /** Shows why the export couldn't start; the prompt can be edited again. */
    public void setError(String error) {
        model.setError(error);
    }

    public Event handleKey(KeyEvent key) {
        if (model.busy()) {
            return new Nothing();
        }
        switch (key.code()) {
            case ESCAPE -> {
                return new Cancel();
            }
            case ENTER -> {
                if (!input.text().isBlank()) {
                    return model.submit().<Event>map(Submit::new).orElse(new Nothing());
                }
            }
            case TAB -> {
                model.nextOption();
                return new Nothing();
            }
            case CHAR -> {
                if (key.hasCtrl() && key.codePoint() == 'y') {
                    return model.toClipboard().<Event>map(Submit::new).orElse(new Nothing());
                }
                if (key.hasCtrl() && key.codePoint() == 'f') {
                    model.toggleFormat();
                    return new Nothing();
                }
            }
            default -> {}
        }
        if (input.handleKey(key, PathCompletion::componentStart) == LineInput.Edit.CHANGED) {
            model.setFile(input.text());
        }
        return new Nothing();
    }

    /** Draws the popup, centered in {@code area}. */
    public void render(Frame frame, Rect area) {
        int width = Math.clamp((long) area.width() - 4, 0, MAX_WIDTH);
        int innerWidth = Math.max(width - 2, 1);
        String error = model.error();
        List<Line> errorLines = error == null ? List.of() : errorLines(error, model.asksToOverwrite(), innerWidth);
        // Input, error, hint, and the top and bottom border.
        int height = Math.min(1 + errorLines.size() + 1 + 2, area.height());
        Rect popup = Panels.centered(area, width, height);
        Panels.clear(frame, popup);
        String title;
        String choice;
        String keys;
        switch (model.kind()) {
            case ExportModel.Kind.Terms terms -> {
                title = " Export the terms of " + terms.field() + " ";
                choice = " Tab delimiter: " + ExportModel.delimiterName(terms.delimiter()) + " · Ctrl+F format: "
                        + (terms.format() == TermExportFormat.FULL ? "full" : "Luke") + " ";
                keys = "Enter export   Tab delimiter   Ctrl+F format   Esc cancel";
            }
            case ExportModel.Kind.Document document -> {
                title = " Export document " + document.docId() + " as JSON ";
                String indexedTerms = document.indexedTerms() ? "on" : "off";
                choice = document.rebuilds()
                        ? " Tab terms and points: " + indexedTerms + " "
                        : " Terms and points: off ";
                keys = document.rebuilds()
                        ? "Enter export   Ctrl+Y copy   Tab terms and points   Esc cancel"
                        : "Enter export   Ctrl+Y copy   Esc cancel";
            }
        }
        Block block = Panels.box()
                .title(title)
                .titleBottom(Title.from(Line.from(choice)).right())
                .build();
        Rect inner = block.inner(popup);
        frame.renderWidget(block, popup);

        List<Rect> parts = Layout.vertical()
                .constraints(Constraint.length(1), Constraint.fill(), Constraint.length(1))
                .split(inner);
        Rect inputArea = parts.get(0);
        LineInput.Visible visible = input.visible(inputArea.width());
        frame.renderWidget(Paragraph.from(Line.from(visible.text())), inputArea);
        if (!model.busy()) {
            frame.setCursorPosition(inputArea.x() + visible.cursorColumn(), inputArea.y());
        }
        if (!errorLines.isEmpty()) {
            frame.renderWidget(Paragraph.from(Text.from(errorLines)), parts.get(1));
        }
        String hint = model.busy()
                ? "Exporting…"
                : KeyLegend.withClear(keys, parts.get(2).width());
        frame.renderWidget(
                Paragraph.from(Line.from(Span.styled(hint, Palette.current().muted()))), parts.get(2));
    }

    /** The error in red, or the question whether to overwrite in yellow, wrapped at {@code width}. */
    private static List<Line> errorLines(String error, boolean question, int width) {
        Style style = question ? Palette.current().warning() : Palette.current().error();
        return Panels.wrap(List.of(Line.styled(error, style)), width);
    }
}
