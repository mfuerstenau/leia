package io.github.mfuerstenau.leia.tui.convert;

import dev.tamboui.layout.Constraint;
import dev.tamboui.layout.Layout;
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
import io.github.mfuerstenau.leia.client.convert.ConvertModel;
import io.github.mfuerstenau.leia.client.convert.ConvertText;
import io.github.mfuerstenau.leia.client.platform.PathCompletion;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertSegments;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.StartConvertParams;
import io.github.mfuerstenau.leia.tui.prompt.CompletionList;
import io.github.mfuerstenau.leia.tui.prompt.LineInput;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.KeyLegend;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The window of {@code W} on the overview (ADR 0134): a copy of the open index, written once by a
 * newer runtime into a new folder. It asks the backend for the runtimes that can write one and for
 * the plan of the one chosen, shows what the copy loses, and follows the job. The folder is typed
 * as in the open prompt, with the keys of a shell and Tab's list of the names that match; the
 * backend checks it, and the window only resolves the path.
 */
public final class ConvertWindow {

    /** The popup is at most this wide, borders included. */
    private static final int MAX_WIDTH = 100;

    /** The label before the folder's input. */
    private static final String INTO = "Into";

    /** The columns of the label, as {@link Panels#labelLine} pads it. */
    private static final int LABEL_WIDTH = 11;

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

    /** Open the copy, written to {@code path}, in place of the index. */
    public record Open(String path) implements Event {}

    private final ConvertModel model;
    private final @Nullable Path home;
    private final LineInput input;

    /** The names that Tab found, while more than one matched; or null. */
    private @Nullable CompletionList list;

    /**
     * @param index the path of the open index, which the default folder is named after
     * @param home what {@code ~} stands for
     * @param cwd what a relative path is resolved against
     */
    public ConvertWindow(String index, @Nullable Path home, @Nullable Path cwd) {
        this.model = new ConvertModel(index, home, cwd);
        this.home = home;
        this.input = new LineInput("");
    }

    /** The folder's line shows what the model holds, once the model chose it. */
    private void showFolder() {
        if (!input.text().equals(model.folder())) {
            input.set(model.folder());
        }
    }

    /** The folder as edited goes to the model. */
    private void takeFolder() {
        model.setFolder(input.text());
    }

    /** Whether the window waits for the backend: for the runtimes, a plan, the start or the copy. */
    public boolean busy() {
        return model.busy();
    }

    /** The job to poll while the copy runs; empty otherwise. */
    public Optional<Long> job() {
        return model.job();
    }

    /**
     * The backend's answer to a {@code planConvert}: the targets, and the plan of one. Returns the
     * runtime to plan for next, the first target's when no plan came yet.
     */
    public Optional<String> planned(PlanConvertResult planned) {
        Optional<String> next = model.planned(planned).map(request -> ((ConvertModel.Request.Plan) request).runtime());
        showFolder();
        return next;
    }

    /** A call failed: the planning, the start, or the running copy. */
    public void failed(String message) {
        model.failed(message);
    }

    /** The copy's job runs. */
    public void started(long jobId) {
        model.started(jobId);
    }

    /** Where the copy is, or its outcome. */
    public void progress(GetConvertResult polled) {
        model.progress(polled);
    }

    public Event handleKey(KeyEvent key) {
        return switch (model.state()) {
            case LOADING, CANCELLED ->
                key.code() == KeyCode.ENTER || key.code() == KeyCode.ESCAPE ? new Close() : new Nothing();
            case DONE -> {
                if (key.code() == KeyCode.ENTER) {
                    ConvertResult done = model.result();
                    yield done == null ? new Close() : new Open(done.path());
                }
                yield key.code() == KeyCode.ESCAPE ? new Close() : new Nothing();
            }
            case STARTING -> new Nothing();
            case RUNNING ->
                key.code() == KeyCode.ESCAPE
                        ? model.cancel()
                                .<Event>map(cancel -> new Cancel(((ConvertModel.Request.Cancel) cancel).jobId()))
                                .orElse(new Nothing())
                        : new Nothing();
            case FAILED -> {
                if (key.code() == KeyCode.ESCAPE) {
                    yield new Close();
                }
                if (key.code() == KeyCode.ENTER) {
                    model.back();
                }
                yield new Nothing();
            }
            case FORM -> formKey(key);
        };
    }

    private Event formKey(KeyEvent key) {
        if (listKey(key)) {
            return new Nothing();
        }
        switch (key.code()) {
            case ESCAPE -> {
                return new Close();
            }
            case ENTER -> {
                return start();
            }
            case TAB -> {
                complete();
                return new Nothing();
            }
            case CHAR -> {
                if (key.hasCtrl()) {
                    Optional<Event> choice = ctrlKey(key.codePoint());
                    if (choice.isPresent()) {
                        return choice.get();
                    }
                }
            }
            default -> {}
        }
        if (input.handleKey(key, PathCompletion::componentStart) == LineInput.Edit.CHANGED) {
            takeFolder();
            if (list != null && !list.narrow(input.text())) {
                list = null;
            }
        }
        return new Nothing();
    }

    /** What a key does while Tab's list is open: returns whether the list took it. */
    private boolean listKey(KeyEvent key) {
        CompletionList open = list;
        if (open == null) {
            return false;
        }
        switch (key.code()) {
            case UP, DOWN, PAGE_UP, PAGE_DOWN -> open.move(key);
            case ENTER, TAB -> {
                input.set(open.chosen());
                takeFolder();
                list = null;
            }
            case ESCAPE -> list = null;
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Completes the folder as far as the names agree, and lists them if more than one matched. */
    private void complete() {
        PathCompletion.Completion completion = PathCompletion.complete(input.text(), home);
        list = completion.candidates().size() > 1 ? new CompletionList(completion, home, name -> false) : null;
        input.set(completion.input());
        takeFolder();
    }

    /**
     * Ctrl+T the next runtime, Ctrl+S the segments, Ctrl+N the norms; empty for the other Ctrl keys,
     * which edit the folder.
     */
    private Optional<Event> ctrlKey(int c) {
        return switch (c) {
            case 't' -> {
                Optional<ConvertModel.Request> plan = model.nextTarget();
                showFolder();
                yield Optional.of(plan.<Event>map(request -> new Plan(((ConvertModel.Request.Plan) request).runtime()))
                        .orElse(new Nothing()));
            }
            case 's' -> {
                model.toggleSegments();
                yield Optional.of(new Nothing());
            }
            case 'n' -> {
                model.toggleNorms();
                yield Optional.of(new Nothing());
            }
            default -> Optional.empty();
        };
    }

    private Event start() {
        Optional<ConvertModel.Request> start = model.start();
        if (start.isEmpty()) {
            return new Nothing();
        }
        list = null;
        return new Start(((ConvertModel.Request.Start) start.get()).params());
    }

    /**
     * Draws the window, centered in {@code area}. In the form, the folder's input comes first, with
     * the cursor and Tab's list under it.
     */
    public void render(Frame frame, Rect area) {
        int width = Math.clamp((long) area.width() - 4, 0, MAX_WIDTH);
        int innerWidth = Math.max(width - 2, 1);
        List<Line> lines = Panels.wrap(lines(innerWidth), innerWidth);
        boolean form = model.state() == ConvertModel.State.FORM || model.state() == ConvertModel.State.STARTING;
        int inputRows = form ? 1 : 0;
        CompletionList open = form ? list : null;
        int listRows = open == null ? 0 : open.rows(area.height() - 2 - inputRows - lines.size());
        int height = Math.min(inputRows + listRows + lines.size() + 2, area.height());
        Rect popup = Panels.centered(area, width, height);
        Panels.clear(frame, popup);
        Block block = Panels.box().title(" Write a copy in a newer Lucene ").build();
        Rect inner = block.inner(popup);
        frame.renderWidget(block, popup);
        List<Rect> parts = Layout.vertical()
                .constraints(Constraint.length(inputRows), Constraint.length(listRows), Constraint.fill())
                .split(inner);
        if (form) {
            renderInput(frame, parts.get(0));
        }
        if (open != null) {
            open.render(frame, parts.get(1));
        }
        frame.renderWidget(Paragraph.from(Text.from(lines)), parts.get(2));
    }

    /** The folder's input after its label, with the cursor while it can be edited. */
    private void renderInput(Frame frame, Rect row) {
        int columns = Math.max(row.width() - LABEL_WIDTH, 1);
        LineInput.Visible visible = input.visible(columns);
        frame.renderWidget(Paragraph.from(Panels.labelLine(INTO, visible.text())), row);
        if (model.state() == ConvertModel.State.FORM && row.width() > LABEL_WIDTH) {
            frame.setCursorPosition(row.x() + LABEL_WIDTH + visible.cursorColumn(), row.y());
        }
    }

    /** What the window shows, before wrapping; in the form, what comes after the folder's input. */
    List<Line> lines(int width) {
        List<Line> lines = new ArrayList<>();
        Palette palette = Palette.current();
        switch (model.state()) {
            case LOADING -> lines.add(Line.styled("Looking for the runtimes that can write a copy…", palette.muted()));
            case FORM, STARTING -> form(lines, palette, width);
            case RUNNING -> {
                GetConvertResult at = model.progressAt();
                lines.add(Line.from(at == null ? "Starting the copy…" : ConvertText.progress(at)));
                lines.add(Line.empty());
                lines.add(hint("Esc stops it, and nothing of the copy is left"));
            }
            case CANCELLED -> {
                lines.add(Line.styled("Stopped: nothing of the copy is left.", palette.warning()));
                lines.add(Line.empty());
                lines.add(hint("Esc close"));
            }
            case DONE -> {
                ConvertResult done = model.result();
                if (done != null) {
                    lines.add(Line.styled(ConvertText.written(done), palette.success()));
                }
                lines.add(Line.empty());
                lines.add(hint(done != null ? "Enter open the copy   Esc close" : "Esc close"));
            }
            case FAILED -> {
                String error = model.error();
                lines.add(Line.styled(error == null ? "The copy failed." : error, palette.error()));
                lines.add(Line.empty());
                lines.add(hint("Enter back   Esc close"));
            }
        }
        return lines;
    }

    private void form(List<Line> lines, Palette palette, int width) {
        ConvertTarget target = model.target();
        List<ConvertTarget> targets = model.targets();
        String runtime = target == null
                ? "–"
                : "Lucene " + target.luceneVersion() + " (" + target.runtime() + ")"
                        + (targets.size() > 1 ? "   Ctrl+T next of " + targets.size() : "");
        lines.add(Panels.labelLine("Lucene", runtime));
        lines.add(Panels.labelLine(
                "Segments",
                (model.segments() == ConvertSegments.KEEP ? "one for each, in order" : "merged into one")
                        + "   Ctrl+S"));
        lines.add(Panels.labelLine(
                "Norms", ConvertText.norms(model.norms()) + (model.plan() != null ? "   Ctrl+N" : "")));
        lines.add(Line.empty());
        ConvertPlan shown = model.plan();
        if (shown == null && target != null) {
            lines.add(Line.styled("Planning the copy…", palette.muted()));
        }
        if (shown != null) {
            lines.add(Line.from(ConvertText.planSummary(shown)));
            for (ConvertChange change : shown.changes()) {
                lines.add(Line.styled(ConvertText.change(change), palette.warning()));
            }
            for (String warning : shown.warnings()) {
                lines.add(Line.from(Span.styled("· ", palette.muted()), Span.raw(warning)));
            }
            for (String planError : shown.errors()) {
                lines.add(Line.styled(planError, palette.error()));
            }
        }
        String error = model.error();
        if (error != null) {
            lines.add(Line.styled(error, palette.error()));
        }
        lines.add(Line.empty());
        boolean startable = model.startable();
        String keys;
        if (model.state() == ConvertModel.State.STARTING) {
            keys = "Starting…";
        } else if (list != null) {
            keys = "Enter choose   ↑↓ move   Esc close";
        } else {
            keys = KeyLegend.withClear(
                    "Type the folder   " + (startable ? "Enter write   " : "") + "Tab complete   Esc cancel", width);
        }
        lines.add(hint(keys));
    }

    private static Line hint(String text) {
        Style muted = Palette.current().muted();
        return Line.styled(text, muted);
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "ConvertWindow[%s, %s]", model.state(), model.index());
    }
}
