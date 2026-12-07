package io.github.mfuerstenau.leia.tui.runtimes;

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
import io.github.mfuerstenau.leia.client.runtimes.Mirrors;
import io.github.mfuerstenau.leia.protocol.app.runtimes.MirrorInfo;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesRetryMirror;
import io.github.mfuerstenau.leia.tui.prompt.LineInput;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.KeyLegend;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import io.github.mfuerstenau.leia.tui.widgets.Selection;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;

/**
 * The list of mirrors in the window of {@code D} (ADR 0124), to choose the one to download from, or
 * to retry a failed download from: a row per mirror, with the reason it failed if it did, and a last
 * row that takes a URL of the user's own.
 */
final class MirrorPicker {

    /** The words of the app, in its language. */
    private final Words words;

    /** What a key did to the picker. */
    sealed interface Result {}

    /** Nothing for the window to do. */
    record Nothing() implements Result {}

    /** The user chose the mirror of {@code uri}: one of the list's, or a URL of the user's own. */
    record Chosen(String uri) implements Result {}

    /** Esc on the list. */
    record Back() implements Result {}

    private final List<MirrorInfo> mirrors;
    private final Map<String, String> failed;
    private int cursor;
    private @Nullable LineInput input;
    private @Nullable String problem;

    /**
     * @param mirrors the mirrors, in order
     * @param failed why the mirrors that failed did, by their URIs
     * @param cursor the row the cursor starts on
     */
    MirrorPicker(Words words, List<MirrorInfo> mirrors, Map<String, String> failed, int cursor) {
        this.words = words;
        this.mirrors = List.copyOf(mirrors);
        this.failed = new LinkedHashMap<>(failed);
        this.cursor = Math.clamp(cursor, 0, Math.max(this.mirrors.size() - 1, 0));
    }

    /** A picker of the mirrors to retry a download from, with the cursor on {@code first}. */
    static MirrorPicker afterFailures(Words words, List<RuntimesRetryMirror> mirrors, int first) {
        Map<String, String> failed = new LinkedHashMap<>();
        mirrors.forEach(each ->
                each.failure().ifPresent(reason -> failed.put(each.mirror().uri(), words.text(reason))));
        return new MirrorPicker(
                words, mirrors.stream().map(RuntimesRetryMirror::mirror).toList(), failed, first);
    }

    /** Whether a URL is typed now. */
    boolean typing() {
        return input != null;
    }

    /** The keys for the legend. */
    String keys() {
        return typing()
                ? KeyLegend.legend(
                                KeyLegend.entry(words, "⏎", "tui-key-use"),
                                KeyLegend.entry(words, "Esc", "tui-key-back"),
                                KeyLegend.clear(words))
                        .strip()
                : KeyLegend.legend(
                                KeyLegend.entry(words, "↑↓", "tui-key-move"),
                                KeyLegend.entry(words, "⏎", "tui-key-choose"),
                                KeyLegend.entry(words, "u", "tui-key-own-url"))
                        .strip();
    }

    Result handleKey(KeyEvent key) {
        if (input != null) {
            return typed(key);
        }
        if (key.code() == KeyCode.ESCAPE || key.isChar('q')) {
            return new Back();
        }
        if (key.isChar('u') || (key.code() == KeyCode.ENTER && cursor == mirrors.size())) {
            input = new LineInput("https://"); // not words: a URL's start
            problem = null;
            return new Nothing();
        }
        if (key.code() == KeyCode.ENTER) {
            return new Chosen(mirrors.get(cursor).uri());
        }
        OptionalInt moved = Selection.moved(cursor, mirrors.size() + 1, key);
        if (moved.isPresent()) {
            cursor = moved.getAsInt();
        }
        return new Nothing();
    }

    private Result typed(KeyEvent key) {
        LineInput typing = input;
        if (typing == null) {
            return new Nothing();
        }
        if (key.code() == KeyCode.ESCAPE) {
            input = null;
            problem = null;
            return new Nothing();
        }
        if (key.code() == KeyCode.ENTER) {
            String url = typing.text().strip();
            problem = Mirrors.check(url).map(words::text).orElse(null);
            if (problem != null) {
                return new Nothing();
            }
            input = null;
            return new Chosen(url);
        }
        if (typing.handleKey(key, LineInput::wordStart) == LineInput.Edit.CHANGED) {
            problem = null;
        }
        return new Nothing();
    }

    /** Draws the list, and below it the URL being typed and why it was refused. */
    void render(Frame frame, Rect area, String title) {
        int inputHeight = input == null ? 0 : 3 + (problem != null ? 1 : 0);
        List<Rect> parts = Layout.vertical()
                .constraints(Constraint.fill(), Constraint.length(inputHeight))
                .split(area);
        Block block = Panels.panel(title, input == null);
        Rect inner = block.inner(parts.get(0));
        List<Line> rows = new ArrayList<>();
        for (int i = 0; i <= mirrors.size(); i++) {
            rows.add(row(i));
        }
        int top = Math.max(cursor - Math.max(inner.height() - 1, 0), 0);
        frame.renderWidget(
                Paragraph.builder()
                        .text(Text.from(rows.subList(Math.min(top, rows.size()), rows.size())))
                        .block(block)
                        .build(),
                parts.get(0));
        if (input == null) {
            return;
        }
        Block inputBlock = Panels.panel(" " + words.t("tui-runtimes-mirror-url") + " ", true);
        Rect inputArea = parts.get(1);
        Rect field = new Rect(inputArea.x(), inputArea.y(), inputArea.width(), Math.min(3, inputArea.height()));
        Rect fieldInner = inputBlock.inner(field);
        frame.renderWidget(inputBlock, field);
        LineInput.Visible visible = input.visible(fieldInner.width());
        frame.renderWidget(Paragraph.from(Line.from(visible.text())), fieldInner);
        frame.setCursorPosition(fieldInner.x() + visible.cursorColumn(), fieldInner.y());
        Optional.ofNullable(problem)
                .ifPresent(text -> frame.renderWidget(
                        Paragraph.from(Line.styled(text, Palette.current().error())),
                        new Rect(inputArea.x(), inputArea.y() + 3, inputArea.width(), 1)));
    }

    private Line row(int i) {
        boolean selected = i == cursor && input == null;
        Style highlight = selected ? Panels.highlight(true) : Style.EMPTY;
        if (i == mirrors.size()) {
            return Line.from(Span.styled(
                    words.t("tui-runtimes-own-url"),
                    highlight.patch(Palette.current().muted())));
        }
        MirrorInfo mirror = mirrors.get(i);
        List<Span> spans = new ArrayList<>();
        String reason = failed.get(mirror.uri());
        spans.add(Span.styled((reason != null ? "✗ " : "  ") + mirror.name(), highlight));
        spans.add(Span.styled(
                " · " + mirror.uri() + words.t("common-mirror-origin", Mirrors.originArg(mirror.origin())),
                Palette.current().muted()));
        if (reason != null) {
            spans.add(Span.styled(" · " + reason, Palette.current().error()));
        }
        return Line.from(spans);
    }

    /** The text of each row, for the tests. */
    List<String> rowTexts() {
        List<String> texts = new ArrayList<>();
        for (int i = 0; i <= mirrors.size(); i++) {
            StringBuilder text = new StringBuilder();
            row(i).spans().forEach(span -> text.append(span.content()));
            texts.add(text.toString());
        }
        return texts;
    }

    /** Why the typed URL was refused. */
    Optional<String> problem() {
        return Optional.ofNullable(problem);
    }
}
