package io.github.mfuerstenau.leia.client.runtimes;

import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimeJar;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesLine;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesLineTone;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesProgress;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesRetry;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesRetryMirror;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesRow;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesRowKind;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesTotal;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesView;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesWindowState;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/** The runtimes window's state as a {@link RuntimesView} (ADR 0148). */
final class RuntimesViews {

    private RuntimesViews() {}

    /**
     * The view of {@code model}.
     *
     * @param install the install, with its first mirror, before the plan names one
     */
    static RuntimesView of(RuntimesModel model, RuntimeInstall install, long session, long version) {
        RuntimeInstall planned = model.install();
        RuntimeInstall current = planned != null ? planned : install;
        InstallJob job = model.job();
        InstallJob.Snapshot snapshot = job != null ? job.snapshot() : null;
        RuntimeInstall.Outcome outcome = model.outcome();
        return new RuntimesView(
                session,
                version,
                state(model.phase()),
                Optional.ofNullable(model.planError()),
                current.runtimesDir().toString(),
                current.source(),
                InstallRecords.mirrors(current.mirrors()),
                model.mirrorProblems(),
                model.downloads(),
                model.refreshed().stream().map(plan -> plan.known().folder()).toList(),
                model.rows().stream().map(row -> row(model, current, row)).toList(),
                total(model.checkedTotal()),
                total(model.removalTotal()),
                Optional.ofNullable(model.hint()),
                snapshot != null
                        ? Optional.of(new RuntimesProgress(
                                snapshot.cancelled(),
                                snapshot.jarCount(),
                                snapshot.total(),
                                snapshot.done(),
                                snapshot.runtimes().stream()
                                        .map(InstallRecords::progress)
                                        .toList()))
                        : Optional.empty(),
                Optional.ofNullable(model.retry()).map(RuntimesViews::retry),
                outcome != null
                        ? Optional.of(InstallRecords.outcome(outcome, snapshot != null ? snapshot.removed() : null))
                        : Optional.empty(),
                model.loadLines().stream().map(RuntimesViews::line).toList(),
                model.reopen(),
                model.runtimes());
    }

    private static RuntimesWindowState state(RuntimesModel.Phase phase) {
        return switch (phase) {
            case PLANNING -> RuntimesWindowState.PLANNING;
            case PLAN_FAILED -> RuntimesWindowState.PLAN_FAILED;
            case CHOOSE -> RuntimesWindowState.CHOOSE;
            case INSTALLING -> RuntimesWindowState.INSTALLING;
            case RETRY -> RuntimesWindowState.RETRY;
            case LOADING -> RuntimesWindowState.LOADING;
            case DONE -> RuntimesWindowState.DONE;
        };
    }

    private static RuntimesTotal total(RuntimesModel.Total total) {
        return new RuntimesTotal(total.runtimes(), total.files(), total.bytes());
    }

    private static RuntimesRow row(RuntimesModel model, RuntimeInstall install, RuntimesModel.Row row) {
        return switch (row) {
            case RuntimesModel.Row.Offered(RuntimeInstall.RuntimePlan plan, boolean checked) ->
                new RuntimesRow(
                        RuntimesRowKind.OFFERED,
                        checked,
                        plan.known().folder(),
                        plan.known().name(),
                        plan.known().indexMajors(),
                        Optional.empty(),
                        plan.downloads().size() - plan.localCopies().size(),
                        plan.downloadSize(),
                        plan.downloads().stream()
                                .map(download -> download(install, download))
                                .toList(),
                        plan.kept().stream().map(RuntimeCatalog.ListedJar::name).toList(),
                        List.of(),
                        plan.ownJars(),
                        Optional.empty(),
                        Optional.empty());
            case RuntimesModel.Row.Present(RuntimeInstall.RuntimePlan plan, Message state) ->
                new RuntimesRow(
                        RuntimesRowKind.PRESENT,
                        true,
                        plan.known().folder(),
                        plan.known().name(),
                        plan.known().indexMajors(),
                        Optional.of(state),
                        0,
                        0,
                        List.of(),
                        List.of(),
                        listed(install, plan),
                        plan.ownJars(),
                        Optional.ofNullable(model.state(plan.known().folder())),
                        Optional.empty());
            case RuntimesModel.Row.Unused(RuntimeInstall.Unused unused, boolean checked) ->
                new RuntimesRow(
                        RuntimesRowKind.UNUSED,
                        checked,
                        unused.folder(),
                        unused.label(),
                        List.of(),
                        Optional.empty(),
                        unused.files(),
                        unused.size(),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(),
                        Optional.empty(),
                        Optional.of(InstallRecords.unused(unused)));
        };
    }

    /** A jar to fetch: from a local cache, or from the first mirror now, which may have changed since the plan. */
    private static RuntimeJar download(RuntimeInstall install, RuntimeInstall.Download download) {
        RuntimeCatalog.ListedJar jar = download.jar();
        LocalCaches.Local local = download.local();
        return new RuntimeJar(
                jar.name(),
                jar.size(),
                url(install, jar, download.uri()),
                jar.sha256(),
                local != null ? local.file().toString() : null,
                local != null ? local.cache().name() : null,
                false);
    }

    /** A present runtime's Lucene jars, each with whether it is there and matches the list. */
    private static List<RuntimeJar> listed(RuntimeInstall install, RuntimeInstall.RuntimePlan plan) {
        Set<String> mismatched =
                plan.downloads().stream().map(download -> download.jar().name()).collect(Collectors.toSet());
        return plan.listed().stream()
                .filter(jar -> jar.mavenPath() != null)
                .map(jar -> new RuntimeJar(
                        jar.name(),
                        jar.size(),
                        url(install, jar, null),
                        jar.sha256(),
                        Optional.empty(),
                        Optional.empty(),
                        mismatched.contains(jar.name())))
                .toList();
    }

    private static String url(RuntimeInstall install, RuntimeCatalog.ListedJar jar, @Nullable URI planned) {
        String path = jar.mavenPath();
        if (path != null) {
            return install.repository().resolve(path).toString();
        }
        return planned != null ? planned.toString() : "";
    }

    private static RuntimesRetry retry(RuntimesModel.Retry retry) {
        MirrorChooser.Failure failure = retry.failure();
        int first = MirrorChooser.firstUntried(retry.mirrors(), retry.reasons().keySet());
        return new RuntimesRetry(
                failure.folder(),
                failure.jar(),
                InstallRecords.mirror(failure.mirror()),
                failure.reason(),
                retry.mirrors().stream()
                        .map(mirror -> new RuntimesRetryMirror(
                                InstallRecords.mirror(mirror),
                                Optional.ofNullable(retry.reasons().get(mirror.uri()))))
                        .toList(),
                Math.max(first, 0));
    }

    private static RuntimesLine line(RuntimesModel.LoadLine line) {
        return new RuntimesLine(
                switch (line.kind()) {
                    case PLAIN -> RuntimesLineTone.PLAIN;
                    case SUCCESS -> RuntimesLineTone.SUCCESS;
                    case WARNING -> RuntimesLineTone.WARNING;
                    case ERROR -> RuntimesLineTone.ERROR;
                },
                line.text());
    }
}
