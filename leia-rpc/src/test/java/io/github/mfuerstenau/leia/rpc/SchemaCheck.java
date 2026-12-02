package io.github.mfuerstenau.leia.rpc;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;

/**
 * Checks a JSON value against a schema of the subset that {@link RpcSchema} writes (ADR 0139):
 * {@code $ref} into {@code components.schemas}, {@code oneOf}, {@code type}, {@code format}, {@code
 * enum}, {@code properties}, {@code required}, {@code additionalProperties}, {@code items} and
 * {@code uniqueItems}. Any other keyword fails, so that the checker and the generator stay in step.
 */
final class SchemaCheck {

    private static final String REF_PREFIX = "#/components/schemas/";

    private static final Set<String> KEYWORDS = Set.of(
            "$ref",
            "oneOf",
            "type",
            "format",
            "enum",
            "properties",
            "required",
            "additionalProperties",
            "items",
            "uniqueItems");

    private final JsonNode schemas;

    /** @param document the OpenRPC document whose {@code components.schemas} a {@code $ref} names */
    SchemaCheck(JsonNode document) {
        this.schemas = document.path("components").path("schemas");
    }

    /** Where {@code value} breaks {@code schema}, as paths from {@code $} with what is wrong; empty if nowhere. */
    List<String> check(JsonNode schema, JsonNode value) {
        List<String> problems = new ArrayList<>();
        check(schema, value, "$", problems);
        return problems;
    }

    private void check(JsonNode schema, JsonNode value, String path, List<String> problems) {
        for (String keyword : schema.propertyNames()) {
            if (!KEYWORDS.contains(keyword)) {
                throw new IllegalArgumentException("Unknown keyword " + keyword + " at " + path);
            }
        }
        JsonNode ref = schema.get("$ref");
        if (ref != null) {
            String target = ref.asString();
            if (!target.startsWith(REF_PREFIX) || !schemas.has(target.substring(REF_PREFIX.length()))) {
                problems.add(path + ": no schema " + target);
                return;
            }
            check(schemas.get(target.substring(REF_PREFIX.length())), value, path, problems);
            return;
        }
        JsonNode oneOf = schema.get("oneOf");
        if (oneOf != null) {
            int matched = 0;
            for (JsonNode alternative : oneOf) {
                if (check(alternative, value).isEmpty()) {
                    matched++;
                }
            }
            if (matched != 1) {
                problems.add(path + ": matches " + matched + " of oneOf, not 1: " + value);
            }
            return;
        }
        JsonNode type = schema.get("type");
        if (type != null && !hasType(type.asString(), schema.path("format").asString(""), value)) {
            problems.add(path + ": not " + type.asString() + formatOf(schema) + ": " + value);
            return;
        }
        JsonNode values = schema.get("enum");
        if (values != null && !contains(values, value)) {
            problems.add(path + ": not one of " + values + ": " + value);
        }
        if (value.isObject()) {
            object(schema, value, path, problems);
        } else if (value.isArray()) {
            array(schema, value, path, problems);
        }
    }

    private void object(JsonNode schema, JsonNode value, String path, List<String> problems) {
        JsonNode properties = schema.path("properties");
        for (JsonNode required : schema.path("required")) {
            if (!value.has(required.asString())) {
                problems.add(path + ": missing " + required.asString());
            }
        }
        JsonNode additional = schema.get("additionalProperties");
        for (Map.Entry<String, JsonNode> property : value.properties()) {
            String at = path + "." + property.getKey();
            JsonNode declared = properties.get(property.getKey());
            if (declared != null) {
                check(declared, property.getValue(), at, problems);
            } else if (additional != null && additional.isObject()) {
                check(additional, property.getValue(), at, problems);
            } else if (additional != null && additional.isBoolean() && !additional.asBoolean()) {
                problems.add(at + ": not a property");
            }
        }
    }

    private void array(JsonNode schema, JsonNode value, String path, List<String> problems) {
        JsonNode items = schema.get("items");
        if (items != null) {
            for (int i = 0; i < value.size(); i++) {
                check(items, value.get(i), path + "[" + i + "]", problems);
            }
        }
        if (schema.path("uniqueItems").asBoolean(false)) {
            Set<JsonNode> seen = new HashSet<>();
            for (JsonNode item : value) {
                if (!seen.add(item)) {
                    problems.add(path + ": " + item + " twice");
                }
            }
        }
    }

    private static boolean hasType(String type, String format, JsonNode value) {
        return switch (type) {
            case "object" -> value.isObject();
            case "array" -> value.isArray();
            case "string" -> value.isString();
            case "boolean" -> value.isBoolean();
            case "number" -> value.isNumber();
            case "integer" -> value.isIntegralNumber() && inRange(format, value);
            default -> throw new IllegalArgumentException("Unknown type " + type);
        };
    }

    private static boolean inRange(String format, JsonNode value) {
        if (!value.canConvertToLong()) {
            return false;
        }
        long number = value.longValue();
        return switch (format) {
            case "int8" -> number >= Byte.MIN_VALUE && number <= Byte.MAX_VALUE;
            case "int16" -> number >= Short.MIN_VALUE && number <= Short.MAX_VALUE;
            case "int32" -> number >= Integer.MIN_VALUE && number <= Integer.MAX_VALUE;
            case "int64", "" -> true;
            default -> throw new IllegalArgumentException("Unknown format " + format);
        };
    }

    private static boolean contains(JsonNode values, JsonNode value) {
        for (JsonNode candidate : values) {
            if (candidate.equals(value)) {
                return true;
            }
        }
        return false;
    }

    private static String formatOf(JsonNode schema) {
        return schema.has("format") ? " (" + schema.get("format").asString() + ")" : "";
    }
}
