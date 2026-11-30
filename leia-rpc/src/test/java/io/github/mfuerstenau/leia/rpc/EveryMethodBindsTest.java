package io.github.mfuerstenau.leia.rpc;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * The params of every method of {@link Methods} and {@link AppMethods} bind from their smallest JSON,
 * the required components alone, and write back to it (ADR 0138 §2). The full contract tests, every
 * record of params and results with each component given, are Stage 3.4's.
 */
class EveryMethodBindsTest {

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    static Stream<RpcMethod<?, ?>> methods() {
        return Stream.concat(Methods.ALL.stream(), AppMethods.ALL.stream());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("methods")
    void bindsItsSmallestParams(RpcMethod<?, ?> method) throws Exception {
        JsonNode smallest = smallest(method.paramsType());

        Object params = Wire.params(method, smallest);

        assertThat(params).isInstanceOf(method.paramsType());
        JsonNode written = Wire.MAPPER.valueToTree(params);
        assertThat(written.toString()).isEqualTo(smallest.toString());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("methods")
    void namesNoServersAndClientsMethodTwice(RpcMethod<?, ?> method) {
        assertThat(RpcServer.method(method.name())).contains(method);
    }

    /** The JSON of a value of {@code type} with what is required and nothing else. */
    private static JsonNode smallest(Type type) {
        Class<?> raw = raw(type);
        if (raw.isRecord()) {
            ObjectNode object = NODES.objectNode();
            for (RecordComponent component : raw.getRecordComponents()) {
                Class<?> componentType = component.getType();
                if (!List.of(Optional.class, OptionalInt.class, OptionalLong.class, OptionalDouble.class)
                        .contains(componentType)) {
                    object.set(component.getName(), smallest(component.getGenericType()));
                }
            }
            return object;
        }
        if (raw.isEnum()) {
            return NODES.stringNode(raw.getEnumConstants()[0].toString());
        }
        if (Collection.class.isAssignableFrom(raw)) {
            return NODES.arrayNode();
        }
        if (Map.class.isAssignableFrom(raw)) {
            return NODES.objectNode();
        }
        if (raw == String.class) {
            return NODES.stringNode("x");
        }
        if (raw == boolean.class || raw == Boolean.class) {
            return NODES.booleanNode(false);
        }
        if (raw == float.class || raw == double.class || raw == Float.class || raw == Double.class) {
            return NODES.numberNode(1.5);
        }
        if (raw.isPrimitive() || Number.class.isAssignableFrom(raw)) {
            return NODES.numberNode(1);
        }
        throw new AssertionError("No JSON for " + type);
    }

    private static Class<?> raw(Type type) {
        if (type instanceof Class<?> plain) {
            return plain;
        }
        return (Class<?>) ((ParameterizedType) type).getRawType();
    }
}
