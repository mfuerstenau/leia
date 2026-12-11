package io.github.mfuerstenau.leia.client.analysis;

import io.github.mfuerstenau.leia.client.analysis.AnalysisModel.Request;
import io.github.mfuerstenau.leia.client.errors.Errors;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.jobs.JobPoller;
import io.github.mfuerstenau.leia.client.jobs.PollCadence;
import io.github.mfuerstenau.leia.client.query.AnalyzerSettings;
import io.github.mfuerstenau.leia.client.session.Failures;
import io.github.mfuerstenau.leia.client.session.Scheduler;
import io.github.mfuerstenau.leia.client.session.ScreenSession;
import io.github.mfuerstenau.leia.client.session.ScrollAnchor;
import io.github.mfuerstenau.leia.client.session.ViewVersion;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.analysis.GetAnalysisComponentsParams;
import io.github.mfuerstenau.leia.protocol.analysis.StartAutoStopWordsParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisAnalyzer;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisTried;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisView;
import io.github.mfuerstenau.leia.protocol.app.analysis.StartAnalysisScreenParams;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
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
public final class AnalysisSession implements ScreenSession {

    private static final Logger LOG = Logger.getLogger(AnalysisSession.class.getName());

    /** The search for auto stop words to poll, with the id the model knows it by. */
    private record Poll(long searchId, long jobId) {}

    /** Which tokens a view's window shows: the analysis and its step. */
    private record ListKey(AnalysisModel.@Nullable Shown shown, int step) {}

    private final long id;
    private final Backend server;
    private final Executor clientThread;
    private final Scheduler scheduler;
    private final ViewVersion version;
    private final JobPoller<Poll> poller = new JobPoller<>();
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

    /** What the view showed last, without its version. */
    private @Nullable AnalysisView shown;

    private boolean ticking;
    private boolean closed;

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
        this.id = id;
        this.server = server;
        this.clientThread = clientThread;
        this.scheduler = scheduler;
        this.version = new ViewVersion(id, sink);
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

    @Override
    public long id() {
        return id;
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
        model.selectToken(row);
        return answer();
    }

    /**
     * The frontend shows the tokens of list {@code list} up to token {@code row}, or the nearest there is
     * (ADR 0153): their window is around it until the selection moves or the list is another. A list no
     * longer shown changes nothing.
     */
    public AnalysisView scroll(long list, int row) {
        int size = model.stageTokens().map(List::size).orElse(0);
        if (size > 0 && list == listId()) {
            anchor.scrolled(list, model.selectedTokenIndex(), Math.clamp(row, 0, size - 1));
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
        if (closed) {
            return;
        }
        model.stopStopWords().ifPresent(this::perform);
        closed = true;
    }

    /** The session ended; only {@code closeSession} ends one of the analysis screen, which outlives the index. */
    @Override
    public void ended() {
        close();
        version.closed();
    }

    /** The view, as an operation's answer: a new version if it changed, handed out. */
    private AnalysisView answer() {
        AnalysisView content = content();
        if (!content.equals(shown)) {
            shown = content;
            version.next();
        }
        version.handedOut();
        watch();
        return AnalysisViews.of(model, id, version.version(), window, listId(), anchor, analyzing > 0, tried);
    }

    /** After the session's own work: a new version, notified, if the view changed. */
    private void changed() {
        if (closed) {
            return;
        }
        AnalysisView content = content();
        if (!content.equals(shown)) {
            shown = content;
            version.changed();
        }
        watch();
    }

    private AnalysisView content() {
        return AnalysisViews.of(model, id, 0, window, listId(), anchor, analyzing > 0, tried);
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
                    if (closed) {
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

    private void cancelJob(long jobId) {
        replied(server.call(Methods.CANCEL_JOB, new JobParams(jobId)), (_, error) -> {
            if (error != null) {
                LOG.log(Level.FINE, error, () -> "Cannot cancel job " + jobId);
            }
        });
    }

    /** Runs {@code reply} with the outcome of {@code call} on the client's thread, unless the session is closed. */
    private <R> void replied(CompletableFuture<R> call, BiConsumer<@Nullable R, @Nullable Throwable> reply) {
        // The reply handles the failure itself.
        var _ = call.whenCompleteAsync(reply, clientThread);
    }

    /** How a failure shows in the view. */
    private static Message message(@Nullable Throwable error) {
        return Failures.of(error, "An analysis");
    }

    /** The job to poll now. */
    private List<Poll> polls() {
        if (closed) {
            return List.of();
        }
        return model.autoStopWordsJob()
                .map(job -> List.of(new Poll(job[0], job[1])))
                .orElse(List.of());
    }

    /** After each event: a new round of first polls if the job changed, and the tick after them. */
    private void watch() {
        if (poller.watch(polls())) {
            scheduleFirstPoll();
        }
    }

    private void scheduleFirstPoll() {
        if (!poller.firstPollsLeft()) {
            scheduleTick();
            return;
        }
        long round = poller.round();
        scheduler.after(PollCadence.FIRST_INTERVAL, () -> {
            if (!closed && poller.firstPollDue(round)) {
                poll();
                scheduleFirstPoll();
            }
        });
    }

    /** Polls every {@link PollCadence#INTERVAL} while the job runs, outside a round of first polls. */
    private void scheduleTick() {
        if (ticking || polls().isEmpty()) {
            return;
        }
        ticking = true;
        scheduler.after(PollCadence.INTERVAL, () -> {
            ticking = false;
            if (closed) {
                return;
            }
            if (!poller.firstPollsLeft()) {
                poll();
            }
            scheduleTick();
        });
    }

    private void poll() {
        for (Poll poll : polls()) {
            if (!poller.send(poll)) {
                continue;
            }
            replied(server.call(Methods.GET_AUTO_STOP_WORDS, new JobParams(poll.jobId())), (result, error) -> {
                poller.returned(poll);
                if (closed) {
                    return;
                }
                if (result != null) {
                    model.autoStopWordsProgress(poll.searchId(), result).ifPresent(this::perform);
                } else {
                    model.autoStopWordsFailed(poll.searchId(), message(error));
                }
                changed();
            });
        }
    }
}
