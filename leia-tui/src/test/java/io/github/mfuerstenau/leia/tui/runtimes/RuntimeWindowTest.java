package io.github.mfuerstenau.leia.tui.runtimes;

import static io.github.mfuerstenau.leia.client.runtimes.FakeRepository.known;
import static io.github.mfuerstenau.leia.client.runtimes.FakeRepository.lucene;
import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.client.runtimes.FakeRepository;
import io.github.mfuerstenau.leia.client.runtimes.LocalCaches;
import io.github.mfuerstenau.leia.client.runtimes.Mirror;
import io.github.mfuerstenau.leia.client.runtimes.Mirrors;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeInstall;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallAnswer;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallResultKind;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallRuntimeProgress;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallRuntimeResult;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesView;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesWindowState;
import io.github.mfuerstenau.leia.protocol.jars.LoadRuntimesResult;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeFolder;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeState;
import io.github.mfuerstenau.leia.tui.TestScreens;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * The window that downloads runtimes inside leia (ADR 0080), over its session (ADR 0148), against a
 * local repository. Only lucene9 and lucene5 need downloads; the others are installed first.
 */
@Timeout(60)
class RuntimeWindowTest {

    private static final int WIDTH = 140;
    private static final int HEIGHT = 34;

    @TempDir
    Path tmp;

    private FakeRepository repository;
    private Path runtimes;
    private RuntimeInstall install;
    private @Nullable RuntimesPlay play;

    /** As {@code getRuntimes} has them: lucene9 and lucene5 are missing, the others there. */
    private static final List<RuntimeFolder> STATES = List.of(
            new RuntimeFolder("lucene10", List.of(9, 10), RuntimeState.LOADED, "10.3.1", null),
            new RuntimeFolder("lucene9", List.of(8), RuntimeState.MISSING, null, null),
            new RuntimeFolder("lucene7", List.of(6, 7), RuntimeState.RESTART, null, null),
            new RuntimeFolder("lucene5", List.of(4, 5), RuntimeState.MISSING, null, null),
            new RuntimeFolder("lucene3", List.of(2, 3), RuntimeState.REFUSED, null, "its API is 0"));

    /** Only the runtimes that are there. */
    private static final List<RuntimeFolder> PRESENT = STATES.stream()
            .filter(state -> state.state() != RuntimeState.MISSING)
            .toList();

    private static final int MISSING = 2;

    @BeforeEach
    void start() throws Exception {
        repository = new FakeRepository();
        runtimes = tmp.resolve("runtimes");
        install = new RuntimeInstall(runtimes, repository.base(), RuntimeWindowTest.class.getClassLoader());
        RuntimeInstall.Plan all = install.plan(RuntimeCatalog.KNOWN);
        assertThat(install.install(all, Set.copyOf(RuntimeCatalog.KNOWN), new RuntimeInstall.Listener() {}, () -> false)
                        .status())
                .isZero();
        deleteFolder("lucene9");
        deleteFolder("lucene5");
        repository.requests.set(0);
    }

    @AfterEach
    void stop() {
        if (play != null) {
            play.close();
        }
        repository.close();
    }

    /** Every runtime leia knows, in {@code state}. */
    private static List<RuntimeFolder> every(RuntimeState state) {
        return RuntimeCatalog.KNOWN.stream()
                .map(known -> new RuntimeFolder(known.folder(), known.indexMajors(), state, null, null))
                .toList();
    }

    /** The runtimes of {@code folders}, missing. */
    private static List<RuntimeFolder> missing(String... folders) {
        return Arrays.stream(folders)
                .map(folder -> new RuntimeFolder(folder, known(folder).indexMajors(), RuntimeState.MISSING, null, null))
                .toList();
    }

    /** The window, its session planned with the server's runtimes in {@code states}. */
    private RuntimesPlay plan(List<RuntimeFolder> states) {
        return plan(states, List.of());
    }

    private RuntimesPlay plan(List<RuntimeFolder> states, List<String> mirrorProblems) {
        play = new RuntimesPlay(install, mirrorProblems);
        play.states(states);
        return play;
    }

    private RuntimeWindow.Input press(KeyCode code) {
        return play().press(key(code));
    }

    private RuntimeWindow.Input press(char c) {
        return play().press(key(c));
    }

    private void type(String text) {
        text.chars().forEach(c -> press((char) c));
    }

    private void down(int times) {
        for (int i = 0; i < times; i++) {
            press(KeyCode.DOWN);
        }
    }

    private RuntimesPlay play() {
        assertThat(play).isNotNull();
        return play;
    }

    private String screen() {
        return screen(WIDTH, HEIGHT);
    }

    private String screen(int width, int height) {
        return play().render(width, height);
    }

    private RuntimesView view() {
        RuntimesView view = play().window.view();
        assertThat(view).isNotNull();
        return view;
    }

    private static List<InstallResultKind> results(RuntimesView view) {
        return view.outcome().orElseThrow().runtimes().stream()
                .map(InstallRuntimeResult::result)
                .toList();
    }

    @Test
    void waitsForItsPlanInsideItsBorder() {
        play = new RuntimesPlay(install, List.of());

        String screen = screen();

        assertThat(screen).contains(" Download runtimes ", "Reading runtimes/…", "Esc close");
        assertThat(play.window.animating()).isTrue();
        // Inside the border: the first row and column belong to the screen behind the window.
        List<String> rows = screen.lines().toList();
        assertThat(rows.getFirst()).isBlank();
        assertThat(rows)
                .filteredOn(row -> row.contains("Reading runtimes/"))
                .singleElement()
                .satisfies(row -> assertThat(row.indexOf('│')).isBetween(1, row.indexOf("Reading") - 1));
        assertThat(press(KeyCode.ESCAPE)).isInstanceOf(RuntimeWindow.Input.Close.class);
    }

    @Test
    void offersOnlyWhatNeedsDownloadsNoneChecked() {
        plan(every(RuntimeState.MISSING));

        assertThat(screen())
                .contains("[ ] Lucene 9 · indexes of 8 · ")
                .contains("[ ] Lucene 5 · indexes of 4 and 5 · ")
                .doesNotContain("[x]", "[ ] Lucene 7")
                .contains("Need no download, and are installed from leia.jar with them: lucene10, lucene7, lucene3")
                .contains("Checked: 0 runtimes, 0 jars, 0 B")
                .contains("Maven Central");
        assertThat(play().window.animating()).isFalse();
    }

    @Test
    void asksForACheckWhenEveryPlannedRuntimeNeedsADownload() {
        plan(missing("lucene9", "lucene5"));

        assertThat(press(KeyCode.ENTER)).isInstanceOf(RuntimeWindow.Op.Install.class);

        assertThat(screen()).contains("Nothing checked: Space checks a runtime; Esc closes");
        assertThat(view().state()).isEqualTo(RuntimesWindowState.CHOOSE);
    }

    @Test
    void saysSoWhenNothingIsMissing() {
        plan(List.of());

        assertThat(screen()).contains("Every runtime is loaded or complete; there is nothing to download.");
        assertThat(press(KeyCode.ENTER)).isInstanceOf(RuntimeWindow.Op.Install.class);
        assertThat(press('q')).isInstanceOf(RuntimeWindow.Input.Close.class);
    }

    @Test
    void showsPresentRuntimesCheckedAndGreyedOut() {
        plan(STATES);

        assertThat(screen())
                .contains("[ ] Lucene 9 · indexes of 8 · ")
                .contains("[ ] Lucene 5 · indexes of 4 and 5 · ")
                .contains("[x] Lucene 10 · indexes of 9 and 10 · loaded")
                .contains("[x] Lucene 7 · indexes of 6 and 7 · loads on restart")
                .contains("[x] Lucene 3 · indexes of 2 and 3 · refused")
                .contains("Checked: 0 runtimes, 0 jars, 0 B")
                .doesNotContain("Need no download");
    }

    @Test
    void cannotChooseAPresentRuntime() {
        plan(STATES);
        down(2);

        assertThat(press(' ')).isEqualTo(new RuntimeWindow.Op.Toggle(2));
        assertThat(screen())
                .contains("Checked: 0 runtimes")
                .contains("lucene10 is loaded; there is nothing to download for it");

        assertThat(press('a')).isEqualTo(new RuntimeWindow.Op.Section(2, true));
        assertThat(screen()).contains("Checked: 2 runtimes");

        assertThat(press(KeyCode.ENTER)).isInstanceOf(RuntimeWindow.Op.Install.class);
        assertThat(view().state()).isEqualTo(RuntimesWindowState.INSTALLING);
        assertThat(view().progress().orElseThrow().runtimes())
                .extracting(InstallRuntimeProgress::folder)
                .containsExactly("lucene9", "lucene5");
    }

    @Test
    void aKeyMovesOnFromTheHint() {
        plan(STATES);
        down(2);
        press(' ');
        assertThat(screen()).contains("there is nothing to download for it");

        press(KeyCode.DOWN);

        assertThat(screen()).doesNotContain("there is nothing to download for it");
        // The same operation again brings it back.
        press(' ');
        assertThat(screen()).contains("lucene7 is complete; there is nothing to download for it");
    }

    @Test
    void showsTheJarsOfAPresentRuntime() throws Exception {
        plan(STATES);
        RuntimeCatalog.ListedJar jar = lucene(known("lucene7")).getFirst();

        down(2);
        assertThat(screen())
                .contains("Loaded (Lucene 10.3.1). Its jars are open")
                .contains("Lucene jars in runtimes/lucene10:");

        press(KeyCode.DOWN);
        String screen = screen();
        assertThat(screen).contains("Complete; restart leia to load it.").contains("Lucene jars in runtimes/lucene7:");
        String details = detailsColumn(screen, "Lucene 7 · runtimes/lucene7");
        assertThat(details)
                .contains(install.repository().resolve(jar.mavenPath()).toString())
                .contains("SHA-256" + jar.sha256());

        press(KeyCode.DOWN);
        assertThat(screen()).contains("Refused: its API is 0.");
    }

    @Test
    void listsPresentRuntimesWhenNothingIsMissing() {
        plan(PRESENT);

        assertThat(screen())
                .contains("Every runtime is loaded or complete; there is nothing to download.")
                .contains("[x] Lucene 10 · indexes of 9 and 10 · loaded")
                .contains("↑↓ move   [/] details   Esc close")
                .doesNotContain("␣ check");
        assertThat(press(KeyCode.ENTER)).isInstanceOf(RuntimeWindow.Op.Install.class);
        assertThat(screen()).contains("Nothing to download; Esc closes");
        assertThat(press(KeyCode.ESCAPE)).isInstanceOf(RuntimeWindow.Input.Close.class);
    }

    @Test
    void checksAndCountsTheRuntimes() throws Exception {
        plan(every(RuntimeState.MISSING));
        int lucene9 = lucene(known("lucene9")).size();
        int lucene5 = lucene(known("lucene5")).size();

        press(' ');
        assertThat(screen())
                .contains("[x] Lucene 9")
                .contains("[ ] Lucene 5")
                .contains("Checked: 1 runtime, " + lucene9 + " jars, ");

        press('a');
        assertThat(screen()).contains("[x] Lucene 5").contains("Checked: 2 runtimes, " + (lucene9 + lucene5) + " jars");

        press('n');
        assertThat(screen()).doesNotContain("[x]").contains("Checked: 0 runtimes");
    }

    @Test
    void showsTheDetailsOfTheHighlightedRuntime() throws Exception {
        plan(every(RuntimeState.MISSING));
        RuntimeInstall.Download first = install.plan(List.of(known("lucene5")))
                .runtimes()
                .getFirst()
                .downloads()
                .getFirst();

        press(KeyCode.DOWN);

        String screen = screen();
        assertThat(screen)
                .contains("Lucene 5 · runtimes/lucene5")
                .contains("To download into runtimes/lucene5:")
                .contains(first.jar().name());
        // The window is narrower than a URL and a SHA-256 on a line: they wrap in the details panel.
        String details = detailsColumn(screen, "Lucene 5 · runtimes/lucene5");
        assertThat(details)
                .contains(first.uri().toString())
                .contains("SHA-256" + first.jar().sha256());
    }

    /** The text of the panel titled {@code title}, its rows joined, without spaces or borders. */
    private static String detailsColumn(String screen, String title) {
        List<String> rows = screen.lines().toList();
        int top = indexOf(rows, title);
        // The title follows the corner and a space; the text starts right of the border.
        int column = rows.get(top).indexOf(title) - 1;
        StringBuilder text = new StringBuilder();
        for (String row : rows.subList(top + 1, rows.size())) {
            if (row.length() > column) {
                text.append(row.substring(column).replaceAll("[\\s│┃]", ""));
            }
        }
        return text.toString();
    }

    @Test
    void installsTheCheckedRuntimesThenShowsWhatWasLoaded() {
        plan(every(RuntimeState.MISSING));
        press(' ');

        press(KeyCode.ENTER);
        play().until(RuntimesWindowState.LOADING);

        assertThat(screen())
                .contains("lucene9: installed")
                .doesNotContain("lucene5")
                .contains("✓ lucene-backward-codecs-9.12.3.jar")
                .contains("Loading the new runtimes…");
        assertThat(play().window.animating()).isTrue();
        assertThat(runtimes.resolve("lucene9/lucene-core-9.12.3.jar")).isRegularFile();
        assertThat(runtimes.resolve("lucene5")).doesNotExist();

        play().loaded(new LoadRuntimesResult(
                List.of("lucene9"),
                List.of(
                        new RuntimeFolder("lucene10", List.of(9, 10), RuntimeState.RESTART, null, null),
                        new RuntimeFolder("lucene9", List.of(8), RuntimeState.LOADED, "9.12.3", null))));

        assertThat(screen())
                .contains("Loaded lucene9 (Lucene 9.12.3)")
                .contains("lucene10: restart leia to load it")
                .contains("Open the index again (o) to read it with the new runtime.")
                .contains("⏎/Esc close");
        assertThat(play().window.animating()).isFalse();
        assertThat(press(KeyCode.ENTER)).isInstanceOf(RuntimeWindow.Input.Close.class);
    }

    @Test
    void escapeCancelsADownloadAndClosesOnlyAfterIt() throws Exception {
        plan(missing("lucene9"));
        press(' ');
        repository.holdBack();

        press(KeyCode.ENTER);
        play().until(view -> repository.requests.get() > 0);
        assertThat(screen()).contains("Downloading ", "of ");

        assertThat(press(KeyCode.ESCAPE)).isInstanceOf(RuntimeWindow.Op.Cancel.class);
        assertThat(screen()).contains("Cancelling…");
        // A second Esc has nothing more to cancel, and doesn't close the window.
        assertThat(press(KeyCode.ESCAPE)).isInstanceOf(RuntimeWindow.Input.Consumed.class);
        repository.release();
        RuntimesView done = play().until(RuntimesWindowState.DONE);

        assertThat(screen()).contains("lucene9: cancelled").doesNotContain("Loading");
        assertThat(results(done)).containsExactly(InstallResultKind.CANCELLED);
        try (Stream<Path> files = Files.list(runtimes.resolve("lucene9"))) {
            assertThat(files).noneMatch(file -> file.getFileName().toString().endsWith(".part"));
        }
        assertThat(press(KeyCode.ESCAPE)).isInstanceOf(RuntimeWindow.Input.Close.class);
    }

    @Test
    void mChoosesTheMirrorToDownloadFrom() {
        Mirror eu = Mirrors.builtIn().get(3);
        install = new RuntimeInstall(
                runtimes,
                List.of(new Mirror(repository.base(), "Local", Mirror.Origin.OPTION), eu),
                RuntimeWindowTest.class.getClassLoader());
        plan(every(RuntimeState.MISSING));
        // The header wraps: its pieces are checked one by one.
        assertThat(screen()).contains("from Local", "(" + repository.base() + ") (--download-url)", "m mirror");

        assertThat(press('m')).isInstanceOf(RuntimeWindow.Input.Consumed.class);
        assertThat(screen())
                .contains(" Mirror to download from ")
                .contains("Local · " + repository.base() + " (--download-url)")
                .contains(eu.name() + " · " + eu.uri())
                .contains("Own URL…")
                .contains("u own URL", "Esc back");
        press(KeyCode.DOWN);

        assertThat(press(KeyCode.ENTER))
                .isEqualTo(new RuntimeWindow.Op.UseMirror(eu.uri().toString()));
        assertThat(view().mirrors().getFirst().uri()).isEqualTo(eu.uri().toString());
        assertThat(screen())
                .contains("from " + eu.name())
                .doesNotContain(repository.base() + "org/apache/lucene/")
                .doesNotContain(" Mirror to download from ");
    }

    @Test
    void refusesAnOwnUrlThatIsNotHttps() {
        plan(every(RuntimeState.MISSING));
        press('m');
        press('u');
        assertThat(screen()).contains(" Mirror URL ", "https://", "⏎ use");
        play().press(TestScreens.ctrl('u'));
        type("http://maven.example.com/");

        assertThat(press(KeyCode.ENTER)).isInstanceOf(RuntimeWindow.Input.Consumed.class);
        assertThat(screen()).contains("is http, which a proxy may rewrite");

        play().press(TestScreens.ctrl('u'));
        type("https://maven.example.com/central");
        assertThat(press(KeyCode.ENTER)).isEqualTo(new RuntimeWindow.Op.UseMirror("https://maven.example.com/central"));
        assertThat(screen()).contains("from maven.example.com", "(https://maven.example.com/central/) (typed)");
    }

    @Test
    void escapeLeavesTheMirrorsAsTheyWere() {
        plan(every(RuntimeState.MISSING));
        press('m');

        assertThat(press(KeyCode.ESCAPE)).isInstanceOf(RuntimeWindow.Input.Consumed.class);
        assertThat(screen()).doesNotContain(" Mirror to download from ").contains("[ ] Lucene 9");
        assertThat(press(KeyCode.ESCAPE)).isInstanceOf(RuntimeWindow.Input.Close.class);
    }

    @Test
    void namesTheMirrorsThatWereLeftOut() {
        plan(every(RuntimeState.MISSING), List.of("/home/u/.config/leia/mirrors, line 2: 'http://x/' is http"));

        assertThat(screen()).contains("Mirror left out: /home/u/.config/leia/mirrors, line 2: 'http://x/' is http");
    }

    @Test
    void asksWhichMirrorToRetryAFailedDownloadFrom() throws Exception {
        try (FakeRepository second = new FakeRepository()) {
            String path = "org/apache/lucene/lucene-backward-codecs/9.12.3/lucene-backward-codecs-9.12.3.jar";
            repository.served.remove(path);
            Mirror local = new Mirror(repository.base(), "Local", Mirror.Origin.OPTION);
            Mirror other = new Mirror(second.base(), "Second", Mirror.Origin.OPTION);
            install = new RuntimeInstall(runtimes, List.of(local, other), RuntimeWindowTest.class.getClassLoader());
            plan(missing("lucene9"));
            press(' ');
            press(KeyCode.ENTER);
            play().until(RuntimesWindowState.RETRY);

            assertThat(screen())
                    .contains("lucene9/lucene-backward-codecs-9.12.3.jar from Local failed: HTTP 404")
                    .contains("Esc stops the download")
                    .contains(" Retry lucene-backward-codecs-9.12.3.jar from ")
                    .contains("✗ Local · " + repository.base() + " (--download-url) · HTTP 404")
                    .contains("✗ lucene-backward-codecs-9.12.3.jar")
                    .contains("✗ Local: HTTP 404")
                    .contains("Esc stop");
            // The cursor is on the first mirror that hasn't failed.
            // The install goes on with it, and so does the next one.
            assertThat(press(KeyCode.ENTER))
                    .isEqualTo(new RuntimeWindow.Op.Answer(
                            InstallAnswer.RETRY, second.base().toString()));
            assertThat(view().mirrors().getFirst().name()).isEqualTo("Second");

            RuntimesView loading = play().until(RuntimesWindowState.LOADING);
            assertThat(results(loading)).containsExactly(InstallResultKind.INSTALLED);
            assertThat(screen())
                    .contains("lucene9: installed")
                    .contains("lucene-backward-codecs-9.12.3.jar, ")
                    .contains("downloaded from Second")
                    .contains("✗ Local: HTTP 404");
            assertThat(loading.progress().orElseThrow().done())
                    .isEqualTo(loading.progress().orElseThrow().total());
        }
    }

    @Test
    void keepsTheFailuresOfAJarAcrossItsRetries() throws Exception {
        try (FakeRepository second = new FakeRepository()) {
            String path = "org/apache/lucene/lucene-backward-codecs/9.12.3/lucene-backward-codecs-9.12.3.jar";
            repository.served.remove(path);
            second.served.remove(path);
            Mirror local = new Mirror(repository.base(), "Local", Mirror.Origin.OPTION);
            Mirror other = new Mirror(second.base(), "Second", Mirror.Origin.OPTION);
            install = new RuntimeInstall(runtimes, List.of(local, other), RuntimeWindowTest.class.getClassLoader());
            plan(missing("lucene9"));
            press(' ');
            press(KeyCode.ENTER);
            play().until(RuntimesWindowState.RETRY);
            assertThat(press(KeyCode.ENTER))
                    .isEqualTo(new RuntimeWindow.Op.Answer(
                            InstallAnswer.RETRY, second.base().toString()));

            play().until(view -> view.retry()
                    .map(retry -> retry.mirror().name().equals("Second"))
                    .orElse(false));

            assertThat(screen())
                    .contains("lucene9/lucene-backward-codecs-9.12.3.jar from Second failed: HTTP 404")
                    .contains("✗ Local · " + repository.base() + " (--download-url) · HTTP 404")
                    .contains("✗ Second · " + second.base() + " (--download-url) · HTTP 404");
            assertThat(press(KeyCode.ESCAPE)).isEqualTo(new RuntimeWindow.Op.Answer(InstallAnswer.ABORT, null));
            RuntimesView done = play().until(RuntimesWindowState.DONE);
            assertThat(results(done)).containsExactly(InstallResultKind.FAILED);
        }
    }

    @Test
    void escapeAfterAFailedDownloadStopsIt() {
        repository.served.remove("org/apache/lucene/lucene-core/9.12.3/lucene-core-9.12.3.jar");
        plan(missing("lucene9", "lucene5"));
        press('a');
        press(KeyCode.ENTER);
        play().until(RuntimesWindowState.RETRY);

        assertThat(press(KeyCode.ESCAPE)).isEqualTo(new RuntimeWindow.Op.Answer(InstallAnswer.ABORT, null));
        assertThat(view().state()).isEqualTo(RuntimesWindowState.INSTALLING);
        RuntimesView done = play().until(RuntimesWindowState.DONE);
        assertThat(done.outcome().orElseThrow().runtimes())
                .containsExactly(
                        new InstallRuntimeResult(
                                "lucene9",
                                InstallResultKind.FAILED,
                                done.outcome()
                                        .orElseThrow()
                                        .runtimes()
                                        .getFirst()
                                        .message()),
                        new InstallRuntimeResult("lucene5", InstallResultKind.CANCELLED, java.util.Optional.empty()));
    }

    @Test
    void copiesAJarThatALocalCacheHas() throws Exception {
        RuntimeCatalog.ListedJar core = lucene(known("lucene9")).stream()
                .filter(jar -> jar.name().equals("lucene-core-9.12.3.jar"))
                .findFirst()
                .orElseThrow();
        Path cached = tmp.resolve("home/.m2/repository").resolve(core.mavenPath());
        Files.createDirectories(cached.getParent());
        Files.copy(FakeRepository.built(known("lucene9")).resolve(core.name()), cached);
        install = new RuntimeInstall(
                runtimes,
                install.mirrors(),
                RuntimeWindowTest.class.getClassLoader(),
                LocalCaches.detect(name -> null, name -> null, tmp.resolve("home")));
        plan(missing("lucene9"));
        RuntimeInstall.RuntimePlan lucene9 =
                install.plan(List.of(known("lucene9"))).runtimes().getFirst();

        assertThat(screen())
                .contains("[ ] Lucene 9 · indexes of 8 · "
                        + (lucene9.downloads().size() - 1) + " jars, " + TextFormat.size(lucene9.downloadSize()))
                .contains("Copied from local caches, not downloaded:")
                .contains("• lucene-core-9.12.3.jar, ", "from Maven's local");

        press(' ');
        press(KeyCode.ENTER);
        RuntimesView loading = play().until(RuntimesWindowState.LOADING);

        assertThat(results(loading)).containsExactly(InstallResultKind.INSTALLED);
        assertThat(screen()).contains("lucene-core-9.12.3.jar, ", "copied from Maven's local repository");
        assertThat(repository.requests).hasValue(lucene9.downloads().size() - 1);
        assertThat(loading.progress().orElseThrow().done())
                .isEqualTo(loading.progress().orElseThrow().total());
    }

    @Test
    void closesWithoutDownloading() {
        plan(every(RuntimeState.MISSING));
        press(' ');

        assertThat(press(KeyCode.ESCAPE)).isInstanceOf(RuntimeWindow.Input.Close.class);

        assertThat(repository.requests).hasValue(0);
        assertThat(runtimes.resolve("lucene9")).doesNotExist();
    }

    @Test
    void saysWhyThePlanFailed() throws Exception {
        try (URLClassLoader empty = new URLClassLoader(new URL[0], null)) {
            install = new RuntimeInstall(runtimes, repository.base(), empty);
            plan(missing("lucene9"));

            assertThat(view().state()).isEqualTo(RuntimesWindowState.PLAN_FAILED);
            assertThat(screen()).contains("Cannot plan the download: ");
            assertThat(press(KeyCode.ESCAPE)).isInstanceOf(RuntimeWindow.Input.Close.class);
        }
    }

    @Test
    void fitsANarrowTerminal() {
        plan(every(RuntimeState.MISSING));
        press(KeyCode.DOWN);
        press(' ');
        press(KeyCode.UP);

        String narrow = screen(64, 28);
        String wide = screen(130, 28);

        // The details go below the list on a narrow terminal, beside it on a wide one.
        List<String> rows = narrow.lines().toList();
        int list = indexOf(rows, "Lucene 9 ·");
        int details = indexOf(rows, "To download into runtimes/lucene9:");
        assertThat(details).isGreaterThan(list);
        List<String> wideRows = wide.lines().toList();
        assertThat(indexOf(wideRows, "To download into runtimes/lucene9:"))
                .isLessThanOrEqualTo(indexOf(wideRows, "Lucene 5 ·"));
        assertThat(narrow).contains("␣ check", "Esc close");
    }

    @Test
    void proposesTheUnusedFilesCheckedAndSpaceUnchecksOne() throws Exception {
        Files.writeString(runtimes.resolve("lucene7/lucene-old-1.0.jar"), "old");
        Files.writeString(runtimes.resolve("lucene10/x.jar123.part"), "half");
        Path old = Files.createDirectories(runtimes.resolve("lucene8"));
        Files.writeString(old.resolve("leia-lucene8.jar"), "a");
        Files.writeString(old.resolve("lucene-core-8.jar"), "bb");
        plan(STATES);

        assertThat(screen())
                .contains("[x] lucene10/x.jar123.part")
                .contains("[x] lucene7/lucene-old-1.0.jar")
                .contains("[x] lucene8/ · 2 files, 3 B")
                .contains("to remove: 4 files, 10 B")
                .contains("⏎ download/remove");

        // The offered runtimes and the present ones come first.
        down(MISSING + PRESENT.size() + 1);
        press(' ');

        assertThat(screen())
                .contains("[x] lucene10/x.jar123.part")
                .contains("[ ] lucene7/lucene-old-1.0.jar")
                .contains("to remove: 3 files, 7 B");
        assertThat(Files.exists(runtimes.resolve("lucene7/lucene-old-1.0.jar"))).isTrue();
    }

    @Test
    void enterWithOnlyRemovalsAndNothingToDownloadStartsAJob() throws Exception {
        Files.writeString(runtimes.resolve("lucene7/lucene-old-1.0.jar"), "old");
        Path old = Files.createDirectories(runtimes.resolve("lucene8"));
        Files.writeString(old.resolve("leia-lucene8.jar"), "a");
        plan(every(RuntimeState.LOADED));
        assertThat(screen())
                .contains("there is nothing to download", "[x] lucene8/")
                .doesNotContain("Nothing checked");

        press(KeyCode.ENTER);
        assertThat(screen()).contains("Removing");
        play().until(RuntimesWindowState.DONE);

        assertThat(runtimes.resolve("lucene7/lucene-old-1.0.jar")).doesNotExist();
        assertThat(old).doesNotExist();
        assertThat(screen())
                .contains("Removed 2 files, 4 B from " + runtimes)
                .doesNotContain("Loading the new runtimes");
        assertThat(press(KeyCode.ENTER)).isInstanceOf(RuntimeWindow.Input.Close.class);
    }

    @Test
    void removesTogetherWithTheDownloadAndKeepsWhatWasUnchecked() throws Exception {
        Path stale = Files.writeString(runtimes.resolve("lucene7/lucene-old-1.0.jar"), "old");
        Path left = Files.writeString(runtimes.resolve("lucene10/x.jar123.part"), "half");
        plan(STATES);
        press('a');
        // Cursor on the first unused row: n unchecks that section only.
        down(MISSING + PRESENT.size());
        press('n');
        press(KeyCode.DOWN);
        press(' ');
        assertThat(screen()).contains("Checked: 2 runtimes").contains("to remove: 1 file, 3 B");

        press(KeyCode.ENTER);
        play().until(RuntimesWindowState.LOADING);

        assertThat(stale).doesNotExist();
        assertThat(left).exists();
        assertThat(runtimes.resolve("lucene9/lucene-core-9.12.3.jar")).isRegularFile();
        assertThat(screen()).contains("lucene9: installed", "Removed 1 file, 3 B");
    }

    @Test
    void showsTheFilesOfAFolderRowInItsDetails() throws Exception {
        Path old = Files.createDirectories(runtimes.resolve("lucene8"));
        Files.writeString(old.resolve("leia-lucene8.jar"), "a");
        Files.writeString(old.resolve("lucene-core-8.jar"), "bb");
        plan(STATES);
        down(MISSING + PRESENT.size());

        assertThat(screen())
                .contains(" lucene8/ ")
                .contains(old.toString())
                .contains("no runtime of this leia is called lucene8")
                .contains("leia-lucene8.jar", "lucene-core-8.jar");
    }

    @Test
    void namesTheFilesRemovedAndTheFailures() throws Exception {
        Path gone = Files.writeString(runtimes.resolve("lucene7/a-old.jar"), "old");
        Files.writeString(runtimes.resolve("lucene7/b-old.jar"), "old");
        plan(every(RuntimeState.LOADED));
        // Since the plan, one of them became a directory.
        Files.delete(gone);
        Files.createDirectory(gone);

        press(KeyCode.ENTER);
        play().until(RuntimesWindowState.DONE);

        assertThat(screen())
                .contains("Removed 1 file, 3 B from " + runtimes)
                .contains(gone + " isn't a file any longer");
    }

    @Test
    void doesNotCheckTheFolderOfANewerLeiasRuntime() throws Exception {
        Path newer = Files.createDirectories(runtimes.resolve("lucene99"));
        Files.writeString(newer.resolve("leia-lucene99.jar"), "a");
        plan(every(RuntimeState.LOADED));

        assertThat(screen()).contains("[ ] lucene99/");
        assertThat(press(KeyCode.ENTER)).isInstanceOf(RuntimeWindow.Op.Install.class);
        assertThat(screen()).contains("nothing checked to remove");
        down(RuntimeCatalog.KNOWN.size());
        press(' ');
        assertThat(screen()).contains("[x] lucene99/");
        assertThat(press(KeyCode.ENTER)).isInstanceOf(RuntimeWindow.Op.Install.class);
        assertThat(view().state()).isEqualTo(RuntimesWindowState.INSTALLING);
    }

    private static int indexOf(List<String> rows, String text) {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).contains(text)) {
                return i;
            }
        }
        throw new AssertionError(text + " not in\n" + String.join("\n", rows));
    }

    private void deleteFolder(String folder) throws IOException {
        try (Stream<Path> files = Files.list(runtimes.resolve(folder))) {
            for (Path file : files.toList()) {
                Files.delete(file);
            }
        }
        Files.delete(runtimes.resolve(folder));
    }
}
