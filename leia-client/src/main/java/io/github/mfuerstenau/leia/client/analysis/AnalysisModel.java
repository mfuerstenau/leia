package io.github.mfuerstenau.leia.client.analysis;

import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import io.github.mfuerstenau.leia.client.query.AnalyzerSettings;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeParams;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeResult;
import io.github.mfuerstenau.leia.protocol.analysis.GetAnalysisComponentsResult;
import io.github.mfuerstenau.leia.protocol.analysis.GetAutoStopWordsResult;
import io.github.mfuerstenau.leia.protocol.analysis.StartAutoStopWordsParams;
import io.github.mfuerstenau.leia.protocol.analysis.Token;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/**
 * The model of the analysis screen (ADR 0014, ADR 0136): the current analyzer, the text, and what the
 * analyzer makes of the text, step by step: the text after each char filter, and the tokens after
 * the tokenizer and each token filter. It works without an open index. With one, a field of it can
 * be picked (ADR 0039): the text is analyzed for that field, with its own analyzer if it has one;
 * and a search finds auto stop words of the index's fields, in a job. A frontend sends its {@link
 * Request}s, draws the state and turns its input into the operations here.
 *
 * <p>Its analyses are not jobs, and the backend answers them in order, so the reply to the last
 * analysis asked for comes last and is the one shown.
 *
 * <p>Not thread-safe: a frontend keeps it on its UI thread.
 */
public final class AnalysisModel {

    /** Why auto stop words can't be found without an index. */
    public static final String NO_INDEX = "needs an index opened with a reader";

    /** What the frontend has to fetch for the analysis screen. */
    public sealed interface Request {

        /** What custom analyzers can be built from, reported back with {@link #componentsLoaded} or {@link #componentsFailed}. */
        record Components() implements Request {}

        /** An analysis, reported back with {@link #analyzed} or {@link #analyzeFailed}. */
        record Analyze(AnalyzeParams params) implements Request {}

        /**
         * A search for auto stop words, reported back with {@link #autoStopWordsStarted}, then {@link
         * #autoStopWordsProgress} or {@link #autoStopWordsFailed}, under {@code id}.
         */
        record StartAutoStopWords(long id, StartAutoStopWordsParams params) implements Request {}

        /** Stops the job of a search for auto stop words; nothing is reported back. */
        record CancelAutoStopWords(long jobId) implements Request {}
    }

    /** What an analysis showed, and the text that was analyzed. */
    public record Shown(String text, AnalyzeResult result) {}

    /** Where the text came from, such as a stored value; shown while the text line holds it. */
    public record Origin(String text, String label) {}

    /** A step of the analysis: the text after a char filter, or the tokens after a stage. */
    public sealed interface Step {
        record CharFilter(int index) implements Step {}

        record Stage(int index) implements Step {}
    }

    private AnalysisSettings settings = new AnalysisSettings();

    /** The indexed fields of the open index; none without one, or without a reader. */
    private List<String> fields = List.of();

    /** Why the open index can't find auto stop words; null if it can. */
    private @Nullable String unsupported = NO_INDEX;

    /** The field the text is analyzed for; null for the default analyzer. */
    private @Nullable String field;

    /** The search for auto stop words, while its popup is open; null otherwise. */
    private @Nullable AutoStopWordsSearch stopWords;

    /** The id of the last search for auto stop words. */
    private long stopWordsId;

    /** The components, once fetched; null before. */
    private @Nullable GetAnalysisComponentsResult components;

    /** Why the components could not be fetched; null otherwise. */
    private @Nullable String componentsError;

    /** Whether no loaded runtime has analysis (ADR 0071): then there are no components to list. */
    private boolean noAnalysis;

    /** The text line. */
    private String line = "";

    private @Nullable Origin origin;

    /** The analysis with an analyzer that is tried, while the backend tries it; null otherwise. */
    private @Nullable AnalysisSettings trying;

    /** The last analysis; null before the first one or after it failed. */
    private @Nullable Shown shown;

    /** Why the last analysis failed; null otherwise. */
    private @Nullable String error;

    private int step = -1;

    private int token;

    /** The current analysis. */
    public AnalysisSettings settings() {
        return settings;
    }

    /** The indexed fields of the open index. */
    public List<String> fields() {
        return fields;
    }

    /**
     * The open index changed (ADR 0039): its indexed fields, none without one or without a reader,
     * and why it can't find auto stop words, null if it can (ADR 0044). Another index drops the auto
     * stop words, a reopen keeps them; the backend stopped the job of a search. A field that is gone
     * is no longer the shown one.
     */
    public void indexChanged(List<String> indexedFields, @Nullable String unsupported, boolean reopen) {
        this.fields = List.copyOf(indexedFields);
        this.unsupported = unsupported;
        settings = settings.forIndex(reopen);
        if (field != null && !fields.contains(field)) {
            field = null;
        }
        if (stopWords != null) {
            stopWords.indexChanged(settings.stopWords());
        }
    }

    /** The field the text is analyzed for; empty for the default analyzer. */
    public Optional<String> field() {
        return Optional.ofNullable(field);
    }

    /** The analyzer of the shown field: its own, or the default one, which a field's first starts from. */
    public AnalyzerSettings analyzerForField() {
        return settings.analyzer(field);
    }

    /** Picks the next field of the index, or the one before, or the default analyzer; then analyzes again. */
    public Optional<Request> cycleField(boolean forward) {
        if (fields.isEmpty()) {
            return Optional.empty();
        }
        List<@Nullable String> choices = new ArrayList<>();
        choices.add(null);
        choices.addAll(fields);
        field = AnalyzerSettings.cycled(field, forward, choices);
        return again();
    }

    /** Whether the shown field has an analyzer of its own, which {@link #dropFieldAnalyzer} drops. */
    public boolean fieldHasOwn() {
        return field != null && settings.hasOwn(field);
    }

    /** Drops the shown field's own analyzer, which then has the default one; then analyzes again. */
    public Optional<Request> dropFieldAnalyzer() {
        if (field == null || !settings.hasOwn(field)) {
            return Optional.empty();
        }
        settings = settings.withoutAnalyzer(field);
        return again();
    }

    /** Opens a search for auto stop words, which shows those found before. */
    public AutoStopWordsSearch openStopWords() {
        AutoStopWordsSearch search = new AutoStopWordsSearch(settings.stopWords());
        stopWords = search;
        return search;
    }

    /** The search for auto stop words, while its popup is open; null otherwise. */
    public @Nullable AutoStopWordsSearch stopWords() {
        return stopWords;
    }

    /** Closes the search for auto stop words; then analyzes again, with the words it found. */
    public Optional<Request> closeStopWords() {
        stopWords = null;
        return again();
    }

    /** Starts the search for auto stop words with {@code params}, unless it runs or the index can't. */
    public Optional<Request> startStopWords(StartAutoStopWordsParams params) {
        if (stopWords == null || !stopWords.start(unsupported)) {
            return Optional.empty();
        }
        stopWordsId++;
        return Optional.of(new Request.StartAutoStopWords(stopWordsId, params));
    }

    /** Stops the search for auto stop words; returns the cancel of its job, once it has one. */
    public Optional<Request> stopStopWords() {
        if (stopWords == null) {
            return Optional.empty();
        }
        OptionalLong job = stopWords.stop();
        return job.isPresent() ? Optional.of(new Request.CancelAutoStopWords(job.getAsLong())) : Optional.empty();
    }

    /** Drops the auto stop words, unless a search for them runs. Returns whether it did. */
    public boolean clearStopWords() {
        if (stopWords == null || !stopWords.clear()) {
            return false;
        }
        settings = settings.withStopWords(null);
        return true;
    }

    /** The search for auto stop words that runs, as its id and job; empty if there is none. */
    public Optional<long[]> autoStopWordsJob() {
        return stopWords != null && stopWords.jobId().isPresent()
                ? Optional.of(new long[] {stopWordsId, stopWords.jobId().getAsLong()})
                : Optional.empty();
    }

    /** The job of search {@code id} has started; one that is no longer wanted is stopped. */
    public Optional<Request> autoStopWordsStarted(long id, long jobId) {
        if (id != stopWordsId || stopWords == null || !stopWords.running()) {
            return Optional.of(new Request.CancelAutoStopWords(jobId));
        }
        stopWords.started(jobId);
        return Optional.empty();
    }

    /** How far search {@code id} has got; the words it found become the current ones. */
    public void autoStopWordsProgress(long id, GetAutoStopWordsResult result) {
        if (id != stopWordsId || stopWords == null) {
            return;
        }
        stopWords.progress(result);
        if (result.stopWords().isPresent()) {
            settings = settings.withStopWords(result.stopWords().orElse(null));
        }
    }

    public void autoStopWordsFailed(long id, String error) {
        if (id == stopWordsId && stopWords != null) {
            stopWords.failed(error);
        }
    }

    /** The components, the first time the screen is shown. */
    public Optional<Request> initialRequest() {
        return hasComponents() ? Optional.empty() : Optional.of(new Request.Components());
    }

    /** Whether the components were fetched, or failed to be. */
    public boolean hasComponents() {
        return components != null || componentsError != null || noAnalysis;
    }

    /** The components, once fetched; null before. */
    public @Nullable GetAnalysisComponentsResult components() {
        return components;
    }

    /** Why the components could not be fetched; null otherwise. */
    public @Nullable String componentsError() {
        return componentsError;
    }

    /** Whether no loaded runtime has analysis (ADR 0071). */
    public boolean hasNoAnalysis() {
        return noAnalysis;
    }

    public void componentsLoaded(GetAnalysisComponentsResult result) {
        components = result;
        componentsError = null;
        noAnalysis = false;
    }

    public void componentsFailed(String error) {
        components = null;
        componentsError = error;
        noAnalysis = false;
    }

    /** No loaded runtime has analysis (ADR 0071), which isn't an error. */
    public void noAnalysis() {
        components = null;
        componentsError = null;
        noAnalysis = true;
    }

    /**
     * Takes the analysis of {@code text}. An analyzer that was tried becomes the current one.
     *
     * @return whether it was one tried, whose form is done then
     */
    public boolean analyzed(String text, AnalyzeResult result) {
        boolean tried = trying != null;
        if (trying != null) {
            settings = trying;
            trying = null;
        }
        int steps = result.charFilters().size() + result.stages().size();
        // The last stage is what the analyzer makes of the text; a new analysis starts there.
        step = steps - 1;
        token = 0;
        shown = new Shown(text, result);
        error = null;
        return tried;
    }

    /**
     * Shows why the analysis failed: in the form of an analyzer that was tried, if it is still open,
     * which then stays open to fix it; otherwise as {@link #error}.
     *
     * @param formOpen whether the form of the analyzer tried is open
     * @return whether the form shows it
     */
    public boolean analyzeFailed(String error, boolean formOpen) {
        boolean tried = trying != null;
        trying = null;
        if (tried && formOpen) {
            return true;
        }
        shown = null;
        this.error = error;
        return false;
    }

    /**
     * Analyzes a value from elsewhere, such as a document's stored value, with the current analyzer;
     * {@code label} says where it is from. A value longer than the backend takes is cut to its start.
     */
    public Optional<Request> analyzeValue(String label, String value) {
        String text = withinLimit(value);
        boolean cut = text.length() < value.length();
        line = text;
        origin = new Origin(text, cut ? label + " · first " + AnalyzeParams.MAX_TEXT_LENGTH + " characters" : label);
        return analyze(settings);
    }

    /** The text line. */
    public String line() {
        return line;
    }

    public void setLine(String text) {
        line = text;
    }

    /** Where the text came from, if it still is the text that came; else null. */
    public @Nullable Origin origin() {
        return origin != null && origin.text().equals(line) ? origin : null;
    }

    /** Analyzes the text line; empty, with {@link #error} saying why, if it is longer than the backend takes. */
    public Optional<Request> submit() {
        if (line.length() > AnalyzeParams.MAX_TEXT_LENGTH) {
            shown = null;
            error = "The text is longer than " + AnalyzeParams.MAX_TEXT_LENGTH + " characters.";
            return Optional.empty();
        }
        return analyze(settings);
    }

    /** Analyzes the text line with {@code draft} for the shown field, which becomes its analyzer once the backend took it. */
    public Optional<Request> tryAnalyzer(AnalyzerSettings draft) {
        trying = settings.withAnalyzer(field, draft);
        return analyze(trying);
    }

    /** The analysis of the text line with {@code with}, for the shown field. */
    private Optional<Request> analyze(AnalysisSettings with) {
        return Optional.of(new Request.Analyze(new AnalyzeParams(with.analyzer(), line, Optional.ofNullable(field))));
    }

    /** The analysis again, if there is one to redo. */
    public Optional<Request> again() {
        return shown != null || error != null ? analyze(settings) : Optional.empty();
    }

    /** The last analysis; null before the first one or after it failed. */
    public @Nullable Shown shown() {
        return shown;
    }

    /** Why the last analysis failed; null otherwise. */
    public @Nullable String error() {
        return error;
    }

    /** How many steps the last analysis has: its char filters and its stages. */
    public int stepsLen() {
        return shown == null
                ? 0
                : shown.result().charFilters().size() + shown.result().stages().size();
    }

    /** The selected step, as an index; -1 without an analysis. */
    public int stepIndex() {
        return step;
    }

    /** The selected token, as an index into the selected stage's tokens. */
    public int tokenIndex() {
        return token;
    }

    /** Selects step {@code row}. Returns whether the selection moved. */
    public boolean selectStep(int row) {
        if (row == step || stepsLen() == 0) {
            return false;
        }
        step = row;
        return true;
    }

    /** Selects token {@code row} of the selected stage. Returns whether the selection moved. */
    public boolean selectToken(int row) {
        if (row == token) {
            return false;
        }
        token = row;
        return true;
    }

    /** The selected step; empty without an analysis. */
    public Optional<Step> step() {
        if (shown == null || step < 0) {
            return Optional.empty();
        }
        int charFilters = shown.result().charFilters().size();
        if (step < charFilters) {
            return Optional.of(new Step.CharFilter(step));
        }
        return step - charFilters < shown.result().stages().size()
                ? Optional.of(new Step.Stage(step - charFilters))
                : Optional.empty();
    }

    /** The tokens of the selected stage; empty if a char filter is selected. */
    public Optional<List<Token>> stageTokens() {
        return step().flatMap(selected -> selected instanceof Step.Stage stage
                ? Optional.of(Objects.requireNonNull(shown)
                        .result()
                        .stages()
                        .get(stage.index())
                        .tokens())
                : Optional.empty());
    }

    /** The selected token; empty if a char filter or an empty stage is selected. */
    public Optional<Token> selectedToken() {
        return stageTokens()
                .filter(tokens -> !tokens.isEmpty())
                .map(tokens -> tokens.get(Math.min(token, tokens.size() - 1)));
    }

    /**
     * The start of {@code text} that the backend takes, cut between two characters: it counts UTF-16
     * code units, as Java's {@code String.length} does.
     */
    public static String withinLimit(String text) {
        if (text.length() <= AnalyzeParams.MAX_TEXT_LENGTH) {
            return text;
        }
        int end = AnalyzeParams.MAX_TEXT_LENGTH;
        if (Character.isLowSurrogate(text.charAt(end)) && Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end);
    }
}
