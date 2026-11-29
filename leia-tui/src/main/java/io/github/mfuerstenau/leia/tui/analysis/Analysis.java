package io.github.mfuerstenau.leia.tui.analysis;

import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.DO;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.FIND;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.highlight;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.panel;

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
import dev.tamboui.widgets.paragraph.Paragraph;
import dev.tamboui.widgets.table.Cell;
import dev.tamboui.widgets.table.Row;
import dev.tamboui.widgets.table.Table;
import dev.tamboui.widgets.table.TableState;
import io.github.mfuerstenau.leia.client.analysis.AnalysisModel;
import io.github.mfuerstenau.leia.client.analysis.AnalysisModel.Request;
import io.github.mfuerstenau.leia.client.analysis.AnalysisModel.Step;
import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import io.github.mfuerstenau.leia.client.query.AnalyzerSettings;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeResult;
import io.github.mfuerstenau.leia.protocol.analysis.CharFilterStep;
import io.github.mfuerstenau.leia.protocol.analysis.GetAnalysisComponentsResult;
import io.github.mfuerstenau.leia.protocol.analysis.GetAutoStopWordsResult;
import io.github.mfuerstenau.leia.protocol.analysis.Token;
import io.github.mfuerstenau.leia.protocol.analysis.TokenAttribute;
import io.github.mfuerstenau.leia.protocol.analysis.TokenStage;
import io.github.mfuerstenau.leia.tui.prompt.LineInput;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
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
 * {@code b} builds the analyzer, which the search screen then parses and likes with. {@code a} on the
 * documents screen brings a stored value here.
 *
 * <p>With an index open, {@code f}/{@code F} pick a field of it (ADR 0039): the text is analyzed for
 * that field, with its own analyzer if it has one, and {@code b} builds that. {@code D} drops it, and
 * {@code w} finds auto stop words of the index's fields, in a job.
 *
 * <p>What it shows and what it fetches is leia-client's {@link AnalysisModel} (ADR 0136); this class
 * turns the keys into the model's operations, holds the popups and the text line's editor, and draws
 * it.
 */
public final class Analysis {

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

    /** What the tab and the analyzer form say when no loaded runtime has analysis (ADR 0071). */
    static final String NO_ANALYSIS = "No loaded runtime has analysis";

    private final AnalysisModel model = new AnalysisModel();

    /** The auto stop words popup; null while it is closed. */
    private @Nullable AutoStopWordsForm stopWordsForm;

    /** The text line's editor; its text is the model's line. */
    private final LineInput input = new LineInput("");

    private boolean editing;
    private @Nullable AnalyzerForm form;

    private Focus focus = Focus.TOKENS;
    private final TableState stepTable = new TableState();
    private final TableState tokenTable = new TableState();

    /** The first line of the details panel that is shown. */
    private int detailsScroll;

    /** The current analysis. */
    public AnalysisSettings settings() {
        return model.settings();
    }

    /** Whether the text line or a popup takes the keys, Esc included. */
    public boolean prompting() {
        return editing || form != null || stopWordsForm != null;
    }

    /**
     * The open index changed (ADR 0039): its indexed fields, none without one or without a reader,
     * and why it can't find auto stop words, empty if it can (ADR 0044). Another index drops the auto
     * stop words, a reopen keeps them; the backend stopped the job of a search. A field that is gone
     * is no longer the shown one.
     */
    public void indexChanged(List<String> indexedFields, @Nullable String unsupported, boolean reopen) {
        model.indexChanged(indexedFields, unsupported, reopen);
    }

    /** The field the text is analyzed for; empty for the default analyzer. */
    Optional<String> field() {
        return model.field();
    }

    /** The search for auto stop words that runs, as its id and job; empty if there is none. */
    public Optional<long[]> autoStopWordsJob() {
        return model.autoStopWordsJob();
    }

    /** The job of search {@code id} has started; one that is no longer wanted is stopped. */
    public Optional<Request> autoStopWordsStarted(long id, long jobId) {
        return model.autoStopWordsStarted(id, jobId);
    }

    /** How far search {@code id} has got; the words it found become the current ones. */
    public void autoStopWordsProgress(long id, GetAutoStopWordsResult result) {
        model.autoStopWordsProgress(id, result);
    }

    public void autoStopWordsFailed(long id, String error) {
        model.autoStopWordsFailed(id, error);
    }

    /** The components, the first time the screen is shown. */
    public Optional<Request> initialRequest() {
        return model.initialRequest();
    }

    /** Whether the components were fetched, or failed to be. */
    public boolean hasComponents() {
        return model.hasComponents();
    }

    public void componentsLoaded(GetAnalysisComponentsResult result) {
        if (form != null) {
            form.setComponents(result);
        }
        model.componentsLoaded(result);
    }

    public void componentsFailed(String error) {
        model.componentsFailed(error);
    }

    /** No loaded runtime has analysis (ADR 0071), which isn't an error: the tab says so. */
    public void noAnalysis() {
        model.noAnalysis();
        if (form != null) {
            form.setNoAnalysis();
        }
    }

    /**
     * Takes the analysis of {@code text}. An analyzer that the form applied becomes the current one,
     * and the form closes.
     */
    public void analyzed(String text, AnalyzeResult result) {
        if (model.analyzed(text, result)) {
            form = null;
        }
        detailsScroll = 0;
    }

    /**
     * Shows why the analysis failed: in the form if it tried an analyzer, which stays open to fix it.
     */
    public void analyzeFailed(String error) {
        if (model.analyzeFailed(error, form != null)) {
            Objects.requireNonNull(form).setError(error);
        }
    }

    /**
     * Analyzes a value from elsewhere, such as a document's stored value, with the current analyzer;
     * {@code label} says where it is from. A value longer than the backend takes is cut to its start.
     */
    public Optional<Request> analyzeValue(String label, String value) {
        Optional<Request> request = model.analyzeValue(label, value);
        input.set(model.line());
        editing = false;
        return request;
    }

    /**
     * Edits the text line while it is open (Enter analyzes, Esc closes it), or the analyzer popup
     * (Enter tries the analyzer, which becomes the current one once the backend took it). Otherwise
     * {@code /} opens the line, {@code e} the popup, {@code r} analyzes again, and Tab switches between
     * the steps, the tokens and the token's details.
     */
    public Optional<Request> handleKey(KeyEvent key) {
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
            return Optional.empty();
        }
        if (key.isChar('e')) {
            // A field's first analyzer starts from the default one.
            form = new AnalyzerForm(model.analyzerForField(), model.components());
            if (model.hasNoAnalysis()) {
                form.setNoAnalysis();
            }
            return Optional.empty();
        }
        if (key.isChar('r')) {
            return model.again();
        }
        if ((key.isChar('f') || key.isChar('F')) && !model.fields().isEmpty()) {
            return model.cycleField(key.isChar('f'));
        }
        if (key.isChar('D') && model.fieldHasOwn()) {
            return model.dropFieldAnalyzer();
        }
        if (key.isChar('w')) {
            stopWordsForm = new AutoStopWordsForm(model.fields(), model.openStopWords());
            return Optional.empty();
        }
        if (key.code() == KeyCode.TAB) {
            focus = nextFocus(focus, key.hasShift());
            return Optional.empty();
        }
        moveKey(key);
        return Optional.empty();
    }

    private Optional<Request> formKey(KeyEvent key) {
        return switch (Objects.requireNonNull(form).handleKey(key)) {
            case Form.Event.None<AnalyzerSettings> _ -> Optional.empty();
            case Form.Event.Cancel<AnalyzerSettings> _ -> {
                form = null;
                yield Optional.empty();
            }
            case Form.Event.Apply<AnalyzerSettings> apply -> model.tryAnalyzer(apply.draft());
        };
    }

    /** A key while the text is edited: Enter analyzes it, Esc stops. */
    private Optional<Request> editKey(KeyEvent key) {
        switch (key.code()) {
            case ENTER -> {
                model.setLine(input.text());
                Optional<Request> request = model.submit();
                if (request.isPresent()) {
                    editing = false;
                }
                return request;
            }
            case ESCAPE -> editing = false;
            default -> {
                input.handleKey(key, LineInput::wordStart);
                model.setLine(input.text());
            }
        }
        return Optional.empty();
    }

    private static Focus nextFocus(Focus focus, boolean back) {
        return switch (focus) {
            case STEPS -> back ? Focus.DETAILS : Focus.TOKENS;
            case TOKENS -> back ? Focus.STEPS : Focus.DETAILS;
            case DETAILS -> back ? Focus.TOKENS : Focus.STEPS;
        };
    }

    /** Moves the selected step or token, or scrolls the details. */
    private void moveKey(KeyEvent key) {
        switch (focus) {
            case STEPS -> {
                OptionalInt moved = Selection.moved(Math.max(model.stepIndex(), 0), model.stepsLen(), key);
                if (moved.isPresent() && model.selectStep(moved.getAsInt())) {
                    detailsScroll = 0;
                }
            }
            case TOKENS -> {
                Optional<List<Token>> tokens = model.stageTokens();
                if (tokens.isPresent()) {
                    OptionalInt moved =
                            Selection.moved(model.tokenIndex(), tokens.get().size(), key);
                    if (moved.isPresent() && model.selectToken(moved.getAsInt())) {
                        detailsScroll = 0;
                    }
                }
            }
            case DETAILS -> scrollDetails(key);
        }
    }

    private Optional<Request> stopWordsKey(KeyEvent key) {
        return switch (Objects.requireNonNull(stopWordsForm).handleKey(key)) {
            case AutoStopWordsForm.Event.None _ -> Optional.empty();
            case AutoStopWordsForm.Event.Close _ -> {
                stopWordsForm = null;
                yield model.closeStopWords();
            }
            case AutoStopWordsForm.Event.Start start -> model.startStopWords(start.params());
            case AutoStopWordsForm.Event.Stop _ -> model.stopStopWords();
            case AutoStopWordsForm.Event.Clear _ -> {
                model.clearStopWords();
                yield Optional.empty();
            }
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
    Optional<Step> step() {
        return model.step();
    }

    /** The selected token; empty if a char filter or an empty stage is selected. */
    Optional<Token> selectedToken() {
        return model.selectedToken();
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
            return Optional.of(" ⏎ analyze   Esc done   ←→ Ctrl+A/E/K/W edit   " + KeyLegend.CLEAR);
        }
        return Optional.empty();
    }

    /** The screen's keys (ADR 0120). */
    public Keys keys() {
        return Keys.builder()
                .key(FIND, "/", "text")
                .keyIf(!model.fields().isEmpty(), FIND, "f/F", "field")
                .key(DO, "e", "analyzer")
                .keyIf(model.fieldHasOwn(), DO, "D", "default analyzer")
                .more(DO, "w", "stop words")
                .key(DO, "r", "again")
                .build();
    }

    public void render(Frame frame, Rect area) {
        List<Line> analyzerLines = analyzerLines();
        int innerWidth = Math.max(area.width() - 2, 1);
        int analyzerHeight = Panels.wrap(analyzerLines, innerWidth).size();
        List<Rect> rows = Layout.vertical()
                .constraints(
                        Constraint.length(Math.clamp(analyzerHeight, 1, 4) + 2),
                        Constraint.length(3),
                        Constraint.fill())
                .split(area);
        frame.renderWidget(
                Panels.wrapped(analyzerLines, panel(" Analyzer · e edits it ", false), rows.get(0)), rows.get(0));
        renderText(frame, rows.get(1));
        Rect body = rows.get(2);
        String error = model.error();
        if (error != null) {
            frame.renderWidget(
                    Panels.wrapped(
                            List.of(Line.styled(error, Palette.current().error())),
                            panel(" Analysis failed ", false),
                            body),
                    body);
        } else if (model.shown() == null) {
            List<Line> hint = List.of(
                    Line.styled(
                            "Press / to type a text, then Enter to analyze it, or g a on the documents "
                                    + "screen for a stored value.",
                            Form.muted()),
                    Line.styled(
                            "Each step shows what the analyzer has made of it so far, and each token "
                                    + "every attribute.",
                            Form.muted()));
            frame.renderWidget(Panels.wrapped(hint, panel(" Analysis ", false), body), body);
        } else {
            // The names, the counts, the borders and a column to spare.
            List<Rect> columns = Layout.horizontal()
                    .constraints(Constraint.length(stepNameWidth() + 10), Constraint.fill())
                    .split(body);
            renderSteps(frame, columns.get(0));
            List<Rect> parts = area.width() >= WIDE
                    ? Layout.horizontal()
                            .constraints(Constraint.fill(), Constraint.length(48))
                            .split(columns.get(1))
                    : Layout.vertical()
                            .constraints(Constraint.fill(3), Constraint.fill(2))
                            .split(columns.get(1));
            renderStep(frame, parts.get(0));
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
    private List<Line> analyzerLines() {
        List<Line> lines = new ArrayList<>(fieldLines());
        othersLine().ifPresent(lines::add);
        String componentsError = model.componentsError();
        if (componentsError != null) {
            lines.add(Line.styled(
                    "Cannot list the components: " + componentsError,
                    Palette.current().error()));
        }
        if (model.hasNoAnalysis()) {
            lines.add(Line.from(NO_ANALYSIS));
        }
        return lines;
    }

    /** The analyzer of the chosen field, or the default one for any field. */
    private List<Line> fieldLines() {
        String field = model.field().orElse(null);
        AnalysisSettings settings = model.settings();
        if (field == null) {
            return List.of(Line.from(
                    Span.raw(settings.analyzer(field).text()),
                    Span.styled(model.fields().isEmpty() ? "" : "   for any field · f picks one", Form.muted())));
        }
        List<Line> lines = new ArrayList<>();
        String name = TextFormat.escapeControl(field);
        boolean own = settings.hasOwn(field);
        lines.add(Line.from(
                Span.styled(name + ": ", Palette.current().label()),
                Span.raw(settings.analyzer(field).text()),
                Span.styled(own ? "   its own · D drops it" : "   the default one", Form.muted())));
        List<String> words = settings.stopWords(field);
        if (!words.isEmpty()) {
            lines.add(
                    Line.styled(AnalysisSettings.count(words.size(), "auto stop word") + " of " + name, Form.muted()));
        }
        return lines;
    }

    /** How many other fields have analyzers of their own, and the auto stop words. */
    private Optional<Line> othersLine() {
        String field = model.field().orElse(null);
        AnalysisSettings settings = model.settings();
        long others = settings.fields().keySet().stream()
                .filter(name -> !name.equals(field))
                .count();
        String stopWords = settings.stopWordsText();
        if (others == 0 && stopWords.isEmpty()) {
            return Optional.empty();
        }
        String noun = field == null ? "field" : "other field";
        String text = others > 0 ? AnalysisSettings.count((int) others, noun) + " with its own" : "";
        if (!stopWords.isEmpty()) {
            text += text.isEmpty() ? stopWords.substring(3) : stopWords;
        }
        return Optional.of(Line.styled(text, Form.muted()));
    }

    private void renderText(Frame frame, Rect area) {
        AnalysisModel.Origin origin = model.origin();
        String title = origin != null ? " Text · " + TextFormat.escapeControl(origin.label()) + " " : " Text ";
        Block block = panel(title, editing);
        Rect inner = block.inner(area);
        frame.renderWidget(block, area);
        if (editing) {
            LineInput.Visible visible = input.visible(inner.width());
            frame.renderWidget(Paragraph.from(Line.from(visible.text())), inner);
            frame.setCursorPosition(inner.x() + visible.cursorColumn(), inner.y());
        } else if (input.text().isEmpty()) {
            frame.renderWidget(Paragraph.from(Line.styled("Press / to type a text.", Form.muted())), inner);
        } else {
            Line line = Line.from(Span.raw(TextFormat.escapeControl(input.text())));
            AnalysisModel.Shown shown = model.shown();
            if (shown != null && !shown.text().equals(input.text())) {
                line = line.append(Span.styled("   (not analyzed yet: Enter)", Form.muted()));
            }
            frame.renderWidget(Paragraph.from(line), inner);
        }
    }

    /**
     * How wide the step names are: as wide as the longest, from 16 to 23 columns, so that Lucene's
     * wrappers, such as {@code LimitTokenCountAnalyzer}, fit (ADR 0023).
     */
    private int stepNameWidth() {
        AnalysisModel.Shown shown = model.shown();
        if (shown == null) {
            return 16;
        }
        int widest = 0;
        for (CharFilterStep filter : shown.result().charFilters()) {
            widest = Math.max(widest, chars(TextFormat.escapeControl(filter.name())));
        }
        for (TokenStage stage : shown.result().stages()) {
            widest = Math.max(widest, chars(TextFormat.escapeControl(stage.name())));
        }
        return Math.clamp(widest, 16, 23);
    }

    private static int chars(String text) {
        return text.codePointCount(0, text.length());
    }

    private boolean focused(Focus panel) {
        return focus == panel && !prompting();
    }

    private void renderSteps(Frame frame, Rect area) {
        int width = stepNameWidth();
        boolean focused = focused(Focus.STEPS);
        List<Row> rows = new ArrayList<>();
        AnalysisModel.Shown shown = Objects.requireNonNull(model.shown());
        for (CharFilterStep filter : shown.result().charFilters()) {
            rows.add(Row.from(Cell.from(Line.from(
                    Span.raw(Form.padded(TextFormat.escapeControl(filter.name()), width) + " "),
                    Span.styled(String.format("%6s", "text"), Form.muted())))));
        }
        for (TokenStage stage : shown.result().stages()) {
            String count = stage.tokens().size() + (stage.truncated() ? "+" : "");
            rows.add(Row.from(Cell.from(
                    Form.padded(TextFormat.escapeControl(stage.name()), width) + " " + String.format("%6s", count))));
        }
        if (model.stepIndex() >= 0) {
            stepTable.select(model.stepIndex());
        }
        Table table = Table.builder()
                .rows(rows)
                .widths(Constraint.fill())
                .highlightStyle(highlight(focused))
                .highlightSymbol("")
                .highlightSpacing(Table.HighlightSpacing.NEVER)
                .block(panel(" Steps ", focused))
                .build();
        frame.renderStatefulWidget(table, area, stepTable);
    }

    /** The text after the selected char filter, or the tokens of the selected stage. */
    private void renderStep(Frame frame, Rect area) {
        boolean focused = focused(Focus.TOKENS);
        Optional<Step> selected = step();
        if (selected.isEmpty()) {
            frame.renderWidget(panel(" Tokens ", focused), area);
            return;
        }
        if (selected.get() instanceof Step.CharFilter charFilter) {
            CharFilterStep filter =
                    Objects.requireNonNull(model.shown()).result().charFilters().get(charFilter.index());
            frame.renderWidget(
                    Panels.wrapped(
                            TextFormat.escapeControl(filter.text()),
                            panel(" Text after " + TextFormat.escapeControl(filter.name()) + " ", focused),
                            area),
                    area);
            return;
        }
        TokenStage stage =
                Objects.requireNonNull(model.shown()).result().stages().get(((Step.Stage) selected.get()).index());
        String title = " Tokens after " + TextFormat.escapeControl(stage.name()) + " · "
                + stage.tokens().size() + " ";
        if (stage.truncated()) {
            title += "· first " + AnalyzeResult.MAX_TOKENS + " only ";
        }
        Block block = panel(title, focused);
        if (stage.tokens().isEmpty()) {
            frame.renderWidget(
                    Paragraph.builder()
                            .text(Text.from(Line.styled("No token.", Form.muted())))
                            .block(block)
                            .build(),
                    area);
            return;
        }
        List<Row> rows = new ArrayList<>();
        for (Token each : stage.tokens()) {
            Row row = Row.from(
                    Cell.from(positionText(each)),
                    Cell.from(TextFormat.escapeControl(each.term())),
                    Cell.from(offsets(each)),
                    Cell.from(TextFormat.escapeControl(each.type())));
            // Stacked on the token before, such as a synonym.
            rows.add(each.positionIncrement() == 0 ? row.style(Palette.current().secondary()) : row);
        }
        tokenTable.select(Math.min(model.tokenIndex(), stage.tokens().size() - 1));
        Table table = Table.builder()
                .rows(rows)
                .header(Row.from(Cell.from("Pos"), Cell.from("Term"), Cell.from("Offsets"), Cell.from("Type"))
                        .style(Palette.current().heading()))
                .widths(
                        Constraint.length(width(stage, each -> chars(positionText(each)))),
                        Constraint.fill(),
                        Constraint.length(Math.max(width(stage, each -> chars(offsets(each))), 7)),
                        Constraint.length(Math.max(width(stage, each -> chars(each.type())), 4)))
                .columnSpacing(COLUMN_SPACING)
                .highlightStyle(highlight(focused))
                .highlightSymbol("")
                .highlightSpacing(Table.HighlightSpacing.NEVER)
                .block(block)
                .build();
        frame.renderStatefulWidget(table, area, tokenTable);
    }

    /** The widest value of a column, from 3 to 40. */
    private static int width(TokenStage stage, ToIntFunction<Token> width) {
        return Math.clamp(stage.tokens().stream().mapToInt(width).max().orElse(0), 3, 40);
    }

    private static String offsets(Token token) {
        return token.startOffset() + "–" + token.endOffset();
    }

    /** Every attribute of the selected token. */
    private void renderDetails(Frame frame, Rect area) {
        boolean focused = focused(Focus.DETAILS);
        Optional<Token> selected = selectedToken();
        Block block = panel(" Token ", focused);
        if (selected.isEmpty()) {
            String hint = step().orElse(null) instanceof Step.CharFilter
                    ? "A char filter changes the text, before any token."
                    : "";
            frame.renderWidget(Panels.wrapped(List.of(Line.styled(hint, Form.muted())), block, area), area);
            return;
        }
        Token shownToken = selected.get();
        List<Line> lines = new ArrayList<>(List.of(
                Line.from("term              " + TextFormat.escapeControl(shownToken.term())),
                Line.from("position          " + shownToken.position()),
                Line.from("positionIncrement " + shownToken.positionIncrement()),
                Line.from("positionLength    " + shownToken.positionLength()),
                Line.from("offsets           " + offsets(shownToken)),
                Line.from("type              " + TextFormat.escapeControl(shownToken.type()))));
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

    /** The start of {@code text} that the backend takes: as {@link AnalysisModel#withinLimit}. */
    static String withinLimit(String text) {
        return AnalysisModel.withinLimit(text);
    }

    /** The text in the text line, for the tests. */
    LineInput input() {
        return input;
    }

    /** Why the last analysis failed, for the tests. */
    Optional<String> error() {
        return Optional.ofNullable(model.error());
    }
}
