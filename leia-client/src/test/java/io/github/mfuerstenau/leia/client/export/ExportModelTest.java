package io.github.mfuerstenau.leia.client.export;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.export.ExportModel.Request;
import io.github.mfuerstenau.leia.client.export.ExportModel.Target;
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
 * The export prompts' model (ADR 0022, ADR 0030, ADR 0136): what is exported with its options, the
 * file, and the check of it before the export starts; the line editor and the drawing are the
 * frontend's.
 */
class ExportModelTest {

    @TempDir
    Path tmp;

    @Test
    void theTermsGoToAFileNamedAsLukeNamesIt() {
        assertThat(ExportModel.defaultFile("body", 1_791_369_000_000L)).isEqualTo("terms_body_20261007T103000Z.out");
        assertThat(ExportModel.defaultFile("a/b c", 0)).isEqualTo("terms_a_b_c_19700101T000000Z.out");
        assertThat(ExportModel.delimiterName(TermDelimiter.SPACE)).isEqualTo("space");
    }

    @Test
    void theTermsExportWithTheDelimiterAndFormatChosen() {
        ExportModel model = ExportModel.terms("body", tmp, tmp);
        model.setFile("out.tsv");

        model.nextOption();
        model.toggleFormat();

        assertThat(model.submit())
                .hasValue(new Request.Terms(new StartExportTermsParams(
                        "body",
                        tmp.resolve("out.tsv").toString(),
                        Optional.of(TermDelimiter.COMMA),
                        Optional.of(false),
                        Optional.of(TermExportFormat.FULL))));
    }

    @Test
    void aFileThatExistsIsOverwrittenOnTheSecondSubmit() throws Exception {
        Files.writeString(tmp.resolve("doc.json"), "{}");
        ExportModel model = ExportModel.document(3, List.of(), true, null, tmp);
        model.setFile("doc.json");

        assertThat(model.submit()).isEmpty();
        assertThat(model.error()).startsWith("File exists: ");
        assertThat(model.asksToOverwrite()).isTrue();
        assertThat(model.submit())
                .hasValue(new Request.Document(
                        3, true, new Target.File(tmp.resolve("doc.json").toString(), true)));

        // An edit asks again.
        model.setFile("doc.json ");
        assertThat(model.asksToOverwrite()).isFalse();
    }

    @Test
    void aDocumentIsNotWrittenIntoAnIndex() {
        Path index = tmp.resolve("index");
        ExportModel model = ExportModel.document(3, List.of(index.toString()), true, null, tmp);
        model.setFile(index.resolve("doc.json").toString());

        assertThat(model.submit()).isEmpty();
        assertThat(model.error()).isNotNull();
    }

    @Test
    void theIndexedTermsAreRebuiltOnlyWhereTheIndexCan() {
        ExportModel rebuilds = ExportModel.document(3, List.of(), true, null, null);
        assertThat(rebuilds.toClipboard()).hasValue(new Request.Document(3, true, new Target.Clipboard()));
        rebuilds.nextOption();
        assertThat(rebuilds.toClipboard()).hasValue(new Request.Document(3, false, new Target.Clipboard()));

        ExportModel cannot = ExportModel.document(3, List.of(), false, null, null);
        cannot.nextOption();
        assertThat(cannot.toClipboard()).hasValue(new Request.Document(3, false, new Target.Clipboard()));
        assertThat(ExportModel.terms("body", null, null).toClipboard()).isEmpty();
    }

    @Test
    void aFailedStartCanBeEditedAgain() {
        ExportModel model = ExportModel.terms("body", null, tmp);
        model.setBusy();
        assertThat(model.busy()).isTrue();

        model.setError("Cannot write");

        assertThat(model.busy()).isFalse();
        assertThat(model.error()).isEqualTo("Cannot write");
        assertThat(model.asksToOverwrite()).isFalse();
    }
}
