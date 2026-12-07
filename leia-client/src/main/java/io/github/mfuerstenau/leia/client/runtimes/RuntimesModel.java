package io.github.mfuerstenau.leia.client.runtimes;

import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.jars.LoadRuntimesResult;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeFolder;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeState;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The model of the window that downloads runtimes inside leia (ADR 0080, ADR 0081, ADR 0133, ADR
 * 0136): the runtimes that need a download, none checked at first; those that are there already,
 * only shown; and the unused files of {@code runtimes/}, those a newer leia doesn't need checked. It
 * starts the install of what is checked as an {@link InstallJob}, answers the install's question
 * after a failed download (ADR 0124) and keeps what came of it. Its session, {@link RuntimesSession},
 * polls the job's snapshots and hands out the state as a view (ADR 0148); the cursor is the
 * frontend's, and the operations take a row.
 *
 * <p>Not thread-safe: the session keeps it on the client's thread; the job runs on a thread of its own.
 */
public final class RuntimesModel {

    /**
     * What Enter says when nothing is checked and nothing needs a download; a frontend adds the keys
     * that help on, which it tells by the key.
     */
    public static final Message NOTHING_TO_DOWNLOAD = Messages.of("client-runtimes-nothing-to-download");

    /** What Enter says when no runtime to download is checked, and there are no unused files. */
    public static final Message NOTHING_CHECKED = Messages.of("client-runtimes-nothing-checked");

    /** What Enter says when nothing is checked, and there are unused files. */
    public static final Message NOTHING_CHECKED_TO_REMOVE = Messages.of("client-runtimes-nothing-checked-to-remove");

    /** What Enter says when nothing needs a download, and no unused file is checked. */
    public static final Message NOTHING_TO_DOWNLOAD_NOTHING_CHECKED =
            Messages.of("client-runtimes-nothing-to-download-or-remove");

    /** The reason of a mirror the jar failed from, when its own is no longer known. */
    private static final Message FAILED = Messages.of("client-install-reason", Arg.text("reason", "failed"));

    /** Where the window is. */
    public enum Phase {
        PLANNING,
        PLAN_FAILED,
        CHOOSE,
        INSTALLING,
        /** A download failed; the install waits for the mirror to retry from (ADR 0124). */
        RETRY,
        LOADING,
        DONE
    }

    /** A row of the list: a runtime offered for download, one that is there, or an unused file. */
    public sealed interface Row {

        record Offered(RuntimeInstall.RuntimePlan runtime, boolean checked) implements Row {}

        /** @param state how the row names its state, such as {@code loaded} or {@code loads on restart} */
        record Present(RuntimeInstall.RuntimePlan runtime, Message state) implements Row {}

        record Unused(RuntimeInstall.Unused unused, boolean checked) implements Row {}
    }

    /** A line of what the backend made of the new runtimes. */
    public record LoadLine(Kind kind, Message text) {

        public enum Kind {
            PLAIN,
            SUCCESS,
            WARNING,
            ERROR
        }
    }

    /**
     * A failed download that waits for the mirror to retry from (ADR 0124): the mirrors, and why
     * the jar failed from each it was tried from.
     */
    public record Retry(MirrorChooser.Failure failure, List<Mirror> mirrors, Map<URI, Message> reasons) {}

    /** How many, and how large. */
    public record Total(int runtimes, int files, long bytes) {}

    private final Set<RuntimeCatalog.Known> checked = new LinkedHashSet<>();
    private final Map<String, RuntimeFolder> states = new LinkedHashMap<>();
    private Phase phase = Phase.PLANNING;
    private @Nullable RuntimeInstall install;
    private RuntimeInstall.@Nullable Plan plan;
    private List<RuntimeInstall.RuntimePlan> offered = List.of();
    private List<RuntimeInstall.RuntimePlan> present = List.of();
    private List<RuntimeInstall.Unused> unused = List.of();
    private final Set<Path> removing = new LinkedHashSet<>();
    private List<Message> mirrorProblems = List.of();
    private @Nullable Message planError;
    private @Nullable Message hint;
    private boolean reopen;
    private @Nullable InstallJob job;
    private RuntimeInstall.@Nullable Outcome outcome;
    private List<LoadLine> loadLines = List.of();
    private @Nullable Retry retry;
    private final Map<URI, Message> jarFailures = new LinkedHashMap<>();

    /** A window that waits for its plan, with the runtimes' states as {@code getRuntimes} has them. */
    public RuntimesModel(List<RuntimeFolder> runtimes) {
        states(runtimes);
    }

    /** The runtimes' states as {@code getRuntimes} has them now. */
    public void states(List<RuntimeFolder> runtimes) {
        states.clear();
        runtimes.forEach(runtime -> states.put(runtime.folder(), runtime));
    }

    /** The runtimes' states: as {@code getRuntimes} had them, then as the load left them. */
    public List<RuntimeFolder> runtimes() {
        return List.copyOf(states.values());
    }

    /** The runtimes to plan for the window: those to download, and those only to show. */
    public record Split(List<RuntimeCatalog.Known> toDownload, List<RuntimeCatalog.Known> there) {}

    /**
     * The runtimes the window plans (ADR 0080, ADR 0081): the missing and incomplete ones to
     * download, which are never loaded, so that no jar that is open gets written; and the loaded,
     * refused and restart ones, planned only to be shown, apart from the install's plan.
     */
    public static Split split(List<RuntimeFolder> runtimes) {
        List<RuntimeCatalog.Known> toDownload = new ArrayList<>();
        List<RuntimeCatalog.Known> there = new ArrayList<>();
        for (RuntimeCatalog.Known known : RuntimeCatalog.KNOWN) {
            runtimes.stream()
                    .filter(runtime -> runtime.folder().equals(known.folder()))
                    .findFirst()
                    .ifPresent(runtime -> {
                        switch (runtime.state()) {
                            case MISSING, INCOMPLETE -> toDownload.add(known);
                            case LOADED, RESTART, REFUSED -> there.add(known);
                        }
                    });
        }
        return new Split(List.copyOf(toDownload), List.copyOf(there));
    }

    /**
     * What {@code install} found: the window lets the user choose now. {@code present} are the plans
     * of the runtimes that are there already, only shown; {@code unused} the files no runtime lists,
     * proposed for removal but for a newer leia's (ADR 0133); {@code mirrorProblems} the mirrors that
     * were left out, and why.
     */
    public void planned(
            RuntimeInstall install,
            RuntimeInstall.Plan plan,
            List<RuntimeInstall.RuntimePlan> present,
            List<RuntimeInstall.Unused> unused,
            List<Message> mirrorProblems) {
        this.unused = List.copyOf(unused);
        removing.clear();
        this.unused.stream().filter(RuntimeInstall.Unused::proposed).forEach(each -> removing.add(each.path()));
        this.mirrorProblems = List.copyOf(mirrorProblems);
        this.install = install;
        this.plan = plan;
        this.offered = plan.needingDownload();
        this.present = List.copyOf(present);
        phase = Phase.CHOOSE;
    }

    /** Why the runtimes couldn't be planned. */
    public void planFailed(Message message) {
        planError = message;
        phase = Phase.PLAN_FAILED;
    }

    public Phase phase() {
        return phase;
    }

    public @Nullable Message planError() {
        return planError;
    }

    /** The install, with the mirror chosen first; null before the plan. */
    public @Nullable RuntimeInstall install() {
        return install;
    }

    /** Whether there is anything to download: a plan with runtimes in it. */
    public boolean downloads() {
        return plan != null && !plan.runtimes().isEmpty();
    }

    public List<RuntimeInstall.RuntimePlan> offered() {
        return offered;
    }

    public List<RuntimeInstall.RuntimePlan> present() {
        return present;
    }

    public List<RuntimeInstall.Unused> unused() {
        return unused;
    }

    public List<Message> mirrorProblems() {
        return mirrorProblems;
    }

    /** The planned runtimes that need no download, which every install refreshes. */
    public List<RuntimeInstall.RuntimePlan> refreshed() {
        return plan == null
                ? List.of()
                : plan.runtimes().stream()
                        .filter(runtime -> !runtime.needsDownload())
                        .toList();
    }

    /** The rows of the list: the offered runtimes, the present ones, then the unused files. */
    public List<Row> rows() {
        List<Row> rows = new ArrayList<>();
        offered.forEach(runtime -> rows.add(new Row.Offered(runtime, checked.contains(runtime.known()))));
        present.forEach(runtime ->
                rows.add(new Row.Present(runtime, presentState(runtime.known().folder()))));
        unused.forEach(each -> rows.add(new Row.Unused(each, removing.contains(each.path()))));
        return rows;
    }

    /** How many rows the list has. */
    public int rowCount() {
        return offered.size() + present.size() + unused.size();
    }

    /** What an operation said last, such as that nothing is checked; null once the next one came. */
    public @Nullable Message hint() {
        return hint;
    }

    /** An operation moved on: the hint is gone. */
    public void clearHint() {
        hint = null;
    }

    /** Whether {@code row} is in the section of the unused files. */
    public boolean inUnused(int row) {
        return row >= offered.size() + present.size() && row < rowCount();
    }

    /**
     * Checks or unchecks {@code row}; a present runtime has nothing to download, which the {@link #hint}
     * says. A row out of the list does nothing.
     */
    public void toggle(int row) {
        if (row < 0 || row >= rowCount()) {
            return;
        }
        if (row < offered.size()) {
            RuntimeCatalog.Known known = offered.get(row).known();
            if (!checked.remove(known)) {
                checked.add(known);
            }
            return;
        }
        if (inUnused(row)) {
            Path path = unused.get(row - offered.size() - present.size()).path();
            if (!removing.remove(path)) {
                removing.add(path);
            }
            return;
        }
        String folder = present.get(row - offered.size()).known().folder();
        hint = Messages.of("client-runtimes-present", Arg.text("folder", folder), Arg.text("state", stateCode(folder)));
    }

    /** Checks, or unchecks, every row of the section of {@code row}: the unused files, or the runtimes to download. */
    public void checkSection(int row, boolean check) {
        if (inUnused(row)) {
            if (check) {
                unused.forEach(each -> removing.add(each.path()));
            } else {
                removing.clear();
            }
        } else if (check) {
            offered.forEach(runtime -> checked.add(runtime.known()));
        } else {
            checked.clear();
        }
    }

    /** How a present runtime's hint names its state: a code of {@code client-runtimes-state}. */
    private String stateCode(String folder) {
        RuntimeFolder state = states.get(folder);
        if (state == null) {
            return "complete";
        }
        return switch (state.state()) {
            case LOADED -> "loaded";
            case REFUSED -> "refused";
            default -> "complete";
        };
    }

    /** How a present runtime's row names its state: as its hint does, or that it loads on a restart. */
    private Message presentState(String folder) {
        RuntimeFolder state = states.get(folder);
        String code = state != null && state.state() == RuntimeState.RESTART ? "restart" : stateCode(folder);
        return Messages.of("client-runtimes-state", Arg.text("state", code));
    }

    /** What {@code getRuntimes} said of the runtime in {@code folder}; null if it said nothing. */
    public @Nullable RuntimeFolder state(String folder) {
        return states.get(folder);
    }

    /** The unused files that are checked, in the list's order. */
    public List<RuntimeInstall.Unused> removable() {
        return unused.stream().filter(each -> removing.contains(each.path())).toList();
    }

    /** The checked runtimes, with their jars and bytes to download. */
    public Total checkedTotal() {
        List<RuntimeInstall.RuntimePlan> runtimes = offered.stream()
                .filter(runtime -> checked.contains(runtime.known()))
                .toList();
        return new Total(
                runtimes.size(),
                runtimes.stream()
                        .mapToInt(runtime -> runtime.downloads().size())
                        .sum(),
                runtimes.stream()
                        .mapToLong(RuntimeInstall.RuntimePlan::downloadSize)
                        .sum());
    }

    /** The files and bytes of the checked unused files. */
    public Total removalTotal() {
        List<RuntimeInstall.Unused> chosen = removable();
        return new Total(
                0,
                chosen.stream().mapToInt(RuntimeInstall.Unused::files).sum(),
                chosen.stream().mapToLong(RuntimeInstall.Unused::size).sum());
    }

    /** The mirror the downloads begin with. */
    public Optional<Mirror> mirror() {
        return install == null
                ? Optional.empty()
                : Optional.of(install.mirrors().getFirst());
    }

    /** The mirror the downloads begin with from now on (ADR 0124). */
    public void useMirror(Mirror mirror) {
        install = Objects.requireNonNull(install).withFirst(mirror);
    }

    /**
     * Enter: the install of the checked runtimes, and of those that need no download, and then the
     * removal of the checked unused files; not started yet. Empty, with a {@link #hint}, if there is
     * nothing to do.
     */
    public Optional<InstallJob> start() {
        if (phase != Phase.CHOOSE) {
            return Optional.empty();
        }
        if (checked.isEmpty() && refreshed().isEmpty() && removing.isEmpty()) {
            if (unused.isEmpty()) {
                hint = offered.isEmpty() ? NOTHING_TO_DOWNLOAD : NOTHING_CHECKED;
            } else {
                hint = offered.isEmpty() ? NOTHING_TO_DOWNLOAD_NOTHING_CHECKED : NOTHING_CHECKED_TO_REMOVE;
            }
            return Optional.empty();
        }
        InstallJob started = InstallJob.of(
                Objects.requireNonNull(install), Objects.requireNonNull(plan), Set.copyOf(checked), removable());
        job = started;
        phase = Phase.INSTALLING;
        return Optional.of(started);
    }

    /** The install, once it started; null before. */
    public @Nullable InstallJob job() {
        return job;
    }

    /**
     * Esc while the install runs: it is cancelled, and ends by itself. A question it waits for is
     * answered with a stop.
     */
    public void cancel() {
        if (installing() && job != null) {
            job.cancel();
            phase = Phase.INSTALLING;
        }
    }

    /**
     * A poll of the install: one that waits for the mirror to retry from shows its question (ADR 0124).
     * Returns whether it asks now.
     */
    public boolean polled() {
        if (phase == Phase.INSTALLING && job != null) {
            InstallJob.Question question = job.snapshot().question();
            if (question != null) {
                asked(question);
                return true;
            }
        }
        return false;
    }

    /** The question of a failed download, while the install waits for it; null otherwise. */
    public @Nullable Retry retry() {
        return phase == Phase.RETRY ? retry : null;
    }

    private void asked(InstallJob.Question question) {
        MirrorChooser.Failure failed = question.failure();
        Retry before = retry;
        if (before == null
                || !before.failure().jar().equals(failed.jar())
                || !before.failure().folder().equals(failed.folder())) {
            jarFailures.clear();
        }
        jarFailures.put(failed.mirror().uri(), failed.reason());
        Map<URI, Message> reasons = new LinkedHashMap<>();
        question.tried().forEach(uri -> reasons.put(uri, jarFailures.getOrDefault(uri, FAILED)));
        retry = new Retry(failed, question.mirrors(), reasons);
        phase = Phase.RETRY;
    }

    /**
     * Answers the install's question: a mirror to retry from, and to go on with, or to stop. A
     * cancel may have answered it meanwhile.
     */
    public void answer(MirrorChooser.Choice choice) {
        if (phase != Phase.RETRY) {
            return;
        }
        phase = Phase.INSTALLING;
        try {
            Objects.requireNonNull(job).choose(choice);
        } catch (IllegalStateException _) {
            // The install doesn't wait any longer: it was cancelled.
        }
    }

    /**
     * The install has ended. Returns whether a runtime was installed, so that the backend loads the
     * new runtimes; the window waits for {@link #loaded} or {@link #loadFailed} then.
     */
    public boolean finished(RuntimeInstall.Outcome outcome) {
        if (phase != Phase.INSTALLING && phase != Phase.RETRY) {
            return false;
        }
        this.outcome = outcome;
        boolean installed =
                outcome.results().values().stream().anyMatch(RuntimeInstall.Result.Installed.class::isInstance);
        phase = installed ? Phase.LOADING : Phase.DONE;
        return installed;
    }

    /** What came of the install; null before it ended. */
    public RuntimeInstall.@Nullable Outcome outcome() {
        return outcome;
    }

    /** What the backend made of the new runtimes; only while the window waits for it. */
    public void loaded(LoadRuntimesResult result) {
        if (phase != Phase.LOADING) {
            return;
        }
        result.runtimes().forEach(runtime -> states.put(runtime.folder(), runtime));
        List<LoadLine> lines = new ArrayList<>();
        for (RuntimeFolder runtime : result.runtimes()) {
            boolean fresh = result.loaded().contains(runtime.folder());
            boolean taken = Objects.requireNonNull(outcome).results().keySet().stream()
                    .anyMatch(known -> known.folder().equals(runtime.folder()));
            if (fresh && runtime.state() == RuntimeState.LOADED) {
                Arg folder = Arg.text("folder", runtime.folder());
                lines.add(new LoadLine(
                        LoadLine.Kind.SUCCESS,
                        runtime.luceneVersion()
                                .map(v -> Messages.of("client-runtimes-loaded-version", folder, Arg.text("version", v)))
                                .orElseGet(() -> Messages.of("client-runtimes-loaded", folder))));
            } else if (runtime.state() == RuntimeState.RESTART) {
                lines.add(new LoadLine(
                        LoadLine.Kind.WARNING,
                        Messages.of("client-runtimes-restart", Arg.text("folder", runtime.folder()))));
            } else if (taken && runtime.state() == RuntimeState.REFUSED) {
                lines.add(new LoadLine(
                        LoadLine.Kind.ERROR,
                        Messages.of(
                                "client-runtimes-refused",
                                Arg.text("folder", runtime.folder()),
                                Arg.text("problem", runtime.problem().orElse("")))));
            } else if (taken && runtime.state() == RuntimeState.INCOMPLETE) {
                lines.add(new LoadLine(
                        LoadLine.Kind.ERROR,
                        Messages.of(
                                "client-runtimes-incomplete",
                                Arg.text("folder", runtime.folder()),
                                Arg.text("problem", runtime.problem().orElse("")))));
            }
        }
        reopen = !result.loaded().isEmpty();
        loadLines = List.copyOf(lines);
        phase = Phase.DONE;
    }

    /** Why the backend couldn't load the new runtimes: a {@code client-failure}. */
    public void loadFailed(Message failure) {
        if (phase != Phase.LOADING) {
            return;
        }
        loadLines =
                List.of(new LoadLine(LoadLine.Kind.ERROR, Messages.embedding("client-runtimes-load-failed", failure)));
        phase = Phase.DONE;
    }

    /** What the backend made of the new runtimes, once it said. */
    public List<LoadLine> loadLines() {
        return loadLines;
    }

    /** Whether a runtime was loaded anew, which the open index reads with once opened again. */
    public boolean reopen() {
        return reopen;
    }

    /** Whether the window shows something that moves: a spinner, or the download's progress. */
    public boolean animating() {
        return phase == Phase.PLANNING || phase == Phase.INSTALLING || phase == Phase.LOADING;
    }

    /** Whether a download runs, which closing the window would leave running. */
    public boolean installing() {
        return phase == Phase.INSTALLING || phase == Phase.RETRY;
    }
}
