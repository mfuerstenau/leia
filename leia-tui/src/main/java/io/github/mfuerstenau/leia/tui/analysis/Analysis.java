package io.github.mfuerstenau.leia.tui.analysis;

import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.DO;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.FIND;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.highlight;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.panel;

import dev.tamboui.layout.Constraint;
import dev.tamboui.layout.Layout;
import dev.tamboui.layout.Rect;
import dev.tamboui.terminal.Frame;
import dev.tamboui.text.CharWidth;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import dev.tamboui.text.Text;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.widgets.block.Block;
import dev.tamboui.widgets.paragraph.Paragraph;
import dev.tamboui.widgets.table.Cell;
import dev.tamboui.widgets.table.Row;
import dev.tamboui.widgets.table.Table;
import dev.tamboui.widgets.table.TableState;
import io.github.mfuerstenau.leia.client.query.AnalyzerSettings;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeParams;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeResult;
import io.github.mfuerstenau.leia.protocol.analysis.StartAutoStopWordsParams;
import io.github.mfuerstenau.leia.protocol.analysis.Token;
import io.github.mfuerstenau.leia.protocol.analysis.TokenAttribute;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisAnalyzer;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisComponentsState;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisInIndex;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisStep;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisStepKind;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisTokens;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisTried;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisView;
import io.github.mfuerstenau.leia.tui.prompt.LineInput;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.Form;
import io.github.mfuerstenau.leia.tui.widgets.KeyLegend;
import io.github.mfuerstenau.leia.tui.widgets.Keys;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import io.github.mfuerstenau.leia.tui.widgets.Selection;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.ToIntFunction;
import org.jspecify.annotations.Nullable;

/**
 * The analysis screen (ADR 0014): the current analyzer, a text line, and what the analyzer makes of
 * the text, step by step: the text after each char filter, and the tokens after the tokenizer and
 * each token filter, with every attribute of the selected token. It works without an open index.
 * {@code e} builds the analyzer, which the search screen then parses and likes with. {@code a} on the
 * documents screen brings a stored value here.
 *
 * <p>With an index open, {@code f}/{@code F} pick a field of it (ADR 0039): the text is analyzed for
 * that field, with its own analyzer if it has one, and {@code e} builds that. {@code D} drops it, and
 * {@code w} finds auto stop words of the index's fields, in a job.
 *
 * <p>What it shows is the {@link AnalysisView} of the analysis screen's session (ADR 0140, ADR 0144);
 * this class turns the keys into the session's operations, holds the popups, the text line's editor,
 * the focus and the scroll, and draws it.
 */
public final class Analysis {

    /** The words of the app, in its language. */
    private final Words words;

    public Analysis(Words words) {
        this.words = words;
    }

    /** How many tokens before and after the selected one a view carries (ADR 0141). */
    public static final int WINDOW = 100;

    /** Rows that PageUp and PageDown scroll the details. */
    private static final int PAGE = 10;

    /** From this width on, the token details stand next to the tokens; below it, under them. */
    private static final int WIDE = 120;

    private static final int COLUMN_SPACING = 1;

    private enum Focus {
        STEPS,
        TOKENS,
        DETAILS
    }

    /** What a key asks for: nothing more, or an operation of the session. */
    public sealed interface Input {

        /** The screen took the key itself. */
        record Consumed() implements Input {}
    }

    /** An operation of the analysis screen's session (ADR 0144). */
    public sealed interface Op extends Input {

        record Submit(String text) implements Op {}

        record AnalyzeValue(
                String label, String value, @Nullable String field) implements Op {}

        record Repeat() implements Op {}

        record SetField(@Nullable String field) implements Op {}

        record TryAnalyzer(AnalysisAnalyzer analyzer) implements Op {}

        record DropFieldAnalyzer() implements Op {}

        record SelectStep(int row) implements Op {}

        record SelectToken(int row) implements Op {}

        record StartStopWords(StartAutoStopWordsParams params) implements Op {}

        record StopStopWords() implements Op {}

        record ClearStopWords() implements Op {}
    }

    /** The session's view shown; null before the session started. */
    private @Nullable AnalysisView view;

    /** The auto stop words popup; null while it is closed. */
    private @Nullable AutoStopWordsForm stopWordsForm;

    /** The text line's editor: the view's line, or what was typed since. */
    private final LineInput input = new LineInput("");

    private boolean editing;
    private @Nullable AnalyzerForm form;

    /** The serial of the last try of an analyzer taken (ADR 0144 §4). */
    private long triedSeen;

    private Focus focus = Focus.TOKENS;
    private final TableState stepTable = new TableState();
    private final TableState tokenTable = new TableState();

    /** The first line of the details panel that is shown. */
    private int detailsScroll;

    /** The session's id; only once it started. */
    public long session() {
        return Objects.requireNonNull(view).session();
    }

    /** The view shown; null before the session started. */
    public @Nullable AnalysisView view() {
        return view;
    }

    /** Whether the keys wait for the session to start. */
    public boolean waiting() {
        return view == null;
    }

    /** Whether an analysis is under way. */
    public boolean busy() {
        return view != null && view.running();
    }

    /** Whether the text line or a popup takes the keys, Esc included. */
    public boolean prompting() {
        return editing || form != null || stopWordsForm != null;
    }

    /**
     * Shows {@code next}, unless a newer view of the session is shown. A line that the session set,
     * such as a value from elsewhere, replaces what was typed. The analyzer form closes once the
     * analyzer it tried was taken, and says why if it was refused.
     */
    public void show(AnalysisView next) {
        AnalysisView before = view;
        if (before != null && before.session() == next.session() && before.version() >= next.version()) {
            return;
        }
        view = next;
        if (before == null || before.session() != next.session()) {
            triedSeen = next.tried().map(AnalysisTried::serial).orElse(0L);
            input.set(next.line());
            return;
        }
        if (!before.line().equals(next.line())) {
            input.set(next.line());
        }
        if (!before.tokens().equals(next.tokens()) || !before.step().equals(next.step())) {
            detailsScroll = 0;
        }
        AnalysisTried tried = next.tried().orElse(null);
        if (tried != null && tried.serial() > triedSeen) {
            triedSeen = tried.serial();
            if (form != null) {
                if (tried.error().isPresent()) {
                    form.setError(words.text(tried.error().get()));
                } else {
                    form = null;
                }
            }
        }
        if (form != null) {
            next.components().components().ifPresent(form::setComponents);
            if (next.components().state() == AnalysisComponentsState.NO_ANALYSIS) {
                form.setNoAnalysis();
            }
        }
        if (stopWordsForm != null) {
            stopWordsForm.show(next.stopWords());
        }
    }

    /**
     * Analyzes a value from elsewhere, such as a document's stored value, with the current analyzer;
     * {@code label} says where it is from. The session cuts a value longer than the backend takes.
     */
    public Op analyzeValue(String label, String value) {
        return analyzeValue(label, value, null);
    }

    /**
     * Analyzes a value of {@code field} from elsewhere, for that field if it is indexed, else with the
     * current analyzer; {@code label} says where it is from.
     */
    public Op analyzeValue(String label, String value, @Nullable String field) {
        editing = false;
        return new Op.AnalyzeValue(label, value, field);
    }

    /**
     * Edits the text line while it is open (Enter analyzes, Esc closes it), or the analyzer popup
     * (Enter tries the analyzer, which becomes the current one once the backend took it). Otherwise
     * {@code /} opens the line, {@code e} the popup, {@code r} analyzes again, and Tab switches between
     * the steps, the tokens and the token's details.
     */
    public Optional<Input> handleKey(KeyEvent key) {
        AnalysisView shown = view;
        if (shown == null) {
            return Optional.empty();
        }
        if (stopWordsForm != null) {
            return stopWordsKey(key);
        }
        if (form != null) {
            return formKey(key);
        }
        if (editing) {
            return editKey(key);
        }
        if (key.isChar('/')) {
            editing = true;
            return consumed();
        }
        if (key.isChar('e')) {
            // A field's first analyzer starts from the default one.
            AnalyzerForm opened = new AnalyzerForm(
                    words,
                    AnalyzerSettings.of(shown.analyzer()),
                    shown.components().components().orElse(null));
            if (shown.components().state() == AnalysisComponentsState.NO_ANALYSIS) {
                opened.setNoAnalysis();
            }
            form = opened;
            return consumed();
        }
        if (key.isChar('r')) {
            return Optional.of(new Op.Repeat());
        }
        if ((key.isChar('f') || key.isChar('F')) && !shown.fields().isEmpty()) {
            List<@Nullable String> choices = new ArrayList<>();
            choices.add(null);
            choices.addAll(shown.fields());
            return Optional.of(
                    new Op.SetField(AnalyzerSettings.cycled(shown.field().orElse(null), key.isChar('f'), choices)));
        }
        if (key.isChar('D') && shown.own()) {
            return Optional.of(new Op.DropFieldAnalyzer());
        }
        if (key.isChar('w')) {
            stopWordsForm = new AutoStopWordsForm(
                    words,
                    shown.fields(),
                    shown.stopWords(),
                    words.text(shown.stopWordsUnsupported()).orElse(null));
            return consumed();
        }
        if (key.code() == KeyCode.TAB) {
            focus = nextFocus(focus, key.hasShift());
            return consumed();
        }
        return moveKey(shown, key);
    }

    private static Optional<Input> consumed() {
        return Optional.of(new Input.Consumed());
    }

    private Optional<Input> formKey(KeyEvent key) {
        return switch (Objects.requireNonNull(form).handleKey(key)) {
            case Form.Event.None<AnalyzerSettings> _ -> consumed();
            case Form.Event.Cancel<AnalyzerSettings> _ -> {
                form = null;
                yield consumed();
            }
            case Form.Event.Apply<AnalyzerSettings> apply ->
                Optional.of(new Op.TryAnalyzer(apply.draft().toRecord()));
        };
    }

    /** A key while the text is edited: Enter analyzes it, Esc stops. */
    private Optional<Input> editKey(KeyEvent key) {
        switch (key.code()) {
            case ENTER -> {
                String text = input.text();
                // The session refuses a text longer than the backend takes; the line stays open to cut it.
                editing = text.length() > AnalyzeParams.MAX_TEXT_LENGTH;
                return Optional.of(new Op.Submit(text));
            }
            case ESCAPE -> editing = false;
            default -> input.handleKey(key, LineInput::wordStart);
        }
        return consumed();
    }

    private static Focus nextFocus(Focus focus, boolean back) {
        return switch (focus) {
            case STEPS -> back ? Focus.DETAILS : Focus.TOKENS;
            case TOKENS -> back ? Focus.STEPS : Focus.DETAILS;
            case DETAILS -> back ? Focus.TOKENS : Focus.STEPS;
        };
    }

    /** Moves the selected step or token, or scrolls the details. */
    private Optional<Input> moveKey(AnalysisView shown, KeyEvent key) {
        switch (focus) {
            case STEPS -> {
                int step = shown.step().orElse(0);
                OptionalInt moved = Selection.moved(step, shown.steps().size(), key);
                if (moved.isPresent() && !shown.steps().isEmpty() && moved.getAsInt() != step) {
                    return Optional.of(new Op.SelectStep(moved.getAsInt()));
                }
            }
            case TOKENS -> {
                AnalysisTokens tokens = shown.tokens().orElse(null);
                if (tokens != null) {
                    OptionalInt moved = Selection.moved(tokens.selected(), tokens.size(), key);
                    if (moved.isPresent() && moved.getAsInt() != tokens.selected()) {
                        return Optional.of(new Op.SelectToken(moved.getAsInt()));
                    }
                }
            }
            case DETAILS -> {
                scrollDetails(key);
                return consumed();
            }
        }
        return Optional.empty();
    }

    private Optional<Input> stopWordsKey(KeyEvent key) {
        return switch (Objects.requireNonNull(stopWordsForm).handleKey(key)) {
            case AutoStopWordsForm.Event.None _ -> consumed();
            case AutoStopWordsForm.Event.Close _ -> {
                stopWordsForm = null;
                yield consumed();
            }
            case AutoStopWordsForm.Event.Start start -> Optional.of(new Op.StartStopWords(start.params()));
            case AutoStopWordsForm.Event.Stop _ -> Optional.of(new Op.StopStopWords());
            case AutoStopWordsForm.Event.Clear _ -> Optional.of(new Op.ClearStopWords());
        };
    }

    private void scrollDetails(KeyEvent key) {
        switch (key.code()) {
            case DOWN -> detailsScroll = saturated(detailsScroll + 1L);
            case UP -> detailsScroll = Math.max(detailsScroll - 1, 0);
            case PAGE_DOWN -> detailsScroll = saturated(detailsScroll + (long) PAGE);
            case PAGE_UP -> detailsScroll = Math.max(detailsScroll - PAGE, 0);
            case HOME -> detailsScroll = 0;
            case END -> detailsScroll = Integer.MAX_VALUE;
            case CHAR -> {
                switch (key.codePoint()) {
                    case 'j' -> detailsScroll = saturated(detailsScroll + 1L);
                    case 'k' -> detailsScroll = Math.max(detailsScroll - 1, 0);
                    case 'g' -> detailsScroll = 0;
                    case 'G' -> detailsScroll = Integer.MAX_VALUE;
                    default -> {}
                }
            }
            default -> {}
        }
    }

    private static int saturated(long value) {
        return (int) Math.min(value, Integer.MAX_VALUE);
    }

    /** The selected step; empty without an analysis. */
    Optional<AnalysisStep> step() {
        AnalysisView shown = view;
        if (shown == null || shown.step().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(shown.steps().get(shown.step().getAsInt()));
    }

    /** The selected token; empty if a char filter or an empty stage is selected. */
    Optional<Token> selectedToken() {
        AnalysisTokens tokens = view == null ? null : view.tokens().orElse(null);
        if (tokens == null || tokens.tokens().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(tokens.tokens().get(tokens.selected() - tokens.offset()));
    }

    /** The keys of the text line or a popup while one takes the keys; empty otherwise. */
    public Optional<String> promptKeys() {
        if (stopWordsForm != null) {
            return Optional.of(stopWordsForm.keys());
        }
        if (form != null) {
            return Optional.of(form.keys());
        }
        if (editing) {
            return Optional.of(KeyLegend.legend(
                    KeyLegend.entry(words, "⏎", "tui-key-analyze"),
                    KeyLegend.entry(words, "Esc", "tui-key-done"),
                    KeyLegend.entry(words, "←→ Ctrl+A/E/K/W", "tui-key-edit"),
                    KeyLegend.clear(words)));
        }
        return Optional.empty();
    }

    /** The screen's keys (ADR 0120). */
    public Keys keys() {
        boolean fields = view != null && !view.fields().isEmpty();
        return Keys.builder(words)
                .key(FIND, "/", "tui-key-text")
                .keyIf(fields, FIND, "f/F", "tui-key-field")
                .key(DO, "e", "tui-key-analyzer")
                .keyIf(view != null && view.own(), DO, "D", "tui-key-default-analyzer")
                .more(DO, "w", "tui-key-stop-words")
                .key(DO, "r", "tui-key-again")
                .build();
    }

    public void render(Frame frame, Rect area) {
        AnalysisView shown = view;
        List<Line> analyzerLines = shown == null ? List.of() : analyzerLines(shown);
        int innerWidth = Math.max(area.width() - 2, 1);
        int analyzerHeight = Panels.wrap(analyzerLines, innerWidth).size();
        List<Rect> rows = Layout.vertical()
                .constraints(
                        Constraint.length(Math.clamp(analyzerHeight, 1, 4) + 2),
                        Constraint.length(3),
                        Constraint.fill())
                .split(area);
        frame.renderWidget(
                Panels.wrapped(
                        analyzerLines,
                        panel(
                                " " + words.t("tui-analysis-analyzer-title", Arg.text("key", words.keys("e"))) + " ",
                                false),
                        rows.get(0)),
                rows.get(0));
        renderText(frame, rows.get(1));
        Rect body = rows.get(2);
        String error = shown == null ? null : words.text(shown.error()).orElse(null);
        if (error != null) {
            frame.renderWidget(
                    Panels.wrapped(
                            List.of(Line.styled(error, Palette.current().error())),
                            panel(" " + words.t("tui-analysis-failed") + " ", false),
                            body),
                    body);
        } else if (shown == null || shown.steps().isEmpty()) {
            List<Line> hint = List.of(
                    Line.styled(
                            words.t(
                                    "tui-analysis-hint",
                                    Arg.text("type", "/"),
                                    Arg.text("enter", words.keys("Enter")),
                                    Arg.text("go", "g a")),
                            Form.muted()),
                    Line.styled(words.t("tui-analysis-hint-steps"), Form.muted()));
            frame.renderWidget(
                    Panels.wrapped(hint, panel(" " + words.t("common-place-analysis") + " ", false), body), body);
        } else {
            // The names, the counts, the borders and a column to spare.
            List<Rect> columns = Layout.horizontal()
                    .constraints(Constraint.length(stepNameWidth(shown) + 10), Constraint.fill())
                    .split(body);
            renderSteps(frame, columns.get(0), shown);
            List<Rect> parts = area.width() >= WIDE
                    ? Layout.horizontal()
                            .constraints(Constraint.fill(), Constraint.length(48))
                            .split(columns.get(1))
                    : Layout.vertical()
                            .constraints(Constraint.fill(3), Constraint.fill(2))
                            .split(columns.get(1));
            renderStep(frame, parts.get(0), shown);
            renderDetails(frame, parts.get(1));
        }
        if (form != null) {
            form.render(frame, area);
        }
        if (stopWordsForm != null) {
            stopWordsForm.render(frame, area);
        }
    }

    /**
     * The shown field and its analyzer, the other fields' own analyzers and the auto stop words, and
     * why the component names are missing.
     */
    private List<Line> analyzerLines(AnalysisView shown) {
        List<Line> lines = new ArrayList<>(fieldLines(shown));
        othersLine(shown).ifPresent(lines::add);
        shown.components()
                .error()
                .ifPresent(error -> lines.add(Line.styled(
                        words.t("tui-analysis-cannot-list", Arg.text("error", words.text(error))),
                        Palette.current().error())));
        if (shown.components().state() == AnalysisComponentsState.NO_ANALYSIS) {
            lines.add(Line.from(words.t("common-analysis-no-runtime")));
        }
        return lines;
    }

    /** The analyzer of the chosen field, or the default one for any field. */
    private List<Line> fieldLines(AnalysisView shown) {
        String field = shown.field().orElse(null);
        if (field == null) {
            return List.of(Line.from(
                    Span.raw(words.join(shown.analyzerText(), " · ")),
                    Span.styled(
                            shown.fields().isEmpty()
                                    ? ""
                                    : "   " + words.t("tui-analysis-any-field", Arg.text("key", words.keys("f"))),
                            Form.muted())));
        }
        List<Line> lines = new ArrayList<>();
        String name = TextFormat.escapeControl(field);
        lines.add(Line.from(
                Span.styled(name + ": ", Palette.current().label()),
                Span.raw(words.join(shown.analyzerText(), " · ")),
                Span.styled(
                        "   "
                                + (shown.own()
                                        ? words.t("tui-analysis-own", Arg.text("key", words.keys("D")))
                                        : words.t("tui-analysis-default")),
                        Form.muted())));
        if (shown.fieldStopWords() > 0) {
            lines.add(Line.styled(
                    words.t(
                            "tui-analysis-field-stop-words",
                            Arg.text("words", words.counted("tui-count-auto-stop-words", shown.fieldStopWords())),
                            Arg.text("field", name)),
                    Form.muted()));
        }
        return List.copyOf(lines);
    }

    /** How many other fields have analyzers of their own, and the auto stop words. */
    private Optional<Line> othersLine(AnalysisView shown) {
        int others = shown.othersOwn();
        String stopWords = words.text(shown.stopWordsText()).orElse("");
        if (others == 0 && stopWords.isEmpty()) {
            return Optional.empty();
        }
        String fields = shown.field().isEmpty()
                ? words.counted("common-count-fields", others)
                : words.counted("tui-count-other-fields", others);
        String text = others > 0 ? words.t("tui-analysis-with-own", Arg.text("fields", fields)) : "";
        if (!stopWords.isEmpty()) {
            text += text.isEmpty() ? stopWords : " · " + stopWords;
        }
        return Optional.of(Line.styled(text, Form.muted()));
    }

    private void renderText(Frame frame, Rect area) {
        AnalysisView shown = view;
        // Where the text came from, while the line still holds it.
        String origin = shown != null && input.text().equals(shown.line())
                ? words.text(shown.origin()).orElse(null)
                : null;
        String title = origin != null
                ? " " + words.t("tui-analysis-text-from", Arg.text("origin", TextFormat.escapeControl(origin))) + " "
                : " " + words.t("tui-analysis-text") + " ";
        Block block = panel(title, editing);
        Rect inner = block.inner(area);
        frame.renderWidget(block, area);
        if (editing) {
            LineInput.Visible visible = input.visible(inner.width());
            frame.renderWidget(Paragraph.from(Line.from(visible.text())), inner);
            frame.setCursorPosition(inner.x() + visible.cursorColumn(), inner.y());
        } else if (input.text().isEmpty()) {
            frame.renderWidget(
                    Paragraph.from(Line.styled(words.t("tui-analysis-type", Arg.text("key", "/")), Form.muted())),
                    inner);
        } else {
            Line line = Line.from(Span.raw(TextFormat.escapeControl(input.text())));
            String analyzed = shown == null ? null : shown.analyzedText().orElse(null);
            if (analyzed != null && !analyzed.equals(input.text())) {
                line = line.append(Span.styled(
                        "   " + words.t("tui-analysis-not-analyzed", Arg.text("key", words.keys("Enter"))),
                        Form.muted()));
            }
            frame.renderWidget(Paragraph.from(line), inner);
        }
    }

    /**
     * How wide the step names are: as wide as the longest, from 16 to 23 columns, so that Lucene's
     * wrappers, such as {@code LimitTokenCountAnalyzer}, fit (ADR 0023).
     */
    private static int stepNameWidth(AnalysisView shown) {
        int widest = 0;
        for (AnalysisStep step : shown.steps()) {
            widest = Math.max(widest, chars(TextFormat.escapeControl(step.name())));
        }
        return Math.clamp(widest, 16, 23);
    }

    private static int chars(String text) {
        return text.codePointCount(0, text.length());
    }

    private boolean focused(Focus panel) {
        return focus == panel && !prompting();
    }

    private void renderSteps(Frame frame, Rect area, AnalysisView shown) {
        int width = stepNameWidth(shown);
        boolean focused = focused(Focus.STEPS);
        List<Row> rows = new ArrayList<>();
        for (AnalysisStep step : shown.steps()) {
            String name = Form.padded(TextFormat.escapeControl(step.name()), width) + " ";
            if (step.kind() == AnalysisStepKind.CHAR_FILTER) {
                rows.add(Row.from(Cell.from(Line.from(
                        Span.raw(name),
                        Span.styled(String.format("%6s", words.t("common-analysis-step-text")), Form.muted())))));
            } else {
                String count = step.tokens() + (step.truncated() ? "+" : "");
                rows.add(Row.from(Cell.from(name + String.format("%6s", count))));
            }
        }
        shown.step().ifPresent(stepTable::select);
        Table table = Table.builder()
                .rows(rows)
                .widths(Constraint.fill())
                .highlightStyle(highlight(focused))
                .highlightSymbol("")
                .highlightSpacing(Table.HighlightSpacing.NEVER)
                .block(panel(" " + words.t("tui-analysis-steps") + " ", focused))
                .build();
        frame.renderStatefulWidget(table, area, stepTable);
    }

    /** The text after the selected char filter, or the tokens of the selected stage. */
    private void renderStep(Frame frame, Rect area, AnalysisView shown) {
        boolean focused = focused(Focus.TOKENS);
        AnalysisStep selected = step().orElse(null);
        if (selected == null) {
            frame.renderWidget(panel(" " + words.t("tui-analysis-tokens") + " ", focused), area);
            return;
        }
        String name = TextFormat.escapeControl(selected.name());
        if (selected.kind() == AnalysisStepKind.CHAR_FILTER) {
            frame.renderWidget(
                    Panels.wrapped(
                            TextFormat.escapeControl(shown.charFilterText().orElse("")),
                            panel(" " + words.t("common-analysis-text-after", Arg.text("step", name)) + " ", focused),
                            area),
                    area);
            return;
        }
        AnalysisTokens tokens = shown.tokens().orElse(new AnalysisTokens(0, 0, 0, 0, List.of()));
        String title = " "
                + words.t("tui-analysis-tokens-after", Arg.text("step", name), Arg.number("count", tokens.size()))
                + " ";
        if (selected.truncated()) {
            title += "· " + words.t("tui-analysis-first-only", Arg.number("count", AnalyzeResult.MAX_TOKENS)) + " ";
        }
        Line inIndex = inIndexLine(shown, area.width() - 4);
        Block block = inIndex == null ? panel(title, focused) : Panels.panel(title, inIndex, focused);
        if (tokens.tokens().isEmpty()) {
            frame.renderWidget(
                    Paragraph.builder()
                            .text(Text.from(Line.styled(words.t("tui-analysis-no-token"), Form.muted())))
                            .block(block)
                            .build(),
                    area);
            return;
        }
        List<Integer> docFreqs = tokens.docFreqs();
        boolean docs = !docFreqs.isEmpty();
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < tokens.tokens().size(); i++) {
            Token each = tokens.tokens().get(i);
            List<Cell> cells = new ArrayList<>(
                    List.of(Cell.from(positionText(each)), Cell.from(TextFormat.escapeControl(each.term()))));
            if (docs) {
                cells.add(docsCell(docFreqs.get(i)));
            }
            cells.add(Cell.from(offsets(each)));
            cells.add(Cell.from(TextFormat.escapeControl(each.type())));
            Row row = Row.from(cells);
            // Stacked on the token before, such as a synonym.
            rows.add(each.positionIncrement() == 0 ? row.style(Palette.current().secondary()) : row);
        }
        tokenTable.select(tokens.selected() - tokens.offset());
        String offsetsTitle = words.t("common-column-offsets");
        String typeTitle = words.t("common-column-type");
        String docsTitle = words.t("common-column-docs");
        List<Cell> header = new ArrayList<>(
                List.of(Cell.from(words.t("common-column-position")), Cell.from(words.t("common-column-term"))));
        List<Constraint> widths = new ArrayList<>(List.of(
                Constraint.length(width(tokens.tokens(), each -> chars(positionText(each)))), Constraint.fill()));
        if (docs) {
            header.add(Cell.from(docsTitle));
            int widest = docFreqs.stream()
                    .mapToInt(count -> chars(docsText(count)))
                    .max()
                    .orElse(0);
            widths.add(Constraint.length(Math.max(widest, CharWidth.of(docsTitle))));
        }
        header.add(Cell.from(offsetsTitle));
        header.add(Cell.from(typeTitle));
        widths.add(Constraint.length(
                Math.max(width(tokens.tokens(), each -> chars(offsets(each))), CharWidth.of(offsetsTitle))));
        widths.add(Constraint.length(
                Math.max(width(tokens.tokens(), each -> chars(each.type())), CharWidth.of(typeTitle))));
        Table table = Table.builder()
                .rows(rows)
                .header(Row.from(header).style(Palette.current().heading()))
                .widths(widths)
                .columnSpacing(COLUMN_SPACING)
                .highlightStyle(highlight(focused))
                .highlightSymbol("")
                .highlightSpacing(Table.HighlightSpacing.NEVER)
                .block(block)
                .build();
        frame.renderStatefulWidget(table, area, tokenTable);
    }

    /**
     * Whether the analysis's terms are in the shown field (ADR 0159), at most {@code width} wide: the
     * summary, in the warning's colours if a term is in no document, or why the lookup failed; null
     * without one, or while it runs.
     */
    private @Nullable Line inIndexLine(AnalysisView shown, int width) {
        AnalysisInIndex inIndex = shown.inIndex().orElse(null);
        if (inIndex == null || width < 4) {
            return null;
        }
        String error = words.text(inIndex.error()).orElse(null);
        if (error != null) {
            return Line.styled(
                    " " + Panels.ellipsized(error, width - 2) + " ",
                    Palette.current().error());
        }
        String summary = words.text(inIndex.summary()).orElse(null);
        if (summary == null) {
            return null;
        }
        String text = " " + Panels.ellipsized(TextFormat.escapeControl(summary), width - 2) + " ";
        return inIndex.missing() > 0 ? Line.styled(text, Palette.current().warning()) : Line.styled(text, Form.muted());
    }

    /** How many documents hold a token's term: in the warning's colours for none, a dash for a term not looked up. */
    private static Cell docsCell(int docFreq) {
        String text = docsText(docFreq);
        return docFreq == 0 ? Cell.from(Line.styled(text, Palette.current().warning())) : Cell.from(text);
    }

    private static String docsText(int docFreq) {
        // A count of documents is data, not formatted by the language.
        return docFreq < 0 ? "–" : Integer.toString(docFreq);
    }

    /** The widest value of a column, from 3 to 40. */
    private static int width(List<Token> tokens, ToIntFunction<Token> width) {
        return Math.clamp(tokens.stream().mapToInt(width).max().orElse(0), 3, 40);
    }

    private static String offsets(Token token) {
        return token.startOffset() + "–" + token.endOffset();
    }

    /** Every attribute of the selected token. */
    private void renderDetails(Frame frame, Rect area) {
        boolean focused = focused(Focus.DETAILS);
        Optional<Token> selected = selectedToken();
        Block block = panel(" " + words.t("tui-analysis-token") + " ", focused);
        if (selected.isEmpty()) {
            String hint = step().map(AnalysisStep::kind).orElse(null) == AnalysisStepKind.CHAR_FILTER
                    ? words.t("tui-analysis-char-filter")
                    : "";
            frame.renderWidget(Panels.wrapped(List.of(Line.styled(hint, Form.muted())), block, area), area);
            return;
        }
        Token shownToken = selected.get();
        List<Line> lines = new ArrayList<>(List.of(
                // Lucene's names of the attributes, as the attributes below them have theirs.
                Line.from("term              " + TextFormat.escapeControl(shownToken.term())), // not words
                Line.from("position          " + shownToken.position()), // not words
                Line.from("positionIncrement " + shownToken.positionIncrement()), // not words
                Line.from("positionLength    " + shownToken.positionLength()), // not words
                Line.from("offsets           " + offsets(shownToken)), // not words
                Line.from("type              " + TextFormat.escapeControl(shownToken.type())))); // not words
        String attribute = null;
        for (TokenAttribute value : shownToken.attributes()) {
            if (!value.attribute().equals(attribute)) {
                attribute = value.attribute();
                lines.add(Line.empty());
                lines.add(Line.styled(
                        TextFormat.escapeControl(value.attribute()),
                        Palette.current().heading()));
            }
            lines.add(Line.from("  " + Form.padded(TextFormat.escapeControl(value.key()), 15) + " "
                    + TextFormat.escapeControl(value.value())));
        }
        // TamboUI scrolls no further than to show the last line at the bottom, so the scroll stops
        // there too (ADR 0034 §10, the commits screen).
        Rect inner = block.inner(area);
        List<Line> wrapped = Panels.wrap(lines, inner.width());
        detailsScroll = Math.clamp(detailsScroll, 0, Math.max(wrapped.size() - inner.height(), 0));
        frame.renderWidget(
                Paragraph.builder()
                        .text(Text.from(wrapped))
                        .scroll(detailsScroll)
                        .block(block)
                        .build(),
                area);
    }

    /**
     * The token's position, and the last one it spans if more than one, such as a multi-word synonym;
     * {@code ·} marks a gap before it, where a token was removed, such as a stop word.
     */
    static String positionText(Token token) {
        String text = Integer.toString(token.position());
        if (token.positionLength() > 1) {
            text += "–" + (token.position() + token.positionLength() - 1);
        }
        if (token.positionIncrement() > 1) {
            text += "·";
        }
        return text;
    }

    /** The text in the text line, for the tests. */
    LineInput input() {
        return input;
    }

    /** Why the last analysis failed, for the tests. */
    Optional<String> error() {
        return view == null ? Optional.empty() : words.text(view.error());
    }
}
