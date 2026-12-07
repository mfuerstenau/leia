package io.github.mfuerstenau.leia.client.runtimes;

import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

/**
 * What a UI needs of the runtimes' install (ADR 0080, ADR 0124, ADR 0126): plans, on a thread of
 * their own, since they hash the jars that are there; install jobs; and the mirror the user chose,
 * which is the first from then on and saved for next time.
 */
public final class RuntimeService {

    /**
     * What {@link #plan} found.
     *
     * @param plan the plan of the runtimes to offer
     * @param present the plans of the runtimes that are there already, which are only shown
     * @param unused what {@code runtimes} holds that no runtime lists, to propose to remove (ADR 0133)
     */
    public record Plans(
            RuntimeInstall.Plan plan, List<RuntimeInstall.RuntimePlan> present, List<RuntimeInstall.Unused> unused) {

        public Plans {
            present = List.copyOf(present);
            unused = List.copyOf(unused);
        }
    }

    private final MirrorSettings settings;
    private final AtomicReference<RuntimeInstall> install;

    public RuntimeService(RuntimeInstall install, MirrorSettings settings) {
        this.install = new AtomicReference<>(install);
        this.settings = settings;
    }

    /** The install, with the mirror chosen last first. */
    public RuntimeInstall install() {
        return install.get();
    }

    /** The mirrors that were left out, and why, such as a bad line of the {@code mirrors} file. */
    public List<Message> mirrorProblems() {
        return settings.problems();
    }

    /**
     * Plans {@code runtimes} and {@code present} on the daemon thread {@code leia-runtime-plan}.
     * Writes and downloads nothing. Completes exceptionally with the {@link
     * RuntimeInstall.InstallException} that says why it can't.
     */
    public CompletableFuture<Plans> plan(List<RuntimeCatalog.Known> runtimes, List<RuntimeCatalog.Known> present) {
        RuntimeInstall current = install.get();
        CompletableFuture<Plans> plans = new CompletableFuture<>();
        Thread.ofPlatform().daemon().name("leia-runtime-plan").start(() -> {
            try {
                plans.complete(
                        new Plans(current.plan(runtimes), current.plan(present).runtimes(), current.unused()));
            } catch (RuntimeInstall.InstallException | RuntimeException e) {
                plans.completeExceptionally(e);
            }
        });
        return plans;
    }

    /** An install of {@code chosen} of {@code plan}, not started yet, that asks after a failed download. */
    public InstallJob job(RuntimeInstall.Plan plan, Set<RuntimeCatalog.Known> chosen) {
        return InstallJob.of(install.get(), plan, chosen);
    }

    /**
     * {@link #job(RuntimeInstall.Plan, Set)}, which then removes {@code remove}, of {@link
     * Plans#unused} (ADR 0133).
     */
    public InstallJob job(
            RuntimeInstall.Plan plan, Set<RuntimeCatalog.Known> chosen, List<RuntimeInstall.Unused> remove) {
        return InstallJob.of(install.get(), plan, chosen, remove);
    }

    /** {@code mirror} is the first from now on, and saved for next time (ADR 0124). */
    public void useMirror(Mirror mirror) {
        install.updateAndGet(current -> current.withFirst(mirror));
        Path file = settings.saveFile();
        if (file != null) {
            Mirrors.save(file, mirror);
        }
    }
}
