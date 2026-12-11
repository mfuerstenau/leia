package io.github.mfuerstenau.leia.tui.analysis;

import dev.tamboui.terminal.Frame;
import dev.tamboui.tui.event.KeyEvent;
import io.github.mfuerstenau.leia.client.analysis.AnalysisModel;
import io.github.mfuerstenau.leia.client.analysis.AnalysisSession;
import io.github.mfuerstenau.leia.client.analysis.SharedAnalysis;
import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeParams;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeResult;
import io.github.mfuerstenau.leia.protocol.analysis.GetAnalysisComponentsResult;
import io.github.mfuerstenau.leia.protocol.analysis.GetAutoStopWordsResult;
import io.github.mfuerstenau.leia.protocol.analysis.StartAutoStopWordsParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisView;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.job.CancelJobResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsResult;
import io.github.mfuerstenau.leia.protocol.terms.TermDocFreq;
import io.github.mfuerstenau.leia.tui.TestScreens;
import io.github.mfuerstenau.leia.tui.text.Words;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The analysis screen over a real {@link AnalysisSession} on the test's thread (ADR 0140, ADR 0144):
 * a key's operation goes to the session as {@code Session} hands it on, and the session's view goes to
 * the screen after every step. The test plays the server: it answers the analyses, the components and
 * the search for auto stop words.
 */
final class AnalysisPlay {

    final ScriptedBackend server = new ScriptedBackend();
    final ManualScheduler scheduler = new ManualScheduler();
    final SharedAnalysis shared = new SharedAnalysis();
    final Analysis screen;
    private final AnalysisSession session;

    AnalysisPlay() {
        this(List.of(), AnalysisModel.NO_INDEX);
    }

    /** The screen with the indexed fields of the open index, and why it can't find auto stop words. */
    AnalysisPlay(List<String> fields, @Nullable Message unsupported) {
        this(Words.english(), fields, unsupported);
    }

    /** The screen in the language of {@code words}. */
    AnalysisPlay(Words words, List<String> fields, @Nullable Message unsupported) {
        screen = new Analysis(words);
        server.answer(Methods.CANCEL_JOB, _ -> new CancelJobResult(true));
        session = new AnalysisSession(
                1, server, Runnable::run, scheduler, new RecordingSink(), shared, fields, unsupported, Analysis.WINDOW);
        screen.show(session.start());
    }

    /** Shows the session's view now. */
    private void refresh() {
        screen.show(session.view());
    }

    /** A key: the operation it asks for, which the session took, or empty if the screen took the key. */
    Optional<Analysis.Op> press(KeyEvent key) {
        Optional<Analysis.Op> op =
                screen.handleKey(key).filter(Analysis.Op.class::isInstance).map(Analysis.Op.class::cast);
        op.ifPresent(this::apply);
        refresh();
        return op;
    }

    /** Types {@code text}, a key at a time. */
    void type(String text) {
        text.codePoints().forEach(c -> press(KeyEvent.ofChar(c)));
    }

    /** What {@code Session} does with {@code op}, on the session. */
    void apply(Analysis.Op op) {
        try {
            screen.show(
                    switch (op) {
                        case Analysis.Op.Submit submit -> session.submit(submit.text());
                        case Analysis.Op.AnalyzeValue value ->
                            session.analyzeValue(value.label(), value.value(), value.field());
                        case Analysis.Op.Repeat _ -> session.repeat();
                        case Analysis.Op.SetField field -> session.setField(field.field());
                        case Analysis.Op.TryAnalyzer tried -> session.tryAnalyzer(tried.analyzer());
                        case Analysis.Op.DropFieldAnalyzer _ -> session.dropFieldAnalyzer();
                        case Analysis.Op.SelectStep step -> session.selectStep(step.row());
                        case Analysis.Op.SelectToken token -> session.selectToken(token.row());
                        case Analysis.Op.StartStopWords start -> startStopWords(start.params());
                        case Analysis.Op.StopStopWords _ -> session.stopStopWords();
                        case Analysis.Op.ClearStopWords _ -> session.clearStopWords();
                    });
        } catch (RpcException e) {
            throw new AssertionError(e);
        }
    }

    private AnalysisView startStopWords(StartAutoStopWordsParams params) throws RpcException {
        return session.startStopWords(
                params.fields(),
                params.maxDocFreq().isPresent() ? params.maxDocFreq().getAsInt() : null,
                params.maxPercentDocs().isPresent() ? params.maxPercentDocs().getAsDouble() : null);
    }

    /** Analyzes a value from elsewhere, as the app hands it on. */
    void analyzeValue(String label, String value) {
        apply(screen.analyzeValue(label, value));
    }

    /** The analysis the session asked for last. */
    AnalyzeParams lastAnalysis() {
        return (AnalyzeParams) server.last(Methods.ANALYZE).params();
    }

    /** How many analyses the session asked for. */
    int analyses() {
        return server.calls(Methods.ANALYZE).size();
    }

    /** The analysis under way shows {@code result}. */
    void analyzed(AnalyzeResult result) {
        server.pending(Methods.ANALYZE).getFirst().complete(result);
        refresh();
    }

    /** The analysis under way fails with {@code message}. */
    void analyzeFailed(String message) {
        server.pending(Methods.ANALYZE).getFirst().fail(new RpcException(ErrorCode.INVALID_PARAMS, message));
        refresh();
    }

    void componentsLoaded(GetAnalysisComponentsResult components) {
        server.last(Methods.GET_ANALYSIS_COMPONENTS).complete(components);
        refresh();
    }

    void componentsFailed(String message) {
        server.last(Methods.GET_ANALYSIS_COMPONENTS).fail(new RpcException(ErrorCode.INTERNAL_ERROR, message));
        refresh();
    }

    /** No loaded runtime has analysis (ADR 0071). */
    void noAnalysis() {
        server.last(Methods.GET_ANALYSIS_COMPONENTS).fail(new RpcException(ErrorCode.NOT_SUPPORTED, "No analysis"));
        refresh();
    }

    /** Another index, or a reopen, as {@code Sessions} tells the client's analysis and the session. */
    void indexChanged(List<String> fields, @Nullable Message unsupported, boolean reopen) {
        shared.indexChanged(reopen);
        session.indexChanged(fields, unsupported);
        refresh();
    }

    /** The lookup of the analysis's terms under way answers {@code docFreqs}, a count per term asked. */
    void termsLookedUp(int... docFreqs) {
        ScriptedBackend.Call call = server.pending(Methods.GET_TERM_DOC_FREQS).getFirst();
        List<String> terms = ((GetTermDocFreqsParams) call.params()).terms();
        List<TermDocFreq> found = new ArrayList<>();
        for (int i = 0; i < terms.size(); i++) {
            found.add(new TermDocFreq(terms.get(i), docFreqs[i]));
        }
        call.complete(new GetTermDocFreqsResult(found));
        refresh();
    }

    /** The client's analysis. */
    AnalysisSettings settings() {
        return shared.settings();
    }

    /** The search for auto stop words starts as job {@code jobId}, and its first poll is sent. */
    void stopWordsStarted(long jobId) {
        server.last(Methods.START_AUTO_STOP_WORDS).complete(new JobStarted(jobId));
        scheduler.advance(10);
        refresh();
    }

    /** The poll under way answers {@code result}, and the next one is sent. */
    void stopWordsPolled(GetAutoStopWordsResult result) {
        server.pending(Methods.GET_AUTO_STOP_WORDS).getFirst().complete(result);
        scheduler.advance(10);
        refresh();
    }

    /** The job the session cancelled last. */
    long cancelled() {
        return ((JobParams) server.last(Methods.CANCEL_JOB).params()).jobId();
    }

    String render(int width) {
        return TestScreens.render((Frame frame) -> screen.render(frame, frame.area()), width, 30);
    }
}
