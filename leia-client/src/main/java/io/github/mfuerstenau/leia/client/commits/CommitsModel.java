package io.github.mfuerstenau.leia.client.commits;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.commits.Commit;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsResult;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import io.github.mfuerstenau.leia.protocol.commits.UnreadableCommit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/**
 * The model of the commits screen (ADR 0009, ADR 0021, ADR 0136): the commits of each index
 * directory, read from the directory, and each commit whole once it is selected, with its segments.
 * It holds which index directory, commit and segment are selected, and the segment the documents
 * screen asked for (ADR 0052). A frontend sends its {@link Request}s, draws the state and turns its
 * input into the operations here.
 *
 * <p>A reply can come after the user moved on, so a fetch that is under way is not asked for again.
 * A reply can't be stale, though: the backend answers its calls one by one and in order, and a new
 * model is only made after an open, reopen or close, which come after every earlier call.
 *
 * <p>Not thread-safe: a frontend keeps it on its UI thread.
 */
public final class CommitsModel {

    /** What the frontend has to fetch, or show, for the commits screen. */
    public sealed interface Request {

        /**
         * The commits of the index directory at this position, reported back with {@link
         * #commitsLoaded} or {@link #commitsFailed}.
         */
        record LoadList(int index) implements Request {}

        /**
         * One commit of the index directory at this position whole, by generation, reported back
         * with {@link #commitLoaded} or {@link #commitFailed}.
         */
        record LoadCommit(int index, long generation) implements Request {}

        /**
         * The documents of the segment {@code segment} of the index directory at this position, from
         * its first one, pinned to it (ADR 0051).
         */
        record ShowDocuments(int index, String segment) implements Request {}
    }

    /** What a fetch brought: the value, or why there is none. */
    // Each variant uses T (ADR 0088)
    @SuppressWarnings("java:S2326")
    public sealed interface Fetched<T> {

        record Done<T>(T value) implements Fetched<T> {}

        record Failed<T>(Message error) implements Fetched<T> {}
    }

    /** What is selected: an index directory, a row of its commits and a segment of that commit. */
    public record Selection(int index, int commit, int segment) {}

    /**
     * What a jump leaves selected, for {@link #restore} to come back to (ADR 0054). The fetched
     * commits are not marked; a jump doesn't replace them.
     */
    public record Mark(Selection selection) {}

    /** A commit of an index directory. */
    private record CommitKey(int index, long generation) {}

    /** The index directories as shown: below the opened path. */
    private final List<String> indexes;

    /** Whether a reader is open, on one of the commits; not after opening without one (ADR 0021). */
    private final boolean readerOpen;

    private int indexRow;

    /** The commits of each index directory; null until they are fetched. */
    private final List<@Nullable Fetched<List<Commit>>> lists = new ArrayList<>();

    /** The {@code segments_N} files of each index directory that could not be read. */
    private final List<List<UnreadableCommit>> unreadable = new ArrayList<>();

    /** The selected row of the commits: a commit, or after them an unreadable one. */
    private int commitRow;

    /** The commits fetched whole, or why they could not be. */
    private final Map<CommitKey, Fetched<GetCommitResult>> details = new HashMap<>();

    /** The fetches that are under way. */
    private final Set<Request> pending = new HashSet<>();

    private int segmentRow;

    /**
     * The segment to select once the opened commit of the shown index directory is in, as the
     * documents screen asked for (ADR 0052); or null.
     */
    private @Nullable String wantedSegment;

    /**
     * The commits of these index directories, as shown; at least one. {@code readerOpen} says whether
     * a reader is open on one of the commits.
     */
    public CommitsModel(List<String> indexes, boolean readerOpen) {
        this.indexes = List.copyOf(indexes);
        this.readerOpen = readerOpen;
        for (int i = 0; i < indexes.size(); i++) {
            lists.add(null);
            unreadable.add(List.of());
        }
    }

    public List<String> indexes() {
        return indexes;
    }

    public boolean readerOpen() {
        return readerOpen;
    }

    /** The index directory whose commits are shown. */
    public int indexRow() {
        return indexRow;
    }

    public int commitRow() {
        return commitRow;
    }

    public int segmentRow() {
        return segmentRow;
    }

    public Selection selection() {
        return new Selection(indexRow, commitRow, segmentRow);
    }

    /** What to fetch when the screen is shown. */
    public Optional<Request> initialRequest() {
        return nextRequest();
    }

    /**
     * The commit list first, then the selected commit whole. A fetch that failed is not repeated by
     * itself; {@link #readAgain} repeats it.
     */
    private Optional<Request> nextRequest() {
        int index = indexRow;
        Request request;
        if (lists.get(index) == null) {
            request = new Request.LoadList(index);
        } else {
            Optional<Commit> commit = selectedCommit();
            if (commit.isEmpty()) {
                return Optional.empty();
            }
            long generation = commit.get().generation();
            if (details.containsKey(new CommitKey(index, generation))) {
                return Optional.empty();
            }
            request = new Request.LoadCommit(index, generation);
        }
        return pending.add(request) ? Optional.of(request) : Optional.empty();
    }

    /** Whether a fetch is under way. */
    public boolean loading() {
        return !pending.isEmpty();
    }

    /** The commits of the shown index directory, or why they could not be listed; null until fetched. */
    public @Nullable Fetched<List<Commit>> list() {
        return lists.get(indexRow);
    }

    /** The commits of the shown index directory; empty if they aren't fetched or failed. */
    public Optional<List<Commit>> commits() {
        return lists.get(indexRow) instanceof Fetched.Done<List<Commit>> done
                ? Optional.of(done.value())
                : Optional.empty();
    }

    /** The {@code segments_N} files of the shown index directory that could not be read. */
    public List<UnreadableCommit> unreadable() {
        return unreadable.get(indexRow);
    }

    /** The rows of the commits: the commits, then the unreadable ones; none until they are fetched. */
    public int commitRows() {
        return commits().map(commits -> commits.size() + unreadable().size()).orElse(0);
    }

    /**
     * Keeps the commits of the index directory at {@code index}, and those that could not be read;
     * the selection stays on its commit, or else goes to the opened one.
     */
    public Optional<Request> commitsLoaded(int index, GetCommitsResult result) {
        pending.remove(new Request.LoadList(index));
        List<Commit> commits = result.commits();
        List<UnreadableCommit> unreadableCommits = result.unreadable();
        if (index == indexRow) {
            Optional<Long> generation = selectedCommit().map(Commit::generation);
            Optional<String> file = selectedUnreadable().map(UnreadableCommit::segmentsFile);
            OptionalInt row = generation
                    .map(g -> firstIndex(commits.size(), i -> commits.get(i).generation() == g))
                    .orElse(OptionalInt.empty());
            if (row.isEmpty() && file.isPresent()) {
                OptionalInt at = firstIndex(
                        unreadableCommits.size(),
                        i -> unreadableCommits.get(i).segmentsFile().equals(file.get()));
                row = at.isPresent() ? OptionalInt.of(commits.size() + at.getAsInt()) : at;
            }
            if (row.isEmpty() || wantedSegment != null) {
                row = firstIndex(commits.size(), i -> commits.get(i).current());
            }
            commitRow = row.orElse(0);
        }
        lists.set(index, new Fetched.Done<>(List.copyOf(commits)));
        unreadable.set(index, List.copyOf(unreadableCommits));
        return nextRequest();
    }

    public void commitsFailed(int index, Message error) {
        pending.remove(new Request.LoadList(index));
        lists.set(index, new Fetched.Failed<>(error));
    }

    public void commitLoaded(int index, long generation, GetCommitResult result) {
        pending.remove(new Request.LoadCommit(index, generation));
        details.put(new CommitKey(index, generation), new Fetched.Done<>(result));
        String wanted = wantedSegment;
        if (wanted != null
                && index == indexRow
                && selectedCommit()
                        .filter(commit -> commit.generation() == generation)
                        .isPresent()) {
            selectSegment(result, wanted);
        }
    }

    public void commitFailed(int index, long generation, Message error) {
        pending.remove(new Request.LoadCommit(index, generation));
        if (index == indexRow) {
            wantedSegment = null;
        }
        details.put(new CommitKey(index, generation), new Fetched.Failed<>(error));
    }

    /**
     * Selects the segment {@code segment} of the opened commit of the index directory at {@code
     * index}, as the documents screen asks for (ADR 0052). Returns what that needs fetched first; the
     * segment is selected once it is in.
     */
    public Optional<Request> showSegment(int index, String segment) {
        switchIndex(index);
        OptionalInt current = commits()
                .map(commits -> firstIndex(commits.size(), i -> commits.get(i).current()))
                .orElse(OptionalInt.empty());
        if (current.isPresent() && current.getAsInt() != commitRow) {
            commitRow = current.getAsInt();
            segmentRow = 0;
        }
        wantedSegment = segment;
        selectedResult().ifPresent(result -> selectSegment(result, segment));
        return nextRequest();
    }

    /** The user moved on from the segment that was asked for: it is no longer selected when it comes in. */
    public void movedOn() {
        wantedSegment = null;
    }

    /** Where the screen is, for {@link #restore} to come back to (ADR 0054). */
    public Mark mark() {
        return new Mark(selection());
    }

    /**
     * Selects what {@code mark} left selected (ADR 0054), and forgets the segment a jump asked for.
     * What is missing comes with {@link #initialRequest}.
     */
    public void restore(Mark mark) {
        indexRow = mark.selection().index();
        commitRow = mark.selection().commit();
        segmentRow = mark.selection().segment();
        wantedSegment = null;
    }

    /** Selects the segment {@code name} of {@code result}, if it has it, and forgets the wanted one. */
    private void selectSegment(GetCommitResult result, String name) {
        wantedSegment = null;
        firstIndex(
                        result.segments().size(),
                        i -> result.segments().get(i).name().equals(name))
                .ifPresent(row -> segmentRow = row);
    }

    /** Shows the commits of another index directory, with its opened commit selected. */
    public Optional<Request> selectIndex(int row) {
        switchIndex(row);
        return nextRequest();
    }

    private void switchIndex(int row) {
        if (row == indexRow || row < 0 || row >= indexes.size()) {
            return;
        }
        indexRow = row;
        commitRow = commits()
                .map(commits -> firstIndex(commits.size(), i -> commits.get(i).current())
                        .orElse(0))
                .orElse(0);
        segmentRow = 0;
    }

    /** Selects a row of the commits, and fetches its commit whole if it is a commit. */
    public Optional<Request> selectCommit(int row) {
        if (commits().isEmpty()) {
            return Optional.empty();
        }
        int clamped = Math.clamp(row, 0, Math.max(commitRows() - 1, 0));
        if (clamped != commitRow) {
            commitRow = clamped;
            segmentRow = 0;
        }
        return nextRequest();
    }

    /** Selects a segment of the selected commit, once it is in. */
    public void selectSegment(int row) {
        selectedResult()
                .ifPresent(result -> segmentRow =
                        Math.clamp(row, 0, Math.max(result.segments().size() - 1, 0)));
    }

    /**
     * Reads the commits of the shown index directory again, to show those written since. The
     * commits stay until the new ones are in, so the selection can stay on its commit.
     */
    public Request readAgain() {
        int index = indexRow;
        details.keySet().removeIf(commit -> commit.index() == index);
        pending.removeIf(request -> request instanceof Request.LoadCommit commit && commit.index() == index);
        Request request = new Request.LoadList(index);
        pending.add(request);
        return request;
    }

    /**
     * The index was reopened (ADR 0145): reads the commits of the shown index directory again, as
     * {@link #readAgain} does, and those of the others when they are shown next.
     */
    public Request readAllAgain() {
        for (int i = 0; i < lists.size(); i++) {
            if (i != indexRow) {
                lists.set(i, null);
                unreadable.set(i, List.of());
            }
        }
        details.clear();
        pending.clear();
        Request request = new Request.LoadList(indexRow);
        pending.add(request);
        return request;
    }

    /** The documents of the selected segment, if a reader is open. */
    public Optional<Request> showDocuments() {
        wantedSegment = null;
        return readerOpen
                ? selectedSegment().map(segment -> new Request.ShowDocuments(indexRow, segment.name()))
                : Optional.empty();
    }

    public Optional<Commit> selectedCommit() {
        return commits().filter(commits -> commitRow < commits.size()).map(commits -> commits.get(commitRow));
    }

    /** The selected unreadable commit, if the selection is below the commits. */
    public Optional<UnreadableCommit> selectedUnreadable() {
        Optional<List<Commit>> commits = commits();
        if (commits.isEmpty() || commitRow < commits.get().size()) {
            return Optional.empty();
        }
        int row = commitRow - commits.get().size();
        List<UnreadableCommit> shown = unreadable.get(indexRow);
        return row < shown.size() ? Optional.of(shown.get(row)) : Optional.empty();
    }

    /** The selected commit whole, or why it could not be read; null if none is selected or it isn't in yet. */
    public @Nullable Fetched<GetCommitResult> selectedDetails() {
        return selectedCommit()
                .map(commit -> details.get(new CommitKey(indexRow, commit.generation())))
                .orElse(null);
    }

    /** The selected commit whole, if it was fetched. */
    public Optional<GetCommitResult> selectedResult() {
        return selectedDetails() instanceof Fetched.Done<GetCommitResult> done
                ? Optional.of(done.value())
                : Optional.empty();
    }

    public Optional<Segment> selectedSegment() {
        return selectedResult()
                .filter(result -> segmentRow < result.segments().size())
                .map(result -> result.segments().get(segmentRow));
    }

    private static OptionalInt firstIndex(int size, IntPredicate matches) {
        return IntStream.range(0, size).filter(matches).findFirst();
    }
}
