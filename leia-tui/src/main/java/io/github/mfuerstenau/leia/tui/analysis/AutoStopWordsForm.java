package io.github.mfuerstenau.leia.tui.analysis;

import dev.tamboui.layout.Rect;
import dev.tamboui.terminal.Frame;
import dev.tamboui.text.Line;
import dev.tamboui.tui.event.KeyEvent;
import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.analysis.AutoStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.FieldStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.StartAutoStopWordsParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisStopWords;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.Form;
import io.github.mfuerstenau.leia.tui.widgets.KeyLegend;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The popup that finds auto stop words (ADR 0039): the terms of fields in more documents than a
 * threshold, as Lucene's {@code QueryAutoStopWordAnalyzer} finds them. It picks the threshold, a
 * percentage of the documents or a document frequency, and the fields, none for every indexed one.
 * Enter runs the search as a job, Esc stops it; the words it finds become the analysis screen's, and
 * the popup shows how many each field has. The search is the analysis screen's session's (ADR 0144
 * §5): the popup chooses its settings and draws it, as each view brings it.
 */
// The rows of the form are in the order Row declares them, from the top
@SuppressWarnings("EnumOrdinal")
public final class AutoStopWordsForm {

    /** The words of the app, in its language. */
    private final Words words;

    /** Lucene's default: a term in more than 40 % of the documents. */
    static final int DEFAULT_PERCENT = 40;

    private static final int WIDTH = 72;

    /** The longest list of words shown for a field. */
    private static final int SHOWN_WORDS = 200;

    /** What a key did. */
    public sealed interface Event {

        /** Nothing for the screen to do. */
        record None() implements Event {}

        /** The popup closes. */
        record Close() implements Event {}

        /** Start the search with these params. */
        record Start(StartAutoStopWordsParams params) implements Event {}

        /** Stop the running job. */
        record Stop() implements Event {}

        /** The words found are dropped. */
        record Clear() implements Event {}
    }

    private enum Row {
        KIND,
        VALUE
    }

    private final List<String> fields;
    private final List<Boolean> chosen;

    /** The search as the analysis screen's last view showed it. */
    private AnalysisStopWords search;

    /** Why the open index can't find auto stop words; null if it can. */
    private final @Nullable String unsupported;

    private boolean percent = true;
    private int percentValue = DEFAULT_PERCENT;
    private int docFreqValue = 1;

    private int selected;

    private @Nullable String listed;

    /**
     * The popup for {@code fields}, the indexed fields of the open index, with the search as the view
     * shows it, and why the index can't find auto stop words, null if it can.
     */
    public AutoStopWordsForm(Words words, List<String> fields, AnalysisStopWords search, @Nullable String unsupported) {
        this.words = words;
        this.fields = List.copyOf(fields);
        this.chosen = new ArrayList<>(Collections.nCopies(fields.size(), false));
        this.search = search;
        this.unsupported = unsupported;
        AutoStopWords found = search.found().orElse(null);
        // The fields of the words found before, unless that was every field.
        if (found != null && found.fields().size() < this.fields.size()) {
            found.fields().forEach(field -> {
                int index = this.fields.indexOf(field.field());
                if (index >= 0) {
                    chosen.set(index, true);
                }
            });
        }
    }

    /** The search as the analysis screen's view shows it now. */
    public void show(AnalysisStopWords next) {
        search = next;
    }

    StartAutoStopWordsParams params() {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < fields.size(); i++) {
            if (chosen.get(i).booleanValue()) {
                names.add(fields.get(i));
            }
        }
        return AnalysisSettings.autoStopWords(names, percent, percentValue, docFreqValue);
    }

    /** The job of the search has started. */
    public Event handleKey(KeyEvent key) {
        int last = 1 + fields.size();
        switch (key.code()) {
            case ESCAPE -> {
                return escape();
            }
            case ENTER -> {
                return start();
            }
            case UP -> selected = Math.max(selected - 1, 0);
            case DOWN -> selected = Math.min(selected + 1, last);
            case HOME -> selected = 0;
            case END -> selected = last;
            case LEFT, RIGHT -> change();
            case BACKSPACE -> {
                if (selected == Row.VALUE.ordinal()) {
                    setValue(value() / 10);
                }
            }
            case CHAR -> {
                return charKey(key.codePoint(), last);
            }
            default -> {}
        }
        return new Event.None();
    }

    /** Esc stops the running job, or else closes the form. */
    private Event escape() {
        return search.running() ? new Event.Stop() : new Event.Close();
    }

    private Event start() {
        return search.running() || unsupported != null ? new Event.None() : new Event.Start(params());
    }

    private Event charKey(int c, int last) {
        if (selected == Row.VALUE.ordinal() && c >= '0' && c <= '9') {
            setValue(Form.typeDigit(value(), (char) c, percent ? 100 : Integer.MAX_VALUE));
            return new Event.None();
        }
        switch (c) {
            case 'k' -> selected = Math.max(selected - 1, 0);
            case 'j' -> selected = Math.min(selected + 1, last);
            case ' ' -> change();
            case 'a' -> Collections.fill(chosen, true);
            case 'n' -> Collections.fill(chosen, false);
            case 'v' -> {
                String field = selectedField().orElse(null);
                listed = Objects.equals(field, listed) ? null : field;
            }
            case 'd' -> {
                if (!search.running() && search.found().isPresent()) {
                    listed = null;
                    return new Event.Clear();
                }
            }
            default -> {}
        }
        return new Event.None();
    }

    private Optional<String> selectedField() {
        int index = selected - 2;
        return index >= 0 && index < fields.size() ? Optional.of(fields.get(index)) : Optional.empty();
    }

    private void change() {
        if (selected == Row.KIND.ordinal()) {
            percent = !percent;
        } else if (selected > Row.VALUE.ordinal()) {
            int index = selected - 2;
            chosen.set(index, !chosen.get(index));
        }
    }

    private int value() {
        return percent ? percentValue : docFreqValue;
    }

    private void setValue(int value) {
        if (percent) {
            percentValue = value;
        } else {
            docFreqValue = value;
        }
    }

    /** The keys for the footer while the popup is open. */
    public String keys() {
        if (search.running()) {
            return KeyLegend.legend(KeyLegend.entry(words, "Esc", "tui-key-stop"));
        }
        return KeyLegend.legend(
                KeyLegend.entry(words, "⏎", "tui-key-find"),
                KeyLegend.entry(words, "Esc", "tui-key-close"),
                KeyLegend.entry(words, "↑↓", "tui-key-select"),
                KeyLegend.entry(words, "Space", "tui-key-change"),
                KeyLegend.entry(words, "0–9", "tui-key-value"),
                KeyLegend.entry(words, "a", "tui-key-all"),
                KeyLegend.entry(words, "n", "tui-key-none"),
                KeyLegend.entry(words, "v", "tui-key-words"),
                KeyLegend.entry(words, "d", "tui-key-drop"));
    }

    public void render(Frame frame, Rect area) {
        List<Line> lines = new ArrayList<>();
        lines.add(Form.row(
                words.t("tui-stop-words-threshold"),
                words.t(percent ? "common-stop-words-percent" : "tui-stop-words-doc-freq"),
                selected == Row.KIND.ordinal()));
        lines.add(Form.row(
                words.t(percent ? "tui-stop-words-more-than-percent" : "tui-stop-words-more-than-docs"),
                Integer.toString(value()),
                selected == Row.VALUE.ordinal()));
        lines.add(Line.empty());
        boolean none = !chosen.contains(true);
        lines.add(Line.styled(
                words.t(none ? "tui-stop-words-fields-none" : "common-column-fields"),
                Palette.current().heading()));
        int selectedLine = selected < 2 ? selected : 0;
        for (int i = 0; i < fields.size(); i++) {
            String field = fields.get(i);
            if (selected == i + 2) {
                selectedLine = lines.size();
            }
            lines.add(Form.row(TextFormat.escapeControl(field), fieldValue(i), selected == i + 2));
            if (field.equals(listed) && search.found().isPresent()) {
                lines.addAll(wordLines(field));
            }
        }
        if (fields.isEmpty()) {
            lines.add(Line.styled("  " + words.t("tui-stop-words-no-fields"), Form.muted()));
        }
        lines.add(Line.empty());
        lines.add(stateLine());
        // The view's words already say what it is about.
        String message =
                unsupported != null ? unsupported : words.text(search.message()).orElse(null);
        if (message != null) {
            for (String line : TextFormat.wrap(message, WIDTH - 2, Integer.MAX_VALUE)) {
                lines.add(Line.styled(line, Palette.current().error()));
            }
        }
        Form.renderPopup(frame, area, " " + words.t("common-stop-words-title") + " ", lines, selectedLine, WIDTH);
    }

    /** Whether field {@code i} is chosen, and how many stop words were found in it. */
    private String fieldValue(int i) {
        String field = fields.get(i);
        String words = search.found().isPresent() && hasField(field) ? "   " + count(field) : "";
        return (Boolean.TRUE.equals(chosen.get(i)) ? "[x]" : "[ ]") + words;
    }

    /** The first stop words found in {@code field}. */
    private List<Line> wordLines(String field) {
        List<String> fieldWords = words(field);
        String more = fieldWords.size() > SHOWN_WORDS ? ", …" : "";
        String text = fieldWords.isEmpty()
                ? words.t("tui-stop-words-no-words")
                : String.join(", ", fieldWords.subList(0, Math.min(fieldWords.size(), SHOWN_WORDS))) + more;
        List<Line> lines = new ArrayList<>();
        for (String line : TextFormat.wrap(TextFormat.escapeControl(text), WIDTH - 6, Integer.MAX_VALUE)) {
            lines.add(Line.styled("    " + line, Form.muted()));
        }
        return lines;
    }

    private Line stateLine() {
        if (search.running()) {
            return Line.from(words.t("tui-stop-words-finding", Arg.number("count", search.scanned())));
        }
        AutoStopWords found = search.found().orElse(null);
        if (found != null) {
            return Line.from(words.t("tui-stop-words-found", Arg.number("count", found.maxDocFreq())));
        }
        return Line.styled(words.t("tui-stop-words-about"), Form.muted());
    }

    private boolean hasField(String field) {
        AutoStopWords found = search.found().orElse(null);
        return found != null
                && found.fields().stream().anyMatch(words -> words.field().equals(field));
    }

    private List<String> words(String field) {
        AutoStopWords found = search.found().orElse(null);
        if (found == null) {
            return List.of();
        }
        return found.fields().stream()
                .filter(words -> words.field().equals(field))
                .findFirst()
                .map(FieldStopWords::words)
                .orElse(List.of());
    }

    private String count(String field) {
        return words.counted("common-count-words", words(field).size());
    }
}
