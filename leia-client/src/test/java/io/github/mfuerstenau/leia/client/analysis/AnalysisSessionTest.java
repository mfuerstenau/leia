package io.github.mfuerstenau.leia.client.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import io.github.mfuerstenau.leia.client.query.AnalyzerSettings;
import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeParams;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeResult;
import io.github.mfuerstenau.leia.protocol.analysis.AutoStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.AvailableComponent;
import io.github.mfuerstenau.leia.protocol.analysis.CharFilterStep;
import io.github.mfuerstenau.leia.protocol.analysis.FieldStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.GetAnalysisComponentsResult;
import io.github.mfuerstenau.leia.protocol.analysis.GetAutoStopWordsResult;
import io.github.mfuerstenau.leia.protocol.analysis.StartAutoStopWordsParams;
import io.github.mfuerstenau.leia.protocol.analysis.Token;
import io.github.mfuerstenau.leia.protocol.analysis.TokenStage;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisAnalyzerKind;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisComponentsState;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisInIndex;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisStep;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisStepKind;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisTokens;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisView;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.ListColumn;
import io.github.mfuerstenau.leia.protocol.app.session.ListSort;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsResult;
import io.github.mfuerstenau.leia.protocol.terms.TermDocFreq;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * The analysis screen's session (ADR 0140, ADR 0144): it fetches the components, analyzes, finds auto
 * stop words in a job, edits the client's analysis, and hands out its views, the selected step's
 * tokens as a window around the selected one.
 */
class AnalysisSessionTest {

    private static final GetAnalysisComponentsResult COMPONENTS = new GetAnalysisComponentsResult(
            List.of(),
            List.of(new AvailableComponent("htmlStrip", "HTMLStripCharFilterFactory")),
            List.of(new AvailableComponent("standard", "StandardTokenizerFactory")),
            List.of(new AvailableComponent("lowercase", "LowerCaseFilterFactory")));

    private final ScriptedBackend server = new ScriptedBackend();
    private final RecordingSink sink = new RecordingSink();
    private final ManualScheduler scheduler = new ManualScheduler();
    private final List<Object> changes = new ArrayList<>();
    private final SharedAnalysis shared =
            new SharedAnalysis((_, source) -> changes.add(source == null ? "index" : source));

    /** The session a test works with. */
    private AnalysisSession last;

    private AnalysisView sessionView() {
        return last.view();
    }

    private AnalysisSession session(List<String> fields, @Nullable Message unsupported, int window) {
        return new AnalysisSession(3, server, Runnable::run, scheduler, sink, shared, fields, unsupported, window);
    }

    private AnalysisSession session() {
        return session(List.of(), AnalysisModel.NO_INDEX, 5);
    }

    private static Token token(int position) {
        return new Token("t" + position, position, 1, 1, position * 3, position * 3 + 2, "<ALPHANUM>", List.of());
    }

    /** A char filter, then a tokenizer with {@code tokens} tokens, then a filter with the first one. */
    private static AnalyzeResult result(int tokens) {
        List<Token> all =
                IntStream.range(0, tokens).mapToObj(AnalysisSessionTest::token).toList();
        return new AnalyzeResult(
                List.of(new CharFilterStep("htmlStrip", "red fox")),
                List.of(
                        new TokenStage("standard", all, false),
                        new TokenStage("stop", all.isEmpty() ? List.of() : List.of(all.getFirst()), true)));
    }

    /** A session whose components came and whose analysis of {@code text} shows {@code tokens} tokens, taken. */
    private AnalysisSession analyzed(AnalysisSession session, String text, int tokens) {
        session.start();
        server.last(Methods.GET_ANALYSIS_COMPONENTS).complete(COMPONENTS);
        session.submit(text);
        server.last(Methods.ANALYZE).complete(result(tokens));
        session.view();
        sink.clear();
        server.clear();
        return session;
    }

    private static ErrorCode code(Throwable e) {
        return ((RpcException) e).code();
    }

    private static AnalysisTokens tokens(AnalysisView view) {
        return view.tokens().orElseThrow();
    }

    @Test
    void itsStartAnswersTheFirstViewAndFetchesTheComponents() {
        last = session();
        AnalysisView view = last.start();

        assertThat(view.session()).isEqualTo(3);
        assertThat(view.fields()).isEmpty();
        assertThat(view.field()).isEmpty();
        assertThat(view.analyzer().kind()).isEqualTo(AnalysisAnalyzerKind.STANDARD);
        assertThat(view.analyzerText().stream().map(Message::fallback)).containsExactly("standard analyzer");
        assertThat(view.components().state()).isEqualTo(AnalysisComponentsState.LOADING);
        assertThat(view.stopWordsUnsupported().map(Message::fallback)).hasValue(AnalysisModel.NO_INDEX.fallback());
        assertThat(view.steps()).isEmpty();
        assertThat(view.running()).isFalse();
        assertThat(server.names()).containsExactly("getAnalysisComponents");
        assertThat(sink.changes()).isEmpty();

        server.last(Methods.GET_ANALYSIS_COMPONENTS).complete(COMPONENTS);

        assertThat(sink.changes())
                .singleElement()
                .satisfies(change -> assertThat(change.session()).isEqualTo(3));
        AnalysisView loaded = sessionView();
        assertThat(loaded.components().state()).isEqualTo(AnalysisComponentsState.LOADED);
        assertThat(loaded.components().components()).hasValue(COMPONENTS);
    }

    @Test
    void componentsThatNoRuntimeHasAreNoError() {
        last = session();
        last.start();

        server.last(Methods.GET_ANALYSIS_COMPONENTS).fail(new RpcException(ErrorCode.NOT_SUPPORTED, "No analysis"));

        assertThat(sessionView().components().state()).isEqualTo(AnalysisComponentsState.NO_ANALYSIS);
        assertThat(sessionView().components().error()).isEmpty();
    }

    @Test
    void componentsThatFailSayWhy() {
        last = session();
        last.start();

        server.last(Methods.GET_ANALYSIS_COMPONENTS).fail(new RpcException(ErrorCode.INVALID_PARAMS, "broken jar"));

        assertThat(sessionView().components().state()).isEqualTo(AnalysisComponentsState.FAILED);
        assertThat(sessionView().components().error())
                .map(Message::fallback)
                .hasValueSatisfying(error -> assertThat(error).contains("broken jar"));
    }

    @Test
    void itsStartIsAWindowFromOneToTheMost() {
        assertThatThrownBy(() -> AnalysisSession.checkWindow(0))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));
        assertThatThrownBy(() -> AnalysisSession.checkWindow(1001)).isInstanceOf(RpcException.class);
    }

    @Test
    void aSubmitAnalyzesAndItsAnalysisIsNotified() {
        last = session();
        last.start();
        server.last(Methods.GET_ANALYSIS_COMPONENTS).complete(COMPONENTS);
        last.view();
        sink.clear();

        AnalysisView submitted = last.submit("red fox");

        assertThat(submitted.line()).isEqualTo("red fox");
        assertThat(submitted.running()).isTrue();
        AnalyzeParams params = (AnalyzeParams) server.last(Methods.ANALYZE).params();
        assertThat(params.text()).isEqualTo("red fox");
        assertThat(params.field()).isEmpty();
        assertThat(sink.changes()).isEmpty();

        server.last(Methods.ANALYZE).complete(result(3));

        assertThat(sink.changes()).hasSize(1);
        AnalysisView view = sessionView();
        assertThat(view.running()).isFalse();
        assertThat(view.analyzedText()).hasValue("red fox");
        assertThat(view.steps())
                .containsExactly(
                        new AnalysisStep(AnalysisStepKind.CHAR_FILTER, "htmlStrip", 0, false),
                        new AnalysisStep(AnalysisStepKind.STAGE, "standard", 3, false),
                        new AnalysisStep(AnalysisStepKind.STAGE, "stop", 1, true));
        assertThat(view.step()).as("the last stage").isEqualTo(OptionalInt.of(2));
        assertThat(tokens(view).tokens()).extracting(Token::term).containsExactly("t0");
        assertThat(view.charFilterText()).isEmpty();
    }

    @Test
    void aTextTooLongShowsWhyWithoutACall() {
        last = analyzed(session(), "red", 1);

        AnalysisView view = last.submit("x".repeat(AnalyzeParams.MAX_TEXT_LENGTH + 1));

        assertThat(view.error())
                .map(Message::fallback)
                .hasValueSatisfying(error -> assertThat(error).contains("longer than"));
        assertThat(view.steps()).isEmpty();
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void aValueFromElsewhereIsAnalyzedWithWhereItCameFrom() {
        last = analyzed(session(), "red", 1);

        AnalysisView view = last.analyzeValue("doc 3 · body", "blue sky");

        assertThat(view.line()).isEqualTo("blue sky");
        assertThat(view.origin().map(Message::fallback)).hasValue("doc 3 · body");
        assertThat(((AnalyzeParams) server.last(Methods.ANALYZE).params()).text())
                .isEqualTo("blue sky");
        assertThat(last.submit("typed").origin()).isEmpty();
    }

    @Test
    void theTokensComeAsAWindowAroundTheSelectedOne() {
        last = analyzed(session(), "many", 50);

        AnalysisView stage = last.selectStep(1);
        AnalysisTokens first = tokens(stage);
        assertThat(first.size()).isEqualTo(50);
        assertThat(first.selected()).isZero();
        assertThat(first.offset()).isZero();
        assertThat(first.tokens()).hasSize(6);

        AnalysisTokens moved = tokens(last.selectToken(40));
        assertThat(moved.list()).as("the same list").isEqualTo(first.list());
        assertThat(moved.selected()).isEqualTo(40);
        assertThat(moved.offset()).isEqualTo(35);
        assertThat(moved.tokens())
                .extracting(Token::position)
                .containsExactly(35, 36, 37, 38, 39, 40, 41, 42, 43, 44, 45);
        assertThat(tokens(last.selectToken(99)).selected()).as("clamped").isEqualTo(49);

        AnalysisView filter = last.selectStep(0);
        assertThat(filter.tokens()).isEmpty();
        assertThat(filter.charFilterText()).hasValue("red fox");
        assertThat(tokens(last.selectStep(2)).list()).as("another step").isNotEqualTo(first.list());
        assertThat(last.selectStep(-4).step()).as("clamped").isEqualTo(OptionalInt.of(0));
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void aScrollMovesTheWindowAndKeepsTheSelection() {
        last = analyzed(session(), "many", 50);
        AnalysisTokens first = tokens(last.selectStep(1));

        AnalysisTokens scrolled = tokens(last.scroll(first.list(), 30));
        assertThat(scrolled.list()).isEqualTo(first.list());
        assertThat(scrolled.selected()).as("the selection stays").isZero();
        assertThat(scrolled.offset()).isEqualTo(25);
        assertThat(scrolled.tokens()).extracting(Token::position).contains(30);
        assertThat(tokens(last.view()).offset()).as("until the selection moves").isEqualTo(25);
        assertThat(tokens(last.scroll(first.list(), 99)).offset()).as("clamped").isEqualTo(44);
        assertThat(server.calls()).isEmpty();

        AnalysisTokens selected = tokens(last.selectToken(2));
        assertThat(selected.offset()).as("a select ends the scroll").isZero();
        assertThat(selected.selected()).isEqualTo(2);
    }

    @Test
    void anOrderSortsEveryStepsTokensAlikeWithTheSelectionOnItsToken() throws RpcException {
        last = analyzed(session(), "many", 50);
        tokens(last.selectStep(1));
        last.selectToken(40);

        AnalysisTokens sorted = tokens(last.order(ListColumn.POSITION, true));
        assertThat(sorted.sort()).hasValue(new ListSort(ListColumn.POSITION, true));
        assertThat(sorted.selected()).isEqualTo(9);
        assertThat(sorted.tokens().get(sorted.selected() - sorted.offset()).position())
                .isEqualTo(40);

        // A token the frontend selects is a position of the order shown.
        AnalysisTokens first = tokens(last.selectToken(0));
        assertThat(first.tokens().getFirst().position()).isEqualTo(49);

        assertThat(tokens(last.selectStep(2)).sort())
                .as("another step alike")
                .hasValue(new ListSort(ListColumn.POSITION, true));
        assertThat(tokens(last.order(null, false)).sort()).isEmpty();
        assertThatThrownBy(() -> last.order(ListColumn.SCORE, false)).isInstanceOf(RpcException.class);
    }

    @Test
    void aScrollEndsWithItsListAndAStaleOneIsIgnored() {
        last = analyzed(session(), "many", 50);
        AnalysisTokens first = tokens(last.selectStep(1));
        last.scroll(first.list(), 30);

        last.repeat();
        server.last(Methods.ANALYZE).complete(result(50));
        AnalysisTokens again = tokens(last.selectStep(1));
        assertThat(again.list()).isNotEqualTo(first.list());
        assertThat(again.offset()).as("a new analysis ends the scroll").isZero();

        AnalysisTokens stale = tokens(last.scroll(first.list(), 30));
        assertThat(stale.offset()).as("a scroll of a list no longer shown").isZero();
        assertThat(tokens(last.scroll(again.list(), 30)).offset()).isEqualTo(25);
        assertThat(last.selectStep(0).tokens()).isEmpty();
        assertThat(last.scroll(again.list(), 30).tokens())
                .as("a char filter has none")
                .isEmpty();
    }

    @Test
    void aValueOfAnIndexedFieldIsAnalyzedForIt() {
        last = analyzed(session(List.of("title", "body"), null, 5), "red", 1);

        AnalysisView view = last.analyzeValue("doc 3 · body", "blue sky", "body");

        assertThat(view.field()).hasValue("body");
        assertThat(view.origin().map(Message::fallback)).hasValue("doc 3 · body");
        AnalyzeParams params = (AnalyzeParams) server.last(Methods.ANALYZE).params();
        assertThat(params.text()).isEqualTo("blue sky");
        assertThat(params.field()).hasValue("body");
        assertThat(server.names()).as("one analysis").containsExactly("analyze");
    }

    @Test
    void aValueOfAFieldNotIndexedKeepsTheShownField() throws RpcException {
        last = analyzed(session(List.of("title", "body"), null, 5), "red", 1);
        last.setField("title");
        server.clear();

        AnalysisView view = last.analyzeValue("doc 3 · id", "x-1", "id");

        assertThat(view.field()).hasValue("title");
        assertThat(((AnalyzeParams) server.last(Methods.ANALYZE).params()).field())
                .hasValue("title");
        String long_ = "a".repeat(AnalyzeParams.MAX_TEXT_LENGTH + 1);
        assertThat(last.analyzeValue("doc 4 · body", long_, "body").origin().map(Message::fallback))
                .hasValue("doc 4 · body · first " + String.format(Locale.ROOT, "%,d", AnalyzeParams.MAX_TEXT_LENGTH)
                        + " characters");
    }

    @Test
    void aNewAnalysisIsANewList() {
        last = analyzed(session(), "many", 5);
        long before = tokens(last.view()).list();

        last.repeat();
        server.last(Methods.ANALYZE).complete(result(4));

        assertThat(tokens(last.view()).list()).isNotEqualTo(before);
    }

    @Test
    void anAnalyzerTriedBecomesTheClientsAndTheTriedSaysSo() {
        last = analyzed(session(), "red", 2);
        AnalyzerSettings english = new AnalyzerSettings();
        english.setKind(AnalyzerSettings.Kind.PRESET);

        AnalysisView trying = last.tryAnalyzer(english.toRecord());
        assertThat(trying.tried()).isEmpty();
        assertThat(trying.analyzer().kind()).as("not yet").isEqualTo(AnalysisAnalyzerKind.STANDARD);
        assertThat(((AnalyzeParams) server.last(Methods.ANALYZE).params()).analyzer())
                .isEqualTo(english.analyzer());
        server.last(Methods.ANALYZE).fail(new RpcException(ErrorCode.INVALID_PARAMS, "no such preset"));

        AnalysisView refused = last.view();
        assertThat(refused.tried()).hasValueSatisfying(tried -> {
            assertThat(tried.serial()).isEqualTo(1);
            assertThat(tried.error())
                    .map(Message::fallback)
                    .hasValueSatisfying(error -> assertThat(error).contains("no such preset"));
        });
        assertThat(refused.error()).as("the form says why").isEmpty();
        assertThat(refused.steps()).as("the analysis before stays").isNotEmpty();
        assertThat(changes).isEmpty();

        last.tryAnalyzer(english.toRecord());
        server.last(Methods.ANALYZE).complete(result(2));

        AnalysisView taken = last.view();
        assertThat(taken.tried()).hasValueSatisfying(tried -> {
            assertThat(tried.serial()).isEqualTo(2);
            assertThat(tried.error()).isEmpty();
        });
        assertThat(taken.analyzer().kind()).isEqualTo(AnalysisAnalyzerKind.PRESET);
        assertThat(taken.analyzerText().stream().map(Message::fallback)).containsExactly("EnglishAnalyzer");
        assertThat(shared.settings().defaultAnalyzer()).isEqualTo(english);
        assertThat(changes).hasSize(1);
    }

    @Test
    void aFieldOfTheIndexIsAnalyzedForAndItsOwnAnalyzerDropped() throws RpcException {
        last = analyzed(session(List.of("title", "body"), null, 5), "red", 2);
        assertThatThrownBy(() -> last.setField("rank"))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.FIELD_NOT_FOUND));

        AnalysisView body = last.setField("body");
        assertThat(body.field()).hasValue("body");
        assertThat(((AnalyzeParams) server.last(Methods.ANALYZE).params()).field())
                .hasValue("body");
        server.last(Methods.ANALYZE).complete(result(2));
        AnalyzerSettings english = new AnalyzerSettings();
        english.setKind(AnalyzerSettings.Kind.PRESET);
        last.tryAnalyzer(english.toRecord());
        server.last(Methods.ANALYZE).complete(result(2));

        AnalysisView own = last.view();
        assertThat(own.own()).isTrue();
        assertThat(own.othersOwn()).isZero();
        assertThat(shared.settings().hasOwn("body")).isTrue();
        assertThat(shared.settings().defaultAnalyzer().isStandard()).isTrue();
        assertThat(last.setField(null).othersOwn()).isOne();

        last.setField("body");
        AnalysisView dropped = last.dropFieldAnalyzer();
        assertThat(dropped.own()).isFalse();
        assertThat(shared.settings().hasOwn("body")).isFalse();
    }

    /** A tokenizer's tokens of {@code terms}, then a filter that keeps them; the filter is the last step. */
    private static AnalyzeResult terms(String... terms) {
        List<Token> all = new ArrayList<>();
        for (int i = 0; i < terms.length; i++) {
            all.add(new Token(terms[i], i, 1, 1, i * 4, i * 4 + 3, "<ALPHANUM>", List.of()));
        }
        return new AnalyzeResult(
                List.of(), List.of(new TokenStage("standard", all, false), new TokenStage("stem", all, false)));
    }

    /** A session of an index with the fields title and body, whose analysis of {@code text} for body came. */
    private AnalysisSession analyzedForBody(AnalyzeResult result) throws RpcException {
        AnalysisSession session = session(List.of("title", "body"), null, 5);
        session.start();
        server.last(Methods.GET_ANALYSIS_COMPONENTS).complete(COMPONENTS);
        session.setField("body");
        session.submit("text");
        server.last(Methods.ANALYZE).complete(result);
        return session;
    }

    private static List<TermDocFreq> docFreqs(Object... termsAndCounts) {
        List<TermDocFreq> all = new ArrayList<>();
        for (int i = 0; i < termsAndCounts.length; i += 2) {
            all.add(new TermDocFreq((String) termsAndCounts[i], (Integer) termsAndCounts[i + 1]));
        }
        return all;
    }

    @Test
    void theLastStepsTermsAreLookedUpInTheShownFieldOnceEach() throws RpcException {
        last = analyzedForBody(terms("runn", "fox", "runn"));

        assertThat(server.last(Methods.GET_TERM_DOC_FREQS).params())
                .isEqualTo(new GetTermDocFreqsParams("body", List.of("runn", "fox")));
        AnalysisInIndex checking = last.view().inIndex().orElseThrow();
        assertThat(checking.checking()).isTrue();
        assertThat(checking.field()).isEqualTo("body");
        assertThat(tokens(last.view()).docFreqs()).isEmpty();
        sink.clear();

        server.last(Methods.GET_TERM_DOC_FREQS).complete(new GetTermDocFreqsResult(docFreqs("runn", 0, "fox", 4)));

        assertThat(sink.changes()).hasSize(1);
        AnalysisView view = last.view();
        AnalysisInIndex checked = view.inIndex().orElseThrow();
        assertThat(checked.checking()).isFalse();
        assertThat(checked.terms()).isEqualTo(2);
        assertThat(checked.missing()).isOne();
        assertThat(checked.partial()).isFalse();
        assertThat(checked.summary().map(Message::fallback)).hasValue("1 of 2 terms not in body");
        assertThat(checked.error()).isEmpty();
        assertThat(tokens(view).docFreqs()).as("one per token").containsExactly(0, 4, 0);
        assertThat(tokens(last.selectStep(0)).docFreqs())
                .as("only the last step's")
                .isEmpty();
    }

    @Test
    void everyTermFoundSaysSo() throws RpcException {
        last = analyzedForBody(terms("fox"));

        server.last(Methods.GET_TERM_DOC_FREQS).complete(new GetTermDocFreqsResult(docFreqs("fox", 4)));

        assertThat(last.view().inIndex().orElseThrow().summary().map(Message::fallback))
                .hasValue("every term in body");
    }

    @Test
    void theDefaultAnalyzerOrNoIndexLooksNothingUp() throws RpcException {
        last = analyzed(session(List.of("title", "body"), null, 5), "red", 2);

        assertThat(server.calls(Methods.GET_TERM_DOC_FREQS)).isEmpty();
        assertThat(last.view().inIndex()).isEmpty();

        last = analyzed(session(), "red", 2);
        assertThat(server.calls(Methods.GET_TERM_DOC_FREQS)).isEmpty();
        assertThat(last.view().inIndex()).isEmpty();
    }

    @Test
    void anOlderLookupIsDropped() throws RpcException {
        last = analyzedForBody(terms("red"));
        last.submit("fox");
        server.last(Methods.ANALYZE).complete(terms("fox"));
        List<ScriptedBackend.Call> lookups = server.calls(Methods.GET_TERM_DOC_FREQS);
        assertThat(lookups).hasSize(2);

        lookups.getFirst().complete(new GetTermDocFreqsResult(docFreqs("red", 0)));
        assertThat(last.view().inIndex().orElseThrow().checking()).isTrue();

        lookups.getLast().complete(new GetTermDocFreqsResult(docFreqs("fox", 2)));
        assertThat(last.view().inIndex().orElseThrow().missing()).isZero();
        assertThat(tokens(last.view()).docFreqs()).containsExactly(2);
    }

    @Test
    void anotherIndexLooksUpAgainOrNotAtAll() throws RpcException {
        last = analyzedForBody(terms("fox"));
        server.last(Methods.GET_TERM_DOC_FREQS).complete(new GetTermDocFreqsResult(docFreqs("fox", 4)));

        last.indexChanged(List.of("title", "body"), null);

        assertThat(server.calls(Methods.GET_TERM_DOC_FREQS)).hasSize(2);
        assertThat(last.view().inIndex().orElseThrow().checking()).isTrue();
        server.last(Methods.GET_TERM_DOC_FREQS).complete(new GetTermDocFreqsResult(docFreqs("fox", 1)));
        assertThat(tokens(last.view()).docFreqs()).containsExactly(1);

        last.indexChanged(List.of("title"), null);

        assertThat(server.calls(Methods.GET_TERM_DOC_FREQS)).hasSize(2);
        assertThat(last.view().inIndex()).isEmpty();
        assertThat(tokens(last.view()).docFreqs()).isEmpty();
    }

    @Test
    void aFailedLookupSaysWhyAndOneNotSupportedShowsNothing() throws RpcException {
        last = analyzedForBody(terms("fox"));

        server.last(Methods.GET_TERM_DOC_FREQS)
                .fail(new RpcException(ErrorCode.INDEX_NOT_READABLE, "Cannot read the terms"));

        AnalysisInIndex failed = last.view().inIndex().orElseThrow();
        assertThat(failed.checking()).isFalse();
        assertThat(failed.error()).isPresent();
        assertThat(failed.summary()).isEmpty();
        assertThat(tokens(last.view()).docFreqs()).isEmpty();

        last.repeat();
        server.last(Methods.ANALYZE).complete(terms("fox"));
        server.last(Methods.GET_TERM_DOC_FREQS).fail(new RpcException(ErrorCode.NOT_SUPPORTED, "No terms"));

        assertThat(last.view().inIndex()).isEmpty();
    }

    @Test
    void beyondTheMostTermsOnlyTheFirstAreLookedUp() throws RpcException {
        int max = GetTermDocFreqsParams.MAX_TERMS;
        last = analyzedForBody(
                terms(IntStream.rangeClosed(0, max).mapToObj(i -> "t" + i).toArray(String[]::new)));

        GetTermDocFreqsParams params =
                (GetTermDocFreqsParams) server.last(Methods.GET_TERM_DOC_FREQS).params();
        assertThat(params.terms()).hasSize(max).doesNotContain("t" + max);
        server.last(Methods.GET_TERM_DOC_FREQS)
                .complete(new GetTermDocFreqsResult(params.terms().stream()
                        .map(term -> new TermDocFreq(term, 1))
                        .toList()));

        AnalysisInIndex checked = last.view().inIndex().orElseThrow();
        assertThat(checked.partial()).isTrue();
        assertThat(checked.terms()).isEqualTo(max);
        assertThat(checked.summary().map(Message::fallback)).hasValue("every term in body · first 1,000 terms only");
        AnalysisTokens end = tokens(last.selectToken(max));
        assertThat(end.docFreqs().getLast()).as("a term not looked up").isEqualTo(-1);
        assertThat(end.docFreqs().getFirst()).isEqualTo(1);
    }

    @Test
    void anotherIndexGivesItOtherFields() throws RpcException {
        last = analyzed(session(List.of("title", "body"), null, 5), "red", 2);
        last.setField("body");
        sink.clear();

        last.indexChanged(List.of("title"), AnalysisModel.unsupported("needs-reader"));

        assertThat(sink.changes()).hasSize(1);
        AnalysisView view = last.view();
        assertThat(view.fields()).containsExactly("title");
        assertThat(view.field()).isEmpty();
        assertThat(view.stopWordsUnsupported().map(Message::fallback)).hasValue("needs a reader");
    }

    @Test
    void autoStopWordsAreFoundInAJobAndAnalyzedWith() throws RpcException {
        last = analyzed(session(List.of("title", "body"), null, 5), "the red fox", 3);

        assertThatThrownBy(() -> last.startStopWords(List.of("rank"), 3, null))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.FIELD_NOT_FOUND));
        assertThatThrownBy(() -> last.startStopWords(List.of(), 3, 0.4))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));
        assertThatThrownBy(() -> last.startStopWords(List.of(), null, null))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));

        AnalysisView started = last.startStopWords(List.of("body"), null, 0.4);
        assertThat(started.stopWords().running()).isTrue();
        assertThat(server.last(Methods.START_AUTO_STOP_WORDS).params())
                .isEqualTo(new StartAutoStopWordsParams(List.of("body"), OptionalInt.empty(), OptionalDouble.of(0.4)));
        server.last(Methods.START_AUTO_STOP_WORDS).complete(new JobStarted(8));
        scheduler.advance(10);
        assertThat(server.last(Methods.GET_AUTO_STOP_WORDS).params()).isEqualTo(new JobParams(8));
        server.last(Methods.GET_AUTO_STOP_WORDS).complete(new GetAutoStopWordsResult(12, Optional.empty()));
        assertThat(last.view().stopWords().scanned()).isEqualTo(12);

        AutoStopWords found = new AutoStopWords(4, List.of(new FieldStopWords("body", List.of("the"))));
        scheduler.advance(10);
        server.last(Methods.GET_AUTO_STOP_WORDS).complete(new GetAutoStopWordsResult(30, Optional.of(found)));

        AnalysisView done = last.view();
        assertThat(done.stopWords().running()).isFalse();
        assertThat(done.stopWords().found()).hasValue(found);
        assertThat(done.stopWordsText().map(Message::fallback)).hasValue("1 auto stop word in 1 field");
        assertThat(((AnalyzeParams) server.last(Methods.ANALYZE).params())
                        .analyzer()
                        .autoStopWords())
                .as("analyzed again with them")
                .isNotEmpty();
        assertThat(shared.settings().stopWords()).isEqualTo(found);

        server.last(Methods.ANALYZE).complete(result(3));
        int calls = server.calls(Methods.ANALYZE).size();
        AnalysisView cleared = last.clearStopWords();
        assertThat(cleared.stopWords().found()).isEmpty();
        assertThat(server.calls(Methods.ANALYZE)).hasSize(calls + 1);
    }

    @Test
    void autoStopWordsNeedAnIndexThatCanFindThem() {
        last = analyzed(session(), "red", 1);

        assertThatThrownBy(() -> last.startStopWords(List.of(), 3, null))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.NOT_SUPPORTED));
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void aSearchForStopWordsIsStoppedAndAClosedSessionStopsItsJob() throws RpcException {
        last = analyzed(session(List.of("body"), null, 5), "red", 1);
        last.startStopWords(List.of(), 3, null);
        server.last(Methods.START_AUTO_STOP_WORDS).complete(new JobStarted(8));

        AnalysisView stopped = last.stopStopWords();
        assertThat(stopped.stopWords().running()).isFalse();
        assertThat(stopped.stopWords().message().map(Message::fallback)).hasValue("Stopped.");
        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(8));

        last.startStopWords(List.of(), 3, null);
        server.last(Methods.START_AUTO_STOP_WORDS).complete(new JobStarted(9));
        last.close();
        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(9));
    }

    @Test
    void anotherSessionsChangeIsAnalyzedAgain() {
        last = analyzed(session(), "red", 1);
        AnalyzerSettings english = new AnalyzerSettings();
        english.setKind(AnalyzerSettings.Kind.PRESET);
        shared.set(new AnalysisSettings().withAnalyzer(null, english), "another");

        last.analysisChanged();

        assertThat(sink.changes()).hasSize(1);
        AnalysisView view = last.view();
        assertThat(view.running()).isTrue();
        assertThat(view.analyzerText().stream().map(Message::fallback)).containsExactly("EnglishAnalyzer");
        assertThat(((AnalyzeParams) server.last(Methods.ANALYZE).params()).analyzer())
                .isEqualTo(english.analyzer());
    }

    @Test
    void newJarsFetchTheComponentsAgain() {
        last = analyzed(session(), "red", 1);

        last.extensionsChanged();

        assertThat(server.names()).containsExactly("getAnalysisComponents");
        assertThat(last.view().components().state())
                .as("the old ones meanwhile")
                .isEqualTo(AnalysisComponentsState.LOADED);
    }
}
