package io.github.mfuerstenau.leia.client.commits;

import io.github.mfuerstenau.leia.client.commits.CommitsModel.Request;
import io.github.mfuerstenau.leia.client.session.Failures;
import io.github.mfuerstenau.leia.client.session.ViewSession;
import io.github.mfuerstenau.leia.client.session.ViewVersion;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsView;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitParams;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexCommitStats;
import io.github.mfuerstenau.leia.protocol.index.ReaderSegment;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The commits screen's session (ADR 0140, ADR 0145): holds a {@link CommitsModel}, performs its
 * fetches on the server, and hands out the model's state as a {@link CommitsView}, with where the
 * selected segment's documents are. It needs an index, not a reader. An operation answers the view
 * it made; a reply that changed the view is notified through its {@link ViewVersion}. It keeps the
 * marks of ADR 0054 under the frontend's ids.
 *
 * <p>Not thread-safe: everything runs on the client's thread, which {@code clientThread} runs the
 * replies on. Its calls go to the server directly, which answers them in order, as the model needs.
 */
public final class CommitsSession extends ViewSession<CommitsView> {

    /** How many marks a session keeps; an older one is forgotten. */
    public static final int MAX_MARKS = 64;

    private final Backend server;
    private final CommitsModel model;

    /** The open reader's segments of each index directory, in order; null without a reader. */
    private @Nullable List<Set<String>> readerSegments;

    /** The marks by the frontend's ids, the oldest first. */
    private final Map<Long, CommitsModel.Mark> marks = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, CommitsModel.Mark> eldest) {
            return size() > MAX_MARKS;
        }
    };

    /**
     * The commits screen of these index directories, as shown.
     *
     * @param id the session's id
     * @param server the server's backend, which the fetches go to
     * @param clientThread runs the replies of the server's calls on the client's thread
     * @param sink where the changes are notified
     * @param indexes the index directories of the open path, as shown; at least one
     * @param stats the statistics of the index, with the open reader's segments; null if it was
     *     opened without a reader
     */
    public CommitsSession(
            long id,
            Backend server,
            Executor clientThread,
            NotificationSink sink,
            List<String> indexes,
            @Nullable GetIndexStatsResult stats) {
        super(id, sink, clientThread);
        this.server = server;
        this.model = new CommitsModel(indexes, stats != null);
        this.readerSegments = readerSegments(stats);
    }

    /** Fetches what the first view lacks, and answers it. */
    public CommitsView start() {
        model.initialRequest().ifPresent(this::perform);
        return answer();
    }

    /** The view now, which the frontend takes: the next change is notified again. */
    public CommitsView view() {
        return answer();
    }

    /**
     * Shows the commits of the index directory at {@code row}, with its opened commit selected.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a row out of range
     */
    public CommitsView selectIndex(int row) throws RpcException {
        checkIndex(row);
        model.movedOn();
        model.selectIndex(row).ifPresent(this::perform);
        return answer();
    }

    /** Selects a row of the commits, or the nearest there is, and fetches its commit whole. */
    public CommitsView selectCommit(int row) {
        model.movedOn();
        model.selectCommit(row).ifPresent(this::perform);
        return answer();
    }

    /** Selects a segment of the selected commit, or the nearest there is. */
    public CommitsView selectSegment(int row) {
        model.movedOn();
        model.selectSegment(row);
        return answer();
    }

    /** Reads the commits of the shown index directory again. */
    public CommitsView readAgain() {
        model.movedOn();
        perform(model.readAgain());
        return answer();
    }

    /**
     * Shows the segment {@code segment} of the opened commit of the index directory at {@code index},
     * as the documents screen asks for (ADR 0052); it is selected once its commit is in.
     *
     * @throws RpcException {@code INVALID_PARAMS} for an index directory out of range
     */
    public CommitsView showSegment(int index, String segment) throws RpcException {
        checkIndex(index);
        model.showSegment(index, segment).ifPresent(this::perform);
        return answer();
    }

    /** Keeps the selection under {@code mark} (ADR 0054). */
    public CommitsView mark(long mark) {
        marks.remove(mark);
        marks.put(mark, model.mark());
        return answer();
    }

    /** Selects what {@code mark} kept, and fetches what is missing; nothing for an unknown one. */
    public CommitsView restore(long mark) {
        CommitsModel.Mark kept = marks.get(mark);
        if (kept != null) {
            model.restore(kept);
            model.initialRequest().ifPresent(this::perform);
        }
        return answer();
    }

    /**
     * The index was reopened (ADR 0145): the commits are read again, the selection stays on its
     * commit, the reader's segments are taken anew, and the marks are dropped.
     */
    @Override
    public void reopened(GetIndexStatsResult stats) {
        readerSegments = readerSegments(stats);
        readAllAgain();
    }

    @Override
    public void reopenedWithoutReader() {
        readAllAgain();
    }

    private void readAllAgain() {
        marks.clear();
        perform(model.readAllAgain());
        changed();
    }

    @Override
    public void close() {
        markClosed();
    }

    @Override
    protected CommitsView view(long version) {
        return CommitsViews.of(model, id(), version, readerSegments);
    }

    /** @throws RpcException {@code INVALID_PARAMS} unless {@code index} is a position among the index directories */
    private void checkIndex(int index) throws RpcException {
        int count = model.indexes().size();
        if (index < 0 || index >= count) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS, "index must be from 0 to " + (count - 1) + ", not " + index);
        }
    }

    /** The open reader's segments of each index directory of {@code stats}; null without statistics. */
    private static @Nullable List<Set<String>> readerSegments(@Nullable GetIndexStatsResult stats) {
        if (stats == null) {
            return null;
        }
        return stats.indexes().stream()
                .map(IndexCommitStats::segments)
                .map(segments -> segments.stream().map(ReaderSegment::name).collect(Collectors.toUnmodifiableSet()))
                .toList();
    }

    private void perform(Request request) {
        switch (request) {
            case Request.LoadList load ->
                fetch(
                        server.call(Methods.GET_COMMITS, new GetCommitsParams(OptionalInt.of(load.index()))),
                        result -> model.commitsLoaded(load.index(), result),
                        error -> {
                            model.commitsFailed(load.index(), error);
                            return Optional.empty();
                        });
            case Request.LoadCommit load ->
                fetch(
                        server.call(
                                Methods.GET_COMMIT,
                                new GetCommitParams(load.generation(), OptionalInt.of(load.index()))),
                        none(result -> model.commitLoaded(load.index(), load.generation(), result)),
                        none(error -> model.commitFailed(load.index(), load.generation(), error)));
            // The view says where the documents are; the frontend makes the jump (ADR 0145 §4).
            case Request.ShowDocuments _ -> {}
        }
    }

    /**
     * Hands the outcome of {@code call} to the model on the client's thread, performs the next fetch it
     * asks for, and notifies the change; a reply after the close is dropped.
     */
    private <R> void fetch(
            CompletableFuture<R> call,
            Function<R, Optional<Request>> loaded,
            Function<Message, Optional<Request>> failed) {
        replied(call, (result, error) -> {
            if (isClosed()) {
                return;
            }
            Optional<Request> next = result != null
                    ? loaded.apply(result)
                    : failed.apply(Failures.of(error, "A fetch of the commits screen"));
            next.ifPresent(this::perform);
            changed();
        });
    }

    /** A reply of the model that asks for no fetch. */
    private static <T> Function<T, Optional<Request>> none(Consumer<T> consumer) {
        return value -> {
            consumer.accept(value);
            return Optional.empty();
        };
    }
}
