package io.github.mfuerstenau.leia.rpc;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import java.io.Serial;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * The JSON of {@code leia --rpc} (ADR 0138): the protocol's records as JSON objects, and the
 * JSON-RPC 2.0 envelope around them.
 *
 * <p>A component that is {@code Optional}, {@code OptionalInt}, {@code OptionalLong} or {@code
 * OptionalDouble} may be left out, or be {@code null}, and an empty one is left out of a result;
 * every other component is required (AGENTS.md, hard rule 3), which {@link #missing} checks before
 * Jackson binds the params, since Jackson would take a missing one as {@code null} or {@code 0}.
 */
final class Wire {

    /** Unknown properties and {@code null} for a primitive fail; empty optionals are left out. */
    static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .disable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
            .changeDefaultPropertyInclusion(inclusion -> inclusion.withValueInclusion(JsonInclude.Include.NON_ABSENT))
            .build();

    /** JSON-RPC's own errors, for what isn't a request of a method leia has (ADR 0138 §3). */
    static final int PARSE_ERROR = -32700;

    static final int INVALID_REQUEST = -32600;
    static final int METHOD_NOT_FOUND = -32601;

    private static final Set<Class<?>> OPTIONALS =
            Set.of(Optional.class, OptionalInt.class, OptionalLong.class, OptionalDouble.class);

    private Wire() {}

    /** Params that can't be bound to the method's record: the message says why. */
    static final class BadParams extends Exception {

        @Serial
        private static final long serialVersionUID = 1L;

        BadParams(String message) {
            super(message);
        }

        /** The message, which the constructor takes. */
        @Override
        public String getMessage() {
            return Objects.requireNonNullElse(super.getMessage(), "Bad params");
        }
    }

    /**
     * The params record of {@code method} from {@code params}; none, or {@code null}, is an empty
     * object.
     *
     * @throws BadParams if they aren't an object, a required component is missing or {@code null},
     *     or Jackson can't bind them, such as for an unknown property or a wrong type
     */
    static <P> P params(RpcMethod<P, ?> method, @Nullable JsonNode params) throws BadParams {
        JsonNode given = params == null || params.isNull() ? MAPPER.createObjectNode() : params;
        if (!given.isObject()) {
            throw new BadParams("The params must be an object");
        }
        List<String> missing = missing(method.paramsType(), given);
        if (!missing.isEmpty()) {
            throw new BadParams("Missing params: " + String.join(", ", missing));
        }
        try {
            return MAPPER.treeToValue(given, method.paramsType());
        } catch (JacksonException e) {
            throw new BadParams("Bad params: " + e.getOriginalMessage());
        }
    }

    /**
     * The paths of the required components that {@code json} lacks or has as {@code null}, for a
     * value of {@code type}, looking into records, lists, sets and maps; a value of the wrong kind is
     * left to Jackson.
     */
    static List<String> missing(Type type, JsonNode json) {
        List<String> missing = new ArrayList<>();
        missing(type, json, "", missing);
        return missing;
    }

    private static void missing(Type type, JsonNode json, String path, List<String> missing) {
        Class<?> raw = raw(type);
        if (raw.isRecord() && json.isObject()) {
            for (RecordComponent component : raw.getRecordComponents()) {
                String at = path.isEmpty() ? component.getName() : path + "." + component.getName();
                JsonNode value = json.get(component.getName());
                Type componentType = component.getGenericType();
                if (optional(componentType)) {
                    if (value != null && !value.isNull() && componentType instanceof ParameterizedType optional) {
                        missing(optional.getActualTypeArguments()[0], value, at, missing);
                    }
                } else if (value == null || value.isNull()) {
                    missing.add(at);
                } else {
                    missing(componentType, value, at, missing);
                }
            }
        } else if (Collection.class.isAssignableFrom(raw)
                && json.isArray()
                && type instanceof ParameterizedType collection) {
            Type element = collection.getActualTypeArguments()[0];
            for (int i = 0; i < json.size(); i++) {
                missing(element, json.get(i), path + "[" + i + "]", missing);
            }
        } else if (Map.class.isAssignableFrom(raw) && json.isObject() && type instanceof ParameterizedType map) {
            Type value = map.getActualTypeArguments()[1];
            json.properties().forEach(entry -> missing(value, entry.getValue(), path + "." + entry.getKey(), missing));
        }
    }

    /**
     * Whether a component of {@code type} is optional: an {@code Optional}, {@code OptionalInt},
     * {@code OptionalLong} or {@code OptionalDouble}, which the binding and the schema leave out of
     * what is required (ADR 0138 §3, ADR 0139).
     */
    static boolean optional(Type type) {
        return OPTIONALS.contains(raw(type));
    }

    /** The class of {@code type}, without its type arguments; {@code Object} for a type variable. */
    static Class<?> raw(Type type) {
        if (type instanceof Class<?> plain) {
            return plain;
        }
        if (type instanceof ParameterizedType parameterized && parameterized.getRawType() instanceof Class<?> raw) {
            return raw;
        }
        return Object.class;
    }

    /** The answer to the request {@code id}: its {@code result}. */
    static ObjectNode response(JsonNode id, JsonNode result) {
        ObjectNode message = envelope(id);
        message.set("result", result);
        return message;
    }

    /** The notification {@code method} with its {@code params}, without an {@code id} (ADR 0140). */
    static ObjectNode notification(String method, JsonNode params) {
        ObjectNode message = MAPPER.createObjectNode();
        message.put("jsonrpc", "2.0");
        message.put("method", method);
        message.set("params", params);
        return message;
    }

    /**
     * The answer to the request {@code id} as an error.
     *
     * @param name the name of leia's {@code ErrorCode}, as {@code data.error}; null for JSON-RPC's
     *     own errors, which have none
     */
    static ObjectNode error(JsonNode id, int code, String message, @Nullable String name) {
        ObjectNode answer = envelope(id);
        ObjectNode error = answer.putObject("error");
        error.put("code", code);
        error.put("message", message);
        if (name != null) {
            error.putObject("data").put("error", name);
        }
        return answer;
    }

    private static ObjectNode envelope(JsonNode id) {
        ObjectNode message = MAPPER.createObjectNode();
        message.put("jsonrpc", "2.0");
        message.set("id", id);
        return message;
    }
}
