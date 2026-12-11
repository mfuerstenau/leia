package io.github.mfuerstenau.leia.tui.runtimes;

import dev.tamboui.layout.Constraint;
import dev.tamboui.layout.Layout;
import dev.tamboui.layout.Rect;
import dev.tamboui.style.Style;
import dev.tamboui.terminal.Frame;
import dev.tamboui.text.CharWidth;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import dev.tamboui.text.Text;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.widgets.block.Block;
import dev.tamboui.widgets.gauge.LineGauge;
import dev.tamboui.widgets.paragraph.Paragraph;
import dev.tamboui.widgets.spinner.Spinner;
import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallAnswer;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallJarProgress;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallJarState;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallOutcome;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallRemoved;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallRuntimeProgress;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallRuntimeResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimeJar;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesLine;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesProgress;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesRetry;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesRow;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesRowKind;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesTotal;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesView;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesWindowState;
import io.github.mfuerstenau.leia.protocol.app.runtimes.UnusedFile;
import io.github.mfuerstenau.leia.protocol.app.runtimes.UnusedKind;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeFolder;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeState;
import io.github.mfuerstenau.leia.tui.text.Structures;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.KeyLegend;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import io.github.mfuerstenau.leia.tui.widgets.Selection;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;

/**
 * The window that downloads runtimes inside leia (ADR 0080), opened with {@code D} on the start
 * screen: the user checks the runtimes to download, none at first, sees what each one downloads from
 * where, and watches the download, which Esc cancels. Once the download is done, the backend loads
 * the new runtimes, and the window says what came of it.
 *
 * <p>The runtimes that are there already, loaded, to be loaded on a restart, or refused, are listed
 * too, checked and greyed out, for their jars' URLs and SHA-256s (ADR 0081). After them come the
 * unused files of {@code runtimes/}, checked, but for a newer leia's, which Enter removes, together
 * with the download or alone (ADR 0133).
 *
 * <p>It draws the {@link RuntimesView} of its session (ADR 0148), which plans, installs, asks after a
 * failed download and loads; it keeps the cursor, the details' scroll, the spinner and the mirror
 * picker, and turns its keys into the session's operations.
 */
public final class RuntimeWindow {

    /** The words of the app, in its language. */
    private final Words words;

    public RuntimeWindow(Words words) {
        this.words = words;
    }

    /** The window is at most this wide, borders included. */
    private static final int MAX_WIDTH = 110;

    /** Below this width the details go below the list instead of beside it. */
    private static final int WIDE = 90;

    private static final String[] SPINNER = Spinner.dots().frames();

    /** What a key asks the app for. */
    public sealed interface Input {

        /** The window took the key; nothing for the app to do. */
        record Consumed() implements Input {}

        /** Close the window, which closes its session. */
        record Close() implements Input {}
    }

    /** An operation of the window's session. */
    public sealed interface Op extends Input {

        /** Check or uncheck {@code row}. */
        record Toggle(int row) implements Op {}

        /** Check, or uncheck, every row of the section of {@code row}. */
        record Section(int row, boolean checked) implements Op {}

        /** Begin the downloads with the mirror of {@code uri}, now and next time. */
        record UseMirror(String uri) implements Op {}

        /** Install what is checked. */
        record Install() implements Op {}

        /** Answer the failed download: retry it from {@code mirror}, or stop. */
        record Answer(InstallAnswer answer, @Nullable String mirror) implements Op {}

        /** Cancel the install. */
        record Cancel() implements Op {}
    }

    /** The view shown; null before the session's first. */
    private @Nullable RuntimesView view;

    private int cursor;
    private int detailsScroll;
    private int ticks;

    /** The mirrors, chosen from with {@code m} or after a failed download. */
    private @Nullable MirrorPicker picker;

    /** The failed download the picker asks about; null for the picker of {@code m}. */
    private @Nullable RuntimesRetry asked;

    /** Whether a key moved on from the view's hint. */
    private boolean hintHidden;

    /** The session whose view is shown; 0 before the first. */
    public long session() {
        return view == null ? 0 : view.session();
    }

    /** The view shown; null before the session's first. */
    public @Nullable RuntimesView view() {
        return view;
    }

    /** The row of the cursor. */
    int cursor() {
        return cursor;
    }

    /**
     * Shows {@code next}, unless a newer view of the same session is shown. A failed download that
     * waits for an answer shows the mirrors to retry from, with the cursor on the first the jar
     * hasn't failed from (ADR 0124).
     */
    public void show(RuntimesView next) {
        RuntimesView before = view;
        if (before != null && before.session() == next.session() && before.version() >= next.version()) {
            return;
        }
        view = next;
        cursor = Math.clamp(cursor, 0, Math.max(next.rows().size() - 1, 0));
        RuntimesRetry retry = next.retry().orElse(null);
        if (retry != null) {
            if (!retry.equals(asked)) {
                asked = retry;
                picker = MirrorPicker.afterFailures(words, retry.mirrors(), retry.firstUntried());
            }
        } else if (asked != null || next.state() != RuntimesWindowState.CHOOSE) {
            asked = null;
            picker = null;
        }
    }

    /** Whether the window shows something that moves: a spinner, or the download's progress. */
    public boolean animating() {
        return view == null
                || switch (view.state()) {
                    case PLANNING, INSTALLING, LOADING -> true;
                    default -> false;
                };
    }

    /** A tick: the spinner moves on. */
    public void tick() {
        ticks++;
    }

    /** What {@code key} asks for. */
    public Input handleKey(KeyEvent key) {
        RuntimesView shown = view;
        boolean close = key.code() == KeyCode.ESCAPE || key.isChar('q');
        if (shown == null) {
            return close ? new Input.Close() : new Input.Consumed();
        }
        return switch (shown.state()) {
            case CHOOSE -> {
                Input input = picker != null ? pick(key) : choose(shown, key);
                // An operation answers with its own hint, if any; any other key moves on from it.
                hintHidden = !(input instanceof Op);
                yield input;
            }
            case RETRY -> retry(key);
            case INSTALLING -> {
                // Closed once the install has ended, and the backend has loaded what it installed.
                boolean cancelled =
                        shown.progress().map(RuntimesProgress::cancelled).orElse(false);
                yield key.code() == KeyCode.ESCAPE && !cancelled ? new Op.Cancel() : new Input.Consumed();
            }
            case PLANNING, PLAN_FAILED, LOADING -> close ? new Input.Close() : new Input.Consumed();
            case DONE -> close || key.code() == KeyCode.ENTER ? new Input.Close() : new Input.Consumed();
        };
    }

    /** A key to the mirrors that {@code m} opened: the one chosen is the first from now on. */
    private Input pick(KeyEvent key) {
        return switch (Objects.requireNonNull(picker).handleKey(key)) {
            case MirrorPicker.Chosen chosen -> {
                picker = null;
                yield new Op.UseMirror(chosen.uri());
            }
            case MirrorPicker.Back _ -> {
                picker = null;
                yield new Input.Consumed();
            }
            case MirrorPicker.Nothing _ -> new Input.Consumed();
        };
    }

    /** A key after a failed download: a mirror to retry from, or Esc, which stops the download. */
    private Input retry(KeyEvent key) {
        if (picker == null) {
            return new Input.Consumed();
        }
        return switch (picker.handleKey(key)) {
            case MirrorPicker.Chosen chosen -> new Op.Answer(InstallAnswer.RETRY, chosen.uri());
            case MirrorPicker.Back _ -> new Op.Answer(InstallAnswer.ABORT, null);
            case MirrorPicker.Nothing _ -> new Input.Consumed();
        };
    }

    private Input choose(RuntimesView shown, KeyEvent key) {
        if (key.code() == KeyCode.ESCAPE || key.isChar('q')) {
            return new Input.Close();
        }
        if (key.isChar('m') && shown.downloads()) {
            picker = new MirrorPicker(words, shown.mirrors(), Map.of(), 0);
            return new Input.Consumed();
        }
        if (key.code() == KeyCode.ENTER) {
            return new Op.Install();
        }
        boolean rows = !shown.rows().isEmpty();
        if (key.isChar(' ')) {
            return rows ? new Op.Toggle(cursor) : new Input.Consumed();
        }
        if (key.isChar('a') || key.isChar('n')) {
            return rows ? new Op.Section(cursor, key.isChar('a')) : new Input.Consumed();
        }
        scrollOrMove(shown, key);
        return new Input.Consumed();
    }

    /** Scrolls the details, or moves the cursor. */
    private void scrollOrMove(RuntimesView shown, KeyEvent key) {
        if (key.isChar(']') || (key.hasShift() && key.code() == KeyCode.DOWN)) {
            detailsScroll++;
        } else if (key.isChar('[') || (key.hasShift() && key.code() == KeyCode.UP)) {
            detailsScroll = Math.max(detailsScroll - 1, 0);
        } else {
            OptionalInt moved = Selection.moved(cursor, shown.rows().size(), key);
            if (moved.isPresent() && moved.getAsInt() != cursor) {
                cursor = moved.getAsInt();
                detailsScroll = 0;
            }
        }
    }

    /** Draws the window, centred in {@code area}. */
    public void render(Frame frame, Rect area) {
        int width = Math.clamp((long) area.width() - 4, 0, MAX_WIDTH);
        int height = Math.max(area.height() - 2, 0);
        Rect window = Panels.centered(area, width, height);
        Panels.clear(frame, window);
        Block block = Panels.box(" " + words.t("tui-runtimes-title") + " ");
        Rect inner = block.inner(window);
        frame.renderWidget(block, window);
        if (inner.width() <= 0 || inner.height() <= 0) {
            return;
        }
        RuntimesView shown = view;
        if (shown == null) {
            frame.renderWidget(
                    Paragraph.from(Line.from(SPINNER[ticks % SPINNER.length] + " " + words.t("tui-runtimes-reading"))),
                    inner);
            return;
        }
        RuntimesWindowState state = shown.state();
        List<Line> header = header(shown);
        List<Line> footer = footer(shown, inner.width());
        List<Line> wrappedHeader = Panels.wrap(header, Math.max(inner.width() - 1, 1));
        // Below the header goes the list or the jars, but only once there is a plan.
        int headerHeight = Math.min(
                wrappedHeader.size(),
                state != RuntimesWindowState.PLANNING && state != RuntimesWindowState.PLAN_FAILED
                        ? Math.max(inner.height() / 3, 1)
                        : inner.height());
        int footerCap = Math.max(inner.height() / 3, 1);
        int footerHeight = Math.min(footer.size(), footerCap);
        RuntimesProgress progress = shown.progress().orElse(null);
        int gaugeHeight = progress != null
                        && (state == RuntimesWindowState.INSTALLING
                                || state == RuntimesWindowState.RETRY
                                || state == RuntimesWindowState.LOADING
                                || state == RuntimesWindowState.DONE)
                ? 1
                : 0;
        List<Rect> rows = Layout.vertical()
                .constraints(
                        Constraint.length(headerHeight),
                        Constraint.length(gaugeHeight),
                        Constraint.fill(),
                        Constraint.length(footerHeight))
                .split(inner);
        frame.renderWidget(Paragraph.from(Text.from(wrappedHeader)), rows.get(0));
        if (state == RuntimesWindowState.CHOOSE && picker != null) {
            picker.render(frame, rows.get(2), " " + words.t("tui-runtimes-mirror-title") + " ");
        } else if (state == RuntimesWindowState.CHOOSE) {
            if (shown.downloads() || !shown.rows().isEmpty()) {
                renderChoose(frame, rows.get(2), shown);
            }
        } else if (state == RuntimesWindowState.RETRY && progress != null) {
            frame.renderWidget(gauge(progress), rows.get(1));
            List<Rect> parts = Layout.vertical()
                    .constraints(Constraint.percentage(40), Constraint.fill())
                    .split(rows.get(2));
            renderProgress(frame, parts.get(0), progress);
            if (picker != null) {
                picker.render(
                        frame,
                        parts.get(1),
                        " "
                                + words.t(
                                        "tui-runtimes-retry-title",
                                        Arg.text(
                                                "jar",
                                                shown.retry()
                                                        .map(RuntimesRetry::jar)
                                                        .orElse("")))
                                + " ");
            }
        } else if (gaugeHeight > 0 && progress != null) {
            frame.renderWidget(gauge(progress), rows.get(1));
            renderProgress(frame, rows.get(2), progress);
        }
        frame.renderWidget(Paragraph.from(Text.from(footer)), rows.get(3));
    }

    private List<Line> header(RuntimesView shown) {
        return switch (shown.state()) {
            case PLANNING ->
                List.of(Line.from(SPINNER[ticks % SPINNER.length] + " " + words.t("tui-runtimes-reading")));
            case PLAN_FAILED ->
                List.of(Line.styled(
                        words.t(
                                "tui-runtimes-cannot-plan",
                                Arg.text("error", words.text(shown.planError()).orElse(""))),
                        Palette.current().error()));
            case CHOOSE -> chooseHeader(shown);
            case RETRY -> {
                RuntimesRetry retry = shown.retry().orElse(null);
                yield List.of(
                        Line.styled(
                                retry == null
                                        ? ""
                                        : words.t(
                                                "tui-runtimes-retry-failed",
                                                Arg.text("jar", retry.folder() + "/" + retry.jar()),
                                                Arg.text(
                                                        "mirror", retry.mirror().name()),
                                                Arg.text("reason", words.text(retry.reason()))),
                                Palette.current().error()),
                        Line.from(words.t("tui-runtimes-retry-choose", Arg.text("key", words.keys("Esc")))));
            }
            case INSTALLING ->
                List.of(Line.from(
                        Span.styled(installingText(shown), Palette.current().heading())));
            case LOADING, DONE -> doneHeader(shown);
        };
    }

    private String installingText(RuntimesView shown) {
        RuntimesProgress progress = shown.progress().orElse(null);
        if (progress != null && progress.cancelled()) {
            return words.t("tui-runtimes-cancelling");
        }
        if ((progress == null || progress.jarCount() == 0) && removing(shown)) {
            return words.t(
                    "tui-runtimes-removing",
                    Arg.text("files", removalTotal(shown.removal())),
                    Arg.text("dir", shown.runtimesDir()));
        }
        return words.t(
                "tui-runtimes-downloading",
                Arg.text("jars", words.counted("common-count-jars", progress == null ? 0 : progress.jarCount())),
                Arg.text("dir", shown.runtimesDir()));
    }

    /** Whether an unused file is checked, to be removed. */
    private static boolean removing(RuntimesView shown) {
        return shown.rows().stream().anyMatch(row -> row.kind() == RuntimesRowKind.UNUSED && row.checked());
    }

    private static boolean hasUnused(RuntimesView shown) {
        return shown.rows().stream().anyMatch(row -> row.kind() == RuntimesRowKind.UNUSED);
    }

    private static boolean hasPresent(RuntimesView shown) {
        return shown.rows().stream().anyMatch(row -> row.kind() == RuntimesRowKind.PRESENT);
    }

    private List<Line> chooseHeader(RuntimesView shown) {
        if (!shown.downloads()) {
            List<Line> nothing = new ArrayList<>();
            nothing.add(Line.from(words.t("tui-runtimes-nothing-to-download")));
            if (hasUnused(shown)) {
                nothing.add(Line.from(Span.styled(
                        words.t("tui-runtimes-to-remove", Arg.text("files", removalTotal(shown.removal()))),
                        Palette.current().heading())));
            }
            return nothing;
        }
        List<Line> header = new ArrayList<>();
        header.add(Line.from(words.t("tui-runtimes-source", Arg.text("source", words.text(shown.source())))));
        for (Message problem : shown.mirrorProblems()) {
            header.add(Line.styled(
                    words.t("tui-runtimes-mirror-left-out", Arg.text("problem", words.text(problem))),
                    Palette.current().warning()));
        }
        if (!shown.refreshed().isEmpty()) {
            header.add(Line.from(
                    words.t("tui-runtimes-refreshed", Arg.text("runtimes", String.join(", ", shown.refreshed())))));
        }
        header.add(Line.from(Span.styled(
                hasUnused(shown)
                        ? words.t(
                                "tui-runtimes-checked-and-to-remove",
                                Arg.text("checked", checkedTotal(shown.checked())),
                                Arg.text("files", removalTotal(shown.removal())))
                        : checkedTotal(shown.checked()),
                Palette.current().heading())));
        return header;
    }

    private List<Line> doneHeader(RuntimesView shown) {
        List<Line> header = new ArrayList<>();
        header.add(Line.from(Span.styled(
                words.t("tui-runtimes-done", Arg.text("dir", shown.runtimesDir())),
                Palette.current().heading())));
        for (InstallRuntimeResult result :
                shown.outcome().map(InstallOutcome::runtimes).orElse(List.of())) {
            header.add(
                    switch (result.result()) {
                        case INSTALLED, CANCELLED ->
                            Line.from(words.t(
                                    "common-install-runtime",
                                    Arg.text("folder", result.folder()),
                                    Arg.key("result", "common-install-result-" + Structures.name(result.result()))));
                        case FAILED ->
                            Line.from(Span.styled(
                                    words.t(
                                            "common-install-runtime-failed",
                                            Arg.text("folder", result.folder()),
                                            Arg.text(
                                                    "reason",
                                                    words.text(result.message()).orElse(""))),
                                    Palette.current().error()));
                    });
            result.details()
                    .forEach(detail -> header.add(Line.from(Span.styled(
                            "  " + words.text(detail), Palette.current().error()))));
        }
        InstallRemoved removed =
                shown.outcome().flatMap(InstallOutcome::removed).orElse(null);
        if (removed != null) {
            if (!removed.removed().isEmpty()) {
                header.add(Line.from(words.t(
                        "tui-runtimes-removed",
                        Arg.number("files", removed.files()),
                        Arg.size("size", removed.bytes()),
                        Arg.text("dir", shown.runtimesDir()))));
            }
            removed.failures()
                    .forEach(failure -> header.add(Line.from(
                            Span.styled(words.text(failure), Palette.current().error()))));
        }
        if (shown.state() == RuntimesWindowState.LOADING) {
            header.add(Line.from(SPINNER[ticks % SPINNER.length] + " " + words.t("tui-runtimes-loading")));
        } else {
            shown.loadLines().forEach(line -> header.add(loadLine(line)));
            if (shown.reopen()) {
                header.add(Line.from(words.t("tui-runtimes-reopen", Arg.text("key", words.keys("o")))));
            }
        }
        return header;
    }

    private List<Line> footer(RuntimesView shown, int width) {
        return switch (shown.state()) {
            case PLANNING, PLAN_FAILED -> KeyLegend.lines(words, close(), width);
            case CHOOSE -> {
                if (picker != null) {
                    yield KeyLegend.lines(
                            words,
                            picker.typing()
                                    ? picker.keys()
                                    : KeyLegend.joined(picker.keys(), KeyLegend.entry(words, "Esc", "tui-key-back")),
                            width);
                }
                List<Line> footer = new ArrayList<>();
                if (!hintHidden) {
                    shown.hint()
                            .ifPresent(hint -> footer.add(Line.from(Span.styled(
                                    " " + words.text(hint) + helpOn(hint),
                                    Palette.current().warning()))));
                }
                footer.addAll(KeyLegend.lines(words, chooseKeys(shown), width));
                yield footer;
            }
            case INSTALLING -> KeyLegend.lines(words, KeyLegend.entry(words, "Esc", "tui-key-cancel"), width);
            case RETRY ->
                picker == null
                        ? List.of()
                        : KeyLegend.lines(
                                words,
                                picker.typing()
                                        ? picker.keys()
                                        : KeyLegend.joined(
                                                picker.keys(), KeyLegend.entry(words, "Esc", "tui-key-stop")),
                                width);
            case LOADING, DONE -> KeyLegend.lines(words, KeyLegend.entry(words, "⏎/Esc", "tui-key-close"), width);
        };
    }

    /** The keys of the list: what Enter does depends on whether there is a download and files to remove. */
    private String chooseKeys(RuntimesView shown) {
        boolean download = shown.downloads();
        boolean unused = hasUnused(shown);
        if (!unused && !download) {
            return hasPresent(shown)
                    ? KeyLegend.joined(
                            KeyLegend.entry(words, "↑↓", "tui-key-move"),
                            KeyLegend.entry(words, "[/]", "tui-key-details"),
                            close())
                    : close();
        }
        List<String> entries = new ArrayList<>(List.of(
                KeyLegend.entry(words, "␣", "tui-key-check"),
                KeyLegend.entry(words, "a", "tui-key-all"),
                KeyLegend.entry(words, "n", "tui-key-none"),
                KeyLegend.entry(words, "↑↓", "tui-key-move"),
                KeyLegend.entry(words, "[/]", "tui-key-details")));
        if (download) {
            entries.add(KeyLegend.entry(words, "m", "tui-key-mirror"));
        }
        entries.add(KeyLegend.entry(
                words, "⏎", !unused ? "tui-key-download" : download ? "tui-key-download-remove" : "tui-key-remove"));
        entries.add(close());
        return KeyLegend.joined(entries.toArray(String[]::new));
    }

    private String close() {
        return KeyLegend.entry(words, "Esc", "tui-key-close");
    }

    /** The files and bytes of the checked unused files, such as {@code 2 files, 5 B}. */
    private String removalTotal(RuntimesTotal total) {
        return words.counted("common-count-files", total.files()) + ", " + words.size(total.bytes());
    }

    /** The jars and bytes of the checked runtimes. */
    private String checkedTotal(RuntimesTotal total) {
        return words.t(
                "tui-runtimes-checked",
                Arg.text("runtimes", words.counted("common-count-runtimes", total.runtimes())),
                Arg.text("jars", words.counted("common-count-jars", total.files())),
                Arg.size("size", total.bytes()));
    }

    /** The keys that help on after {@code hint}, which the client words without them. */
    private String helpOn(Message hint) {
        Arg esc = Arg.text("esc", words.keys("Esc"));
        Arg space = Arg.text("space", words.keys("Space"));
        return switch (hint.key()) {
            case "client-runtimes-nothing-to-download" -> words.t("tui-runtimes-help-close", esc);
            case "client-runtimes-nothing-checked" -> words.t("tui-runtimes-help-check-runtime", esc, space);
            case "client-runtimes-nothing-checked-to-remove" -> words.t("tui-runtimes-help-check-row", esc, space);
            case "client-runtimes-nothing-to-download-or-remove" ->
                words.t("tui-runtimes-help-check-row-more", esc, space);
            default -> "";
        };
    }

    private Line loadLine(RuntimesLine line) {
        String text = words.text(line.text());
        return switch (line.tone()) {
            case PLAIN -> Line.from(text);
            case SUCCESS -> Line.styled(text, Palette.current().success());
            case WARNING -> Line.styled(text, Palette.current().warning());
            case ERROR -> Line.styled(text, Palette.current().error());
        };
    }

    /** A row for each runtime: the offered ones first, then the present ones, then the unused files. */
    private List<String> rowTexts(RuntimesView shown) {
        List<String> texts = new ArrayList<>();
        for (RuntimesRow row : shown.rows()) {
            String check = row.checked() ? "[x] " : "[ ] ";
            texts.add(
                    switch (row.kind()) {
                        case OFFERED ->
                            check + row.name() + " · " + indexesOf(row.indexMajors()) + " · "
                                    + words.counted("common-count-jars", row.jars()) + ", " + words.size(row.size());
                        case PRESENT ->
                            check + row.name() + " · " + indexesOf(row.indexMajors()) + " · "
                                    + words.text(row.state()).orElse("");
                        case UNUSED ->
                            check + row.name() + " · "
                                    + (row.unused().map(UnusedFile::kind).orElse(UnusedKind.JAR) == UnusedKind.FOLDER
                                            ? words.counted("common-count-files", row.jars()) + ", "
                                            : "")
                                    + words.size(row.size());
                    });
        }
        return texts;
    }

    private void renderChoose(Frame frame, Rect area, RuntimesView shown) {
        Block listBlock = Panels.panel(
                " " + words.t(hasUnused(shown) ? "tui-runtimes-list-and-unused" : "common-place-runtimes") + " ", true);
        List<String> texts = rowTexts(shown);
        int listWidth = texts.stream().mapToInt(CharWidth::of).max().orElse(0) + 2;
        List<Rect> parts = area.width() >= WIDE
                ? Layout.horizontal()
                        .constraints(Constraint.length(Math.min(listWidth, area.width() / 2)), Constraint.fill())
                        .split(area)
                : Layout.vertical()
                        .constraints(
                                Constraint.length(Math.min(shown.rows().size() + 2, area.height() / 2)),
                                Constraint.fill())
                        .split(area);
        List<Line> lines = new ArrayList<>();
        for (int i = 0; i < texts.size(); i++) {
            // A present runtime's row is greyed out: it can't be chosen. The cursor's colours come
            // last, so that a theme whose selection has colours of its own keeps them readable.
            Style style = shown.rows().get(i).kind() == RuntimesRowKind.PRESENT
                    ? Palette.current().muted()
                    : Style.EMPTY;
            lines.add(Line.from(Span.styled(texts.get(i), i == cursor ? style.patch(Panels.highlight(true)) : style)));
        }
        Rect listInner = listBlock.inner(parts.get(0));
        int listTop = Math.max(cursor - Math.max(listInner.height() - 1, 0), 0);
        frame.renderWidget(
                Paragraph.builder()
                        .text(Text.from(lines.subList(Math.min(listTop, lines.size()), lines.size())))
                        .block(listBlock)
                        .build(),
                parts.get(0));
        if (shown.rows().isEmpty()) {
            return;
        }
        RuntimesRow current = shown.rows().get(cursor);
        Block detailsBlock;
        List<Line> details;
        if (current.kind() == RuntimesRowKind.UNUSED && current.unused().isPresent()) {
            UnusedFile unused = current.unused().get();
            detailsBlock = Panels.panel(" " + unused.label() + " ", false);
            details = unusedDetails(unused);
        } else {
            detailsBlock = Panels.panel(
                    " " + current.name() + " · runtimes/" + current.folder() + " ", false); // not words: a path
            details = current.kind() == RuntimesRowKind.OFFERED ? details(current) : presentDetails(current);
        }
        List<Line> wrapped =
                Panels.wrap(details, Math.max(detailsBlock.inner(parts.get(1)).width(), 1));
        int maxScroll =
                Math.max(wrapped.size() - detailsBlock.inner(parts.get(1)).height(), 0);
        detailsScroll = Math.min(detailsScroll, maxScroll);
        frame.renderWidget(
                Paragraph.builder()
                        .text(Text.from(wrapped))
                        .block(detailsBlock)
                        .scroll(detailsScroll)
                        .build(),
                parts.get(1));
    }

    /** The details of an unused row: its path, size and why it is unused, and a folder's files. */
    private List<Line> unusedDetails(UnusedFile each) {
        List<Line> lines = new ArrayList<>();
        lines.add(Line.from(each.path()));
        lines.add(Line.from(words.counted("common-count-files", each.files()) + ", " + words.size(each.size())));
        lines.add(Line.from(words.text(each.reason()) + "."));
        if (!each.proposed()) {
            lines.add(Line.styled(
                    words.t("tui-runtimes-unused-newer"), Palette.current().warning()));
        }
        if (each.kind() == UnusedKind.FOLDER) {
            lines.add(Line.empty());
            lines.add(Line.from(Span.styled(
                    words.t("tui-runtimes-unused-files"), Palette.current().heading())));
            each.names().forEach(name -> lines.add(Line.from("  " + name)));
        }
        return lines;
    }

    /** What an offered runtime downloads from where, what it keeps, and what comes from leia.jar. */
    private List<Line> details(RuntimesRow runtime) {
        List<Line> lines = new ArrayList<>();
        List<RuntimeJar> copies = runtime.downloads().stream()
                .filter(jar -> jar.localFile().isPresent())
                .toList();
        // First, so that they are in sight: these jars cost no download (ADR 0125).
        if (!copies.isEmpty()) {
            lines.add(Line.from(Span.styled(
                    words.t("tui-runtimes-copied-heading"), Palette.current().heading())));
            for (RuntimeJar jar : copies) {
                lines.add(Line.from("• "
                        + words.t(
                                "tui-runtimes-jar-from",
                                Arg.text("jar", jar.name()),
                                Arg.size("size", jar.size()),
                                Arg.text("cache", jar.localCache().orElse("")))));
                lines.add(Line.styled(
                        jar.localFile().orElse(""), Palette.current().muted()));
            }
            lines.add(Line.empty());
        }
        lines.add(Line.from(Span.styled(
                words.t("tui-runtimes-download-heading", Arg.text("folder", runtime.folder())),
                Palette.current().heading())));
        for (RuntimeJar jar : runtime.downloads()) {
            if (jar.localFile().isPresent()) {
                continue;
            }
            // Unindented: a URL or a SHA-256 wraps on a narrow screen, and loses its indent then.
            lines.add(Line.from("• " + jar.name() + ", " + words.size(jar.size())));
            lines.add(Line.from(jar.url()));
            lines.add(Line.from(
                    Span.styled("SHA-256 " + jar.sha256(), Palette.current().muted()))); // not words: the hash's name
        }
        if (!runtime.kept().isEmpty()) {
            lines.add(Line.empty());
            lines.add(Line.from(Span.styled(
                    words.t("tui-runtimes-kept-heading"), Palette.current().heading())));
            runtime.kept().forEach(jar -> lines.add(Line.from("  " + jar)));
        }
        ownJars(runtime, lines);
        return lines;
    }

    /**
     * What a present runtime's folder holds: its state, each Lucene jar with where it comes from, and
     * what comes from leia.jar.
     */
    private List<Line> presentDetails(RuntimesRow runtime) {
        String folder = runtime.folder();
        RuntimeFolder state = runtime.runtime().orElse(null);
        List<Line> lines = new ArrayList<>();
        if (state != null && state.state() == RuntimeState.LOADED) {
            lines.add(Line.from(words.t(
                    "tui-runtimes-present-loaded",
                    Arg.text(
                            "version",
                            state.luceneVersion()
                                    .map(v -> " " + words.t("tui-runtimes-present-lucene", Arg.text("version", v)))
                                    .orElse("")),
                    Arg.text(
                            "from",
                            state.path()
                                    .map(path -> " " + words.t("tui-runtimes-present-from", Arg.text("path", path)))
                                    .orElse("")),
                    Arg.text("folder", folder))));
        } else if (state != null && state.state() == RuntimeState.REFUSED) {
            lines.add(Line.styled(
                    words.t(
                            "tui-runtimes-present-refused",
                            Arg.text("problem", state.problem().orElse(""))),
                    Palette.current().error()));
        } else {
            lines.add(Line.from(words.t("tui-runtimes-present-restart")));
        }
        lines.add(Line.empty());
        lines.add(Line.from(Span.styled(
                words.t("tui-runtimes-present-jars", Arg.text("folder", folder)),
                Palette.current().heading())));
        for (RuntimeJar jar : runtime.listed()) {
            // Unindented, as in the details of an offered runtime.
            lines.add(Line.from("• " + jar.name() + ", " + words.size(jar.size())));
            if (jar.mismatched()) {
                lines.add(Line.styled(
                        words.t("tui-runtimes-present-mismatched"),
                        Palette.current().warning()));
            }
            lines.add(Line.from(jar.url()));
            lines.add(Line.from(
                    Span.styled("SHA-256 " + jar.sha256(), Palette.current().muted()))); // not words: the hash's name
        }
        ownJars(runtime, lines);
        return lines;
    }

    /** Adds what of {@code runtime} comes from leia.jar to {@code lines}. */
    private void ownJars(RuntimesRow runtime, List<Line> lines) {
        lines.add(Line.empty());
        lines.add(Line.from(Span.styled(
                words.t("tui-runtimes-own-jars-heading"), Palette.current().heading())));
        runtime.ownJars().forEach(jar -> lines.add(Line.from("  " + jar)));
    }

    /** Such as {@code indexes of 8}, {@code indexes of 6 and 7}. */
    private String indexesOf(List<Integer> majors) {
        List<String> names = majors.stream().map(String::valueOf).toList();
        String text = names.isEmpty()
                ? ""
                : names.size() == 1
                        ? names.getFirst()
                        : words.t(
                                "tui-runtimes-and",
                                Arg.text("first", String.join(", ", names.subList(0, names.size() - 1))),
                                Arg.text("last", names.getLast()));
        return words.t("tui-runtimes-indexes-of", Arg.text("majors", text));
    }

    private LineGauge gauge(RuntimesProgress progress) {
        long total = progress.total();
        long done = progress.done();
        double ratio = total == 0 ? 1 : Math.min((double) done / total, 1);
        return LineGauge.builder()
                .ratio(ratio)
                .label(words.t("common-bytes-of", Arg.size("done", done), Arg.size("total", total)) + " ")
                .lineSet(LineGauge.THICK)
                .filledStyle(Palette.current().success())
                .build();
    }

    private void renderProgress(Frame frame, Rect area, RuntimesProgress progress) {
        Block block = Panels.panel(" " + words.t("common-place-jars") + " ", true);
        Rect inner = block.inner(area);
        List<Line> lines = Panels.wrap(lines(progress, SPINNER[ticks % SPINNER.length]), Math.max(inner.width(), 1));
        // The active jar stays in sight.
        int active = activeLine(progress);
        int top = Math.clamp((long) active - inner.height() / 2, 0, Math.max(lines.size() - inner.height(), 0));
        frame.renderWidget(
                Paragraph.builder()
                        .text(Text.from(lines))
                        .block(block)
                        .scroll(top)
                        .build(),
                area);
    }

    /** The line of the active jar in {@link #lines}, or 0. */
    private static int activeLine(RuntimesProgress progress) {
        int line = 0;
        for (InstallRuntimeProgress runtime : progress.runtimes()) {
            line++;
            if (runtime.failure().isPresent()) {
                line++;
            }
            for (InstallJarProgress jar : runtime.jars()) {
                if (jar.state() == InstallJarState.ACTIVE) {
                    return line;
                }
                line += 1 + jar.failures().size();
            }
        }
        return 0;
    }

    /** A line per runtime, its failure if any, and a line per Lucene jar of it. */
    private List<Line> lines(RuntimesProgress progress, String spinner) {
        List<Line> lines = new ArrayList<>();
        for (InstallRuntimeProgress runtime : progress.runtimes()) {
            lines.add(Line.from(Span.styled(
                    name(runtime.folder()) + " · runtimes/" + runtime.folder(), // not words: a path
                    Palette.current().heading())));
            runtime.failure()
                    .ifPresent(failure -> lines.add(Line.from(Span.styled(
                            "  ✗ " + words.text(failure), Palette.current().error()))));
            for (InstallJarProgress jar : runtime.jars()) {
                lines.add(line(jar, spinner));
                jar.failures()
                        .forEach(failed -> lines.add(Line.styled(
                                "      ✗ " + words.text(failed),
                                Palette.current().error())));
            }
        }
        return lines;
    }

    /** The name of the runtime in {@code folder}, such as {@code Lucene 9}. */
    private static String name(String folder) {
        return RuntimeCatalog.KNOWN.stream()
                .filter(known -> known.folder().equals(folder))
                .map(RuntimeCatalog.Known::name)
                .findFirst()
                .orElse(folder);
    }

    private Line line(InstallJarProgress jar, String spinner) {
        String size = words.size(jar.size());
        Optional<String> source = jar.source();
        return switch (jar.state()) {
            case WAITING ->
                Line.from(Span.styled(
                        "  · " + jar.name() + ", " + size, Palette.current().muted()));
            case ACTIVE ->
                Line.from(
                        Span.styled("  " + spinner + " ", Palette.current().accent()),
                        Span.raw(jar.name() + ", " + words.size(jar.bytes()) + " / " + size));
            case DOWNLOADED ->
                Line.from(
                        Span.styled("  ✓ ", Palette.current().success()),
                        Span.raw(jar.name() + ", "
                                + words.t(
                                        source.isPresent()
                                                ? "tui-runtimes-jar-downloaded-from"
                                                : "tui-runtimes-jar-downloaded",
                                        Arg.text("size", size),
                                        Arg.text("source", source.orElse("")))));
            case COPIED ->
                Line.from(
                        Span.styled("  ✓ ", Palette.current().success()),
                        Span.raw(jar.name() + ", "
                                + words.t(
                                        "tui-runtimes-jar-copied",
                                        Arg.text("size", size),
                                        Arg.text("source", source.orElse("")))));
            case KEPT ->
                Line.from(Span.raw(
                        "  = " + jar.name() + ", " + words.t("tui-runtimes-jar-kept", Arg.text("size", size))));
            case FAILED ->
                Line.from(Span.styled(
                        "  ✗ " + jar.name() + ", " + size, Palette.current().error()));
            case CANCELLED ->
                Line.from(Span.styled(
                        "  – " + jar.name() + ", "
                                + words.t(
                                        "tui-runtimes-jar-cancelled",
                                        Arg.text("done", words.size(jar.bytes())),
                                        Arg.text("size", size)),
                        Palette.current().muted()));
        };
    }
}
