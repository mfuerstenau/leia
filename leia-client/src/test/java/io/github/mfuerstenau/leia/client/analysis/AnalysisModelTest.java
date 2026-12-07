package io.github.mfuerstenau.leia.client.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.client.analysis.AnalysisModel.Request;
import io.github.mfuerstenau.leia.client.analysis.AnalysisModel.Step;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import io.github.mfuerstenau.leia.client.query.AnalyzerSettings;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeParams;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeResult;
import io.github.mfuerstenau.leia.protocol.analysis.AutoStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.CharFilterStep;
import io.github.mfuerstenau.leia.protocol.analysis.FieldStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.GetAnalysisComponentsResult;
import io.github.mfuerstenau.leia.protocol.analysis.GetAutoStopWordsResult;
import io.github.mfuerstenau.leia.protocol.analysis.StartAutoStopWordsParams;
import io.github.mfuerstenau.leia.protocol.analysis.Token;
import io.github.mfuerstenau.leia.protocol.analysis.TokenStage;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/**
 * The analysis screen's model (ADR 0136): the analyzer and the field, the text, each analysis with
 * its steps and the selected token, and the search for auto stop words; popups, keys and drawing are
 * the frontend's.
 */
class AnalysisModelTest {

    private static Token token(String term, int position) {
        return new Token(term, position, 1, 1, position * 4, position * 4 + 3, "<ALPHANUM>", List.of());
    }

    /** One char filter, then the tokenizer's two tokens and a filter's one. */
    private static AnalyzeResult result() {
        return new AnalyzeResult(
                List.of(new CharFilterStep("html", "red fox")),
                List.of(
                        new TokenStage("standard", List.of(token("red", 0), token("fox", 1)), false),
                        new TokenStage("stop", List.of(token("fox", 1)), false)));
    }

    /** The selected token; empty if a char filter or an empty stage is selected. */
    private static Optional<Token> selected(AnalysisModel model) {
        return model.stageTokens()
                .filter(tokens -> !tokens.isEmpty())
                .map(tokens -> tokens.get(model.selectedTokenIndex()));
    }

    private static AnalyzeParams params(Optional<Request> request) {
        assertThat(request).isPresent().get().isInstanceOf(Request.Analyze.class);
        return ((Request.Analyze) request.orElseThrow()).params();
    }

    @Test
    void knowsWhetherTheComponentsWereFetched() {
        AnalysisModel model = new AnalysisModel();

        assertThat(model.components()).isEqualTo(new Request.Components());
        assertThat(model.hasComponents()).isFalse();
        model.componentsLoaded(new GetAnalysisComponentsResult(List.of(), List.of(), List.of(), List.of()));
        assertThat(model.hasComponents()).isTrue();
        AnalysisModel without = new AnalysisModel();
        without.noAnalysis();
        assertThat(without.hasComponents()).isTrue();
        assertThat(without.hasNoAnalysis()).isTrue();
    }

    @Test
    void analyzesTheLineAndShowsTheLastStage() {
        AnalysisModel model = new AnalysisModel();

        AnalyzeParams params = params(model.submit("red fox"));
        assertThat(params.text()).isEqualTo("red fox");
        assertThat(params.field()).isEmpty();
        assertThat(model.analyzed("red fox", result())).isFalse();

        assertThat(model.step()).hasValue(new Step.Stage(1));
        assertThat(selected(model).map(Token::term)).hasValue("fox");
        assertThat(model.selectStep(0)).isTrue();
        assertThat(model.step()).hasValue(new Step.CharFilter(0));
        assertThat(selected(model)).isEmpty();
        model.selectStep(1);
        assertThat(model.selectToken(1)).isTrue();
        assertThat(selected(model).map(Token::term)).hasValue("fox");
        assertThat(model.selectToken(1)).isFalse();
        assertThat(model.selectToken(9)).as("clamped, kept").isFalse();
        assertThat(model.selectStep(-3)).as("clamped").isTrue();
        assertThat(model.stepIndex()).isZero();
    }

    @Test
    void refusesATextLongerThanTheBackendTakes() {
        AnalysisModel model = new AnalysisModel();

        assertThat(model.submit("x".repeat(AnalyzeParams.MAX_TEXT_LENGTH + 1))).isEmpty();
        assertThat(Objects.requireNonNull(model.error()).fallback()).contains("longer than");
    }

    @Test
    void aValueFromElsewhereIsCutAndSaysWhereItIsFrom() {
        AnalysisModel model = new AnalysisModel();

        AnalyzeParams params =
                params(model.analyzeValue("doc 3 · body", "y".repeat(AnalyzeParams.MAX_TEXT_LENGTH + 5)));

        assertThat(params.text()).hasSize(AnalyzeParams.MAX_TEXT_LENGTH);
        assertThat(Objects.requireNonNull(model.origin()).label().fallback())
                .isEqualTo("doc 3 · body · first 10,000 characters");
    }

    @Test
    void anAnalyzerTriedBecomesTheClientsOnceItAnalyzes() {
        List<Object> sources = new ArrayList<>();
        SharedAnalysis shared = new SharedAnalysis((_, source) -> sources.add(source));
        AnalysisModel model = new AnalysisModel(shared);
        model.submit("red");
        model.analyzed("red", result());
        // A form edits a copy: the analyzer itself is the client's.
        AnalyzerSettings draft = model.analyzerForField().copy();
        draft.setKind(AnalyzerSettings.Kind.PRESET);

        assertThat(params(model.tryAnalyzer(draft)).analyzer()).isEqualTo(draft.analyzer());
        assertThat(model.analyzeFailed(Messages.verbatim("bad")))
                .as("the form shows it")
                .isTrue();
        assertThat(model.error()).isNull();
        assertThat(model.shown()).as("the analysis before stays").isNotNull();
        assertThat(model.settings().isStandard()).isTrue();
        params(model.tryAnalyzer(draft));
        assertThat(model.analyzed("red", result())).as("the form closes").isTrue();
        assertThat(shared.settings().defaultAnalyzer()).isEqualTo(draft);
        assertThat(sources)
                .singleElement()
                .satisfies(source -> assertThat(model.isSource(source)).isTrue());
    }

    @Test
    void anAnalysisThatFailsWithoutATryShowsWhy() {
        AnalysisModel model = new AnalysisModel();
        model.submit("red");

        assertThat(model.analyzeFailed(Messages.verbatim("no runtime"))).isFalse();

        assertThat(Objects.requireNonNull(model.error()).fallback()).isEqualTo("no runtime");
        assertThat(model.again()).as("an error is analyzed again").isPresent();
    }

    @Test
    void picksAFieldOfTheIndexAndAnalyzesAgain() {
        AnalysisModel model = new AnalysisModel();
        model.indexChanged(List.of("title", "body"), null);
        assertThat(model.setField("title")).as("nothing analyzed yet").isEmpty();
        model.submit("red");
        model.analyzed("red", result());

        assertThat(params(model.setField("body")).field()).isEqualTo(Optional.of("body"));
        assertThat(model.field()).hasValue("body");
        assertThat(model.setField("body")).as("the same field").isEmpty();
        assertThatThrownBy(() -> model.setField("rank")).isInstanceOf(IllegalArgumentException.class);
        model.indexChanged(List.of("title"), null);
        assertThat(model.field()).as("gone with the index").isEmpty();
        assertThat(model.setField(null)).as("nothing to change").isEmpty();
    }

    @Test
    void dropsTheFieldsOwnAnalyzer() {
        AnalysisModel model = new AnalysisModel();
        model.indexChanged(List.of("title", "body"), null);
        model.setField("body");
        model.submit("red");
        AnalyzerSettings english = new AnalyzerSettings();
        english.setKind(AnalyzerSettings.Kind.PRESET);
        model.tryAnalyzer(english);
        model.analyzed("red", result());
        assertThat(model.fieldHasOwn()).isTrue();
        assertThat(model.othersOwn()).isZero();
        model.setField("title");
        assertThat(model.othersOwn()).isOne();

        assertThat(model.dropFieldAnalyzer()).as("title has none").isEmpty();
        model.setField("body");
        assertThat(params(model.dropFieldAnalyzer()).analyzer().fields()).isEmpty();
        assertThat(model.fieldHasOwn()).isFalse();
    }

    @Test
    void findsAutoStopWordsInAJob() {
        AnalysisModel model = new AnalysisModel();
        model.indexChanged(List.of("body"), null);
        model.submit("the red fox");
        model.analyzed("the red fox", result());
        StartAutoStopWordsParams params =
                new StartAutoStopWordsParams(List.of(), OptionalInt.empty(), OptionalDouble.of(0.4));

        Optional<Request> start = model.startStopWords(params);
        assertThat(start).hasValue(new Request.StartAutoStopWords(1, params));
        assertThat(model.startStopWords(params)).as("while it runs").isEmpty();
        assertThat(model.autoStopWordsStarted(1, 5)).isEmpty();
        assertThat(model.autoStopWordsJob())
                .hasValueSatisfying(job -> assertThat(job).containsExactly(1, 5));
        AutoStopWords found = new AutoStopWords(3, List.of(new FieldStopWords("body", List.of("the"))));
        assertThat(model.autoStopWordsProgress(1, new GetAutoStopWordsResult(4, Optional.empty())))
                .isEmpty();
        assertThat(model.stopWordsScanned()).isEqualTo(4);

        assertThat(params(model.autoStopWordsProgress(1, new GetAutoStopWordsResult(10, Optional.of(found))))
                        .analyzer()
                        .autoStopWords())
                .as("analyzed again with them")
                .containsExactly(new FieldStopWords("body", List.of("the")));
        assertThat(model.stopWordsRunning()).isFalse();
        assertThat(model.foundStopWords()).isEqualTo(found);
        assertThat(params(model.clearStopWords()).analyzer().autoStopWords()).isEmpty();
        assertThat(model.foundStopWords()).isNull();
        assertThat(model.clearStopWords()).as("none left").isEmpty();
    }

    @Test
    void aSearchForStopWordsStopsWithTheIndexAndKeepsWhy() {
        AnalysisModel model = new AnalysisModel();
        model.indexChanged(List.of("body"), null);
        model.startStopWords(new StartAutoStopWordsParams(List.of(), OptionalInt.of(3), OptionalDouble.empty()));
        model.autoStopWordsStarted(1, 5);

        model.indexChanged(List.of("body"), null);
        model.autoStopWordsFailed(1, Messages.verbatim("No job 5"));

        assertThat(model.stopWordsRunning()).isFalse();
        assertThat(Objects.requireNonNull(model.stopWordsMessage()).fallback())
                .isEqualTo("Stopped: the index changed.");
        assertThat(model.autoStopWordsJob()).isEmpty();
    }

    @Test
    void aSearchForStopWordsNeedsAnIndex() {
        AnalysisModel model = new AnalysisModel();

        assertThat(model.startStopWords(
                        new StartAutoStopWordsParams(List.of(), OptionalInt.empty(), OptionalDouble.of(0.4))))
                .isEmpty();
        assertThat(Objects.requireNonNull(model.stopWordsMessage()).fallback())
                .isEqualTo("Auto stop words: needs an index opened with a reader");
    }

    @Test
    void aStopWordsJobThatIsNoLongerWantedIsStopped() {
        AnalysisModel model = new AnalysisModel();

        assertThat(model.autoStopWordsStarted(1, 5)).hasValue(new Request.CancelAutoStopWords(5));
    }

    @Test
    void theSearchForAutoStopWordsIsByShareOrByDocumentFrequency() {
        assertThat(AnalysisSettings.autoStopWords(List.of("body"), true, 40, 1))
                .isEqualTo(new StartAutoStopWordsParams(List.of("body"), OptionalInt.empty(), OptionalDouble.of(0.4)));
        assertThat(AnalysisSettings.autoStopWords(List.of(), false, 40, 7))
                .isEqualTo(new StartAutoStopWordsParams(List.of(), OptionalInt.of(7), OptionalDouble.empty()));
    }
}
