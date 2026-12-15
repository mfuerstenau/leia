package io.github.mfuerstenau.leia.client.analysis;

import io.github.mfuerstenau.leia.client.analysis.AnalysisModel.Request;
import io.github.mfuerstenau.leia.client.errors.Errors;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.jobs.PollCadence;
import io.github.mfuerstenau.leia.client.query.AnalyzerSettings;
import io.github.mfuerstenau.leia.client.session.Failures;
import io.github.mfuerstenau.leia.client.session.JobSession;
import io.github.mfuerstenau.leia.client.session.ListOrder;
import io.github.mfuerstenau.leia.client.session.Scheduler;
import io.github.mfuerstenau.leia.client.session.ScrollAnchor;
import io.github.mfuerstenau.leia.client.session.ViewVersion;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.analysis.GetAnalysisComponentsParams;
import io.github.mfuerstenau.leia.protocol.analysis.StartAutoStopWordsParams;
import io.github.mfuerstenau.leia.protocol.analysis.Token;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisAnalyzer;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisTried;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisView;
import io.github.mfuerstenau.leia.protocol.app.analysis.StartAnalysisScreenParams;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.ListColumn;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.concurrent.Executor;
import org.jspecify.annotations.Nullable;

/**
 * The analysis screen's session (ADR 0140, ADR 0144): holds an {@link AnalysisModel}, fetches the
 * components, analyzes, and runs the search for auto stop words on the server, which it polls at
 * {@link PollCadence}'s pace, and hands out the model's state as an {@link AnalysisView}. Its analyzer
 * is the client's {@link SharedAnalysis}. It outlives the index: another index, or none, gives it
 * other fields. An operation answers the view it made; a reply or poll that changed the view is
 * notified through its {@link ViewVersion}.
 *
 * <p>Not thread-safe: everything runs on the client's thread, which {@code clientThread} and {@code
 * scheduler} run the replies and the polls on.
 */
public final class AnalysisSession extends JobSession<AnalysisView, AnalysisSession.Poll> {

    /** The search for auto stop words to poll, with the id the model knows it by. */
    record Poll(long searchId, long jobId) {}

    /** Which tokens a view's window shows: the analysis and its step. */
    private record ListKey(AnalysisModel.@Nullable Shown shown, int step) {}

    private final int window;
    private final AnalysisModel model;

    /** The analyses asked for whose replies are still to come. */
    private int analyzing;

    /** How the last try of an analyzer went; or null before the first. */
    private @Nullable AnalysisTried tried;

    private long nextTried = 1;

    /** The tokens the last view's window showed, and the id of their list. */
    private @Nullable ListKey listKey;

    private long listId;

    /** Where the frontend scrolled the tokens to (ADR 0153). */
    private final ScrollAnchor anchor = new ScrollAnchor();

    /** The tokens' order (ADR 0170), each step's and each analysis's alike. */
    private final ListOrder<Token> order = new ListOrder<Token>(Map.of(
                    ListColumn.POSITION, Comparator.comparingInt(Token::position),
                    ListColumn.TERM, Comparator.comparing(Token::term),
                    ListColumn.DOCS, Comparator.comparingInt(this::docFreq),
                    ListColumn.OFFSETS,
                            Comparator.comparingInt(Token::startOffset).thenComparingInt(Token::endOffset),
                    ListColumn.TYPE, Comparator.comparing(Token::type)))
            .without(ListColumn.DOCS, this::withoutDocFreq);

    /**
     * The analysis screen, with the indexed fields of the open index, none without one, and why it
     * can't find auto stop words, null if it can.
     *
     * @param id the session's id
     * @param server the server's backend, which the analyses and the job go to
     * @param clientThread runs the replies of the server's calls on the client's thread
     * @param scheduler runs the polls on the client's thread
     * @param sink where the changes are notified
     * @param shared the client's analysis, which the session edits
     * @param window how many tokens before and after the selected one the view carries (ADR 0141)
     */
    // A session is its server, its threads, its sink, its analysis and its index (ADR 0144)
    @SuppressWarnings("java:S107")
    public AnalysisSession(
            long id,
            Backend server,
            Executor clientThread,
            Scheduler scheduler,
            NotificationSink sink,
            SharedAnalysis shared,
            List<String> fields,
            @Nullable Message unsupported,
            int window) {
        super(id, server, clientThread, scheduler, sink);
        this.window = window;
        this.model = new AnalysisModel(shared);
        model.indexChanged(fields, unsupported);
    }

    /** @throws RpcException {@code INVALID_PARAMS} unless {@code window} is from 1 to {@code MAX_WINDOW} */
    public static void checkWindow(int window) throws RpcException {
        if (window < 1 || window > StartAnalysisScreenParams.MAX_WINDOW) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "window must be from 1 to " + StartAnalysisScreenParams.MAX_WINDOW + ", not " + window);
        }
    }

    /** The indexed fields of an index with these statistics, which the screen offers (ADR 0039). */
    public static List<String> indexedFields(GetIndexStatsResult stats) {
        return stats.fields().stream()
                .filter(field -> field.indexOptions() != IndexOptions.NONE)
                .map(IndexField::name)
                .toList();
    }

    /** Whether {@code source}, which changed the client's analysis, is this session. */
    public boolean isSource(@Nullable Object source) {
        return model.isSource(source);
    }

    /** The first view; fetches the components. */
    public AnalysisView start() {
        perform(model.components());
        return answer();
    }

    /** The view now, which the frontend takes: the next change is notified again. */
    public AnalysisView view() {
        return answer();
    }

    /** Analyzes {@code text}, or shows why not if it is longer than the server takes. */
    public AnalysisView submit(String text) {
        model.submit(text).ifPresent(this::perform);
        return answer();
    }

    /** Analyzes a value from elsewhere, which {@code label} says where it is from, cut to what the server takes. */
    public AnalysisView analyzeValue(String label, String value) {
        return analyzeValue(label, value, null);
    }

    /**
     * Analyzes a value of {@code field} from elsewhere, for that field if it is indexed, which becomes
     * the shown one, else for the shown field: a field stored only, or of another index, is no error.
     */
    public AnalysisView analyzeValue(String label, String value, @Nullable String field) {
        model.analyzeValue(label, value, field).ifPresent(this::perform);
        return answer();
    }

    /** Analyzes the text again, if there is an analysis or an error shown. */
    public AnalysisView repeat() {
        model.again().ifPresent(this::perform);
        return answer();
    }

    /**
     * Analyzes the text for {@code field}, or with the default analyzer for null.
     *
     * @throws RpcException {@code FIELD_NOT_FOUND} for a field that isn't indexed
     */
    public AnalysisView setField(@Nullable String field) throws RpcException {
        if (field != null && !model.fields().contains(field)) {
            throw new RpcException(ErrorCode.FIELD_NOT_FOUND, "Field " + field + " isn't indexed");
        }
        model.setField(field).ifPresent(this::perform);
        return answer();
    }

    /** Analyzes the text with {@code analyzer} for the shown field, which becomes its analyzer once the server took it. */
    public AnalysisView tryAnalyzer(AnalysisAnalyzer analyzer) {
        model.tryAnalyzer(AnalyzerSettings.of(analyzer)).ifPresent(this::perform);
        return answer();
    }

    /** Drops the shown field's own analyzer, and analyzes again. */
    public AnalysisView dropFieldAnalyzer() {
        model.dropFieldAnalyzer().ifPresent(this::perform);
        return answer();
    }

    /** Selects step {@code row}, or the nearest there is. */
    public AnalysisView selectStep(int row) {
        model.selectStep(row);
        return answer();
    }

    /** Selects token {@code row} of the selected step, or the nearest there is. */
    public AnalysisView selectToken(int row) {
        ordered();
        model.selectToken(order.natural(row));
        return answer();
    }

    /**
     * Sorts the tokens by {@code by}, or back to their own order with null (ADR 0170); each step's and
     * each analysis's sort alike. The selection stays on its token.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a column the tokens don't show
     */
    public AnalysisView order(@Nullable ListColumn by, boolean descending) throws RpcException {
        order.sort(listId(), by, descending);
        return answer();
    }

    /** Whether the documents of the shown field with {@code token}'s term are unknown. */
    private boolean withoutDocFreq(Token token) {
        return model.docFreqs(List.of(token)).isEmpty();
    }

    /** The documents of the shown field with {@code token}'s term; 0 where unknown. */
    private int docFreq(Token token) {
        List<Integer> docFreqs = model.docFreqs(List.of(token));
        return docFreqs.isEmpty() ? 0 : docFreqs.getFirst();
    }

    /** Brings the tokens' order up to the list shown, which another step or analysis sorts alike. */
    private void ordered() {
        long list = listId();
        if (list != order.list() && order.column() != null) {
            try {
                order.sort(list, order.column(), order.descending());
            } catch (RpcException e) {
                throw new IllegalStateException("a column the tokens sorted by before", e);
            }
        }
        order.update(list, model.stageTokens().orElse(List.of()), true);
    }

    /**
     * The frontend shows the tokens of list {@code list} up to token {@code row}, or the nearest there is
     * (ADR 0153): their window is around it until the selection moves or the list is another. A list no
     * longer shown changes nothing.
     */
    public AnalysisView scroll(long list, int row) {
        int size = model.stageTokens().map(List::size).orElse(0);
        if (size > 0 && list == listId()) {
            ordered();
            anchor.scrolled(list, model.selectedTokenIndex(), order.natural(Math.clamp(row, 0, size - 1)));
        }
        return answer();
    }

    /**
     * Starts the search for auto stop words of {@code fields}, every indexed one for none, unless it
     * runs.
     *
     * @throws RpcException {@code NOT_SUPPORTED} without an index or for one that can't, {@code
     *     FIELD_NOT_FOUND} for a field that isn't indexed, {@code INVALID_PARAMS} unless exactly one
     *     threshold is given
     */
    public AnalysisView startStopWords(
            List<String> fields, @Nullable Integer maxDocFreq, @Nullable Double maxPercentDocs) throws RpcException {
        Message unsupported = model.unsupported();
        if (unsupported != null) {
            throw new RpcException(
                    ErrorCode.NOT_SUPPORTED,
                    Messages.english(Messages.embedding("client-stop-words-unsupported", unsupported)));
        }
        for (String field : fields) {
            if (!model.fields().contains(field)) {
                throw new RpcException(ErrorCode.FIELD_NOT_FOUND, "Field " + field + " isn't indexed");
            }
        }
        if ((maxDocFreq == null) == (maxPercentDocs == null)) {
            throw new RpcException(ErrorCode.INVALID_PARAMS, "Give exactly one of maxDocFreq and maxPercentDocs");
        }
        StartAutoStopWordsParams params = new StartAutoStopWordsParams(
                List.copyOf(fields),
                maxDocFreq == null ? OptionalInt.empty() : OptionalInt.of(maxDocFreq),
                maxPercentDocs == null ? OptionalDouble.empty() : OptionalDouble.of(maxPercentDocs));
        model.startStopWords(params).ifPresent(this::perform);
        return answer();
    }

    /** Stops the search for auto stop words. */
    public AnalysisView stopStopWords() {
        model.stopStopWords().ifPresent(this::perform);
        return answer();
    }

    /** Drops the auto stop words, unless a search for them runs, and analyzes again. */
    public AnalysisView clearStopWords() {
        model.clearStopWords().ifPresent(this::perform);
        return answer();
    }

    /**
     * The open index changed (ADR 0144 §2): its indexed fields, none without one or without a reader,
     * and why it can't find auto stop words, null if it can; a new version, notified.
     */
    public void indexChanged(List<String> fields, @Nullable Message unsupported) {
        model.indexChanged(fields, unsupported);
        model.checkTerms().ifPresent(this::perform);
        changed();
    }

    /** Another session changed the client's analysis (ADR 0144 §3): analyzes again with it. */
    public void analysisChanged() {
        model.again().ifPresent(this::perform);
        changed();
    }

    /** Jars or runtimes were loaded, which may bring components: fetches them again if they were fetched. */
    public void extensionsChanged() {
        if (model.hasComponents()) {
            perform(model.components());
        }
    }

    /** The index was reopened with these statistics: its fields, and the same reason, if any. */
    @Override
    public void reopened(GetIndexStatsResult stats) {
        indexChanged(indexedFields(stats), model.unsupported());
    }

    /** Closes the session at the frontend's asking: stops its job, and notifies nothing. */
    @Override
    public void close() {
        if (isClosed()) {
            return;
        }
        model.stopStopWords().ifPresent(this::perform);
        markClosed();
    }

    /** The session ended; only {@code closeSession} ends one of the analysis screen, which outlives the index. */
    @Override
    public void ended() {
        close();
        super.ended();
    }

    @Override
    protected AnalysisView view(long version) {
        ordered();
        return AnalysisViews.of(model, id(), version, window, listId(), anchor, order, analyzing > 0, tried);
    }

    /** The id of the tokens' list: new with each analysis and each step selected. */
    private long listId() {
        ListKey key = new ListKey(model.shown(), model.stepIndex());
        if (!key.equals(listKey)) {
            listKey = key;
            listId++;
        }
        return listId;
    }

    /** Performs what the model asks of the server. */
    private void perform(Request request) {
        switch (request) {
            case Request.Components _ ->
                replied(
                        server.call(Methods.GET_ANALYSIS_COMPONENTS, new GetAnalysisComponentsParams()),
                        (result, error) -> {
                            if (result != null) {
                                model.componentsLoaded(result);
                            } else {
                                RpcException expected = Errors.expected(Objects.requireNonNull(error));
                                if (expected != null && expected.code() == ErrorCode.NOT_SUPPORTED) {
                                    model.noAnalysis();
                                } else {
                                    model.componentsFailed(message(error));
                                }
                            }
                            changed();
                        });
            case Request.Analyze analyze -> {
                analyzing++;
                replied(server.call(Methods.ANALYZE, analyze.params()), (result, error) -> {
                    analyzing--;
                    boolean wasTry = result != null
                            ? model.analyzed(analyze.params().text(), result)
                            : model.analyzeFailed(message(error));
                    if (wasTry) {
                        tried = new AnalysisTried(
                                nextTried++, result != null ? Optional.empty() : Optional.of(message(error)));
                    }
                    model.checkTerms().ifPresent(this::perform);
                    changed();
                });
            }
            case Request.StartAutoStopWords start ->
                replied(server.call(Methods.START_AUTO_STOP_WORDS, start.params()), (job, error) -> {
                    if (isClosed()) {
                        if (job != null) {
                            cancelJob(job.jobId());
                        }
                        return;
                    }
                    if (job != null) {
                        model.autoStopWordsStarted(start.id(), job.jobId()).ifPresent(this::perform);
                    } else {
                        model.autoStopWordsFailed(start.id(), message(error));
                    }
                    changed();
                });
            case Request.CancelAutoStopWords cancel -> cancelJob(cancel.jobId());
            case Request.LookupTerms lookup ->
                replied(server.call(Methods.GET_TERM_DOC_FREQS, lookup.params()), (result, error) -> {
                    if (result != null) {
                        model.termsFound(lookup.id(), result);
                    } else {
                        RpcException expected = Errors.expected(Objects.requireNonNull(error));
                        boolean none = expected != null && expected.code() == ErrorCode.NOT_SUPPORTED;
                        model.termsFailed(lookup.id(), none ? null : Failures.of(error, "The terms' lookup"));
                    }
                    changed();
                });
        }
    }

    /** How a failure shows in the view. */
    private static Message message(@Nullable Throwable error) {
        return Failures.of(error, "An analysis");
    }

    @Override
    protected List<Poll> polls() {
        return model.autoStopWordsJob()
                .map(job -> List.of(new Poll(job[0], job[1])))
                .orElse(List.of());
    }

    @Override
    protected void poll(Poll poll) {
        polled(poll, server.call(Methods.GET_AUTO_STOP_WORDS, new JobParams(poll.jobId())), (result, error) -> {
            if (result != null) {
                model.autoStopWordsProgress(poll.searchId(), result).ifPresent(this::perform);
            } else {
                model.autoStopWordsFailed(poll.searchId(), message(error));
            }
        });
    }
}
