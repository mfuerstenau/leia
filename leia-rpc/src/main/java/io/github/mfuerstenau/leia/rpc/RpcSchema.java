package io.github.mfuerstenau.leia.rpc;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.AppNotifications;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeMap;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * The OpenRPC document of leia's methods (ADR 0139): every method of {@link Methods} and {@link
 * AppMethods} with its params and result, the records and enums as JSON Schemas in {@code
 * components.schemas}, and the error codes in {@code components.errors}; the client's notifications
 * (ADR 0140) in the extension {@code x-leia-notifications}, as OpenRPC has no place for them. It describes the binding of
 * {@link Wire} (ADR 0138 §3): a component that isn't optional is required, and a float that isn't
 * finite is a string.
 */
final class RpcSchema {

    /** The version of OpenRPC that the document follows. */
    static final String OPENRPC = "1.3.2";

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    private static final String REF_PREFIX = "#/components/schemas/";

    /** How Jackson writes a float or double that isn't finite. */
    private static final List<String> NOT_FINITE = List.of("NaN", "Infinity", "-Infinity");

    private static final Set<Class<?>> INT8 = Set.of(byte.class, Byte.class);
    private static final Set<Class<?>> INT16 = Set.of(short.class, Short.class);
    private static final Set<Class<?>> INT32 = Set.of(int.class, Integer.class, OptionalInt.class);
    private static final Set<Class<?>> INT64 = Set.of(long.class, Long.class, OptionalLong.class);
    private static final Set<Class<?>> FLOAT32 = Set.of(float.class, Float.class);
    private static final Set<Class<?>> FLOAT64 = Set.of(double.class, Double.class, OptionalDouble.class);

    /** JSON-RPC's own errors that leia sends, which have no {@link ErrorCode} (ADR 0138 §4). */
    private record JsonRpcError(String name, int code) {}

    private static final List<JsonRpcError> JSON_RPC_ERRORS = List.of(
            new JsonRpcError("PARSE_ERROR", Wire.PARSE_ERROR),
            new JsonRpcError("INVALID_REQUEST", Wire.INVALID_REQUEST),
            new JsonRpcError("METHOD_NOT_FOUND", Wire.METHOD_NOT_FOUND));

    /** The definitions by name, sorted, so that a new record changes the document in one place. */
    private final Map<String, ObjectNode> definitions = new TreeMap<>();

    /** The type of each definition, to refuse two types of one name. */
    private final Map<String, Class<?>> named = new HashMap<>();

    private RpcSchema() {}

    /**
     * The document of every method of {@link Methods} and {@link AppMethods}, and every notification
     * of {@link AppNotifications}, for leia {@code version}.
     */
    static ObjectNode document(String version) {
        return document(version, Methods.ALL, AppMethods.ALL, AppNotifications.ALL);
    }

    /**
     * The document of {@code server}'s and {@code client}'s methods, in that order, and of the
     * client's {@code notifications}.
     *
     * @throws IllegalArgumentException for a type that has no schema, or two types of one simple name
     */
    static ObjectNode document(
            String version,
            List<RpcMethod<?, ?>> server,
            List<RpcMethod<?, ?>> client,
            List<RpcNotification<?>> notifications) {
        RpcSchema schema = new RpcSchema();
        ObjectNode document = NODES.objectNode();
        document.put("openrpc", OPENRPC);
        ObjectNode info = document.putObject("info");
        info.put("title", "leia");
        info.put("version", version);
        ArrayNode methods = document.putArray("methods");
        server.forEach(method -> methods.add(schema.method(method, "server")));
        client.forEach(method -> methods.add(schema.method(method, "client")));
        ArrayNode notified = document.putArray("x-leia-notifications");
        notifications.forEach(notification -> notified.add(schema.notification(notification)));
        ObjectNode components = document.putObject("components");
        ObjectNode schemas = components.putObject("schemas");
        schema.definitions.forEach(schemas::set);
        components.set("errors", errors());
        return document;
    }

    private ObjectNode method(RpcMethod<?, ?> method, String side) {
        ObjectNode node = NODES.objectNode();
        node.put("name", method.name());
        node.put("paramStructure", "by-name");
        ArrayNode params = node.putArray("params");
        for (RecordComponent component : components(method.paramsType())) {
            ObjectNode param = params.addObject();
            param.put("name", component.getName());
            param.put("required", !Wire.optional(component.getGenericType()));
            param.set("schema", schema(component.getGenericType()));
        }
        ObjectNode result = node.putObject("result");
        result.put("name", method.resultType().getSimpleName());
        result.set("schema", schema(method.resultType()));
        // The params as one record too, for a generator that makes a type of each (ADR 0139).
        node.set("x-leia-params", schema(method.paramsType()));
        node.put("x-leia-side", side);
        return node;
    }

    /** A notification of the client's (ADR 0140): its name and its params record. */
    private ObjectNode notification(RpcNotification<?> notification) {
        ObjectNode node = NODES.objectNode();
        node.put("name", notification.name());
        components(notification.paramsType());
        node.set("params", schema(notification.paramsType()));
        node.put("x-leia-side", "client");
        return node;
    }

    private static RecordComponent[] components(Class<?> type) {
        RecordComponent[] components = type.getRecordComponents();
        if (components == null) {
            throw new IllegalArgumentException("No schema for " + type + ": params are a record");
        }
        return components;
    }

    /** The schema of a value of {@code type}: inline, or a {@code $ref} to its definition. */
    private ObjectNode schema(Type type) {
        Class<?> raw = Wire.raw(type);
        ObjectNode schema = NODES.objectNode();
        if (Wire.optional(type)) {
            if (type instanceof ParameterizedType optional) {
                return schema(optional.getActualTypeArguments()[0]);
            }
            // OptionalInt, OptionalLong, OptionalDouble: the number they hold.
        }
        if (raw == String.class) {
            schema.put("type", "string");
        } else if (raw == boolean.class || raw == Boolean.class) {
            schema.put("type", "boolean");
        } else if (INT8.contains(raw)) {
            schema.put("type", "integer");
            schema.put("format", "int8");
        } else if (INT16.contains(raw)) {
            schema.put("type", "integer");
            schema.put("format", "int16");
        } else if (INT32.contains(raw)) {
            schema.put("type", "integer");
            schema.put("format", "int32");
        } else if (INT64.contains(raw)) {
            schema.put("type", "integer");
            schema.put("format", "int64");
        } else if (FLOAT32.contains(raw)) {
            return ref(floatDefinition("Float32", "float", float.class));
        } else if (FLOAT64.contains(raw)) {
            return ref(floatDefinition("Float64", "double", double.class));
        } else if ((raw == List.class || raw == Set.class) && type instanceof ParameterizedType collection) {
            schema.put("type", "array");
            schema.set("items", schema(collection.getActualTypeArguments()[0]));
            if (raw == Set.class) {
                schema.put("uniqueItems", true);
            }
        } else if (raw == Map.class
                && type instanceof ParameterizedType map
                && map.getActualTypeArguments()[0] == String.class) {
            schema.put("type", "object");
            schema.set("additionalProperties", schema(map.getActualTypeArguments()[1]));
        } else if (raw.isEnum() || raw.isRecord()) {
            return ref(definition(raw));
        } else {
            throw new IllegalArgumentException("No schema for " + type);
        }
        return schema;
    }

    private static ObjectNode ref(String name) {
        ObjectNode ref = NODES.objectNode();
        ref.put("$ref", REF_PREFIX + name);
        return ref;
    }

    /** The name of the definition of enum or record {@code type}, defining it on first sight. */
    private String definition(Class<?> type) {
        String name = type.getSimpleName();
        Class<?> taken = named.putIfAbsent(name, type);
        if (taken != null) {
            if (taken != type) {
                throw new IllegalArgumentException("Two types named " + name + ": " + taken + " and " + type);
            }
            return name;
        }
        // In place before its components, so that a record that holds itself refers to itself.
        ObjectNode definition = NODES.objectNode();
        definitions.put(name, definition);
        if (type.isEnum()) {
            definition.put("type", "string");
            ArrayNode values = definition.putArray("enum");
            for (Object constant : type.getEnumConstants()) {
                values.add(((Enum<?>) constant).name());
            }
            return name;
        }
        definition.put("type", "object");
        ObjectNode properties = definition.putObject("properties");
        ArrayNode required = NODES.arrayNode();
        for (RecordComponent component : components(type)) {
            properties.set(component.getName(), schema(component.getGenericType()));
            if (!Wire.optional(component.getGenericType())) {
                required.add(component.getName());
            }
        }
        if (!required.isEmpty()) {
            definition.set("required", required);
        }
        definition.put("additionalProperties", false);
        return name;
    }

    /** A float of {@code format}, or the name of one that isn't finite (ADR 0138 §3). */
    private String floatDefinition(String name, String format, Class<?> type) {
        if (named.putIfAbsent(name, type) == null) {
            ObjectNode definition = NODES.objectNode();
            ArrayNode oneOf = definition.putArray("oneOf");
            ObjectNode number = oneOf.addObject();
            number.put("type", "number");
            number.put("format", format);
            ObjectNode notFinite = oneOf.addObject();
            notFinite.put("type", "string");
            ArrayNode values = notFinite.putArray("enum");
            NOT_FINITE.forEach(values::add);
            definitions.put(name, definition);
        }
        return name;
    }

    /** Every {@link ErrorCode}, with its name in {@code data.error}, then JSON-RPC's own. */
    private static ObjectNode errors() {
        ObjectNode errors = NODES.objectNode();
        for (ErrorCode code : ErrorCode.values()) {
            ObjectNode error = errors.putObject(code.name());
            error.put("code", code.code());
            error.put("message", code.name());
            error.putObject("data").put("error", code.name());
        }
        for (JsonRpcError own : JSON_RPC_ERRORS) {
            ObjectNode error = errors.putObject(own.name());
            error.put("code", own.code());
            error.put("message", own.name());
        }
        return errors;
    }
}
