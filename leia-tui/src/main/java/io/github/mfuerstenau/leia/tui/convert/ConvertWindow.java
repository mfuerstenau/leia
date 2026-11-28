package io.github.mfuerstenau.leia.tui.convert;

import dev.tamboui.layout.Rect;
import dev.tamboui.style.Style;
import dev.tamboui.terminal.Frame;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import dev.tamboui.text.Text;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.widgets.block.Block;
import dev.tamboui.widgets.paragraph.Paragraph;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPhase;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertSegments;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.StartConvertParams;
import io.github.mfuerstenau.leia.tui.prompt.LineInput;
import io.github.mfuerstenau.leia.tui.prompt.PathCompletion;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The window of {@code W} on the overview (ADR 0134): a copy of the open index, written once by a
 * newer runtime into a new folder. It asks the backend for the runtimes that can write one and for
 * the plan of the one chosen, shows what the copy loses, and follows the job. The backend checks the
 * folder; the window only resolves the path.
 */
public final class ConvertWindow {

    /** The popup is at most this wide, borders included. */
    private static final int MAX_WIDTH = 100;

    /** What a key did to the window. */
    public sealed interface Event {}

    /** Nothing for the caller to do. */
    public record Nothing() implements Event {}

    /** Close the window. */
    public record Close() implements Event {}

    /** Ask for the plan of a copy by {@code runtime}. */
    public record Plan(String runtime) implements Event {}

    /** Start the copy. */
    public record Start(StartConvertParams params) implements Event {}

    /** Stop the running copy's job, which removes what it wrote. */
    public record Cancel(long jobId) implements Event {}

    private enum State {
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
    private final LineInput input;
    private State state = State.LOADING;
    private List<ConvertTarget> targets = List.of();
    private int selected;
    private @Nullable ConvertPlan plan;
    private ConvertSegments segments = ConvertSegments.KEEP;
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
    public ConvertWindow(String index, @Nullable Path home, @Nullable Path cwd) {
        this.index = index;
        this.home = home;
        this.cwd = cwd;
        this.input = new LineInput("");
    }

    /** The folder a copy by {@code runtime} goes to by default: beside the index, named after both. */
    static String defaultFolder(String index, String runtime) {
        String trimmed = index.endsWith("/") || index.endsWith("\\") ? index.substring(0, index.length() - 1) : index;
        return trimmed + "-" + runtime;
    }

    private @Nullable ConvertTarget target() {
        return targets.isEmpty() ? null : targets.get(selected);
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
     * runtime to plan for next, the first target's when no plan came yet.
     */
    public Optional<String> planned(PlanConvertResult planned) {
        if (state != State.LOADING && state != State.FORM) {
            return Optional.empty();
        }
        if (targets.isEmpty() && !planned.targets().isEmpty()) {
            targets = List.copyOf(planned.targets());
            selected = 0;
            input.set(defaultFolder(index, targets.getFirst().runtime()));
        }
        state = State.FORM;
        if (targets.isEmpty()) {
            error = "No runtime that writes is loaded and new enough for this index: D on the start screen"
                    + " installs them";
            return Optional.empty();
        }
        Optional<ConvertPlan> answered = planned.plan();
        ConvertTarget target = target();
        if (answered.isPresent()
                && target != null
                && answered.get().target().runtime().equals(target.runtime())) {
            plan = answered.get();
            return Optional.empty();
        }
        return target == null ? Optional.empty() : Optional.of(target.runtime());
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

    public Event handleKey(KeyEvent key) {
        return switch (state) {
            case LOADING, CANCELLED, DONE ->
                key.code() == KeyCode.ENTER || key.code() == KeyCode.ESCAPE ? new Close() : new Nothing();
            case STARTING -> new Nothing();
            case RUNNING -> {
                if (key.code() == KeyCode.ESCAPE && jobId != null) {
                    state = State.CANCELLED;
                    yield new Cancel(jobId);
                }
                yield new Nothing();
            }
            case FAILED -> {
                if (key.code() == KeyCode.ESCAPE) {
                    yield new Close();
                }
                if (key.code() == KeyCode.ENTER) {
                    state = State.FORM;
                }
                yield new Nothing();
            }
            case FORM -> formKey(key);
        };
    }

    private Event formKey(KeyEvent key) {
        switch (key.code()) {
            case ESCAPE -> {
                return new Close();
            }
            case ENTER -> {
                return start();
            }
            case TAB -> {
                PathCompletion.Completion completion = PathCompletion.complete(input.text(), home);
                input.set(completion.input());
                return new Nothing();
            }
            case CHAR -> {
                if (key.hasCtrl()) {
                    return ctrlKey(key.codePoint());
                }
            }
            default -> {}
        }
        if (input.handleKey(key, PathCompletion::componentStart) == LineInput.Edit.CHANGED) {
            error = null;
        }
        return new Nothing();
    }

    /** Ctrl+T the next runtime, Ctrl+S the segments, Ctrl+N the norms. */
    private Event ctrlKey(int c) {
        return switch (c) {
            case 't' -> nextTarget();
            case 's' -> {
                segments = segments == ConvertSegments.KEEP ? ConvertSegments.ONE : ConvertSegments.KEEP;
                yield new Nothing();
            }
            case 'n' -> {
                if (plan != null) {
                    norms = norms() == ConvertNorms.COPY ? ConvertNorms.RECOMPUTE : ConvertNorms.COPY;
                }
                yield new Nothing();
            }
            default -> new Nothing();
        };
    }

    /** The next runtime, whose plan is asked for; the default folder follows it. */
    private Event nextTarget() {
        ConvertTarget before = target();
        if (before == null || targets.size() < 2) {
            return new Nothing();
        }
        selected = (selected + 1) % targets.size();
        ConvertTarget now = targets.get(selected);
        if (input.text().equals(defaultFolder(index, before.runtime()))) {
            input.set(defaultFolder(index, now.runtime()));
        }
        plan = null;
        norms = null;
        error = null;
        return new Plan(now.runtime());
    }

    private ConvertNorms norms() {
        if (norms != null) {
            return norms;
        }
        return plan == null ? ConvertNorms.COPY : plan.norms();
    }

    private Event start() {
        ConvertTarget target = target();
        if (target == null
                || plan == null
                || !plan.errors().isEmpty()
                || input.text().isBlank()) {
            return new Nothing();
        }
        Path path;
        try {
            Path typed = Path.of(PathCompletion.expandHome(input.text().strip(), home));
            path = cwd != null && !typed.isAbsolute() ? cwd.resolve(typed) : typed;
        } catch (InvalidPathException e) {
            error = "Not a path: " + e.getMessage();
            return new Nothing();
        }
        state = State.STARTING;
        error = null;
        return new Start(new StartConvertParams(
                path.normalize().toString(), target.runtime(), Optional.of(segments), Optional.of(norms())));
    }

    /** Draws the window, centered in {@code area}. */
    public void render(Frame frame, Rect area) {
        int width = Math.clamp((long) area.width() - 4, 0, MAX_WIDTH);
        int innerWidth = Math.max(width - 2, 1);
        List<Line> lines = Panels.wrap(lines(), innerWidth);
        int height = Math.min(lines.size() + 2, area.height());
        Rect popup = Panels.centered(area, width, height);
        Panels.clear(frame, popup);
        Block block = Panels.box().title(" Write a copy in a newer Lucene ").build();
        frame.renderWidget(
                Paragraph.builder().text(Text.from(lines)).block(block).build(), popup);
    }

    /** What the window shows, before wrapping. */
    List<Line> lines() {
        List<Line> lines = new ArrayList<>();
        Palette palette = Palette.current();
        switch (state) {
            case LOADING -> lines.add(Line.styled("Looking for the runtimes that can write a copy…", palette.muted()));
            case FORM, STARTING -> form(lines, palette);
            case RUNNING -> {
                lines.add(Line.from(progressText()));
                lines.add(Line.empty());
                lines.add(hint("Esc stops it, and nothing of the copy is left"));
            }
            case CANCELLED -> {
                lines.add(Line.styled("Stopped: nothing of the copy is left.", palette.warning()));
                lines.add(Line.empty());
                lines.add(hint("Esc close"));
            }
            case DONE -> {
                ConvertResult done = result;
                if (done != null) {
                    lines.add(Line.styled(
                            "Wrote " + TextFormat.count(done.documents(), "document") + " in "
                                    + TextFormat.count(done.segments(), "segment") + " with Lucene "
                                    + done.luceneVersion() + " to " + done.path(),
                            palette.success()));
                }
                lines.add(Line.empty());
                lines.add(hint("Esc close"));
            }
            case FAILED -> {
                lines.add(Line.styled(error == null ? "The copy failed." : error, palette.error()));
                lines.add(Line.empty());
                lines.add(hint("Enter back   Esc close"));
            }
        }
        return lines;
    }

    private String progressText() {
        GetConvertResult at = progress;
        if (at == null || at.phase().isEmpty()) {
            return "Starting the copy…";
        }
        return "Copying segment " + (at.segment() + 1) + " of " + at.segments() + ": "
                + phaseName(at.phase().get()) + (at.done() > 0 ? ", " + TextFormat.count(at.done(), "item") : "");
    }

    static String phaseName(ConvertPhase phase) {
        return switch (phase) {
            case NORMS -> "norms";
            case POSTINGS -> "terms and postings";
            case DOC_VALUES -> "doc values";
            case POINTS -> "points";
            case VECTORS -> "vectors";
            case STORED_FIELDS -> "stored fields";
            case TERM_VECTORS -> "term vectors";
            case MERGE -> "merging into one segment";
            case COMMIT -> "committing";
        };
    }

    private void form(List<Line> lines, Palette palette) {
        lines.add(Panels.labelLine("Into", input.text()));
        ConvertTarget target = target();
        String runtime = target == null
                ? "–"
                : "Lucene " + target.luceneVersion() + " (" + target.runtime() + ")"
                        + (targets.size() > 1 ? "   Ctrl+T next of " + targets.size() : "");
        lines.add(Panels.labelLine("Lucene", runtime));
        lines.add(Panels.labelLine(
                "Segments",
                (segments == ConvertSegments.KEEP ? "one for each, in order" : "merged into one") + "   Ctrl+S"));
        lines.add(Panels.labelLine(
                "Norms",
                (norms() == ConvertNorms.COPY ? "copied" : "computed anew") + (plan != null ? "   Ctrl+N" : "")));
        lines.add(Line.empty());
        ConvertPlan shown = plan;
        if (shown == null && target != null) {
            lines.add(Line.styled("Planning the copy…", palette.muted()));
        }
        if (shown != null) {
            lines.add(Line.from(TextFormat.count(shown.documents(), "document") + " in "
                    + TextFormat.count(shown.segments(), "segment")
                    + (shown.deletedDocuments() > 0
                            ? "; " + TextFormat.count(shown.deletedDocuments(), "deleted one") + " dropped"
                            : "")));
            for (ConvertChange change : shown.changes()) {
                lines.add(Line.styled(change.field() + ": " + change.change(), palette.warning()));
            }
            for (String warning : shown.warnings()) {
                lines.add(Line.from(Span.styled("· ", palette.muted()), Span.raw(warning)));
            }
            for (String planError : shown.errors()) {
                lines.add(Line.styled(planError, palette.error()));
            }
        }
        if (error != null) {
            lines.add(Line.styled(error, palette.error()));
        }
        lines.add(Line.empty());
        boolean startable = shown != null && shown.errors().isEmpty();
        lines.add(hint(
                state == State.STARTING
                        ? "Starting…"
                        : (startable ? "Enter write   " : "") + "Tab complete   Esc cancel"));
    }

    private static Line hint(String text) {
        Style muted = Palette.current().muted();
        return Line.styled(text, muted);
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "ConvertWindow[%s, %s]", state, index);
    }
}
