package io.github.mfuerstenau.leia.client.runtimes;

import static io.github.mfuerstenau.leia.client.runtimes.FakeRepository.known;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.runtimes.RuntimesModel.Phase;
import io.github.mfuerstenau.leia.client.runtimes.RuntimesModel.Row;
import io.github.mfuerstenau.leia.protocol.jars.LoadRuntimesResult;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeFolder;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeState;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * The model of the window that downloads runtimes (ADR 0080, ADR 0081, ADR 0133, ADR 0136): the
 * rows, what is checked, what Enter starts, and what came of it. The cursor, the drawing, the mirror
 * picker and the scroll are the frontend's (ADR 0148).
 */
@Timeout(60)
class RuntimesModelTest {

    @TempDir
    Path tmp;

    private FakeRepository repository;
    private RuntimeInstall install;

    private static final List<RuntimeFolder> STATES = List.of(
            new RuntimeFolder("lucene10", List.of(9, 10), RuntimeState.LOADED, "10.3.1", null),
            new RuntimeFolder("lucene9", List.of(8), RuntimeState.MISSING, null, null),
            new RuntimeFolder("lucene7", List.of(6, 7), RuntimeState.RESTART, null, null),
            new RuntimeFolder("lucene3", List.of(2, 3), RuntimeState.REFUSED, null, "its API is 0"));

    @BeforeEach
    void serve() throws Exception {
        repository = new FakeRepository();
        install = new RuntimeInstall(
                tmp.resolve("runtimes"), repository.base(), RuntimesModelTest.class.getClassLoader());
    }

    @AfterEach
    void stop() {
        repository.close();
    }

    private static RuntimeInstall.Unused unused(String name, String folder) {
        return new RuntimeInstall.Unused(
                Path.of("/runtimes", folder, name),
                folder,
                RuntimeInstall.Unused.Kind.JAR,
                5,
                1,
                List.of(),
                Messages.verbatim("not listed"));
    }

    private RuntimesModel planned(List<RuntimeInstall.Unused> unused) throws Exception {
        RuntimesModel model = new RuntimesModel(STATES);
        model.planned(
                install,
                install.plan(List.of(known("lucene9"))),
                install.plan(List.of(known("lucene10"), known("lucene7"))).runtimes(),
                unused,
                List.of());
        return model;
    }

    @Test
    void splitsTheRuntimesIntoThoseToDownloadAndThoseToShow() {
        RuntimesModel.Split split = RuntimesModel.split(STATES);

        assertThat(split.toDownload()).containsExactly(known("lucene9"));
        assertThat(split.there()).containsExactly(known("lucene10"), known("lucene7"), known("lucene3"));
    }

    @Test
    void listsTheOfferedRuntimesUncheckedThenThePresentOnesThenTheUnusedFiles() throws Exception {
        RuntimesModel model = planned(List.of(unused("old.jar", "lucene9")));

        assertThat(model.phase()).isEqualTo(Phase.CHOOSE);
        List<Row> rows = model.rows();
        assertThat(rows).hasSize(4);
        assertThat(rows.get(0))
                .isInstanceOfSatisfying(
                        Row.Offered.class, row -> assertThat(row.checked()).isFalse());
        assertThat(rows.get(1))
                .isInstanceOfSatisfying(
                        Row.Present.class,
                        row -> assertThat(row.state().fallback()).isEqualTo("loaded"));
        assertThat(rows.get(2))
                .isInstanceOfSatisfying(
                        Row.Present.class,
                        row -> assertThat(row.state().fallback()).isEqualTo("loads on restart"));
        // An unused file is proposed for removal, checked.
        assertThat(rows.get(3))
                .isInstanceOfSatisfying(
                        Row.Unused.class, row -> assertThat(row.checked()).isTrue());
    }

    @Test
    void aRowIsToggledAndASectionCheckedByItsPosition() throws Exception {
        RuntimesModel model = planned(List.of(unused("old.jar", "lucene9")));

        model.toggle(0);
        assertThat(model.checkedTotal().runtimes()).isEqualTo(1);
        assertThat(model.checkedTotal().files()).isPositive();
        model.checkSection(0, false);
        assertThat(model.checkedTotal().runtimes()).isZero();
        model.checkSection(0, true);
        assertThat(model.checkedTotal().runtimes()).isEqualTo(1);

        assertThat(model.inUnused(3)).isTrue();
        assertThat(model.inUnused(0)).isFalse();
        assertThat(model.removalTotal()).isEqualTo(new RuntimesModel.Total(0, 1, 5));
        model.checkSection(3, false);
        assertThat(model.removable()).isEmpty();
        // The runtimes stay checked.
        assertThat(model.checkedTotal().runtimes()).isEqualTo(1);
        model.toggle(3);
        assertThat(model.removable()).hasSize(1);
    }

    @Test
    void theRowsAreCounted() throws Exception {
        assertThat(planned(List.of(unused("old.jar", "lucene9"))).rowCount()).isEqualTo(4);
        assertThat(new RuntimesModel(List.of()).rowCount()).isZero();
    }

    @Test
    void aPresentRuntimeHasNothingToDownload() throws Exception {
        RuntimesModel model = planned(List.of());

        model.toggle(1);

        assertThat(Objects.requireNonNull(model.hint()).fallback())
                .isEqualTo("lucene10 is loaded; there is nothing to download for it");
        assertThat(model.checkedTotal().runtimes()).isZero();
        model.clearHint();
        assertThat(model.hint()).isNull();
    }

    @Test
    void enterWithNothingCheckedSaysSo() throws Exception {
        RuntimesModel model = planned(List.of());

        assertThat(model.start()).isEmpty();
        assertThat(model.hint()).isEqualTo(RuntimesModel.NOTHING_CHECKED);
        assertThat(model.phase()).isEqualTo(Phase.CHOOSE);

        RuntimesModel withFiles = planned(List.of(unused("old.jar", "lucene9")));
        withFiles.checkSection(3, false);
        assertThat(withFiles.start()).isEmpty();
        assertThat(withFiles.hint()).isEqualTo(RuntimesModel.NOTHING_CHECKED_TO_REMOVE);
    }

    @Test
    void enterStartsTheInstallOfWhatIsChecked() throws Exception {
        RuntimesModel model = planned(List.of());
        model.toggle(0);

        InstallJob job = model.start().orElseThrow();

        assertThat(model.phase()).isEqualTo(Phase.INSTALLING);
        assertThat(model.installing()).isTrue();
        assertThat(model.job()).isSameAs(job);
        RuntimeInstall.Outcome outcome = job.start().done().get();
        assertThat(model.finished(outcome)).isTrue();
        assertThat(model.phase()).isEqualTo(Phase.LOADING);
    }

    @Test
    void saysWhatTheBackendMadeOfTheNewRuntimes() throws Exception {
        RuntimesModel model = planned(List.of());
        model.toggle(0);
        RuntimeInstall.Outcome outcome =
                model.start().orElseThrow().start().done().get();
        model.finished(outcome);

        model.loaded(new LoadRuntimesResult(
                List.of("lucene9"),
                List.of(
                        new RuntimeFolder("lucene9", List.of(8), RuntimeState.LOADED, "9.12.3", null),
                        new RuntimeFolder("lucene7", List.of(6, 7), RuntimeState.RESTART, null, null))));

        assertThat(model.phase()).isEqualTo(Phase.DONE);
        assertThat(model.loadLines())
                .extracting(line -> line.kind() + " " + line.text().fallback())
                .containsExactly(
                        "SUCCESS Loaded lucene9 (Lucene 9.12.3)",
                        "WARNING lucene7: restart leia to load it, since jars are loaded already");
        assertThat(model.reopen()).isTrue();
    }

    @Test
    void aPollOutsideTheInstallAsksNothing() throws Exception {
        RuntimesModel model = planned(List.of());

        assertThat(model.polled()).isFalse();
        assertThat(model.retry()).isNull();
    }

    @Test
    void theMirrorChosenIsTheFirst() throws Exception {
        RuntimesModel model = planned(List.of());
        Mirror other = new Mirror(URI.create("https://mirror.example/maven2/"), "other", Mirror.Origin.OPTION);

        model.useMirror(other);

        assertThat(model.mirror()).hasValue(other);
    }

    @Test
    void aRetryStartsFromTheFirstMirrorTheJarHasntFailedFrom() {
        Mirror a = new Mirror(URI.create("https://a.example/"), "a", Mirror.Origin.OPTION);
        Mirror b = new Mirror(URI.create("https://b.example/"), "b", Mirror.Origin.OPTION);

        assertThat(MirrorChooser.firstUntried(List.of(a, b), Set.of(a.uri()))).isEqualTo(1);
        assertThat(MirrorChooser.firstUntried(List.of(a, b), Set.of(a.uri(), b.uri())))
                .isEqualTo(-1);
        assertThat(MirrorChooser.fallback().choose(null, List.of(a, b), Set.of(a.uri())))
                .isEqualTo(new MirrorChooser.Choice.Retry(b));
    }

    @Test
    void nothingToPlanForIsNothingToDownload() throws Exception {
        RuntimesModel model = new RuntimesModel(List.of());
        model.planned(install, install.plan(List.<RuntimeCatalog.Known>of()), List.of(), List.of(), List.of());

        assertThat(model.downloads()).isFalse();
        assertThat(model.start()).isEmpty();
        assertThat(model.hint()).isEqualTo(RuntimesModel.NOTHING_TO_DOWNLOAD);
    }
}
