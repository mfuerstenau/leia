package io.github.mfuerstenau.leia.client.analysis;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import io.github.mfuerstenau.leia.client.query.AnalyzerSettings;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeParams;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeResult;
import io.github.mfuerstenau.leia.protocol.analysis.AutoStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.GetAnalysisComponentsResult;
import io.github.mfuerstenau.leia.protocol.analysis.GetAutoStopWordsResult;
import io.github.mfuerstenau.leia.protocol.analysis.StartAutoStopWordsParams;
import io.github.mfuerstenau.leia.protocol.analysis.Token;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisInIndex;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/**
 * The model of the analysis screen (ADR 0014, ADR 0136, ADR 0144): the text, the field it is analyzed
 * for, and what the analyzer makes of the text, step by step: the text after each char filter, and
 * the tokens after the tokenizer and each token filter. The analyzer is the client's {@link
 * SharedAnalysis}, which this model edits. It works without an open index. With one, a field of it can
 * be picked (ADR 0039): the text is analyzed for that field, with its own analyzer if it has one; and
 * a search finds auto stop words of the index's fields, in a job. Its session sends its {@link
 * Request}s and hands out its state as a view.
 *
 * <p>Its analyses are not jobs, and the backend answers them in order, so the reply to the last
 * analysis asked for comes last and is the one shown.
 *
 * <p>Not thread-safe: on the client's thread.
 */
public final class AnalysisModel {

    /** Why auto stop words can't be found without an index. */
    public static final Message NO_INDEX = unsupported("no-index");

    /** Why auto stop words can't be found: a {@code reason} of {@code client-analysis-unsupported}. */
    public static Message unsupported(String reason, Arg... args) {
        List<Arg> all = new ArrayList<>(List.of(Arg.text("reason", reason)));
        all.addAll(List.of(args));
        return Messages.of("client-analysis-unsupported", all);
    }

    /** What the session has to fetch for the analysis screen. */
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

        /**
         * The documents of the analysis's terms in the shown field (ADR 0159), reported back with {@link
         * #termsFound} or {@link #termsFailed} under {@code id}.
         */
        record LookupTerms(long id, GetTermDocFreqsParams params) implements Request {}
    }

    /** What an analysis showed, and the text that was analyzed. */
    public record Shown(String text, AnalyzeResult result) {}

    /**
     * Where the text came from, such as a stored value.
     *
     * @param label a {@code client-analysis-origin}
     */
    public record Origin(String text, Message label) {}

    /** A step of the analysis: the text after a char filter, or the tokens after a stage. */
    public sealed interface Step {
        record CharFilter(int index) implements Step {}

        record Stage(int index) implements Step {}
    }

    /** An analyzer tried for a field, null for the default one, while the backend tries it. */
    private record Trying(@Nullable String field, AnalyzerSettings draft) {}

    private final SharedAnalysis shared;

    /** The indexed fields of the open index; none without one, or without a reader. */
    private List<String> fields = List.of();

    /** Why the open index can't find auto stop words; null if it can. */
    private @Nullable Message unsupported = NO_INDEX;

    /** The field the text is analyzed for; null for the default analyzer. */
    private @Nullable String field;

    /** The search for auto stop words. */
    private final AutoStopWordsSearch stopWords = new AutoStopWordsSearch();

    /** Whether the analysis's terms are in the shown field (ADR 0159). */
    private final TermsInIndex inIndex = new TermsInIndex();

    /** The id of the last search for auto stop words. */
    private long stopWordsId;

    /** The components, once fetched; null before. */
    private @Nullable GetAnalysisComponentsResult components;

    /** Why the components could not be fetched; null otherwise. */
    private @Nullable Message componentsError;

    /** Whether no loaded runtime has analysis (ADR 0071): then there are no components to list. */
    private boolean noAnalysis;

    /** The text, as last submitted. */
    private String line = "";

    private @Nullable Origin origin;

    /** The analyzer that is tried, while the backend tries it; null otherwise. */
    private @Nullable Trying trying;

    /** The last analysis; null before the first one or after it failed. */
    private @Nullable Shown shown;

    /** Why the last analysis failed; null otherwise. */
    private @Nullable Message error;

    private int step = -1;

    private int token;

    /** A model with an analysis of its own. */
    public AnalysisModel() {
        this(new SharedAnalysis());
    }

    /** A model that edits {@code shared}, the client's analysis. */
    public AnalysisModel(SharedAnalysis shared) {
        this.shared = shared;
    }

    /** The current analysis. */
    public AnalysisSettings settings() {
        return shared.settings();
    }

    /** Whether {@code source}, which changed the client's analysis, is this model. */
    public boolean isSource(@Nullable Object source) {
        return source == this;
    }

    /** The indexed fields of the open index. */
    public List<String> fields() {
        return fields;
    }

    /** Why the open index can't find auto stop words; null if it can. */
    public @Nullable Message unsupported() {
        return unsupported;
    }

    /**
     * The open index changed (ADR 0039): its indexed fields, none without one or without a reader,
     * and why it can't find auto stop words, null if it can (ADR 0044). The client's analysis kept or
     * dropped the auto stop words already; the backend stopped the job of a search. A field that is
     * gone is no longer the shown one.
     */
    public void indexChanged(List<String> indexedFields, @Nullable Message unsupported) {
        this.fields = List.copyOf(indexedFields);
        this.unsupported = unsupported;
        if (field != null && !fields.contains(field)) {
            field = null;
        }
        stopWords.indexChanged();
        inIndex.indexChanged();
    }

    /**
     * The lookup of the analysis's terms in the shown field (ADR 0159), if the analysis, the field or
     * the index is another than the last lookup's; none for the default analyzer or without an
     * analysis, which drops the last one.
     */
    public Optional<Request> checkTerms() {
        String in = field != null && fields.contains(field) ? field : null;
        return inIndex.check(shown, in).map(lookup -> new Request.LookupTerms(lookup.id(), lookup.params()));
    }

    /** The documents of the terms of lookup {@code id}, unless another was asked since. */
    public void termsFound(long id, GetTermDocFreqsResult result) {
        inIndex.found(id, result);
    }

    /** Lookup {@code id} failed: {@code why}, or null to show nothing, such as for an index without terms. */
    public void termsFailed(long id, @Nullable Message why) {
        inIndex.failed(id, why);
    }

    /** Whether the analysis's terms are in the shown field; empty without a lookup. */
    public Optional<AnalysisInIndex> inIndex() {
        return inIndex.view();
    }

    /**
     * The documents of each of {@code tokens}, a window of the selected stage's, -1 for a term not looked
     * up; empty unless the stage is the last and its terms were found.
     */
    public List<Integer> docFreqs(List<Token> tokens) {
        boolean last = shown != null && step == stepsLen() - 1 && step().orElse(null) instanceof Step.Stage;
        return last ? inIndex.docFreqs(tokens) : List.of();
    }

    /** The field the text is analyzed for; empty for the default analyzer. */
    public Optional<String> field() {
        return Optional.ofNullable(field);
    }

    /** The analyzer of the shown field: its own, or the default one, which a field's first starts from. */
    public AnalyzerSettings analyzerForField() {
        return settings().analyzer(field);
    }

    /**
     * Analyzes the text for {@code name}, an indexed field, or with the default analyzer for null;
     * then again, if there is an analysis to redo.
     *
     * @throws IllegalArgumentException for a field that isn't indexed
     */
    public Optional<Request> setField(@Nullable String name) {
        if (name != null && !fields.contains(name)) {
            throw new IllegalArgumentException("Field " + name + " isn't indexed");
        }
        if (Objects.equals(name, field)) {
            return Optional.empty();
        }
        field = name;
        return again();
    }

    /** Whether the shown field has an analyzer of its own, which {@link #dropFieldAnalyzer} drops. */
    public boolean fieldHasOwn() {
        return field != null && settings().hasOwn(field);
    }

    /** How many fields other than the shown one have an analyzer of their own. */
    public int othersOwn() {
        return (int) settings().fields().keySet().stream()
                .filter(name -> !name.equals(field))
                .count();
    }

    /** Drops the shown field's own analyzer, which then has the default one; then analyzes again. */
    public Optional<Request> dropFieldAnalyzer() {
        if (field == null || !settings().hasOwn(field)) {
            return Optional.empty();
        }
        shared.set(settings().withoutAnalyzer(field), this);
        return again();
    }

    /** Whether the search for auto stop words runs. */
    public boolean stopWordsRunning() {
        return stopWords.running();
    }

    /** How many terms the search for auto stop words has scanned. */
    public long stopWordsScanned() {
        return stopWords.scanned();
    }

    /** Why the search for auto stop words failed, stopped or can't run; or null. */
    public @Nullable Message stopWordsMessage() {
        return stopWords.message();
    }

    /** The auto stop words of the client's analysis; null for none. */
    public @Nullable AutoStopWords foundStopWords() {
        return settings().stopWords();
    }

    /** Starts the search for auto stop words with {@code params}, unless it runs or the index can't. */
    public Optional<Request> startStopWords(StartAutoStopWordsParams params) {
        if (!stopWords.start(unsupported)) {
            return Optional.empty();
        }
        stopWordsId++;
        return Optional.of(new Request.StartAutoStopWords(stopWordsId, params));
    }

    /** Stops the search for auto stop words; returns the cancel of its job, once it has one. */
    public Optional<Request> stopStopWords() {
        OptionalLong job = stopWords.stop();
        return job.isPresent() ? Optional.of(new Request.CancelAutoStopWords(job.getAsLong())) : Optional.empty();
    }

    /** Drops the auto stop words, unless a search for them runs; then analyzes again. */
    public Optional<Request> clearStopWords() {
        if (stopWords.running() || settings().stopWords() == null) {
            return Optional.empty();
        }
        shared.set(settings().withStopWords(null), this);
        return again();
    }

    /** The search for auto stop words that runs, as its id and job; empty if there is none. */
    public Optional<long[]> autoStopWordsJob() {
        return stopWords.jobId().isPresent()
                ? Optional.of(new long[] {stopWordsId, stopWords.jobId().getAsLong()})
                : Optional.empty();
    }

    /** The job of search {@code id} has started; one that is no longer wanted is stopped. */
    public Optional<Request> autoStopWordsStarted(long id, long jobId) {
        if (id != stopWordsId || !stopWords.running()) {
            return Optional.of(new Request.CancelAutoStopWords(jobId));
        }
        stopWords.started(jobId);
        return Optional.empty();
    }

    /**
     * How far search {@code id} has got; the words it found become the client's, and the text is
     * analyzed again with them.
     */
    public Optional<Request> autoStopWordsProgress(long id, GetAutoStopWordsResult result) {
        if (id != stopWordsId || !stopWords.running()) {
            return Optional.empty();
        }
        Optional<AutoStopWords> found = stopWords.progress(result);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        shared.set(settings().withStopWords(found.get()), this);
        return again();
    }

    /** Search {@code id} failed; one that no longer runs keeps why it stopped. */
    public void autoStopWordsFailed(long id, Message error) {
        if (id == stopWordsId && stopWords.running()) {
            stopWords.failed(error);
        }
    }

    /** The components, the first time; again if they were fetched, since new jars may bring more. */
    public Request components() {
        return new Request.Components();
    }

    /** Whether the components were fetched, or failed to be. */
    public boolean hasComponents() {
        return loadedComponents() != null || componentsError != null || noAnalysis;
    }

    /** The components, once fetched; null before. */
    public @Nullable GetAnalysisComponentsResult loadedComponents() {
        return components;
    }

    /** Why the components could not be fetched; null otherwise. */
    public @Nullable Message componentsError() {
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

    public void componentsFailed(Message error) {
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
     * Takes the analysis of {@code text}. An analyzer that was tried becomes the client's for its
     * field.
     *
     * @return whether it was one tried
     */
    public boolean analyzed(String text, AnalyzeResult result) {
        Trying tried = trying;
        trying = null;
        if (tried != null) {
            shared.set(settings().withAnalyzer(tried.field(), tried.draft()), this);
        }
        int steps = result.charFilters().size() + result.stages().size();
        // The last stage is what the analyzer makes of the text; a new analysis starts there.
        step = steps - 1;
        token = 0;
        shown = new Shown(text, result);
        error = null;
        return tried != null;
    }

    /**
     * The analysis failed. If it tried an analyzer, which is not taken, the analysis shown stays, since
     * the form says why (ADR 0144 §4); otherwise {@link #error} says why.
     *
     * @return whether it was one tried
     */
    public boolean analyzeFailed(Message error) {
        boolean tried = trying != null;
        trying = null;
        if (!tried) {
            shown = null;
            this.error = error;
        }
        return tried;
    }

    /**
     * Analyzes a value from elsewhere, such as a document's stored value, with the current analyzer;
     * {@code label} says where it is from. A value longer than the backend takes is cut to its start.
     */
    public Optional<Request> analyzeValue(String label, String value) {
        return analyzeValue(label, value, null);
    }

    /**
     * Analyzes a value of {@code ofField} from elsewhere, for that field if it is indexed, which becomes
     * the shown one, else for the shown field; cut to what the backend takes.
     */
    public Optional<Request> analyzeValue(String label, String value, @Nullable String ofField) {
        if (ofField != null && fields.contains(ofField)) {
            field = ofField;
        }
        String text = withinLimit(value);
        boolean cut = text.length() < value.length();
        line = text;
        origin = new Origin(
                text,
                Messages.of(
                        "client-analysis-origin",
                        Arg.text("label", label),
                        Arg.text("cut", cut ? "yes" : "no"),
                        Arg.number("max", AnalyzeParams.MAX_TEXT_LENGTH)));
        return analyze(settings(), field);
    }

    /** The text, as last submitted. */
    public String line() {
        return line;
    }

    /** Where the text came from, if it is the text that came; else null. */
    public @Nullable Origin origin() {
        return origin != null && origin.text().equals(line) ? origin : null;
    }

    /** Analyzes {@code text}; empty, with {@link #error} saying why, if it is longer than the backend takes. */
    public Optional<Request> submit(String text) {
        line = text;
        if (line.length() > AnalyzeParams.MAX_TEXT_LENGTH) {
            shown = null;
            error = Messages.of("client-analysis-too-long", Arg.number("max", AnalyzeParams.MAX_TEXT_LENGTH));
            return Optional.empty();
        }
        return analyze(settings(), field);
    }

    /** Analyzes the text with {@code draft} for the shown field, which becomes its analyzer once the backend took it. */
    public Optional<Request> tryAnalyzer(AnalyzerSettings draft) {
        trying = new Trying(field, draft.copy());
        return analyze(settings().withAnalyzer(field, draft), field);
    }

    /** The analysis of the text with {@code with}, for {@code forField}. */
    private Optional<Request> analyze(AnalysisSettings with, @Nullable String forField) {
        return Optional.of(
                new Request.Analyze(new AnalyzeParams(with.analyzer(), line, Optional.ofNullable(forField))));
    }

    /** The analysis again, if there is one to redo. */
    public Optional<Request> again() {
        return shown != null || error != null ? analyze(settings(), field) : Optional.empty();
    }

    /** The last analysis; null before the first one or after it failed. */
    public @Nullable Shown shown() {
        return shown;
    }

    /** Why the last analysis failed; null otherwise. */
    public @Nullable Message error() {
        return error;
    }

    /** How many steps the last analysis has: its char filters and its stages. */
    private int stepsLen() {
        return shown == null
                ? 0
                : shown.result().charFilters().size() + shown.result().stages().size();
    }

    /** The selected step, as an index; -1 without an analysis. */
    public int stepIndex() {
        return step;
    }

    /** Selects step {@code row}, or the nearest there is. Returns whether the selection moved. */
    public boolean selectStep(int row) {
        int steps = stepsLen();
        if (steps == 0) {
            return false;
        }
        int at = Math.clamp(row, 0, steps - 1);
        if (at == step) {
            return false;
        }
        step = at;
        return true;
    }

    /** Selects token {@code row} of the selected stage, or the nearest there is. Returns whether the selection moved. */
    public boolean selectToken(int row) {
        int tokens = stageTokens().map(List::size).orElse(0);
        int at = tokens == 0 ? 0 : Math.clamp(row, 0, tokens - 1);
        if (at == token) {
            return false;
        }
        token = at;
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

    /** The selected token, as an index into {@link #stageTokens}: the token kept, within them. */
    public int selectedTokenIndex() {
        int tokens = stageTokens().map(List::size).orElse(0);
        return tokens == 0 ? 0 : Math.min(token, tokens - 1);
    }

    /**
     * The start of {@code text} that the backend takes, cut between two characters: it counts UTF-16
     * code units, as Java's {@code String.length} does.
     */
    private static String withinLimit(String text) {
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
