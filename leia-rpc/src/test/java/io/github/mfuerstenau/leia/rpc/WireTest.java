package io.github.mfuerstenau.leia.rpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.export.DocumentExportState;
import io.github.mfuerstenau.leia.protocol.app.export.GetDocumentExportResult;
import io.github.mfuerstenau.leia.protocol.app.export.StartDocumentExportParams;
import io.github.mfuerstenau.leia.protocol.app.values.FormatValuesParams;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.search.Hit;
import io.github.mfuerstenau.leia.protocol.version.VersionParams;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** The JSON of the protocol's records on the wire (ADR 0138 §2). */
class WireTest {

    private static JsonNode json(String text) {
        return Wire.MAPPER.readTree(text);
    }

    @Test
    void leavesOutAnOptionalComponent() throws Exception {
        OpenIndexParams params = Wire.params(Methods.OPEN_INDEX, json("{\"path\":\"/data/index\"}"));

        assertThat(params).isEqualTo(new OpenIndexParams("/data/index"));
    }

    @Test
    void bindsAnOptionalComponentThatIsGivenOrNull() throws Exception {
        assertThat(Wire.params(Methods.OPEN_INDEX, json("{\"path\":\"/a\",\"directoryImpl\":\"NIO\"}"))
                        .directoryImpl())
                .contains(DirectoryImpl.NIO);
        assertThat(Wire.params(Methods.OPEN_INDEX, json("{\"path\":\"/a\",\"directoryImpl\":null}"))
                        .directoryImpl())
                .isEmpty();
    }

    @Test
    void takesNoParamsOrNullAsAnEmptyObject() throws Exception {
        assertThat(Wire.params(Methods.VERSION, null)).isEqualTo(new VersionParams());
        assertThat(Wire.params(Methods.VERSION, json("null"))).isEqualTo(new VersionParams());
        assertThat(Wire.params(Methods.VERSION, json("{}"))).isEqualTo(new VersionParams());
    }

    @Test
    void refusesParamsThatArentAnObject() {
        assertThatThrownBy(() -> Wire.params(Methods.VERSION, json("[]")))
                .isInstanceOf(Wire.BadParams.class)
                .hasMessage("The params must be an object");
    }

    @Test
    void namesEveryRequiredComponentThatIsMissingOrNull() {
        assertThatThrownBy(() -> Wire.params(Methods.OPEN_INDEX, json("{}")))
                .isInstanceOf(Wire.BadParams.class)
                .hasMessage("Missing params: path");
        assertThatThrownBy(() -> Wire.params(Methods.OPEN_INDEX, json("{\"path\":null}")))
                .hasMessage("Missing params: path");
        // A primitive, which Jackson would otherwise take as 0.
        assertThatThrownBy(() -> Wire.params(Methods.CANCEL_JOB, json("{}"))).hasMessage("Missing params: jobId");
    }

    @Test
    void namesAMissingComponentInsideListsAndRecords() {
        assertThatThrownBy(() -> Wire.params(
                        AppMethods.FORMAT_VALUES,
                        json("{\"numbers\":[{\"number\":1,\"encoding\":\"LONG\"},{\"number\":2}],\"points\":[]}")))
                .hasMessage("Missing params: numbers[1].encoding, infer");
    }

    @Test
    void refusesAnUnknownPropertyAndAWrongType() {
        assertThatThrownBy(() -> Wire.params(Methods.CANCEL_JOB, json("{\"jobId\":1,\"force\":true}")))
                .isInstanceOf(Wire.BadParams.class)
                .hasMessageContaining("force");
        assertThatThrownBy(() -> Wire.params(Methods.CANCEL_JOB, json("{\"jobId\":\"one\"}")))
                .isInstanceOf(Wire.BadParams.class);
    }

    @Test
    void bindsARecordWithSeveralConstructorsThroughItsCanonicalOne() throws Exception {
        StartDocumentExportParams params = Wire.params(
                AppMethods.START_DOCUMENT_EXPORT,
                json("{\"docId\":3,\"indexedTerms\":true,\"file\":\"/tmp/d.json\",\"overwrite\":false}"));

        assertThat(params).isEqualTo(new StartDocumentExportParams(3, true, Optional.of("/tmp/d.json"), false));
        assertThat(Wire.params(
                                AppMethods.START_DOCUMENT_EXPORT,
                                json("{\"docId\":3,\"indexedTerms\":false," + "\"overwrite\":false}"))
                        .file())
                .isEmpty();
    }

    @Test
    void bindsAFormatValuesBatch() throws Exception {
        FormatValuesParams params = Wire.params(
                AppMethods.FORMAT_VALUES,
                json("{\"numbers\":[{\"number\":7,\"encoding\":\"LONG\"}],\"points\":[],\"infer\":[]}"));

        assertThat(params.numbers()).hasSize(1);
        assertThat(params.numbers().getFirst().number()).isEqualTo(7);
    }

    @Test
    void leavesAnEmptyOptionalOutOfAResult() {
        JsonNode running = Wire.MAPPER.valueToTree(new GetDocumentExportResult(
                DocumentExportState.LOADING, 5, OptionalLong.of(9), Optional.empty(), Optional.empty()));

        assertThat(running.toString()).isEqualTo("{\"state\":\"LOADING\",\"scanned\":5,\"total\":9}");
    }

    @Test
    void writesANonFiniteScoreAsAStringThatReadsBack() {
        JsonNode hit = Wire.MAPPER.valueToTree(new Hit(4, Float.NaN, List.of(), List.of(), List.of()));

        assertThat(hit.get("score").asString()).isEqualTo("NaN");
        assertThat(Wire.MAPPER.treeToValue(hit, Hit.class).score()).isNaN();
    }

    @Test
    void writesAnErrorWithTheNameOfItsCode() {
        assertThat(Wire.error(json("7"), -32004, "No index is open", "NO_INDEX_OPEN")
                        .toString())
                .isEqualTo("{\"jsonrpc\":\"2.0\",\"id\":7,\"error\":{\"code\":-32004,"
                        + "\"message\":\"No index is open\",\"data\":{\"error\":\"NO_INDEX_OPEN\"}}}");
        assertThat(Wire.error(json("null"), -32700, "Parse error", null).toString())
                .isEqualTo("{\"jsonrpc\":\"2.0\",\"id\":null,\"error\":{\"code\":-32700,\"message\":\"Parse error\"}}");
    }

    @Test
    void writesAResponse() {
        assertThat(Wire.response(json("\"a\""), Wire.MAPPER.valueToTree(new JobParams(3)))
                        .toString())
                .isEqualTo("{\"jsonrpc\":\"2.0\",\"id\":\"a\",\"result\":{\"jobId\":3}}");
    }

    @Test
    void writesANotificationWithoutAnId() {
        JsonNode message = Wire.notification("sessionChanged", json("{\"session\":3,\"version\":17,\"closed\":false}"));

        assertThat(message.toString())
                .isEqualTo("{\"jsonrpc\":\"2.0\",\"method\":\"sessionChanged\","
                        + "\"params\":{\"session\":3,\"version\":17,\"closed\":false}}");
    }
}
