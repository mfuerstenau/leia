package io.github.mfuerstenau.leia.client.runtimes;

import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallJarProgress;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallJarState;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallOutcome;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallQuestion;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallRemoved;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallResultKind;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallRuntimeProgress;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallRuntimeResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.MirrorInfo;
import io.github.mfuerstenau.leia.protocol.app.runtimes.MirrorOrigin;
import io.github.mfuerstenau.leia.protocol.app.runtimes.PlannedDownload;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimePlanInfo;
import io.github.mfuerstenau.leia.protocol.app.runtimes.UnusedFile;
import io.github.mfuerstenau.leia.protocol.app.runtimes.UnusedKind;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The install's objects as the protocol's records (ADR 0137, ADR 0148), for the client's methods of
 * the install and for the runtimes window's session; and a mirror named by the frontend.
 */
public final class InstallRecords {

    private InstallRecords() {}

    /**
     * The mirror of {@code uri}: one of {@code known}, or a new one that {@link Mirrors#check} allows.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a URL that can't be a mirror
     */
    public static Mirror mirror(String uri, List<Mirror> known) throws RpcException {
        String normalized = uri.endsWith("/") ? uri : uri + "/";
        Optional<Mirror> listed = known.stream()
                .filter(mirror -> mirror.uri().toString().equals(normalized))
                .findFirst();
        if (listed.isPresent()) {
            return listed.get();
        }
        Optional<Message> problem = Mirrors.check(uri);
        if (problem.isPresent()) {
            throw new RpcException(ErrorCode.INVALID_PARAMS, Messages.english(problem.get()));
        }
        return Mirror.of(URI.create(normalized), Mirror.Origin.TYPED);
    }

    public static RuntimePlanInfo plan(RuntimeInstall.RuntimePlan plan) {
        RuntimeCatalog.Known known = plan.known();
        return new RuntimePlanInfo(
                known.folder(),
                known.name(),
                known.indexMajors(),
                plan.ownJars(),
                plan.downloads().stream().map(InstallRecords::download).toList(),
                plan.kept().stream().map(RuntimeCatalog.ListedJar::name).toList(),
                plan.downloadSize());
    }

    private static PlannedDownload download(RuntimeInstall.Download download) {
        LocalCaches.Local local = download.local();
        return new PlannedDownload(
                download.jar().name(),
                download.jar().size(),
                download.jar().sha256(),
                download.uri().toString(),
                local != null ? Optional.of(local.file().toString()) : Optional.empty());
    }

    public static UnusedFile unused(RuntimeInstall.Unused unused) {
        return new UnusedFile(
                unused.path().toString(),
                unused.folder(),
                switch (unused.kind()) {
                    case JAR -> UnusedKind.JAR;
                    case PART -> UnusedKind.PART;
                    case FOLDER -> UnusedKind.FOLDER;
                },
                unused.size(),
                unused.files(),
                unused.names(),
                unused.reason(),
                unused.proposed(),
                unused.label());
    }

    public static List<MirrorInfo> mirrors(List<Mirror> mirrors) {
        return mirrors.stream().map(InstallRecords::mirror).toList();
    }

    public static MirrorInfo mirror(Mirror mirror) {
        return new MirrorInfo(
                mirror.uri().toString(),
                mirror.name(),
                MirrorOrigin.valueOf(mirror.origin().name()));
    }

    public static InstallRuntimeProgress progress(InstallJob.RuntimeProgress runtime) {
        return new InstallRuntimeProgress(
                runtime.known().folder(),
                Optional.ofNullable(runtime.failure()),
                runtime.jars().stream()
                        .map(jar -> new InstallJarProgress(
                                jar.folder(),
                                jar.name(),
                                jar.size(),
                                jar.bytes(),
                                InstallJarState.valueOf(jar.state().name()),
                                Optional.ofNullable(jar.source()),
                                jar.failures()))
                        .toList());
    }

    public static InstallQuestion question(InstallJob.Question question) {
        MirrorChooser.Failure failure = question.failure();
        // The mirrors tried, in the install's order, then any other.
        Set<String> tried = new LinkedHashSet<>();
        Set<URI> left = new HashSet<>(question.tried());
        for (Mirror mirror : question.mirrors()) {
            if (left.remove(mirror.uri())) {
                tried.add(mirror.uri().toString());
            }
        }
        left.stream().map(URI::toString).sorted().forEach(tried::add);
        return new InstallQuestion(
                failure.folder(),
                failure.jar(),
                mirror(failure.mirror()),
                failure.reason(),
                failure.message(),
                mirrors(question.mirrors()),
                List.copyOf(tried));
    }

    public static InstallOutcome outcome(RuntimeInstall.Outcome outcome, RuntimeInstall.@Nullable Removed removed) {
        List<InstallRuntimeResult> runtimes = new ArrayList<>();
        outcome.results()
                .forEach((known, result) -> runtimes.add(
                        switch (result) {
                            case RuntimeInstall.Result.Installed _ ->
                                new InstallRuntimeResult(known.folder(), InstallResultKind.INSTALLED, Optional.empty());
                            case RuntimeInstall.Result.Failed failed ->
                                new InstallRuntimeResult(
                                        known.folder(),
                                        InstallResultKind.FAILED,
                                        Optional.of(failed.message()),
                                        failed.details());
                            case RuntimeInstall.Result.Cancelled _ ->
                                new InstallRuntimeResult(known.folder(), InstallResultKind.CANCELLED, Optional.empty());
                        }));
        return new InstallOutcome(
                runtimes,
                removed != null
                        ? Optional.of(new InstallRemoved(
                                removed.removed().stream()
                                        .map(unused -> unused.path().toString())
                                        .toList(),
                                removed.fileCount(),
                                removed.bytes(),
                                removed.failures()))
                        : Optional.empty());
    }
}
