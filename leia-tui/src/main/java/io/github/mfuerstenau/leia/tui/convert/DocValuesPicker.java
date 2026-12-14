package io.github.mfuerstenau.leia.tui.convert;

import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDerivable;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTermEncoding;
import io.github.mfuerstenau.leia.tui.prompt.LineInput;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.KeyLegend;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The list of Ctrl+V in the window of {@code W} (ADR 0166): the fields that doc values can be derived
 * from, each with the kind chosen, if any, and the name to write them under. Space and the arrows
 * change a field's kind among those its terms allow, Enter names it, Esc hands the choice back. A
 * name is typed on the window's input row, which shows the folder otherwise.
 */
final class DocValuesPicker {

    /** A field's choice: its kind, null for none, and the name to write it under, null for its own. */
    private record Choice(
            @Nullable ConvertDocValuesKind kind, @Nullable String into) {}

    private final Words words;
    private final List<ConvertDerivable> rows;
    private final Map<String, Choice> choices = new HashMap<>();

    /** The doc values asked for of fields that aren't rows, which the choice keeps. */
    private final List<ConvertDocValues> others = new ArrayList<>();

    private final List<ConvertDocValues> before;
    private int cursor;
    private int top;

    /** The name being typed for the row at the cursor; null while none is. */
    private @Nullable LineInput name;

    DocValuesPicker(Words words, List<ConvertDerivable> rows, List<ConvertDocValues> chosen) {
        this.words = words;
        this.rows = List.copyOf(rows);
        this.before = List.copyOf(chosen);
        for (ConvertDocValues request : chosen) {
            boolean row = rows.stream().anyMatch(derivable -> derivable.field().equals(request.field()));
            if (row && !choices.containsKey(request.field())) {
                choices.put(
                        request.field(),
                        new Choice(request.kind(), request.into().orElse(null)));
            } else {
                others.add(request);
            }
        }
    }

    /** The kinds that doc values of terms of {@code encoding} can be, the likeliest first. */
    static List<ConvertDocValuesKind> kinds(ConvertTermEncoding encoding) {
        return switch (encoding) {
            case TEXT ->
                List.of(
                        ConvertDocValuesKind.SORTED,
                        ConvertDocValuesKind.LONG,
                        ConvertDocValuesKind.INT,
                        ConvertDocValuesKind.DOUBLE,
                        ConvertDocValuesKind.FLOAT);
            case TRIE_INT -> List.of(ConvertDocValuesKind.INT, ConvertDocValuesKind.FLOAT);
            case TRIE_LONG -> List.of(ConvertDocValuesKind.LONG, ConvertDocValuesKind.DOUBLE);
        };
    }

    /** The doc values chosen: the rows' in their order, then those of other fields as they were. */
    List<ConvertDocValues> chosen() {
        List<ConvertDocValues> chosen = new ArrayList<>();
        for (ConvertDerivable row : rows) {
            Choice choice = choices.get(row.field());
            if (choice != null && choice.kind() != null) {
                chosen.add(new ConvertDocValues(row.field(), choice.kind(), choice.into()));
            }
        }
        chosen.addAll(others);
        return List.copyOf(chosen);
    }

    /** Whether the choice differs from the one the list opened with. */
    boolean changed() {
        return !chosen().equals(before);
    }

    /** The name being typed; null while none is. */
    @Nullable
    LineInput name() {
        return name;
    }

    /** What a key does: returns whether the list is done, which Esc says outside a name. */
    boolean handleKey(KeyEvent key) {
        LineInput typing = name;
        if (typing != null) {
            switch (key.code()) {
                case ENTER -> {
                    String typed = typing.text().strip();
                    ConvertDerivable row = rows.get(cursor);
                    Choice choice = choices.get(row.field());
                    if (choice != null) {
                        choices.put(
                                row.field(),
                                new Choice(choice.kind(), typed.isEmpty() || typed.equals(row.field()) ? null : typed));
                    }
                    name = null;
                }
                case ESCAPE -> name = null;
                default -> typing.handleKey(key, LineInput::wordStart);
            }
            return false;
        }
        if (rows.isEmpty()) {
            return key.code() == KeyCode.ESCAPE || key.code() == KeyCode.ENTER;
        }
        switch (key.code()) {
            case ESCAPE -> {
                return true;
            }
            case UP -> cursor = Math.max(cursor - 1, 0);
            case DOWN -> cursor = Math.min(cursor + 1, rows.size() - 1);
            case PAGE_UP -> cursor = Math.max(cursor - 10, 0);
            case PAGE_DOWN -> cursor = Math.min(cursor + 10, rows.size() - 1);
            case RIGHT -> step(1);
            case LEFT -> step(-1);
            case DELETE, BACKSPACE -> choices.remove(rows.get(cursor).field());
            case ENTER -> {
                Choice choice = choices.get(rows.get(cursor).field());
                if (choice != null && choice.kind() != null) {
                    name = new LineInput(choice.into() == null ? "" : choice.into());
                }
            }
            case CHAR -> {
                if (key.codePoint() == ' ' && !key.hasCtrl()) {
                    step(1);
                }
            }
            default -> {}
        }
        return false;
    }

    /** The kind of the row at the cursor, {@code by} further among none and its kinds. */
    private void step(int by) {
        ConvertDerivable row = rows.get(cursor);
        List<ConvertDocValuesKind> kinds = kinds(row.encoding());
        Choice choice = choices.get(row.field());
        int at = choice == null || choice.kind() == null ? -1 : kinds.indexOf(choice.kind());
        int next = Math.floorMod(at + 1 + by, kinds.size() + 1) - 1;
        if (next < 0) {
            choices.remove(row.field());
        } else {
            choices.put(row.field(), new Choice(kinds.get(next), choice == null ? null : choice.into()));
        }
    }

    /** The list as lines, at most {@code height} of them, {@code width} columns wide. */
    List<Line> lines(int width, int height) {
        Palette palette = Palette.current();
        List<Line> lines = new ArrayList<>();
        lines.add(Line.styled(words.t("tui-convert-dv-title"), palette.heading()));
        if (rows.isEmpty()) {
            lines.add(Line.styled(words.t("tui-convert-dv-nothing"), palette.muted()));
            lines.add(Line.empty());
            lines.add(Line.styled(KeyLegend.entry(words, "Esc", "tui-key-back"), palette.muted()));
            return lines;
        }
        int visible = Math.max(height - 3, 1);
        if (cursor < top) {
            top = cursor;
        } else if (cursor >= top + visible) {
            top = cursor - visible + 1;
        }
        int fieldWidth = Math.min(
                rows.stream().mapToInt(row -> row.field().length()).max().orElse(0), Math.max(width / 3, 8));
        for (int i = top; i < Math.min(rows.size(), top + visible); i++) {
            lines.add(row(rows.get(i), i == cursor, fieldWidth, palette));
        }
        lines.add(Line.empty());
        String keys = name != null
                ? KeyLegend.joined(
                        words.t("tui-convert-dv-type-name"),
                        KeyLegend.entry(words, "Enter", "tui-key-done"),
                        KeyLegend.entry(words, "Esc", "tui-key-cancel"))
                : KeyLegend.joined(
                        KeyLegend.entry(words, "Space", "tui-key-change"),
                        KeyLegend.entry(words, "Enter", "tui-key-name"),
                        KeyLegend.entry(words, "Del", "tui-key-none"),
                        KeyLegend.entry(words, "Esc", "tui-key-done"));
        lines.add(Line.styled(keys, palette.muted()));
        return lines;
    }

    private Line row(ConvertDerivable row, boolean selected, int fieldWidth, Palette palette) {
        Choice choice = choices.get(row.field());
        ConvertDocValuesKind kind = choice == null ? null : choice.kind();
        List<Span> spans = new ArrayList<>();
        spans.add(Span.raw(selected ? "› " : "  "));
        spans.add(Span.styled(pad(row.field(), fieldWidth), selected ? palette.selection() : palette.label()));
        spans.add(Span.raw("  "));
        spans.add(
                kind == null
                        ? Span.styled(pad("–", 6), palette.muted())
                        : Span.raw(pad(kind.name(), 6))); // not words: Lucene's notation
        String into = choice == null ? null : choice.into();
        if (kind != null && into != null) {
            spans.add(Span.raw("  → " + into));
        }
        spans.add(Span.styled(
                "  "
                        + words.t(
                                "tui-convert-dv-terms",
                                Arg.text("encoding", row.encoding().name().toLowerCase(Locale.ROOT)),
                                Arg.text("values", row.values().name().toLowerCase(Locale.ROOT))),
                palette.muted()));
        return Line.from(spans);
    }

    /** {@code text} cut or padded to {@code width} columns. */
    private static String pad(String text, int width) {
        if (text.length() > width) {
            return text.substring(0, Math.max(width - 1, 0)) + "…";
        }
        return text + " ".repeat(width - text.length());
    }
}
