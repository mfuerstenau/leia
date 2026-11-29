package io.github.mfuerstenau.leia.client.convert;

import io.github.mfuerstenau.leia.client.platform.PathCompletion;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertSegments;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.StartConvertParams;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The model of the converter's window (ADR 0134, ADR 0136): a copy of the open index, written once
 * by a newer runtime into a new folder. It holds the runtimes that can write one, the plan of the
 * one chosen, the folder, the options and the job. The backend checks the folder; the model only
 * resolves the path. A frontend sends its {@link Request}s, draws the state and turns its input into
 * the operations here.
 *
 * <p>Not thread-safe: a frontend keeps it on its UI thread.
 */
public final class ConvertModel {

    /** Why there is nothing to write a copy with. */
    public static final String NO_TARGET =
            "No runtime that writes is loaded and new enough for this index: D on the start screen installs them";

    /** What the frontend has to do for the window. */
    public sealed interface Request {

        /** Ask for the plan of a copy by {@code runtime}, and report back with {@link #planned} or {@link #failed}. */
        record Plan(String runtime) implements Request {}

        /** Start the copy, and report back with {@link #started} or {@link #failed}. */
        record Start(StartConvertParams params) implements Request {}

        /** Stop the running copy's job, which removes what it wrote; nothing is reported back. */
        record Cancel(long jobId) implements Request {}
    }

    /** Where the window is. */
    public enum State {
        /** Waiting for the runtimes that can write a copy. */
        LOADING,
        /** The folder, the runtime and the plan, to start from. */
        FORM,
        STARTING,
        RUNNING,
        CANCELLED,
        DONE,
        FAILED
    }

    private final String index;
    private final @Nullable Path home;
    private final @Nullable Path cwd;
    private String folder = "";
    private State state = State.LOADING;
    private List<ConvertTarget> targets = List.of();
    private int selected;
    private @Nullable ConvertPlan plan;
    private ConvertSegments segments = ConvertSegments.KEEP;

    /** The norms chosen; null for the plan's default. */
    private @Nullable ConvertNorms norms;

    private @Nullable String error;
    private @Nullable Long jobId;
    private @Nullable GetConvertResult progress;
    private @Nullable ConvertResult result;

    /**
     * @param index the path of the open index, which the default folder is named after
     * @param home what {@code ~} stands for
     * @param cwd what a relative path is resolved against
     */
    public ConvertModel(String index, @Nullable Path home, @Nullable Path cwd) {
        this.index = index;
        this.home = home;
        this.cwd = cwd;
    }

    /** The folder a copy by {@code runtime} goes to by default: beside the index, named after both. */
    public static String defaultFolder(String index, String runtime) {
        String trimmed = index.endsWith("/") || index.endsWith("\\") ? index.substring(0, index.length() - 1) : index;
        return trimmed + "-" + runtime;
    }

    public String index() {
        return index;
    }

    public State state() {
        return state;
    }

    /** The folder as typed. */
    public String folder() {
        return folder;
    }

    /** The folder as typed now; another than before clears the error. */
    public void setFolder(String folder) {
        if (!folder.equals(this.folder)) {
            error = null;
        }
        this.folder = folder;
    }

    public List<ConvertTarget> targets() {
        return targets;
    }

    /** The runtime chosen; null without one. */
    public @Nullable ConvertTarget target() {
        return targets.isEmpty() ? null : targets.get(selected);
    }

    /** The plan of the runtime chosen; null until it is in. */
    public @Nullable ConvertPlan plan() {
        return plan;
    }

    public ConvertSegments segments() {
        return segments;
    }

    /** The norms of the copy: as chosen, else as the plan proposes. */
    public ConvertNorms norms() {
        if (norms != null) {
            return norms;
        }
        return plan == null ? ConvertNorms.COPY : plan.norms();
    }

    /** Why the last call failed, or the plan can't be had; null otherwise. */
    public @Nullable String error() {
        return error;
    }

    /** Where the copy is; null before its first poll. */
    public @Nullable GetConvertResult progressAt() {
        return progress;
    }

    /** What the copy wrote; null until it is done. */
    public @Nullable ConvertResult result() {
        return result;
    }

    /** Whether the window waits for the backend: for the runtimes, a plan, the start or the copy. */
    public boolean busy() {
        return switch (state) {
            case LOADING, STARTING, RUNNING -> true;
            case FORM -> plan == null && target() != null && error == null;
            case CANCELLED, DONE, FAILED -> false;
        };
    }

    /** The job to poll while the copy runs; empty otherwise. */
    public Optional<Long> job() {
        return state == State.RUNNING ? Optional.ofNullable(jobId) : Optional.empty();
    }

    /**
     * The backend's answer to a {@code planConvert}: the targets, and the plan of one. Returns the
     * plan to ask for next, the first target's when no plan came yet.
     */
    public Optional<Request> planned(PlanConvertResult planned) {
        if (state != State.LOADING && state != State.FORM) {
            return Optional.empty();
        }
        if (targets.isEmpty() && !planned.targets().isEmpty()) {
            targets = List.copyOf(planned.targets());
            selected = 0;
            folder = defaultFolder(index, targets.getFirst().runtime());
        }
        state = State.FORM;
        ConvertTarget target = target();
        if (target == null) {
            error = NO_TARGET;
            return Optional.empty();
        }
        Optional<ConvertPlan> answered = planned.plan();
        if (answered.isPresent() && answered.get().target().runtime().equals(target.runtime())) {
            plan = answered.get();
            return Optional.empty();
        }
        return Optional.of(new Request.Plan(target.runtime()));
    }

    /** A call failed: the planning, the start, or the running copy. */
    public void failed(String message) {
        error = message;
        state = switch (state) {
            case LOADING, FORM, STARTING -> State.FORM;
            case RUNNING, CANCELLED, DONE, FAILED -> State.FAILED;
        };
    }

    /** The copy's job runs. */
    public void started(long jobId) {
        if (state == State.STARTING) {
            this.jobId = jobId;
            state = State.RUNNING;
        }
    }

    /** Where the copy is, or its outcome. */
    public void progress(GetConvertResult polled) {
        if (state != State.RUNNING) {
            return;
        }
        progress = polled;
        if (polled.result().isPresent()) {
            result = polled.result().get();
            state = State.DONE;
        }
    }

    /** The next runtime, whose plan is asked for; the default folder follows it, a typed one stays. */
    public Optional<Request> nextTarget() {
        ConvertTarget before = target();
        if (state != State.FORM || before == null || targets.size() < 2) {
            return Optional.empty();
        }
        selected = (selected + 1) % targets.size();
        ConvertTarget now = targets.get(selected);
        if (folder.equals(defaultFolder(index, before.runtime()))) {
            folder = defaultFolder(index, now.runtime());
        }
        plan = null;
        norms = null;
        error = null;
        return Optional.of(new Request.Plan(now.runtime()));
    }

    /** One segment for each, or all merged into one. */
    public void toggleSegments() {
        segments = segments == ConvertSegments.KEEP ? ConvertSegments.ONE : ConvertSegments.KEEP;
    }

    /** Copies the norms, or computes them anew; once the plan says which it proposes. */
    public void toggleNorms() {
        if (plan != null) {
            norms = norms() == ConvertNorms.COPY ? ConvertNorms.RECOMPUTE : ConvertNorms.COPY;
        }
    }

    /** Whether the copy can start: its plan is in and has no errors. */
    public boolean startable() {
        return plan != null && plan.errors().isEmpty();
    }

    /** Starts the copy into the folder, resolved, if it can start. */
    public Optional<Request> start() {
        ConvertTarget target = target();
        if (state != State.FORM || target == null || !startable() || folder.isBlank()) {
            return Optional.empty();
        }
        Path path;
        try {
            Path typed = Path.of(PathCompletion.expandHome(folder.strip(), home));
            path = cwd != null && !typed.isAbsolute() ? cwd.resolve(typed) : typed;
        } catch (InvalidPathException e) {
            error = "Not a path: " + e.getMessage();
            return Optional.empty();
        }
        state = State.STARTING;
        error = null;
        return Optional.of(new Request.Start(new StartConvertParams(
                path.normalize().toString(), target.runtime(), Optional.of(segments), Optional.of(norms()))));
    }

    /** Stops the running copy, which removes what it wrote. */
    public Optional<Request> cancel() {
        Long job = jobId;
        if (state != State.RUNNING || job == null) {
            return Optional.empty();
        }
        state = State.CANCELLED;
        return Optional.of(new Request.Cancel(job));
    }

    /** From a failed copy back to the form, to try again. */
    public void back() {
        if (state == State.FAILED) {
            state = State.FORM;
        }
    }
}
