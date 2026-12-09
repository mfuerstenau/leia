package io.github.mfuerstenau.leia.client.export;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.export.ExportModel.Request;
import io.github.mfuerstenau.leia.client.export.ExportModel.State;
import io.github.mfuerstenau.leia.client.export.ExportModel.Target;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.protocol.app.export.DocumentExportState;
import io.github.mfuerstenau.leia.protocol.terms.ExportTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetExportTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.StartExportTermsParams;
import io.github.mfuerstenau.leia.protocol.terms.TermDelimiter;
import io.github.mfuerstenau.leia.protocol.terms.TermExportFormat;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The export window's model (ADR 0022, ADR 0030, ADR 0136, ADR 0149): what is exported with its
 * options, the file and the check of it before the export starts, and the export as it runs; the
 * line editor and the drawing are the frontend's.
 */
class ExportModelTest {

    @TempDir
    Path tmp;

    private static ExportJob.Snapshot snapshot(ExportJob.State state, long scanned, Long total) {
        return new ExportJob.Snapshot(state, scanned, total, null, null, null, null);
    }

    @Test
    void theTermsGoToAFileNamedAsLukeNamesIt() {
        assertThat(ExportModel.defaultFile("body", 1_791_369_000_000L)).isEqualTo("terms_body_20261007T103000Z.out");
        assertThat(ExportModel.defaultFile("a/b c", 0)).isEqualTo("terms_a_b_c_19700101T000000Z.out");
        assertThat(ExportModel.document(3, List.of(), true, null, null).file()).isEqualTo("doc-3.json");
    }

    @Test
    void theTermsExportWithTheDelimiterAndFormatChosen() {
        ExportModel model = ExportModel.terms("body", tmp, tmp);

        model.setOptions(TermDelimiter.COMMA, TermExportFormat.FULL, null);

        assertThat(model.state()).isEqualTo(State.FORM);
        assertThat(model.submit("out.tsv"))
                .hasValue(new Request.Terms(new StartExportTermsParams(
                        "body",
                        tmp.resolve("out.tsv").toString(),
                        Optional.of(TermDelimiter.COMMA),
                        Optional.of(false),
                        Optional.of(TermExportFormat.FULL))));
        assertThat(model.file()).isEqualTo("out.tsv");
        assertThat(model.state()).isEqualTo(State.STARTING);
        assertThat(model.busy()).isTrue();
    }

    @Test
    void aBlankFileStartsNothing() {
        ExportModel model = ExportModel.terms("body", null, tmp);

        assertThat(model.submit("  ")).isEmpty();
        assertThat(model.state()).isEqualTo(State.FORM);
        assertThat(model.error()).isNull();
    }

    @Test
    void aFileThatExistsIsOverwrittenOnTheSecondSubmit() throws Exception {
        Files.writeString(tmp.resolve("doc.json"), "{}");
        ExportModel model = ExportModel.document(3, List.of(), true, null, tmp);

        assertThat(model.submit("doc.json")).isEmpty();
        assertThat(model.error().fallback()).isEqualTo("File exists: " + tmp.resolve("doc.json"));
        assertThat(model.asksToOverwrite()).isTrue();
        assertThat(model.state()).isEqualTo(State.FORM);
        assertThat(model.submit("doc.json"))
                .hasValue(new Request.Document(
                        3, true, new Target.File(tmp.resolve("doc.json").toString(), true)));
    }

    @Test
    void anotherFileAsksAgain() throws Exception {
        Files.writeString(tmp.resolve("doc.json"), "{}");
        ExportModel model = ExportModel.document(3, List.of(), true, null, tmp);
        model.submit("doc.json");

        assertThat(model.submit("./doc.json")).isEmpty();
        assertThat(model.asksToOverwrite())
                .as("asked anew for the file as typed")
                .isTrue();
        assertThat(model.file()).isEqualTo("./doc.json");
    }

    @Test
    void aDocumentIsNotWrittenIntoAnIndex() {
        Path index = tmp.resolve("index");
        ExportModel model = ExportModel.document(3, List.of(index.toString()), true, null, tmp);

        assertThat(model.submit(index.resolve("doc.json").toString())).isEmpty();
        assertThat(model.error()).isNotNull();
        assertThat(model.asksToOverwrite()).isFalse();
    }

    @Test
    void theIndexedTermsAreRebuiltOnlyWhereTheIndexCan() {
        ExportModel rebuilds = ExportModel.document(3, List.of(), true, null, null);
        rebuilds.setOptions(null, null, false);
        assertThat(rebuilds.toClipboard()).hasValue(new Request.Document(3, false, new Target.Clipboard()));

        ExportModel cannot = ExportModel.document(3, List.of(), false, null, null);
        assertThat(cannot.kind()).isEqualTo(new ExportModel.Kind.Document(3, false, List.of(), false));
        assertThat(ExportModel.terms("body", null, null).toClipboard()).isEmpty();
    }

    @Test
    void aTermsExportRunsOnceItsJobHasStartedUntilItIsWritten() {
        ExportModel model = ExportModel.terms("body", null, tmp);
        model.submit("out.tsv");

        assertThat(model.termsStarted(7)).isEmpty();
        assertThat(model.state()).isEqualTo(State.RUNNING);
        assertThat(model.termsJob()).isEqualTo(7L);

        model.termsProgress(7, new GetExportTermsResult(120, Optional.empty()));
        assertThat(model.termsWritten()).isEqualTo(120);

        model.termsProgress(7, new GetExportTermsResult(300, Optional.of(new ExportTermsResult("/w/out.tsv", 300, 9))));
        assertThat(model.state()).isEqualTo(State.DONE);
        assertThat(model.writtenPath()).isEqualTo("/w/out.tsv");
        assertThat(model.termsWritten()).isEqualTo(300);
        assertThat(model.termsJob()).isNull();
    }

    @Test
    void aJobThatStartsForAnExportNoLongerStartingIsCancelled() {
        ExportModel model = ExportModel.terms("body", null, tmp);
        model.submit("out.tsv");
        assertThat(model.cancel()).as("no job to cancel yet").isEmpty();

        assertThat(model.termsStarted(7)).hasValue(new Request.CancelTerms(7));
    }

    @Test
    void aDocumentExportRunsOnceItsRebuildHasBegun() {
        ExportModel model = ExportModel.document(3, List.of(), true, null, tmp);
        model.submit("doc.json");

        model.documentProgress(snapshot(ExportJob.State.LOADING, 0, null));
        assertThat(model.state()).isEqualTo(State.STARTING);
        assertThat(model.documentState()).isEqualTo(DocumentExportState.LOADING);

        model.documentProgress(snapshot(ExportJob.State.REBUILDING, 5, 40L));
        assertThat(model.state()).isEqualTo(State.RUNNING);
        assertThat(model.scanned()).isEqualTo(5);
        assertThat(model.total()).isEqualTo(40L);

        model.documentProgress(snapshot(ExportJob.State.WRITING, 40, 40L));
        assertThat(model.state()).isEqualTo(State.RUNNING);
        assertThat(model.documentState()).isEqualTo(DocumentExportState.WRITING);

        model.documentProgress(
                new ExportJob.Snapshot(ExportJob.State.DONE, 40, 40L, null, tmp.resolve("doc.json"), null, null));
        assertThat(model.state()).isEqualTo(State.DONE);
        assertThat(model.writtenPath()).isEqualTo(tmp.resolve("doc.json").toString());
        assertThat(model.copy()).isNull();
    }

    @Test
    void aCopyIsHandedOutOnce() {
        ExportModel model = ExportModel.document(3, List.of(), false, null, null);
        model.toClipboard();

        model.documentProgress(new ExportJob.Snapshot(ExportJob.State.WRITING, 0, null, null, null, null, null));
        assertThat(model.state()).as("no rebuild: the prompt stays busy").isEqualTo(State.STARTING);
        model.documentProgress(new ExportJob.Snapshot(ExportJob.State.DONE, 0, null, "{}", null, null, null));

        assertThat(model.state()).isEqualTo(State.DONE);
        assertThat(model.copy()).isEqualTo("{}");
        assertThat(model.copyBytes()).isEqualTo(2);
        model.copyTaken();
        assertThat(model.copy()).isNull();
        assertThat(model.copyBytes()).as("still in the words").isEqualTo(2);
    }

    @Test
    void aFailureBeforeTheExportRunsGoesBackToTheForm() {
        ExportModel model = ExportModel.document(3, List.of(), true, null, tmp);
        model.submit("doc.json");

        model.failed(Messages.verbatim("No document 3"));

        assertThat(model.state()).isEqualTo(State.FORM);
        assertThat(model.error().fallback()).isEqualTo("No document 3");
        assertThat(model.busy()).isFalse();
        assertThat(model.submit("doc.json")).as("can start again").isPresent();
    }

    @Test
    void aFailureOfTheRunningExportEndsIt() {
        ExportModel model = ExportModel.terms("body", null, tmp);
        model.submit("out.tsv");
        model.termsStarted(7);

        model.failed(Messages.verbatim("Disk full"));

        assertThat(model.state()).isEqualTo(State.FAILED);
        assertThat(model.error().fallback()).isEqualTo("Disk full");
        assertThat(model.termsJob()).isNull();
        assertThat(model.submit("out.tsv")).isEmpty();
    }

    @Test
    void aCancelStopsTheJobThatRuns() {
        ExportModel terms = ExportModel.terms("body", null, tmp);
        terms.submit("out.tsv");
        terms.termsStarted(7);
        assertThat(terms.cancel()).hasValue(new Request.CancelTerms(7));

        ExportModel document = ExportModel.document(3, List.of(), true, null, tmp);
        document.submit("doc.json");
        assertThat(document.cancel()).hasValue(new Request.CancelDocument());

        assertThat(ExportModel.terms("body", null, tmp).cancel())
                .as("in the form")
                .isEmpty();
    }

    @Test
    void aReopenStopsTheExportThatRuns() {
        ExportModel model = ExportModel.terms("body", null, tmp);
        model.submit("out.tsv");
        model.termsStarted(7);

        assertThat(model.reopened(true)).hasValue(new Request.CancelTerms(7));
        assertThat(model.state()).isEqualTo(State.FAILED);
        assertThat(model.error()).isEqualTo(ExportModel.REOPENED);
    }

    @Test
    void aReopenOfTheFormTakesWhetherTheIndexRebuilds() {
        ExportModel model = ExportModel.document(3, List.of(), true, null, tmp);

        assertThat(model.reopened(false)).isEmpty();

        assertThat(model.kind()).isEqualTo(new ExportModel.Kind.Document(3, false, List.of(), false));
        assertThat(model.state()).isEqualTo(State.FORM);
    }

    @Test
    void aStreamStartsOnlyFromTheFormAndOverwritesItsOwnFile() {
        ExportModel model = ExportModel.terms("body", null, tmp);

        Request request = model.stream("/cache/exports/export-1.part").orElseThrow();

        assertThat(request).isInstanceOf(Request.Terms.class);
        assertThat(((Request.Terms) request).params().overwrite()).hasValue(true);
        assertThat(model.streamed()).isTrue();
        assertThat(model.stream("/cache/exports/export-2.part"))
                .as("not while it starts")
                .isEmpty();
    }

    @Test
    void aStreamDoneCanBeLostAfterAllAndIsThenAFailure() {
        ExportModel model = ExportModel.terms("body", null, tmp);
        model.stream("/cache/exports/export-1.part");
        model.termsStarted(7);
        model.streamedDone(15);
        assertThat(model.streamedSize()).as("not before it is done").isNull();
        model.termsProgress(7, new GetExportTermsResult(2, Optional.of(new ExportTermsResult("/c/e.part", 2, 15))));

        model.streamedDone(15);
        assertThat(model.streamedSize()).isEqualTo(15L);
        model.streamLost(Messages.verbatim("gone"));

        assertThat(model.state()).isEqualTo(State.FAILED);
        assertThat(model.error()).isEqualTo(Messages.verbatim("gone"));
        assertThat(model.streamed()).isFalse();
        assertThat(model.streamedSize()).isNull();
        model.streamLost(Messages.verbatim("again"));
        assertThat(model.error()).as("lost once").isEqualTo(Messages.verbatim("gone"));
    }

    @Test
    void theOptionsChangeOnlyInTheForm() {
        ExportModel model = ExportModel.terms("body", null, tmp);
        model.submit("out.tsv");

        model.setOptions(TermDelimiter.SPACE, null, null);

        assertThat(model.kind())
                .isEqualTo(new ExportModel.Kind.Terms("body", TermDelimiter.TAB, TermExportFormat.LUKE));
    }
}
