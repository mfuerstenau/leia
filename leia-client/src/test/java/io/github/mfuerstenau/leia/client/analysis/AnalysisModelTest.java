package io.github.mfuerstenau.leia.client.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.analysis.AnalysisModel.Request;
import io.github.mfuerstenau.leia.client.analysis.AnalysisModel.Step;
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
import java.util.List;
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

    private static AnalyzeParams params(Optional<Request> request) {
        assertThat(request).isPresent().get().isInstanceOf(Request.Analyze.class);
        return ((Request.Analyze) request.orElseThrow()).params();
    }

    @Test
    void fetchesTheComponentsOnce() {
        AnalysisModel model = new AnalysisModel();

        assertThat(model.initialRequest()).hasValue(new Request.Components());
        model.componentsLoaded(new GetAnalysisComponentsResult(List.of(), List.of(), List.of(), List.of()));
        assertThat(model.initialRequest()).isEmpty();
        AnalysisModel without = new AnalysisModel();
        without.noAnalysis();
        assertThat(without.initialRequest()).isEmpty();
    }

    @Test
    void analyzesTheLineAndShowsTheLastStage() {
        AnalysisModel model = new AnalysisModel();
        model.setLine("red fox");

        AnalyzeParams params = params(model.submit());
        assertThat(params.text()).isEqualTo("red fox");
        assertThat(params.field()).isEmpty();
        assertThat(model.analyzed("red fox", result())).isFalse();

        assertThat(model.step()).hasValue(new Step.Stage(1));
        assertThat(model.selectedToken().map(Token::term)).hasValue("fox");
        assertThat(model.selectStep(0)).isTrue();
        assertThat(model.step()).hasValue(new Step.CharFilter(0));
        assertThat(model.selectedToken()).isEmpty();
        model.selectStep(1);
        assertThat(model.selectToken(1)).isTrue();
        assertThat(model.selectedToken().map(Token::term)).hasValue("fox");
        assertThat(model.selectToken(1)).isFalse();
    }

    @Test
    void refusesATextLongerThanTheBackendTakes() {
        AnalysisModel model = new AnalysisModel();
        model.setLine("x".repeat(AnalyzeParams.MAX_TEXT_LENGTH + 1));

        assertThat(model.submit()).isEmpty();
        assertThat(model.error()).contains("longer than");
    }

    @Test
    void aValueFromElsewhereIsCutAndSaysWhereItIsFrom() {
        AnalysisModel model = new AnalysisModel();

        AnalyzeParams params =
                params(model.analyzeValue("doc 3 · body", "y".repeat(AnalyzeParams.MAX_TEXT_LENGTH + 5)));

        assertThat(params.text()).hasSize(AnalyzeParams.MAX_TEXT_LENGTH);
        assertThat(model.origin().label())
                .isEqualTo("doc 3 · body · first " + AnalyzeParams.MAX_TEXT_LENGTH + " characters");
    }

    @Test
    void anAnalyzerTriedBecomesTheCurrentOneOnceItAnalyzes() {
        AnalysisModel model = new AnalysisModel();
        model.setLine("red");
        AnalyzerSettings draft = model.analyzerForField();

        params(model.tryAnalyzer(draft));
        assertThat(model.analyzeFailed("bad", true)).as("the form shows it").isTrue();
        assertThat(model.error()).isNull();
        params(model.tryAnalyzer(draft));
        assertThat(model.analyzed("red", result())).as("the form closes").isTrue();
    }

    @Test
    void picksAFieldOfTheIndexAndAnalyzesAgain() {
        AnalysisModel model = new AnalysisModel();
        model.indexChanged(List.of("title", "body"), null, false);
        assertThat(model.cycleField(true)).as("nothing analyzed yet").isEmpty();
        model.setLine("red");
        model.analyzed("red", result());

        assertThat(params(model.cycleField(true)).field()).isEqualTo(Optional.of("body"));
        assertThat(model.field()).hasValue("body");
        model.indexChanged(List.of("title"), null, true);
        assertThat(model.field()).as("gone with the index").isEmpty();
    }

    @Test
    void findsAutoStopWordsInAJob() {
        AnalysisModel model = new AnalysisModel();
        model.indexChanged(List.of("body"), null, false);
        AutoStopWordsSearch search = model.openStopWords();
        StartAutoStopWordsParams params =
                new StartAutoStopWordsParams(List.of(), OptionalInt.empty(), OptionalDouble.of(0.4));

        Optional<Request> start = model.startStopWords(params);
        assertThat(start).hasValue(new Request.StartAutoStopWords(1, params));
        assertThat(model.startStopWords(params)).as("while it runs").isEmpty();
        assertThat(model.autoStopWordsStarted(1, 5)).isEmpty();
        assertThat(model.autoStopWordsJob())
                .hasValueSatisfying(job -> assertThat(job).containsExactly(1, 5));
        AutoStopWords found = new AutoStopWords(3, List.of(new FieldStopWords("body", List.of("the"))));
        model.autoStopWordsProgress(1, new GetAutoStopWordsResult(10, Optional.of(found)));

        assertThat(search.running()).isFalse();
        assertThat(model.settings().stopWords()).isEqualTo(found);
        assertThat(model.clearStopWords()).isTrue();
        assertThat(model.settings().stopWords()).isNull();
    }

    @Test
    void aSearchForStopWordsNeedsAnIndex() {
        AnalysisModel model = new AnalysisModel();
        AutoStopWordsSearch search = model.openStopWords();

        assertThat(model.startStopWords(
                        new StartAutoStopWordsParams(List.of(), OptionalInt.empty(), OptionalDouble.of(0.4))))
                .isEmpty();
        assertThat(search.message()).isEqualTo("Auto stop words: " + AnalysisModel.NO_INDEX);
    }

    @Test
    void aStopWordsJobThatIsNoLongerWantedIsStopped() {
        AnalysisModel model = new AnalysisModel();

        assertThat(model.autoStopWordsStarted(1, 5)).hasValue(new Request.CancelAutoStopWords(5));
    }

    @Test
    void theSearchForAutoStopWordsIsByShareOrByDocumentFrequency() {
        assertThat(AutoStopWordsSearch.params(List.of("body"), true, 40, 1))
                .isEqualTo(new StartAutoStopWordsParams(List.of("body"), OptionalInt.empty(), OptionalDouble.of(0.4)));
        assertThat(AutoStopWordsSearch.params(List.of(), false, 40, 7))
                .isEqualTo(new StartAutoStopWordsParams(List.of(), OptionalInt.of(7), OptionalDouble.empty()));
    }
}
