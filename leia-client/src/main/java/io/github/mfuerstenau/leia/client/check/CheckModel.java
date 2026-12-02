package io.github.mfuerstenau.leia.client.check;

import io.github.mfuerstenau.leia.client.values.Units;
import io.github.mfuerstenau.leia.protocol.app.check.CheckLineTone;
import io.github.mfuerstenau.leia.protocol.app.check.CheckMark;
import io.github.mfuerstenau.leia.protocol.check.CheckIndexResult;
import io.github.mfuerstenau.leia.protocol.check.CheckTarget;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetIndex;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetSegment;
import io.github.mfuerstenau.leia.protocol.check.GetCheckIndexResult;
import io.github.mfuerstenau.leia.protocol.check.GetCheckTargetsResult;
import io.github.mfuerstenau.leia.protocol.check.IndexCheck;
import io.github.mfuerstenau.leia.protocol.check.SegmentCheck;
import io.github.mfuerstenau.leia.protocol.check.StartCheckIndexParams;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The model of the check screen (ADR 0022, ADR 0093, ADR 0136): Lucene's {@code CheckIndex} on the
 * indexes of the open path, with or without a reader. It lists each index with the segments of its
 * latest commit, to mark what to check (everything if nothing is marked), holds the level and the
 * threads of the next check, runs the check as a job, and joins its outcome to what is listed. Its
 * session, {@link CheckSession}, performs its {@link Request}s and hands its state out as a view
 * (ADR 0146); the cursor is the frontend's, so the marks are toggled by position and name.
 *
 * <p>Each check has an id, which its start, its polls and its replies carry: a reply for a check
 * that was stopped or replaced is dropped, and a job that starts for one is cancelled.
 *
 * <p>Not thread-safe: a frontend keeps it on its UI thread.
 */
public final class CheckModel {

    /** What the frontend has to do for the check screen. */
    public sealed interface Request {

        /**
         * Start check {@code checkId} at this level, or at the only one of a Lucene without levels,
         * on this many threads, or all the processors, of the indexes and segments of {@code only},
         * or of everything, and report back with {@link #started} or {@link #failed}.
         */
        record Start(
                long checkId,
                @Nullable Integer level,
                @Nullable Integer threads,
                @Nullable List<CheckTarget> only) implements Request {}

        /** Fetch the indexes with their segments, and report back with {@link #targetsLoaded} or {@link #targetsFailed}. */
        record LoadTargets() implements Request {}
    }

    /** The indexes and segments to mark. */
    public sealed interface Targets {

        record NotLoaded() implements Targets {}

        record Loading() implements Targets {}

        record Loaded(List<CheckTargetIndex> indexes) implements Targets {}

        record Failed(String error) implements Targets {}
    }

    /** Where the check is. */
    public sealed interface State {

        /** No check yet. */
        record Idle() implements State {}

        /**
         * Asked to start.
         *
         * @param jobId null until the backend has started the job
         */
        record Running(long id, @Nullable Long jobId) implements State {}

        record Done(CheckIndexResult result) implements State {}

        record Failed(String error) implements State {}

        /** Cancelled, or stopped by a reopen that stopped the backend's jobs. */
        record Stopped(String message) implements State {}
    }

    /**
     * Whether the check has levels, as the feature {@code CHECK_LEVELS} says: Lucene 10 and 5.5 have
     * them, Lucene 3.6 doesn't (ADR 0045, ADR 0046).
     */
    private final boolean levels;

    /** Whether the check has threads, as the feature {@code CHECK_THREADS} says (ADR 0093). */
    private final boolean threadsSupported;

    /** The threads of the JVM that checks, which the threads cycle up to. */
    private final int processors;

    private int threads;
    private int level = StartCheckIndexParams.DEFAULT_LEVEL;
    private Targets targets = new Targets.NotLoaded();

    /** The marked segments by index path, for the indexes that have segments. */
    private final Map<String, Set<String>> markedSegments = new HashMap<>();

    /** The marked indexes that have no segments to mark, by path. */
    private final Set<String> markedWhole = new HashSet<>();

    private State state = new State.Idle();
    private final List<String> lines = new ArrayList<>();

    /** The widest of the output's lines as shown, in code points. */
    private int widest;

    private long nextId = 1;

    /**
     * The check of an index with levels if {@code levels} and threads if {@code threads}, in a JVM
     * with {@code processors}, which the next check runs on all of.
     */
    public CheckModel(boolean levels, boolean threads, int processors) {
        this.levels = levels;
        this.threadsSupported = threads;
        this.processors = Math.max(processors, 1);
        this.threads = this.processors;
    }

    public boolean levels() {
        return levels;
    }

    public boolean threadsSupported() {
        return threadsSupported;
    }

    /** The level the next check runs at. */
    public int level() {
        return level;
    }

    /** The threads the next check runs on. */
    public int threads() {
        return threads;
    }

    public Targets targets() {
        return targets;
    }

    public State state() {
        return state;
    }

    /** The output of the last check, as far as it arrived. */
    public List<String> lines() {
        return List.copyOf(lines);
    }

    /** The lines of the output from {@code from} to before {@code to}. */
    public List<String> lines(int from, int to) {
        return List.copyOf(lines.subList(from, to));
    }

    /** The widest of the output's lines as shown ({@link #outputText}), in code points. */
    public int widest() {
        return widest;
    }

    /** The levels a check can run at, from the first to the slowest; none without levels. */
    public List<Integer> levelChoices() {
        if (!levels) {
            return List.of();
        }
        List<Integer> choices = new ArrayList<>();
        for (int level = StartCheckIndexParams.MIN_LEVEL; level <= StartCheckIndexParams.MAX_LEVEL; level++) {
            choices.add(level);
        }
        return List.copyOf(choices);
    }

    /** The threads a check can run on, 1, 2, 4, … up to the processors; none without threads. */
    public List<Integer> threadChoices() {
        if (!threadsSupported) {
            return List.of();
        }
        List<Integer> choices = new ArrayList<>();
        for (int threads = 1; threads < processors; threads *= 2) {
            choices.add(threads);
        }
        choices.add(processors);
        return List.copyOf(choices);
    }

    /** Fetches the indexes with their segments, the first time the screen is shown. */
    public Optional<Request> initialRequest() {
        if (targets instanceof Targets.NotLoaded) {
            targets = new Targets.Loading();
            return Optional.of(new Request.LoadTargets());
        }
        return Optional.empty();
    }

    /** Fetches the indexes again, unless a check runs or they are being fetched. */
    public Optional<Request> listAgain() {
        if (running() || targets instanceof Targets.Loading) {
            return Optional.empty();
        }
        targets = new Targets.Loading();
        return Optional.of(new Request.LoadTargets());
    }

    /** Shows the indexes and segments, keeping the marks of those that are still there. */
    public void targetsLoaded(GetCheckTargetsResult result) {
        targets = new Targets.Loaded(List.copyOf(result.indexes()));
        Map<String, Set<String>> segmentNames = new HashMap<>();
        for (CheckTargetIndex index : result.indexes()) {
            segmentNames.put(
                    index.path(),
                    index.segments().stream().map(CheckTargetSegment::name).collect(Collectors.toSet()));
        }
        markedSegments.keySet().removeIf(index -> !segmentNames.containsKey(index));
        markedSegments.forEach((index, names) -> names.retainAll(segmentNames.get(index)));
        markedWhole.removeIf(index ->
                !segmentNames.containsKey(index) || !segmentNames.get(index).isEmpty());
    }

    public void targetsFailed(String error) {
        targets = new Targets.Failed(error);
        markedSegments.clear();
        markedWhole.clear();
    }

    /** What the list says while it isn't there: being fetched, or why it can't be. */
    public Optional<String> listing() {
        return switch (targets) {
            case Targets.Loading _ -> Optional.of("Listing the segments…");
            case Targets.Failed(String error) -> Optional.of("Cannot list the segments: " + error + " (r tries again)");
            case Targets.NotLoaded _, Targets.Loaded _ -> Optional.empty();
        };
    }

    public boolean running() {
        return state instanceof State.Running;
    }

    /**
     * Starts a check of what is marked, or of everything, unless one runs; its output starts anew.
     */
    public Optional<Request> start() {
        if (running()) {
            return Optional.empty();
        }
        long id = nextId++;
        state = new State.Running(id, null);
        lines.clear();
        widest = 0;
        return Optional.of(new Request.Start(
                id,
                levels ? Integer.valueOf(level) : null,
                threadsSupported ? Integer.valueOf(threads) : null,
                only().orElse(null)));
    }

    /** The level of the next check, one of {@link #levelChoices}, unless a check runs. */
    public void setLevel(int level) {
        if (!running()) {
            this.level = level;
        }
    }

    /** The threads of the next check, from 1 to the processors, unless a check runs. */
    public void setThreads(int threads) {
        if (!running()) {
            this.threads = threads;
        }
    }

    /** The processors of the JVM that checks, the most threads a check runs on. */
    public int processors() {
        return processors;
    }

    /** The job to poll, once the backend has started it: its check id and job id. */
    public Optional<long[]> job() {
        return state instanceof State.Running(long id, Long jobId) && jobId != null
                ? Optional.of(new long[] {id, jobId})
                : Optional.empty();
    }

    /** The first line the next poll asks for: the lines there are. */
    public int fromLine() {
        return lines.size();
    }

    /**
     * The job of check {@code checkId} has started. If that check was stopped meanwhile, returns the
     * job to cancel.
     */
    public OptionalLong started(long checkId, long jobId) {
        if (state instanceof State.Running(long id, Long job) && id == checkId && job == null) {
            state = new State.Running(id, jobId);
            return OptionalLong.empty();
        }
        return OptionalLong.of(jobId);
    }

    /** Adds the new lines of check {@code checkId}, and keeps the outcome once it is there. */
    public void progress(long checkId, GetCheckIndexResult result) {
        if (!isRunning(checkId)) {
            return;
        }
        lines.addAll(result.lines());
        for (String line : result.lines()) {
            String text = outputText(line);
            widest = Math.max(widest, text.codePointCount(0, text.length()));
        }
        result.result().ifPresent(outcome -> state = new State.Done(outcome));
    }

    public void failed(long checkId, String error) {
        if (isRunning(checkId)) {
            state = new State.Failed(error);
        }
    }

    private boolean isRunning(long checkId) {
        return state instanceof State.Running(long id, Long _) && id == checkId;
    }

    /**
     * Stops the running check at once. Returns its job to cancel, if it has started; a job that
     * starts later is cancelled then.
     */
    public OptionalLong cancel() {
        if (!(state instanceof State.Running(long _, Long jobId))) {
            return OptionalLong.empty();
        }
        state = new State.Stopped("Cancelled.");
        return jobId == null ? OptionalLong.empty() : OptionalLong.of(jobId);
    }

    /** A reopen stopped the backend's jobs, the running check among them. */
    public void stoppedByReopen() {
        if (running()) {
            state = new State.Stopped("Stopped: the index was reopened.");
        }
        // The segments may have changed: the next showing fetches them again.
        targets = new Targets.NotLoaded();
    }

    /** What the screen says of the check, but for its outcome, which {@link #headline} words. */
    public String statusText() {
        return switch (state) {
            case State.Idle _ ->
                "Lucene's CheckIndex reports what is broken; it writes nothing, and works without a reader. "
                        + (levels ? "Levels: 1 checksums, 2 integrity, 3 slow." : "This Lucene has no levels.");
            case State.Running _ -> "Checking… " + Units.count(lines.size(), "line") + " so far. Esc cancels.";
            case State.Failed(String error) -> "The check failed: " + error;
            case State.Stopped(String message) -> message;
            case State.Done(CheckIndexResult result) -> headline(result);
        };
    }

    /** The listed indexes; none before they are fetched. */
    public List<CheckTargetIndex> indexes() {
        return targets instanceof Targets.Loaded(List<CheckTargetIndex> indexes) ? indexes : List.of();
    }

    public boolean isMarked(CheckTargetIndex index, String segment) {
        return markedSegments.getOrDefault(index.path(), Set.of()).contains(segment);
    }

    public CheckMark mark(CheckTargetIndex index) {
        if (index.segments().isEmpty()) {
            return markedWhole.contains(index.path()) ? CheckMark.ALL : CheckMark.NONE;
        }
        long marked = index.segments().stream()
                .filter(segment -> isMarked(index, segment.name()))
                .count();
        if (marked == 0) {
            return CheckMark.NONE;
        }
        return marked == index.segments().size() ? CheckMark.ALL : CheckMark.SOME;
    }

    public boolean anyMarked() {
        return indexes().stream().anyMatch(index -> mark(index) != CheckMark.NONE);
    }

    /**
     * Marks or clears the listed index at {@code position} with all its segments, or its segment {@code
     * segment}; nothing for a segment it doesn't list, or while a check runs.
     *
     * @throws IndexOutOfBoundsException unless {@code position} is one of the listed indexes
     */
    public void toggle(int position, @Nullable String segment) {
        CheckTargetIndex index = indexes().get(position);
        if (running()) {
            return;
        }
        if (segment == null) {
            setIndex(index, mark(index) != CheckMark.ALL);
            return;
        }
        if (index.segments().stream().noneMatch(listed -> listed.name().equals(segment))) {
            return;
        }
        Set<String> marked = markedSegments.computeIfAbsent(index.path(), _ -> new LinkedHashSet<>());
        if (!marked.remove(segment)) {
            marked.add(segment);
        }
    }

    /** Marks everything, or clears the marks if everything is marked; not while a check runs. */
    public void toggleAll() {
        if (running()) {
            return;
        }
        boolean all = indexes().stream().allMatch(index -> mark(index) == CheckMark.ALL);
        indexes().forEach(index -> setIndex(index, !all));
    }

    private void setIndex(CheckTargetIndex index, boolean marked) {
        if (index.segments().isEmpty()) {
            if (marked) {
                markedWhole.add(index.path());
            } else {
                markedWhole.remove(index.path());
            }
        } else if (marked) {
            markedSegments.put(
                    index.path(),
                    index.segments().stream()
                            .map(CheckTargetSegment::name)
                            .collect(Collectors.toCollection(LinkedHashSet::new)));
        } else {
            markedSegments.remove(index.path());
        }
    }

    /**
     * What to check: the marked segments of the indexes with marks, an index whose every segment is
     * marked as a whole; absent if nothing is marked, which checks everything.
     */
    private Optional<List<CheckTarget>> only() {
        List<CheckTarget> only = new ArrayList<>();
        for (CheckTargetIndex index : indexes()) {
            switch (mark(index)) {
                case ALL -> only.add(new CheckTarget(index.path(), Optional.empty()));
                case SOME ->
                    only.add(new CheckTarget(
                            index.path(),
                            Optional.of(index.segments().stream()
                                    .map(CheckTargetSegment::name)
                                    .filter(name -> isMarked(index, name))
                                    .toList())));
                case NONE -> {
                    // Not checked.
                }
            }
        }
        return only.isEmpty() ? Optional.empty() : Optional.of(List.copyOf(only));
    }

    /** The outcome of the last check for a listed index; null before one is done, or if it wasn't checked. */
    public @Nullable IndexCheck outcome(CheckTargetIndex index) {
        if (!(state instanceof State.Done(CheckIndexResult result))) {
            return null;
        }
        return result.indexes().stream()
                .filter(checked -> checked.path().equals(index.path()))
                .findFirst()
                .orElse(null);
    }

    /** The outcome of the last check for a listed segment; null before one is done, or if it wasn't checked. */
    public @Nullable SegmentCheck outcome(CheckTargetIndex index, CheckTargetSegment segment) {
        IndexCheck checked = outcome(index);
        if (checked == null) {
            return null;
        }
        return checked.segments().stream()
                .filter(candidate -> candidate.name().equals(segment.name()))
                .findFirst()
                .orElse(null);
    }

    /**
     * What the last check found of indexes that aren't listed, such as an index that came after the
     * list was fetched: each of several, or a single one that isn't clean.
     */
    public List<IndexCheck> unlisted() {
        if (!(state instanceof State.Done(CheckIndexResult result))) {
            return List.of();
        }
        Set<String> listed = indexes().stream().map(CheckTargetIndex::path).collect(Collectors.toSet());
        boolean several = result.indexes().size() > 1;
        return result.indexes().stream()
                .filter(index -> !listed.contains(index.path()) && (several || !index.clean()))
                .toList();
    }

    /** Whether a check found no problems. */
    public static boolean passed(CheckIndexResult result) {
        return result.indexes().stream().allMatch(IndexCheck::clean);
    }

    /** The headline of a check: whether it passed, of how many indexes, and how long it took. */
    public static String headline(CheckIndexResult result) {
        long bad = result.indexes().stream().filter(index -> !index.clean()).count();
        String took = String.format(Locale.ROOT, "took %.1f s", result.tookMillis() / 1000.0);
        int count = result.indexes().size();
        return bad == 0
                ? "OK: no problems found in " + indexCount(count) + " (" + took + ")"
                : "BAD: problems in " + bad + " of " + indexCount(count) + " (" + took + ")";
    }

    /** What the summary line of a checked index says. */
    public static String indexSummary(IndexCheck index) {
        if (index.error().isPresent()) {
            return "could not be checked";
        }
        Optional<String> segmentsFile = index.segmentsFile();
        if (segmentsFile.isEmpty()) {
            return "no readable commit";
        }
        String file = segmentsFile.get();
        String segments = Units.count(index.segmentCount(), "segment");
        if (index.badSegments() > 0) {
            return file + ", " + index.badSegments() + " of " + segments + " broken, "
                    + Units.count(index.lostDocs(), "document") + " would be lost";
        }
        return index.clean() ? file + ", " + segments + ", no problems" : file + ", " + segments;
    }

    /** What is wrong with a checked index besides its broken segments. */
    public static List<String> indexProblems(IndexCheck index) {
        Optional<String> error = index.error();
        if (error.isPresent()) {
            return List.of(error.get());
        }
        List<String> problems = new ArrayList<>();
        if (index.missingSegments()) {
            problems.add("A commit can't be read: see the output for why.");
        }
        if (index.toolOutOfDate()) {
            problems.add("The index was written by a newer Lucene than leia's.");
        }
        if (!index.validCounter() && !index.missingSegments()) {
            problems.add("The commit's counter for segment names is not above every segment's name.");
        }
        if (!index.segmentsNotFound().isEmpty()) {
            problems.add("Not in the latest commit: " + String.join(", ", index.segmentsNotFound()));
        }
        return problems;
    }

    /** {@code 1 index}, {@code 3 indexes}. */
    private static String indexCount(int n) {
        return n == 1 ? "1 index" : n + " indexes";
    }

    /** What a level checks: {@code checksums}, {@code integrity} or {@code slow}. */
    public static String levelName(int level) {
        return switch (level) {
            case 1 -> "checksums";
            case 2 -> "integrity";
            default -> "slow";
        };
    }

    /** How an output line as shown reads: an error, a warning, or plain. */
    public static CheckLineTone lineTone(String text) {
        String trimmed = text.stripLeading();
        if (trimmed.startsWith("ERROR") || text.contains("FAILED")) {
            return CheckLineTone.ERROR;
        }
        return trimmed.startsWith("WARNING") ? CheckLineTone.WARNING : CheckLineTone.PLAIN;
    }

    /** An output line as shown: tabs as spaces, other control characters dropped. */
    public static String outputText(String line) {
        StringBuilder text = new StringBuilder(line.length());
        line.codePoints().forEach(c -> {
            if (c == '\t') {
                text.append("    ");
            } else if (!Character.isISOControl(c)) {
                text.appendCodePoint(c);
            }
        });
        return text.toString();
    }
}
