package io.github.mfuerstenau.leia.client.convert;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.platform.PathCompletion;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDerivable;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValues;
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
 * The model of the converter's window (ADR 0134, ADR 0136, ADR 0147): a copy of the open index,
 * written once by a newer runtime into a new folder. It holds the runtimes that can write one, the
 * plan of the one chosen, the folder, the options and the job. The backend checks the folder; the
 * model only resolves the path. Its operations are absolute, and those that need the folder take it
 * as the frontend shows it, since the line editor is the frontend's. {@link ConvertSession} performs
 * its {@link Request}s.
 *
 * <p>Not thread-safe: the session keeps it on the client's thread.
 */
public final class ConvertModel {

    /**
     * Why there is nothing to write a copy with. A frontend says how to install the runtimes, with its own
     * keys or buttons.
     */
    public static final Message NO_TARGET = Messages.of("client-convert-no-target");

    /** Why the copy stopped, when the frontend stopped it. */
    public static final Message STOPPED = Messages.of("client-convert-stopped");

    /** Why a stop changed nothing: the copy at {@code path} was written before it came. */
    public static Message finishedBeforeStop(String path) {
        return Messages.of("client-convert-written-before-stop", Arg.text("path", path));
    }

    /** Why the copy stopped, when the index was reopened. */
    public static final Message REOPENED = Messages.of("client-convert-reopened");

    /** What the session has to do for the window. */
    public sealed interface Request {

        /**
         * Ask for the plan of a copy by {@code runtime} that derives {@code docValues}, and report back
         * with {@link #planned} or {@link #planFailed}.
         */
        record Plan(String runtime, List<ConvertDocValues> docValues) implements Request {

            public Plan {
                docValues = List.copyOf(docValues);
            }

            /** Without doc values to derive. */
            public Plan(String runtime) {
                this(runtime, List.of());
            }
        }

        /** Start the copy, and report back with {@link #started} or {@link #startFailed}. */
        record Start(StartConvertParams params) implements Request {}

        /** Stop the copy's job, which removes what it wrote; nothing is reported back. */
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
        STOPPED,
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

    /** The doc values to derive from fields' terms (ADR 0166). */
    private List<ConvertDocValues> docValues = List.of();

    /** The fields they can come from, as the last plan said, kept while the next is asked for. */
    private List<ConvertDerivable> derivable = List.of();

    /** The norms chosen; null for the plan's default. */
    private @Nullable ConvertNorms norms;

    private @Nullable Message error;
    private @Nullable Message startError;
    private @Nullable Long jobId;
    private @Nullable GetConvertResult progress;
    private @Nullable ConvertResult result;
    private @Nullable Message stopped;

    /** The folder of the copy asked for last, resolved. */
    private @Nullable String path;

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

    /** The folder: the runtime's default, or the one the frontend sent last. */
    public String folder() {
        return folder;
    }

    public List<ConvertTarget> targets() {
        return targets;
    }

    /** The runtime chosen; null without one. */
    public @Nullable ConvertTarget target() {
        return targets.isEmpty() ? null : targets.get(selected);
    }

    /** Whether {@code runtime} can write a copy. */
    public boolean isTarget(String runtime) {
        return indexOf(runtime) >= 0;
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

    /** The doc values to derive from fields' terms, as the frontend chose them (ADR 0166). */
    public List<ConvertDocValues> docValues() {
        return docValues;
    }

    /** The fields doc values can be derived from, as the last plan said; empty before one. */
    public List<ConvertDerivable> derivable() {
        return derivable;
    }

    /** Whether the norms can be chosen: once the plan says which it proposes. */
    public boolean normsChoosable() {
        return plan != null;
    }

    /** Why there is nothing to write with, the plan can't be had, or the copy failed; null otherwise. */
    public @Nullable Message error() {
        return error;
    }

    /** Why the copy didn't start into {@link #folder}; null otherwise. */
    public @Nullable Message startError() {
        return startError;
    }

    /** Where the copy is; null before its first poll. */
    public @Nullable GetConvertResult progressAt() {
        return progress;
    }

    /** What the copy wrote; null until it is done. */
    public @Nullable ConvertResult result() {
        return result;
    }

    /** Why the copy stopped; null unless it did. */
    public @Nullable Message stopped() {
        return stopped;
    }

    /** Whether the window waits for the backend: for the runtimes, a plan, the start or the copy. */
    public boolean busy() {
        return switch (state) {
            case LOADING, STARTING, RUNNING -> true;
            case FORM -> plan == null && target() != null && error == null;
            case STOPPED, DONE, FAILED -> false;
        };
    }

    /** The job to poll while the copy runs; empty otherwise. */
    public Optional<Long> job() {
        return state == State.RUNNING ? Optional.ofNullable(jobId) : Optional.empty();
    }

    /** Whether the copy can start: its plan is in and has no errors. */
    public boolean startable() {
        return plan != null && plan.errors().isEmpty();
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
        if (answered.isPresent()
                && answered.get().target().runtime().equals(target.runtime())
                && answered.get().docValues().equals(docValues)) {
            plan = answered.get();
            derivable = plan.derivable();
            return Optional.empty();
        }
        if (answered.isPresent() && answered.get().target().runtime().equals(target.runtime())) {
            // An answer for doc values since changed: the plan of those asked for last follows.
            return Optional.empty();
        }
        return Optional.of(new Request.Plan(target.runtime(), docValues));
    }

    /** Asking for the targets or a plan failed. */
    public void planFailed(Message message) {
        if (state == State.LOADING || state == State.FORM) {
            state = State.FORM;
            error = message;
        }
    }

    /**
     * Chooses the runtime {@code runtime}, and asks for its plan; nothing if it is chosen already, or
     * outside the form. If {@code typed}, the folder as the frontend shows it, is the default of the
     * runtime chosen before, the new runtime's default follows; else it stays as typed.
     */
    public Optional<Request> chooseTarget(String runtime, String typed) {
        ConvertTarget before = target();
        int chosen = indexOf(runtime);
        if (state != State.FORM || before == null || chosen < 0) {
            return Optional.empty();
        }
        folder = typed.equals(defaultFolder(index, before.runtime())) ? defaultFolder(index, runtime) : typed;
        if (chosen == selected) {
            return Optional.empty();
        }
        selected = chosen;
        plan = null;
        norms = null;
        error = null;
        startError = null;
        return Optional.of(new Request.Plan(runtime, docValues));
    }

    /** One segment for each or all merged into one, and the norms, or null for the plan's; the norms once the plan is in. */
    public void setOptions(ConvertSegments segments, @Nullable ConvertNorms norms) {
        if (state != State.FORM) {
            return;
        }
        this.segments = segments;
        if (plan != null) {
            this.norms = norms;
        }
    }

    /**
     * Derives {@code docValues} from fields' terms (ADR 0166), and asks for the plan anew, which checks
     * them; nothing if they are those chosen already, or outside the form.
     */
    public Optional<Request> setDocValues(List<ConvertDocValues> docValues) {
        ConvertTarget target = target();
        List<ConvertDocValues> chosen = List.copyOf(docValues);
        if (state != State.FORM || target == null || chosen.equals(this.docValues)) {
            return Optional.empty();
        }
        this.docValues = chosen;
        plan = null;
        error = null;
        startError = null;
        return Optional.of(new Request.Plan(target.runtime(), chosen));
    }

    /** Starts the copy into {@code folder}, as typed, resolved, if it can start. */
    public Optional<Request> start(String folder) {
        ConvertTarget target = target();
        if (state != State.FORM) {
            return Optional.empty();
        }
        this.folder = folder;
        if (target == null || !startable() || folder.isBlank()) {
            return Optional.empty();
        }
        Path path;
        try {
            Path typed = Path.of(PathCompletion.expandHome(folder.strip(), home));
            path = cwd != null && !typed.isAbsolute() ? cwd.resolve(typed) : typed;
        } catch (InvalidPathException e) {
            startError = Messages.of("client-path-invalid", Arg.text("reason", String.valueOf(e.getMessage())));
            return Optional.empty();
        }
        state = State.STARTING;
        startError = null;
        this.path = path.normalize().toString();
        return Optional.of(new Request.Start(new StartConvertParams(
                this.path, target.runtime(), Optional.of(segments), Optional.of(norms()), docValues)));
    }

    /** The copy's job runs; returns its cancel if the copy no longer waits for it. */
    public Optional<Request> started(long jobId) {
        if (state != State.STARTING) {
            return Optional.of(new Request.Cancel(jobId));
        }
        this.jobId = jobId;
        progress = null;
        state = State.RUNNING;
        return Optional.empty();
    }

    /** The copy didn't start: back to the form, which says why. */
    public void startFailed(Message message) {
        if (state == State.STARTING) {
            state = State.FORM;
            startError = message;
        }
    }

    /** Where the copy of job {@code jobId} is, or its outcome. */
    public void progress(long jobId, GetConvertResult polled) {
        if (!running(jobId)) {
            return;
        }
        progress = polled;
        if (polled.result().isPresent()) {
            result = polled.result().get();
            state = State.DONE;
        }
    }

    /** The copy of job {@code jobId} failed. */
    public void copyFailed(long jobId, Message message) {
        if (running(jobId)) {
            state = State.FAILED;
            error = message;
        }
    }

    /** Stops the running copy, which removes what it wrote. */
    public Optional<Request> cancel() {
        Long job = jobId;
        if (state != State.RUNNING || job == null) {
            return Optional.empty();
        }
        state = State.STOPPED;
        stopped = STOPPED;
        return Optional.of(new Request.Cancel(job));
    }

    /**
     * The folder the copy stopped by {@link #cancel} went to, if the stop came after the copy had
     * finished: it may have been written, or failed and removed what it wrote; null otherwise.
     */
    public @Nullable String stoppedTooLate() {
        return state == State.STOPPED && STOPPED.equals(stopped) ? path : null;
    }

    /** The stop came after the copy had been written to {@link #stoppedTooLate}: it says where. */
    public void writtenBeforeStop() {
        String written = stoppedTooLate();
        if (written != null) {
            stopped = finishedBeforeStop(written);
        }
    }

    /** From a failed copy back to the form, to try again. */
    public void back() {
        if (state == State.FAILED) {
            state = State.FORM;
            error = null;
        }
    }

    /**
     * The index was reopened, which stopped the copy: it says so. In the form, the plan is asked for
     * again, since the documents and segments may have changed; it is returned.
     */
    public Optional<Request> reopened() {
        return switch (state) {
            case STARTING, RUNNING -> {
                state = State.STOPPED;
                stopped = REOPENED;
                yield Optional.empty();
            }
            case FORM -> {
                ConvertTarget target = target();
                if (target == null) {
                    yield Optional.empty();
                }
                plan = null;
                norms = null;
                error = null;
                yield Optional.of(new Request.Plan(target.runtime(), docValues));
            }
            case LOADING, STOPPED, DONE, FAILED -> Optional.empty();
        };
    }

    private boolean running(long jobId) {
        Long job = this.jobId;
        return state == State.RUNNING && job != null && job == jobId;
    }

    private int indexOf(String runtime) {
        for (int i = 0; i < targets.size(); i++) {
            if (targets.get(i).runtime().equals(runtime)) {
                return i;
            }
        }
        return -1;
    }
}
