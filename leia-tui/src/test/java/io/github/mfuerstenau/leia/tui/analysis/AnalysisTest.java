package io.github.mfuerstenau.leia.tui.analysis;

import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.tui.event.KeyModifiers;
import io.github.mfuerstenau.leia.client.analysis.AnalysisModel;
import io.github.mfuerstenau.leia.client.query.AnalyzerSettings;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeParams;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeResult;
import io.github.mfuerstenau.leia.protocol.analysis.AutoStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.CharFilterStep;
import io.github.mfuerstenau.leia.protocol.analysis.FieldStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.GetAutoStopWordsResult;
import io.github.mfuerstenau.leia.protocol.analysis.StartAutoStopWordsParams;
import io.github.mfuerstenau.leia.protocol.analysis.Token;
import io.github.mfuerstenau.leia.protocol.analysis.TokenAttribute;
import io.github.mfuerstenau.leia.protocol.analysis.TokenStage;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisStep;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisStepKind;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/**
 * The analysis screen (ADR 0014, ADR 0039), over its session (ADR 0144): the tests of {@code
 * analysis.rs}, ported.
 */
class AnalysisTest {

    private static Token token(String term, int position, int increment) {
        return new Token(
                term,
                position,
                increment,
                1,
                0,
                term.length(),
                "<ALPHANUM>",
                List.of(new TokenAttribute("KeywordAttribute", "keyword", "false")));
    }

    private static AnalyzeResult result() {
        return new AnalyzeResult(
                List.of(new CharFilterStep("htmlStrip", "The Fox")),
                List.of(
                        new TokenStage("standard", List.of(token("The", 0, 1), token("Fox", 1, 1)), false),
                        new TokenStage("stop", List.of(token("fox", 1, 2)), false)));
    }

    private static AnalyzeResult empty() {
        return new AnalyzeResult(List.of(), List.of());
    }

    private static AnalyzeParams analyze(String text) {
        return new AnalyzeParams(AnalyzerSettings.standardAnalyzer(), text, Optional.empty());
    }

    @Test
    void saysWhyTheComponentsCantBeListed() {
        AnalysisPlay play = new AnalysisPlay();

        play.componentsFailed("down");

        assertThat(play.render(100)).contains("Cannot list the components: down");
    }

    /** Without a loaded runtime that has analysis, the tab says so, and it is no error (ADR 0071). */
    @Test
    void saysWhenNoRuntimeHasAnalysis() {
        AnalysisPlay play = new AnalysisPlay();

        play.noAnalysis();

        assertThat(play.render(100))
                .contains("No loaded runtime has analysis")
                .doesNotContain("Cannot list the components");
    }

    @Test
    void analyzesTheTypedTextWithTheCurrentAnalyzer() {
        AnalysisPlay play = new AnalysisPlay();
        Analysis analysis = play.screen;
        play.press(key('r'));
        assertThat(play.analyses()).as("nothing to analyze again").isZero();
        play.press(key('/'));
        assertThat(analysis.prompting()).isTrue();
        play.type("<b>The</b> Fox");
        assertThat(play.analyses()).as("not while typing").isZero();
        assertThat(play.press(key(KeyCode.ENTER))).isPresent();
        assertThat(play.lastAnalysis()).isEqualTo(analyze("<b>The</b> Fox"));
        assertThat(analysis.prompting()).isFalse();
        play.analyzed(result());

        // The last stage is selected, with its first token.
        assertThat(analysis.step().map(AnalysisStep::name)).hasValue("stop");
        assertThat(analysis.selectedToken().orElseThrow().term()).isEqualTo("fox");
        assertThat(play.render(130))
                .contains("standard analyzer", "htmlStrip", "Tokens after stop · 1", "1·", "KeywordAttribute");

        // r analyzes again; the steps go up to the char filter's text.
        play.press(key('r'));
        assertThat(play.analyses()).isEqualTo(2);
        play.analyzed(result());
        play.press(KeyEvent.ofKey(KeyCode.TAB, KeyModifiers.SHIFT));
        play.press(key(KeyCode.UP));
        assertThat(analysis.step().map(AnalysisStep::name)).hasValue("standard");
        assertThat(analysis.selectedToken().orElseThrow().term()).isEqualTo("The");
        play.press(key(KeyCode.UP));
        assertThat(analysis.step().map(AnalysisStep::kind)).hasValue(AnalysisStepKind.CHAR_FILTER);
        assertThat(analysis.selectedToken()).isEmpty();
        assertThat(play.render(100)).contains("Text after htmlStrip", "The Fox");
    }

    @Test
    void refusesATextTheBackendWouldRefuse() {
        AnalysisPlay play = new AnalysisPlay();
        Analysis analysis = play.screen;
        play.press(key('/'));
        analysis.input().set("é".repeat(AnalyzeParams.MAX_TEXT_LENGTH + 1));

        play.press(key(KeyCode.ENTER));

        assertThat(play.analyses()).isZero();
        assertThat(analysis.prompting()).isTrue();
        assertThat(analysis.error())
                .hasValueSatisfying(error -> assertThat(error).contains("longer"));
    }

    @Test
    void anAppliedAnalyzerBecomesCurrentOnceTheBackendTookIt() {
        AnalysisPlay play = new AnalysisPlay();
        Analysis analysis = play.screen;
        play.press(key('e'));
        // ← switches to the custom chain; Enter applies it.
        play.press(key(KeyCode.LEFT));
        assertThat(play.press(key(KeyCode.ENTER))).containsInstanceOf(Analysis.Op.TryAnalyzer.class);
        assertThat(play.lastAnalysis().analyzer().custom()).isPresent();
        assertThat(play.settings().defaultAnalyzer().isCustom()).isFalse();

        // Refused: the form stays open with the error, the analyzer stays as it was.
        play.analyzeFailed("Invalid analyzer: no tokenizer 'x'");
        assertThat(analysis.prompting()).isTrue();
        assertThat(play.settings().defaultAnalyzer().isCustom()).isFalse();
        assertThat(play.render(100)).contains("no tokenizer 'x'");

        // Taken: the form closes and the analyzer is the current one.
        play.press(key(KeyCode.ENTER));
        play.analyzed(empty());
        assertThat(analysis.prompting()).isFalse();
        assertThat(play.settings().defaultAnalyzer().isCustom()).isTrue();
        assertThat(play.render(100)).contains("standard › lowercase");

        // Esc closes the form without a change.
        play.press(key('e'));
        play.press(key(' '));
        assertThat(play.press(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(analysis.prompting()).isFalse();
        assertThat(play.settings().defaultAnalyzer().isCustom()).isTrue();
    }

    @Test
    void analyzesAValueFromElsewhereCutToWhatTheBackendTakes() {
        AnalysisPlay play = new AnalysisPlay();
        Analysis analysis = play.screen;
        play.analyzeValue("doc 3 · body", "The Fox");
        assertThat(play.lastAnalysis()).isEqualTo(analyze("The Fox"));
        play.analyzed(result());
        assertThat(play.render(100)).contains("Text · doc 3 · body");

        // Once edited, the text is no longer the value.
        play.press(key('/'));
        play.type("!");
        assertThat(play.render(100)).doesNotContain("doc 3");

        // A surrogate pair counts two, and is not split.
        String start = "a".repeat(AnalyzeParams.MAX_TEXT_LENGTH - 1);
        play.analyzeValue("doc 4 · body", start + "🦊");
        assertThat(play.lastAnalysis()).isEqualTo(analyze(start));
        assertThat(analysis.prompting()).isFalse();
        assertThat(play.render(120)).contains("doc 4 · body · first 10,000 characters");
    }

    @Test
    void positionsShowGapsAndSpans() {
        assertThat(Analysis.positionText(token("fox", 3, 1))).isEqualTo("3");
        assertThat(Analysis.positionText(token("fox", 3, 2))).isEqualTo("3·");
        Token span = new Token("wireless", 1, 1, 2, 0, 8, "SYNONYM", List.of());
        assertThat(Analysis.positionText(span)).isEqualTo("1–2");
    }

    @Test
    void showsWhyTheAnalysisFailed() {
        AnalysisPlay play = new AnalysisPlay();
        play.analyzeValue("doc 3 · body", "The Fox");

        play.analyzeFailed("Invalid analyzer: config directory: /x is not a directory");

        assertThat(play.render(100)).contains("/x is not a directory");
    }

    @Test
    void theDetailsScrollNoFurtherThanTheLastLine() {
        AnalysisPlay play = new AnalysisPlay();
        play.analyzeValue("doc 3 · body", "The Fox");
        play.analyzed(result());
        play.press(key(KeyCode.TAB));
        play.press(key(KeyCode.END));
        play.render(100);
        // The next key after End moves at once.
        play.press(key(KeyCode.UP));
        assertThat(play.render(100)).contains("KeywordAttribute");
    }

    @Test
    void marksTheLastStepsTermsThatNoDocumentOfTheFieldHolds() {
        AnalysisPlay play = new AnalysisPlay();
        play.indexChanged(List.of("body", "title"), null, false);
        play.analyzeValue("doc 3 · body", "The Fox");
        play.analyzed(result());
        play.press(key('f'));
        play.analyzed(result());

        play.termsLookedUp(0);

        assertThat(play.render(130)).contains("Docs", "no term in body");
        // An earlier step has no documents.
        play.press(key(KeyCode.TAB));
        play.press(key(KeyCode.TAB));
        play.press(key(KeyCode.UP));
        assertThat(play.render(130)).doesNotContain("Docs").contains("no term in body");
    }

    @Test
    void analyzesForAFieldWithItsOwnAnalyzer() {
        AnalysisPlay play = new AnalysisPlay();
        Analysis analysis = play.screen;
        // Without an index, f picks nothing.
        assertThat(play.press(key('f'))).isEmpty();
        play.indexChanged(List.of("body", "title"), null, false);
        play.analyzeValue("doc 3 · body", "The Fox");
        play.analyzed(result());

        play.press(key('f'));
        assertThat(play.lastAnalysis().field()).hasValue("body");
        play.analyzed(result());
        play.press(key('F'));
        assertThat(play.lastAnalysis().field()).isEmpty();
        play.analyzed(result());
        play.press(key('F'));
        play.analyzed(result());
        assertThat(analysis.view().field()).hasValue("title");
        assertThat(play.render(130)).contains("title: standard analyzer", "the default one");

        // e builds title's own analyzer, from the default one: ← to custom, Enter applies it.
        play.press(key('e'));
        play.press(key(KeyCode.LEFT));
        play.press(key(KeyCode.ENTER));
        AnalyzeParams tried = play.lastAnalysis();
        assertThat(tried.field()).hasValue("title");
        assertThat(tried.analyzer().fields()).singleElement().satisfies(field -> {
            assertThat(field.field()).isEqualTo("title");
            assertThat(field.analyzer().custom()).isPresent();
        });
        assertThat(tried.analyzer().standard()).isPresent();
        play.analyzed(result());
        assertThat(play.settings().hasOwn("title")).isTrue();
        assertThat(play.settings().defaultAnalyzer().isStandard()).isTrue();
        assertThat(play.render(130)).contains("title: standard › lowercase", "its own · D drops it");
        assertThat(analysis.keys().text()).contains("D default");

        // D drops it again.
        assertThat(play.press(key('D'))).containsInstanceOf(Analysis.Op.DropFieldAnalyzer.class);
        assertThat(play.settings().hasOwn("title")).isFalse();

        // Another index without the field shows the default analyzer again.
        play.indexChanged(List.of("body"), null, false);
        assertThat(analysis.view().field()).isEmpty();
    }

    @Test
    void findsAutoStopWordsInAJob() {
        AnalysisPlay play = new AnalysisPlay(List.of("body", "title"), null);
        Analysis analysis = play.screen;
        play.analyzeValue("doc 3 · body", "The Fox");
        play.analyzed(result());
        play.press(key('w'));
        assertThat(analysis.prompting()).isTrue();
        assertThat(play.render(100)).contains("Auto stop words", "every indexed field");

        assertThat(play.press(key(KeyCode.ENTER))).containsInstanceOf(Analysis.Op.StartStopWords.class);
        assertThat(play.server
                        .last(io.github.mfuerstenau.leia.protocol.Methods.START_AUTO_STOP_WORDS)
                        .params())
                .isEqualTo(new StartAutoStopWordsParams(List.of(), OptionalInt.empty(), OptionalDouble.of(0.4)));
        play.stopWordsStarted(7);
        play.stopWordsPolled(new GetAutoStopWordsResult(5000, Optional.empty()));
        assertThat(play.render(100)).contains("5,000 terms scanned");

        var found = new AutoStopWords(
                3, List.of(new FieldStopWords("body", List.of("a", "the")), new FieldStopWords("title", List.of())));
        play.stopWordsPolled(new GetAutoStopWordsResult(6000, Optional.of(found)));
        assertThat(play.settings().stopWords()).isEqualTo(found);
        assertThat(play.lastAnalysis().analyzer().autoStopWords())
                .as("analyzed again with them")
                .containsExactly(new FieldStopWords("body", List.of("a", "the")));
        play.analyzed(result());
        assertThat(play.render(100)).contains("2 words", "more than 3 documents");

        // Esc closes the popup; the field's words show with it.
        play.press(key(KeyCode.ESCAPE));
        assertThat(analysis.prompting()).isFalse();
        play.press(key('f'));
        play.analyzed(result());
        assertThat(play.render(130)).contains("2 auto stop words of body");

        // A reopen keeps them, another index drops them.
        play.indexChanged(List.of("body", "title"), null, true);
        assertThat(play.settings().text()).endsWith("(from before the reopen)");
        play.indexChanged(List.of("body"), null, false);
        assertThat(play.settings().stopWords()).isNull();
    }

    @Test
    void escStopsARunningSearch() {
        AnalysisPlay play = new AnalysisPlay(List.of("body"), null);
        Analysis analysis = play.screen;
        play.press(key('w'));
        play.press(key(KeyCode.ENTER));
        play.stopWordsStarted(7);

        assertThat(play.press(key(KeyCode.ESCAPE))).containsInstanceOf(Analysis.Op.StopStopWords.class);
        assertThat(play.cancelled()).isEqualTo(7);
        assertThat(analysis.prompting()).isTrue();
        assertThat(play.render(100)).contains("Stopped.");
        assertThat(play.press(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(analysis.prompting()).isFalse();

        // Without a reader, the popup says so.
        play.indexChanged(List.of(), AnalysisModel.NO_INDEX, false);
        play.press(key('w'));
        assertThat(play.press(key(KeyCode.ENTER))).isEmpty();
        assertThat(play.render(100)).contains("needs an index opened with a reader");
    }
}
