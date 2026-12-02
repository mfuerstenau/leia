package io.github.mfuerstenau.leia.rpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.AppNotifications;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.core.util.DefaultIndenter;
import tools.jackson.core.util.DefaultPrettyPrinter;
import tools.jackson.core.util.Separators;
import tools.jackson.databind.JsonNode;

/**
 * The OpenRPC document of leia's methods (ADR 0139), pinned by {@code docs/rpc/leia.openrpc.json}:
 * a change to a method or a record shows there. On a mismatch, the document is in {@code
 * build/leia.openrpc.json}.
 */
class RpcSchemaTest {

    private static final JsonNode DOCUMENT = RpcSchema.document("0");

    private static JsonNode method(String name) {
        return StreamSupport.stream(DOCUMENT.path("methods").spliterator(), false)
                .filter(method -> method.path("name").asString().equals(name))
                .findFirst()
                .orElseThrow();
    }

    private static JsonNode schema(String name) {
        JsonNode schema = DOCUMENT.path("components").path("schemas").get(name);
        assertThat(schema).as(name).isNotNull();
        return schema;
    }

    private static JsonNode param(JsonNode method, String name) {
        return StreamSupport.stream(method.path("params").spliterator(), false)
                .filter(param -> param.path("name").asString().equals(name))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void isTheGoldenCopy() throws Exception {
        // ": " and \n on every platform, as the file has them.
        DefaultPrettyPrinter pretty = new DefaultPrettyPrinter(
                        Separators.createDefaultInstance().withObjectNameValueSpacing(Separators.Spacing.AFTER))
                .withObjectIndenter(new DefaultIndenter("  ", "\n"))
                .withArrayIndenter(new DefaultIndenter("  ", "\n"));
        String actual = Wire.MAPPER.writer().with(pretty).writeValueAsString(DOCUMENT) + "\n";
        Path golden = Path.of(System.getProperty("leia.test.rpc.schema"));
        String expected = Files.exists(golden) ? Files.readString(golden, StandardCharsets.UTF_8) : "";
        if (!actual.equals(expected)) {
            Files.writeString(Path.of("build/leia.openrpc.json"), actual);
        }

        assertThat(actual)
                .as("docs/rpc/leia.openrpc.json; the new one is in build/")
                .isEqualTo(expected);
    }

    @Test
    void isAnOpenRpcDocument() {
        assertThat(DOCUMENT.path("openrpc").asString()).isEqualTo("1.3.2");
        assertThat(DOCUMENT.path("info").toString()).isEqualTo("{\"title\":\"leia\",\"version\":\"0\"}");
    }

    @Test
    void listsEveryMethodOnceInOrderWithItsSide() {
        List<String> names = StreamSupport.stream(DOCUMENT.path("methods").spliterator(), false)
                .map(method -> method.path("name").asString())
                .toList();

        assertThat(names)
                .containsExactlyElementsOf(Stream.concat(Methods.ALL.stream(), AppMethods.ALL.stream())
                        .map(RpcMethod::name)
                        .toList());
        assertThat(method("openIndex").path("x-leia-side").asString()).isEqualTo("server");
        assertThat(method("getHistory").path("x-leia-side").asString()).isEqualTo("client");
        assertThat(method("openIndex").path("paramStructure").asString()).isEqualTo("by-name");
    }

    @Test
    void listsTheNotificationsWithTheirParams() {
        JsonNode notifications = DOCUMENT.path("x-leia-notifications");

        assertThat(StreamSupport.stream(notifications.spliterator(), false)
                        .map(notification -> notification.path("name").asString())
                        .toList())
                .containsExactlyElementsOf(
                        AppNotifications.ALL.stream().map(RpcNotification::name).toList());
        assertThat(notifications.get(0).toString())
                .isEqualTo("{\"name\":\"sessionChanged\","
                        + "\"params\":{\"$ref\":\"#/components/schemas/SessionChanged\"},\"x-leia-side\":\"client\"}");
        assertThat(schema("SessionChanged").path("required").toString())
                .isEqualTo("[\"session\",\"version\",\"closed\"]");
        assertThat(DOCUMENT.path("components")
                        .path("errors")
                        .path("SESSION_NOT_FOUND")
                        .path("code")
                        .asInt())
                .isEqualTo(-32022);
    }

    @Test
    void theNotificationsComeAfterTheMethods() {
        List<String> keys = StreamSupport.stream(DOCUMENT.propertyNames().spliterator(), false)
                .toList();

        assertThat(keys).containsExactly("openrpc", "info", "methods", "x-leia-notifications", "components");
    }

    @Test
    void aParamIsRequiredExactlyWhenItIsntOptional() {
        JsonNode open = method("openIndex");

        assertThat(param(open, "path").toString())
                .isEqualTo("{\"name\":\"path\",\"required\":true,\"schema\":{\"type\":\"string\"}}");
        assertThat(param(open, "directoryImpl").toString())
                .isEqualTo("{\"name\":\"directoryImpl\",\"required\":false,"
                        + "\"schema\":{\"$ref\":\"#/components/schemas/DirectoryImpl\"}}");
        assertThat(method("version").path("params").isEmpty()).isTrue();
        assertThat(open.path("x-leia-params").toString())
                .isEqualTo("{\"$ref\":\"#/components/schemas/OpenIndexParams\"}");
        assertThat(schema("OpenIndexParams").path("required").toString()).isEqualTo("[\"path\"]");
        assertThat(method("openIndex").path("result").toString())
                .isEqualTo(
                        "{\"name\":\"OpenIndexResult\",\"schema\":{\"$ref\":\"#/components/schemas/OpenIndexResult\"}}");
    }

    @Test
    void aRecordIsAClosedObjectOfItsComponents() {
        JsonNode opened = schema("OpenIndexResult");

        assertThat(opened.path("type").asString()).isEqualTo("object");
        assertThat(opened.path("additionalProperties").asBoolean(true)).isFalse();
        assertThat(opened.path("required").toString())
                .isEqualTo("[\"path\",\"mode\",\"indexes\",\"skipped\",\"features\",\"luceneRuntime\"]");
        assertThat(opened.path("properties").path("numDocs").toString())
                .isEqualTo("{\"type\":\"integer\",\"format\":\"int32\"}");
        assertThat(opened.path("properties").path("features").toString())
                .isEqualTo("{\"type\":\"array\",\"items\":{\"$ref\":\"#/components/schemas/Feature\"},"
                        + "\"uniqueItems\":true}");
        assertThat(schema("Commit").path("properties").path("userData").toString())
                .isEqualTo("{\"type\":\"object\",\"additionalProperties\":{\"type\":\"string\"}}");
        assertThat(schema("JobParams").path("properties").path("jobId").toString())
                .isEqualTo("{\"type\":\"integer\",\"format\":\"int64\"}");
    }

    @Test
    void anEnumIsItsConstantsNames() {
        assertThat(schema("DirectoryImpl").toString())
                .isEqualTo("{\"type\":\"string\",\"enum\":[\"FS\",\"MMAP\",\"NIO\"]}");
    }

    @Test
    void aRecordThatHoldsItselfRefersToItself() {
        assertThat(schema("Explanation").path("properties").path("details").toString())
                .isEqualTo("{\"type\":\"array\",\"items\":{\"$ref\":\"#/components/schemas/Explanation\"}}");
    }

    @Test
    void aFloatIsANumberOrTheNameOfOneThatIsntFinite() {
        assertThat(schema("Hit").path("properties").path("score").toString())
                .isEqualTo("{\"$ref\":\"#/components/schemas/Float32\"}");
        assertThat(schema("Float32").toString())
                .isEqualTo("{\"oneOf\":[{\"type\":\"number\",\"format\":\"float\"},"
                        + "{\"type\":\"string\",\"enum\":[\"NaN\",\"Infinity\",\"-Infinity\"]}]}");
        assertThat(schema("Float64").path("oneOf").get(0).toString())
                .isEqualTo("{\"type\":\"number\",\"format\":\"double\"}");
    }

    @Test
    void listsEveryErrorCodeAndJsonRpcsOwn() {
        JsonNode errors = DOCUMENT.path("components").path("errors");

        for (ErrorCode code : ErrorCode.values()) {
            assertThat(errors.path(code.name()).toString())
                    .isEqualTo("{\"code\":" + code.code() + ",\"message\":\"" + code.name()
                            + "\",\"data\":{\"error\":\"" + code.name() + "\"}}");
        }
        assertThat(errors.path("PARSE_ERROR").toString()).isEqualTo("{\"code\":-32700,\"message\":\"PARSE_ERROR\"}");
        assertThat(errors.path("INVALID_REQUEST").path("code").asInt()).isEqualTo(-32600);
        assertThat(errors.path("METHOD_NOT_FOUND").path("code").asInt()).isEqualTo(-32601);
    }

    /** A record with a component that has no schema. */
    record Untyped(Object value) {}

    record Named(String value) {}

    /** A second record named {@code Named}. */
    static final class Other {
        record Named(int value) {}

        private Other() {}
    }

    record Both(Named one, Other.Named two) {}

    @Test
    void refusesATypeItHasNoSchemaFor() {
        RpcMethod<Untyped, Untyped> untyped = new RpcMethod<>("untyped", Untyped.class, Untyped.class);

        assertThatThrownBy(() -> RpcSchema.document("0", List.of(untyped), List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("No schema for class java.lang.Object");
    }

    @Test
    void refusesTwoTypesOfOneName() {
        RpcMethod<Both, Both> both = new RpcMethod<>("both", Both.class, Both.class);

        assertThatThrownBy(() -> RpcSchema.document("0", List.of(both), List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Two types named Named");
    }
}
