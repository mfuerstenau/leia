package io.github.mfuerstenau.leia.client.runtimes;

import static io.github.mfuerstenau.leia.client.runtimes.FakeRepository.TEST_RUNTIMES;
import static io.github.mfuerstenau.leia.client.runtimes.FakeRepository.built;
import static io.github.mfuerstenau.leia.client.runtimes.FakeRepository.known;
import static io.github.mfuerstenau.leia.client.runtimes.FakeRepository.listed;
import static io.github.mfuerstenau.leia.client.runtimes.FakeRepository.lucene;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code --download-runtimes} against a local repository that serves the Lucene jars of the
 * runtimes' folders that the build puts together (ADR 0073, ADR 0079). leia's own jars come from the
 * test classpath, which has leia.jar's resources.
 */
class RuntimeInstallTest {

    @TempDir
    Path tmp;

    private FakeRepository repository;
    private Path runtimes;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    @BeforeEach
    void serve() throws IOException {
        repository = new FakeRepository();
        runtimes = tmp.resolve("runtimes");
    }

    @AfterEach
    void stop() {
        repository.close();
    }

    @Test
    void installsEveryRuntimeAndKeepsWhatMatches() throws Exception {
        assertThat(yes()).isZero();

        for (RuntimeCatalog.Known known : RuntimeCatalog.KNOWN) {
            Path folder = runtimes.resolve(known.folder());
            assertThat(folder.resolve(known.adapterJar())).isRegularFile();
            for (RuntimeCatalog.ListedJar jar : listed(known)) {
                assertThat(Files.mismatch(
                                folder.resolve(jar.name()), built(known).resolve(jar.name())))
                        .as(jar.name())
                        .isEqualTo(-1L);
            }
        }
        assertThat(output())
                .contains("lucene9/lucene-core-9.12.3.jar: downloaded, ")
                .contains("lucene9/leia-lucene9.jar: written, ")
                .contains("lucene10/leia-core-")
                .contains("Installed the runtimes into " + runtimes);

        out.reset();
        repository.requests.set(0);
        assertThat(yes()).isZero();
        assertThat(output())
                .contains("nothing to download")
                .contains("lucene9/lucene-core-9.12.3.jar: kept", "lucene9/leia-lucene9.jar: kept")
                .doesNotContain("downloaded", "written");
        assertThat(repository.requests).hasValue(0);
    }

    @Test
    void replacesAJarThatDoesNotMatchAndRemovesStaleOnes() throws Exception {
        assertThat(yes()).isZero();
        Path core = runtimes.resolve("lucene9/lucene-core-9.12.3.jar");
        Files.writeString(core, "corrupt");
        Path stale = Files.writeString(runtimes.resolve("lucene9/lucene-core-9.12.2.jar"), "old");
        Path part = Files.writeString(runtimes.resolve("lucene9/lucene-core-9.12.3.jar123.part"), "half");
        out.reset();

        assertThat(yes()).isZero();

        assertThat(Files.mismatch(core, TEST_RUNTIMES.resolve("lucene9/lucene-core-9.12.3.jar")))
                .isEqualTo(-1L);
        assertThat(stale).doesNotExist();
        assertThat(part).doesNotExist();
        assertThat(output())
                .contains("  lucene9/lucene-core-9.12.3.jar, ")
                .doesNotContain("  lucene7/lucene-core-7.7.3.jar, ")
                .contains("already there and matching are kept")
                .contains("lucene9/lucene-core-9.12.3.jar: downloaded, ")
                .contains("lucene9/lucene-core-9.12.2.jar: removed");
    }

    @Test
    void listsWhereEachJarComesFrom() throws Exception {
        RuntimeCatalog.ListedJar core = lucene(known("lucene9")).stream()
                .filter(jar -> jar.name().equals("lucene-core-9.12.3.jar"))
                .findFirst()
                .orElseThrow();

        assertThat(yes()).isZero();

        assertThat(output())
                .contains(repository.base() + core.mavenPath())
                .contains("SHA-256 " + core.sha256())
                .contains("unchanged", "Maven Central", "come from leia.jar");
    }

    @Test
    void failsOneRuntimeOnBytesThatDoNotMatchAndInstallsTheOthers() throws Exception {
        String path = "org/apache/lucene/lucene-core/9.12.3/lucene-core-9.12.3.jar";
        repository.served.put(path, "not lucene".getBytes(StandardCharsets.UTF_8));

        assertThat(yes()).isEqualTo(1);

        assertThat(error())
                .contains("leia: the download of lucene-core-9.12.3.jar from " + repository.base() + path
                        + " doesn't match");
        assertThat(runtimes.resolve("lucene9/lucene-core-9.12.3.jar")).doesNotExist();
        assertNoPart(runtimes.resolve("lucene9"));
        for (String other : List.of("lucene10", "lucene7", "lucene5", "lucene3")) {
            for (RuntimeCatalog.ListedJar jar : listed(known(other))) {
                assertThat(runtimes.resolve(other).resolve(jar.name())).isRegularFile();
            }
        }
        assertThat(output()).doesNotContain("Installed the runtimes");
    }

    @Test
    void failsOnAJarTheRepositoryLacks() throws Exception {
        String path = "org/apache/lucene/lucene-core/7.7.3/lucene-core-7.7.3.jar";
        repository.served.remove(path);

        assertThat(yes()).isEqualTo(1);

        assertThat(error())
                .contains(
                        "leia: cannot download lucene-core-7.7.3.jar from " + repository.base() + path + ": HTTP 404");
    }

    @Test
    void failsOnAFolderItCannotCreate() throws Exception {
        runtimes = Files.writeString(tmp.resolve("runtimes"), "a file");

        assertThat(yes()).isEqualTo(1);

        assertThat(error()).contains("leia: cannot create " + runtimes.resolve("lucene10"), "runtimes/ isn't writable");
    }

    @Test
    void leiaJarEmbedsAFolderForEveryKnownRuntime() {
        for (RuntimeCatalog.Known known : RuntimeCatalog.KNOWN) {
            assertThat(RuntimeInstallTest.class
                            .getClassLoader()
                            .getResource(RuntimeCatalog.EMBEDDED + known.folder() + "/" + known.adapterJar()))
                    .as(known.folder())
                    .isNotNull();
        }
    }

    @Test
    void plansWithoutWritingOrDownloading() throws Exception {
        RuntimeInstall.Plan plan = install().plan(RuntimeCatalog.KNOWN);

        assertThat(plan.runtimes())
                .extracting(RuntimeInstall.RuntimePlan::known)
                .isEqualTo(RuntimeCatalog.KNOWN);
        assertThat(plan.needingDownload()).hasSize(RuntimeCatalog.KNOWN.size());
        RuntimeInstall.RuntimePlan lucene9 = plan.runtimes().get(1);
        assertThat(lucene9.downloads())
                .extracting(download -> download.jar().name())
                .containsExactlyElementsOf(lucene(known("lucene9")).stream()
                        .map(RuntimeCatalog.ListedJar::name)
                        .toList());
        assertThat(lucene9.ownJars()).containsExactly("leia-lucene9.jar");
        assertThat(plan.runtimes().getFirst().ownJars()).first().isEqualTo("leia-lucene10.jar");
        assertThat(plan.runtimes().getFirst().ownJars())
                .anySatisfy(jar -> assertThat(jar).startsWith("leia-core-"));
        assertThat(repository.requests).hasValue(0);
        assertThat(runtimes).doesNotExist();
    }

    @Test
    void leavesARuntimeThatIsNotChosenAlone() throws Exception {
        assertThat(yes()).isZero();
        Path lucene5 = runtimes.resolve("lucene5");
        Path core5 = lucene5.resolve("lucene-core-5.5.5.jar");
        Files.writeString(core5, "corrupt");
        Files.writeString(lucene5.resolve("stale.jar"), "stale");
        Path core9 = runtimes.resolve("lucene9/lucene-core-9.12.3.jar");
        Files.delete(core9);
        Map<String, String> before = snapshot(lucene5);
        RuntimeInstall install = install();
        RuntimeInstall.Plan plan = install.plan(RuntimeCatalog.KNOWN);
        assertThat(plan.needingDownload())
                .extracting(runtime -> runtime.known().folder())
                .containsExactly("lucene9", "lucene5");

        RuntimeInstall.Outcome outcome = install.install(plan, Set.of(known("lucene9")), listener(), () -> false);

        assertThat(outcome.status()).isZero();
        // Complete runtimes are refreshed without being chosen; lucene5 isn't touched.
        assertThat(outcome.results().keySet())
                .extracting(RuntimeCatalog.Known::folder)
                .containsExactly("lucene10", "lucene9", "lucene7", "lucene3");
        assertThat(snapshot(lucene5)).isEqualTo(before);
        assertThat(core9).isRegularFile();
        assertThat(outcome.summary()).contains("lucene9: installed");
    }

    @Test
    void reportsTheBytesOfEachDownload() throws Exception {
        AtomicLong bytes = new AtomicLong();
        Set<String> started = new HashSet<>();
        RuntimeInstall install = install();
        RuntimeInstall.Plan plan = install.plan(List.of(known("lucene7")));

        RuntimeInstall.Outcome outcome = install.install(
                plan,
                Set.of(known("lucene7")),
                new RuntimeInstall.Listener() {
                    @Override
                    public void jarStarted(String folder, String jar, long size) {
                        started.add(folder + "/" + jar);
                    }

                    @Override
                    public void bytes(long n) {
                        bytes.addAndGet(n);
                    }
                },
                () -> false);

        assertThat(outcome.status()).isZero();
        assertThat(bytes).hasValue(plan.runtimes().getFirst().downloadSize());
        assertThat(started).hasSize(lucene(known("lucene7")).size());
    }

    @Test
    void cancelsAfterTheFirstBytesAndLeavesNoPartBehind() throws Exception {
        AtomicBoolean cancelled = new AtomicBoolean();
        RuntimeInstall install = install();
        RuntimeInstall.Plan plan = install.plan(List.of(known("lucene9"), known("lucene7")));

        RuntimeInstall.Outcome outcome = install.install(
                plan,
                Set.of(known("lucene9"), known("lucene7")),
                new RuntimeInstall.Listener() {
                    @Override
                    public void bytes(long n) {
                        cancelled.set(true);
                    }
                },
                cancelled::get);

        assertThat(outcome.status()).isEqualTo(1);
        assertThat(outcome.results())
                .containsEntry(known("lucene9"), new RuntimeInstall.Result.Cancelled())
                .containsEntry(known("lucene7"), new RuntimeInstall.Result.Cancelled());
        assertNoPart(runtimes.resolve("lucene9"));
        assertThat(runtimes.resolve("lucene7")).doesNotExist();
        assertThat(outcome.summary()).containsExactly("lucene9: cancelled", "lucene7: cancelled");
    }

    @Test
    void installsOnlyTheNamedRuntimes() throws Exception {
        assertThat(RuntimeDownload.run(install(), List.of("lucene9"), print(out), print(err)))
                .isZero();

        try (Stream<Path> folders = Files.list(runtimes)) {
            assertThat(folders).map(folder -> folder.getFileName().toString()).containsExactly("lucene9");
        }
    }

    @Test
    void downloadsNothingWhenEveryJarMatches() throws Exception {
        assertThat(yes()).isZero();
        out.reset();
        int requests = repository.requests.get();

        assertThat(yes()).isZero();

        assertThat(output()).contains("nothing to download", "lucene9/lucene-core-9.12.3.jar: kept");
        assertThat(repository.requests).hasValue(requests);
    }

    @Test
    void refreshesLeiasOwnJarsThatDifferAndKeepsTheRest() throws Exception {
        assertThat(RuntimeDownload.run(install(), List.of("lucene10", "lucene9"), print(out), print(err)))
                .isZero();
        Path leiaCore = ownJar(known("lucene10"), "leia-core-");
        Files.writeString(runtimes.resolve("lucene10/leia-lucene10.jar"), "an older leia's");
        Files.writeString(leiaCore, "an older leia's");
        Path lucene9Core = runtimes.resolve("lucene9/lucene-core-9.12.3.jar");
        Files.writeString(lucene9Core, "corrupt");
        Map<String, String> lucene9 = snapshot(runtimes.resolve("lucene9"));
        out.reset();
        repository.requests.set(0);

        assertThat(install().refreshOwnJars(listener())).isEmpty();

        for (RuntimeCatalog.Known known : List.of(known("lucene10"), known("lucene9"))) {
            for (String own :
                    install().plan(List.of(known)).runtimes().getFirst().ownJars()) {
                assertThat(Files.mismatch(
                                runtimes.resolve(known.folder()).resolve(own),
                                built(known).resolve(own)))
                        .as(own)
                        .isEqualTo(-1L);
            }
        }
        // Lucene's jars aren't touched, nor is a matching adapter rewritten.
        assertThat(snapshot(runtimes.resolve("lucene9"))).isEqualTo(lucene9);
        assertThat(output())
                .contains("lucene10/leia-lucene10.jar: written, ", "lucene10/" + leiaCore.getFileName() + ": written, ")
                .contains("lucene9/leia-lucene9.jar: kept")
                .doesNotContain("downloaded", "removed");
        assertThat(repository.requests).hasValue(0);
    }

    @Test
    void refreshesNoFolderWithoutAnAdapterAndCreatesNone() throws Exception {
        Path lucene7 = Files.createDirectories(runtimes.resolve("lucene7"));
        Files.writeString(lucene7.resolve("lucene-core-7.7.3.jar"), "a Lucene");

        assertThat(install().refreshOwnJars(listener())).isEmpty();

        assertThat(snapshot(lucene7)).containsOnlyKeys("lucene-core-7.7.3.jar");
        try (Stream<Path> folders = Files.list(runtimes)) {
            assertThat(folders).map(folder -> folder.getFileName().toString()).containsExactly("lucene7");
        }
        assertThat(output()).isEmpty();

        runtimes = tmp.resolve("none");
        assertThat(install().refreshOwnJars(listener())).isEmpty();
        assertThat(runtimes).doesNotExist();
    }

    @Test
    void reportsAFolderItCannotRefresh() throws Exception {
        assertThat(RuntimeDownload.run(install(), List.of("lucene9"), print(out), print(err)))
                .isZero();
        Path lucene9 = runtimes.resolve("lucene9");
        Files.writeString(lucene9.resolve("leia-lucene9.jar"), "an older leia's");
        assertThat(lucene9.toFile().setWritable(false)).isTrue();
        try {
            assumeFalse(Files.isWritable(lucene9), "a folder that root can still write");

            Map<RuntimeCatalog.Known, String> failed = install().refreshOwnJars(listener());

            assertThat(failed).containsOnlyKeys(known("lucene9"));
            assertThat(failed.get(known("lucene9"))).contains("cannot write " + lucene9.resolve("leia-lucene9.jar"));
            assertThat(error()).contains("leia: cannot write ");
            assertThat(lucene9.resolve("leia-lucene9.jar")).hasContent("an older leia's");
        } finally {
            assertThat(lucene9.toFile().setWritable(true)).isTrue();
        }
    }

    @Test
    void findsTheUnlistedJarsAndPartsOfACompleteFolder() throws Exception {
        installLucene9();
        Path stale = Files.writeString(runtimes.resolve("lucene9/lucene-core-9.12.2.jar"), "old");
        Path part = Files.writeString(runtimes.resolve("lucene9/lucene-core-9.12.3.jar123.part"), "half");

        List<RuntimeInstall.Unused> unused = install().unused();

        assertThat(unused).extracting(RuntimeInstall.Unused::path).containsExactlyInAnyOrder(stale, part);
        assertThat(unused).allSatisfy(each -> {
            assertThat(each.folder()).isEqualTo("lucene9");
            assertThat(each.proposed()).isTrue();
            assertThat(each.files()).isEqualTo(1);
        });
        RuntimeInstall.Unused jar = unusedAt(unused, stale);
        assertThat(jar.kind()).isEqualTo(RuntimeInstall.Unused.Kind.JAR);
        assertThat(jar.size()).isEqualTo(3);
        assertThat(jar.reason().fallback()).contains("not in the list of leia-lucene9.jar");
        assertThat(unusedAt(unused, part).kind()).isEqualTo(RuntimeInstall.Unused.Kind.PART);
        // It only reads.
        assertThat(stale).hasContent("old");
    }

    @Test
    void findsNothingUnusedInACleanFolderOrWithoutRuntimes() throws Exception {
        assertThat(install().unused()).isEmpty();
        assertThat(runtimes).doesNotExist();

        installLucene9();

        assertThat(install().unused()).isEmpty();
    }

    @Test
    void keepsTheAdapterTheListedJarsAndThoseOfTheAdaptersOnDisk() throws Exception {
        installLucene9();
        Path folder = runtimes.resolve("lucene9");
        // An older leia's adapter, which names a Lucene jar that the new list doesn't.
        Path adapter = folder.resolve("leia-lucene9.jar");
        byte[] current = Files.readAllBytes(adapter);
        Path older = Files.writeString(folder.resolve("lucene-core-9.12.2.jar"), "still open");
        Path unlisted = Files.writeString(folder.resolve("lucene-x.jar"), "x");
        writeAdapter(adapter, "lucene-core-9.12.2.jar 00 10 org/x/y.jar");

        assertThat(install().unused()).extracting(RuntimeInstall.Unused::path).containsExactly(unlisted);

        // The listed jars and the adapter stay unused-free whatever the disk's adapter says.
        Files.write(adapter, current);
        assertThat(install().unused())
                .extracting(RuntimeInstall.Unused::path)
                .containsExactlyInAnyOrder(older, unlisted);
        for (RuntimeCatalog.ListedJar listed : listed(known("lucene9"))) {
            assertThat(install().unused()).noneMatch(each -> each.path().endsWith(listed.name()));
        }
    }

    @Test
    void findsAFolderOfAnOlderLeiaAsOneRow() throws Exception {
        Path old = Files.createDirectories(runtimes.resolve("lucene8"));
        Files.writeString(old.resolve("leia-lucene8.jar"), "adapter");
        Files.writeString(old.resolve("lucene-core-8.11.jar"), "core!");
        Files.writeString(old.resolve("lucene-x.jar123.part"), "p");

        List<RuntimeInstall.Unused> unused = install().unused();

        assertThat(unused).singleElement().satisfies(each -> {
            assertThat(each.path()).isEqualTo(old);
            assertThat(each.kind()).isEqualTo(RuntimeInstall.Unused.Kind.FOLDER);
            assertThat(each.folder()).isEqualTo("lucene8");
            assertThat(each.files()).isEqualTo(3);
            assertThat(each.size()).isEqualTo("adapter".length() + "core!".length() + 1);
            assertThat(each.names())
                    .containsExactly("leia-lucene8.jar", "lucene-core-8.11.jar", "lucene-x.jar123.part");
            assertThat(each.reason().fallback()).contains("no runtime of this leia is called lucene8");
            assertThat(each.proposed()).isTrue();
        });
    }

    @Test
    void leavesAFolderAloneThatIsNotOnlyJarsOfLeiasAdapterShape() throws Exception {
        Path withDirectory = Files.createDirectories(runtimes.resolve("lucene8"));
        Files.writeString(withDirectory.resolve("leia-lucene8.jar"), "a");
        Files.createDirectories(withDirectory.resolve("sub"));
        Path withOtherFile = Files.createDirectories(runtimes.resolve("lucene6"));
        Files.writeString(withOtherFile.resolve("leia-lucene6.jar"), "a");
        Files.writeString(withOtherFile.resolve("notes.txt"), "mine");
        Path withoutAdapter = Files.createDirectories(runtimes.resolve("backup"));
        Files.writeString(withoutAdapter.resolve("lucene-core.jar"), "a");
        Files.createDirectories(runtimes.resolve("empty"));
        Files.writeString(runtimes.resolve("loose.jar"), "a");

        assertThat(install().unused()).isEmpty();
    }

    @Test
    void doesNotProposeAFolderOfANewerLeiasRuntime() throws Exception {
        Path newer = Files.createDirectories(runtimes.resolve("lucene99"));
        Files.writeString(newer.resolve("leia-lucene99.jar"), "a");
        Path older = Files.createDirectories(runtimes.resolve("lucene8"));
        Files.writeString(older.resolve("leia-lucene8.jar"), "a");

        List<RuntimeInstall.Unused> unused = install().unused();

        assertThat(unused).hasSize(2);
        assertThat(unusedAt(unused, newer).proposed()).isFalse();
        assertThat(unusedAt(unused, older).proposed()).isTrue();
    }

    @Test
    void removesExactlyWhatItIsGiven() throws Exception {
        installLucene9();
        Path stale = Files.writeString(runtimes.resolve("lucene9/lucene-core-9.12.2.jar"), "old");
        Path part = Files.writeString(runtimes.resolve("lucene9/x.part"), "half");
        Path old = Files.createDirectories(runtimes.resolve("lucene8"));
        Files.writeString(old.resolve("leia-lucene8.jar"), "a");
        Files.writeString(old.resolve("lucene-core-8.jar"), "b");
        List<RuntimeInstall.Unused> unused = install().unused();
        assertThat(unused).hasSize(3);
        Map<String, String> lucene9 = snapshot(runtimes.resolve("lucene9"));

        RuntimeInstall.Removed removed = install()
                .remove(
                        unused.stream()
                                .filter(each -> !each.path().equals(part))
                                .toList(),
                        listener());

        assertThat(removed.failures()).isEmpty();
        assertThat(removed.removed()).extracting(RuntimeInstall.Unused::path).containsExactlyInAnyOrder(stale, old);
        assertThat(removed.fileCount()).isEqualTo(3);
        assertThat(removed.bytes()).isEqualTo(3 + 1 + 1);
        assertThat(stale).doesNotExist();
        assertThat(old).doesNotExist();
        assertThat(part).exists();
        lucene9.remove("lucene-core-9.12.2.jar");
        assertThat(snapshot(runtimes.resolve("lucene9"))).containsAllEntriesOf(lucene9);
        assertThat(output())
                .contains("lucene9/lucene-core-9.12.2.jar: removed")
                .contains("lucene8/leia-lucene8.jar: removed", "lucene8/lucene-core-8.jar: removed");
    }

    @Test
    void reportsAFailureAndGoesOn() throws Exception {
        installLucene9();
        Path stale = Files.writeString(runtimes.resolve("lucene9/a-stale.jar"), "old");
        Path other = Files.writeString(runtimes.resolve("lucene9/b-stale.jar"), "old");
        List<RuntimeInstall.Unused> unused = install().unused();
        // The first was replaced by a directory since it was found.
        Files.delete(stale);
        Files.createDirectory(stale);

        RuntimeInstall.Removed removed = install().remove(unused, listener());

        assertThat(removed.removed()).extracting(RuntimeInstall.Unused::path).containsExactly(other);
        assertThat(removed.failures()).singleElement().asString().contains(stale.toString());
        assertThat(stale).isDirectory();
        assertThat(other).doesNotExist();
    }

    @Test
    void refusesWhatIsNotBelowTheRuntimesFolderOrNoLongerQualifies() throws Exception {
        Path outside = Files.writeString(tmp.resolve("outside.jar"), "mine");
        Path old = Files.createDirectories(runtimes.resolve("lucene8"));
        Files.writeString(old.resolve("leia-lucene8.jar"), "a");
        RuntimeInstall.Unused found = install().unused().getFirst();
        // Since then the folder got a file that is not a jar.
        Path note = Files.writeString(old.resolve("notes.txt"), "mine");

        RuntimeInstall.Removed removed = install()
                .remove(
                        List.of(
                                found,
                                new RuntimeInstall.Unused(
                                        outside,
                                        "lucene9",
                                        RuntimeInstall.Unused.Kind.JAR,
                                        4,
                                        1,
                                        List.of("outside.jar"),
                                        Messages.verbatim("x"))),
                        listener());

        assertThat(removed.removed()).isEmpty();
        assertThat(removed.failures()).hasSize(2);
        assertThat(outside).exists();
        assertThat(note).exists();
        assertThat(old.resolve("leia-lucene8.jar")).exists();
    }

    @Test
    void installWithoutRemovingStaleLeavesTheUnlistedJars() throws Exception {
        installLucene9();
        Path stale = Files.writeString(runtimes.resolve("lucene9/lucene-core-9.12.2.jar"), "old");
        Files.delete(runtimes.resolve("lucene9/lucene-core-9.12.3.jar"));
        RuntimeInstall install = install();
        RuntimeInstall.Plan plan = install.plan(List.of(known("lucene9")));

        RuntimeInstall.Outcome outcome = install.install(
                plan, Set.of(known("lucene9")), listener(), () -> false, MirrorChooser.fallback(), false);

        assertThat(outcome.status()).isZero();
        assertThat(runtimes.resolve("lucene9/lucene-core-9.12.3.jar")).isRegularFile();
        assertThat(stale).exists();
        assertThat(output()).doesNotContain("removed");
        assertThat(install.unused()).extracting(RuntimeInstall.Unused::path).containsExactly(stale);

        // The ordinary install still removes it.
        install.install(plan, Set.of(known("lucene9")), listener(), () -> false);
        assertThat(stale).doesNotExist();
    }

    private void installLucene9() {
        assertThat(RuntimeDownload.run(install(), List.of("lucene9"), print(out), print(err)))
                .isZero();
        out.reset();
    }

    private static RuntimeInstall.Unused unusedAt(List<RuntimeInstall.Unused> unused, Path path) {
        return unused.stream()
                .filter(each -> each.path().equals(path))
                .findFirst()
                .orElseThrow();
    }

    /** An adapter jar whose list is {@code lines}. */
    private static void writeAdapter(Path adapter, String lines) throws IOException {
        try (var jar = new java.util.jar.JarOutputStream(Files.newOutputStream(adapter))) {
            jar.putNextEntry(new java.util.jar.JarEntry(RuntimeCatalog.LIST));
            jar.write(lines.getBytes(StandardCharsets.UTF_8));
            jar.closeEntry();
        }
    }

    /** The own jar of {@code known}'s installed folder whose name starts with {@code prefix}. */
    private Path ownJar(RuntimeCatalog.Known known, String prefix) throws IOException {
        try (Stream<Path> files = Files.list(runtimes.resolve(known.folder()))) {
            return files.filter(file -> file.getFileName().toString().startsWith(prefix))
                    .findFirst()
                    .orElseThrow();
        }
    }

    /** {@code --download-runtimes} with every runtime named. */
    private int yes() {
        return RuntimeDownload.run(
                install(),
                RuntimeCatalog.KNOWN.stream().map(RuntimeCatalog.Known::folder).toList(),
                print(out),
                print(err));
    }

    private RuntimeInstall install() {
        return new RuntimeInstall(runtimes, repository.base(), RuntimeInstallTest.class.getClassLoader());
    }

    private RuntimeInstall.Listener listener() {
        return RuntimeInstall.Listener.printing(print(out), print(err));
    }

    private static PrintStream print(ByteArrayOutputStream stream) {
        return new PrintStream(stream, true, StandardCharsets.UTF_8);
    }

    private static void assertNoPart(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            assertThat(files).noneMatch(file -> file.getFileName().toString().endsWith(".part"));
        }
    }

    /** Each file of {@code folder} with its content. */
    private static Map<String, String> snapshot(Path folder) throws IOException {
        Map<String, String> files = new TreeMap<>();
        try (Stream<Path> list = Files.list(folder)) {
            for (Path file : list.toList()) {
                files.put(file.getFileName().toString(), HexFormat.of().formatHex(Files.readAllBytes(file)));
            }
        }
        return files;
    }

    private String output() {
        return out.toString(StandardCharsets.UTF_8);
    }

    private String error() {
        return err.toString(StandardCharsets.UTF_8);
    }
}
