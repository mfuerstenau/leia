package io.github.mfuerstenau.leia.rpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** The test-only checker of the schema's subset, which the contract tests rely on. */
class SchemaCheckTest {

    private static final JsonNode DOCUMENT = json("""
            {"components": {"schemas": {
              "Kind": {"type": "string", "enum": ["A", "B"]},
              "Float32": {"oneOf": [{"type": "number", "format": "float"},
                                    {"type": "string", "enum": ["NaN", "Infinity", "-Infinity"]}]},
              "Item": {"type": "object",
                       "properties": {"name": {"type": "string"},
                                      "count": {"type": "integer", "format": "int32"},
                                      "kind": {"$ref": "#/components/schemas/Kind"},
                                      "score": {"$ref": "#/components/schemas/Float32"},
                                      "tags": {"type": "array", "items": {"type": "string"}, "uniqueItems": true},
                                      "attributes": {"type": "object", "additionalProperties": {"type": "string"}},
                                      "children": {"type": "array", "items": {"$ref": "#/components/schemas/Item"}}},
                       "required": ["name", "count"],
                       "additionalProperties": false}}}}""");

    private static final JsonNode ITEM = json("{\"$ref\": \"#/components/schemas/Item\"}");

    private final SchemaCheck check = new SchemaCheck(DOCUMENT);

    private static JsonNode json(String text) {
        return Wire.MAPPER.readTree(text);
    }

    @Test
    void acceptsAValueThatFits() {
        assertThat(check.check(
                        ITEM,
                        json("{\"name\":\"a\",\"count\":1,\"kind\":\"B\",\"score\":\"NaN\",\"tags\":[\"x\",\"y\"],"
                                + "\"attributes\":{\"k\":\"v\"},\"children\":[{\"name\":\"b\",\"count\":2,"
                                + "\"score\":1.5}]}")))
                .isEmpty();
    }

    @Test
    void namesAMissingRequiredPropertyAndOneThatIsntDeclared() {
        assertThat(check.check(ITEM, json("{\"name\":\"a\",\"extra\":true}")))
                .containsExactly("$: missing count", "$.extra: not a property");
    }

    @Test
    void namesAWrongTypeAnEnumValueAndANumberOutOfItsFormat() {
        assertThat(check.check(
                        ITEM,
                        json("{\"name\":1,\"count\":3000000000,\"kind\":\"C\",\"score\":\"high\","
                                + "\"tags\":[\"x\",\"x\"],\"attributes\":{\"k\":1}}")))
                .containsExactly(
                        "$.name: not string: 1",
                        "$.count: not integer (int32): 3000000000",
                        "$.kind: not one of [\"A\",\"B\"]: \"C\"",
                        "$.score: matches 0 of oneOf, not 1: \"high\"",
                        "$.tags: \"x\" twice",
                        "$.attributes.k: not string: 1");
    }

    @Test
    void looksIntoTheItemsOfAnArrayAndFollowsARefToItself() {
        assertThat(check.check(ITEM, json("{\"name\":\"a\",\"count\":1,\"children\":[{\"name\":\"b\"}]}")))
                .containsExactly("$.children[0]: missing count");
    }

    @Test
    void refusesAKeywordItDoesntKnow() {
        assertThatThrownBy(() -> check.check(json("{\"type\":\"string\",\"pattern\":\"a+\"}"), json("\"a\"")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown keyword pattern at $");
    }
}
