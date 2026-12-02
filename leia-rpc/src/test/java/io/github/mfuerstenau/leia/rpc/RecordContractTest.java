package io.github.mfuerstenau.leia.rpc;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.AppNotifications;
import java.lang.reflect.Constructor;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * The contract of every method's records on the wire (ADR 0138 §3, ADR 0139): its params and its
 * result, once with every component given and once with only the required ones, are written as the
 * schema says, and read back to what was written.
 */
class RecordContractTest {

    private static final JsonNode DOCUMENT = RpcSchema.document("0");
    private static final SchemaCheck CHECK = new SchemaCheck(DOCUMENT);

    /** How deep the fullest instance goes before its lists and optionals are empty, for the records that hold themselves. */
    private static final int MAX_DEPTH = 4;

    static Stream<RpcMethod<?, ?>> methods() {
        return Stream.concat(Methods.ALL.stream(), AppMethods.ALL.stream());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("methods")
    void theFullestParamsRoundTripAsTheSchemaSays(RpcMethod<?, ?> method) throws Exception {
        Object params = new Instances(true).of(method.paramsType());

        assertThat(params(method, params)).isEqualTo(params);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("methods")
    void theSmallestParamsRoundTripAsTheSchemaSays(RpcMethod<?, ?> method) throws Exception {
        Object params = new Instances(false).of(method.paramsType());

        assertThat(params(method, params)).isEqualTo(params);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("methods")
    void theFullestResultRoundTripsAsTheSchemaSays(RpcMethod<?, ?> method) {
        Object result = new Instances(true).of(method.resultType());

        assertThat(result(method, result)).isEqualTo(result);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("methods")
    void theSmallestResultRoundTripsAsTheSchemaSays(RpcMethod<?, ?> method) {
        Object result = new Instances(false).of(method.resultType());

        assertThat(result(method, result)).isEqualTo(result);
    }

    static Stream<RpcNotification<?>> notifications() {
        return AppNotifications.ALL.stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("notifications")
    void theFullestNotificationRoundTripsAsTheSchemaSays(RpcNotification<?> notification) {
        Object params = new Instances(true).of(notification.paramsType());

        assertThat(notified(notification, params)).isEqualTo(params);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("notifications")
    void theSmallestNotificationRoundTripsAsTheSchemaSays(RpcNotification<?> notification) {
        Object params = new Instances(false).of(notification.paramsType());

        assertThat(notified(notification, params)).isEqualTo(params);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("methods")
    void theServerFindsItByItsName(RpcMethod<?, ?> method) {
        assertThat(RpcServer.method(method.name())).contains(method);
    }

    /** {@code params} written, checked against the schema, and bound back as {@code leia --rpc} binds them. */
    private static Object params(RpcMethod<?, ?> method, Object params) throws Wire.BadParams {
        JsonNode json = written(method.paramsType(), params);
        return Wire.params(method, json);
    }

    /** {@code result} written, checked against the schema, and read back as a frontend reads it. */
    private static Object result(RpcMethod<?, ?> method, Object result) {
        JsonNode json = written(method.resultType(), result);
        return Wire.MAPPER.treeToValue(json, method.resultType());
    }

    /** A notification's {@code params} as {@link Wire#notification} writes them, checked, and read back as a frontend reads them. */
    private static Object notified(RpcNotification<?> notification, Object params) {
        JsonNode message = Wire.notification(notification.name(), Wire.MAPPER.valueToTree(params));
        assertThat(message.has("id")).isFalse();
        JsonNode json = written(notification.paramsType(), params);
        assertThat(message.get("params")).isEqualTo(json);
        return Wire.MAPPER.treeToValue(json, notification.paramsType());
    }

    private static JsonNode written(Class<?> type, Object value) {
        JsonNode json = Wire.MAPPER.valueToTree(value);
        ObjectNode ref = JsonNodeFactory.instance.objectNode();
        ref.put("$ref", "#/components/schemas/" + type.getSimpleName());
        assertThat(CHECK.check(ref, json)).as(json.toString()).isEmpty();
        return json;
    }

    /**
     * Records built by reflection: the fullest with every optional present and one element in each
     * list, set and map, or the smallest with the required components alone. Numbers count up, so
     * that no two components hold the same; the first float of the fullest is NaN, and a long lies
     * beyond an int.
     */
    private static final class Instances {
        private final boolean fullest;
        private int counter;
        private boolean nanGiven;

        Instances(boolean fullest) {
            this.fullest = fullest;
        }

        Object of(Class<?> type) {
            return value(type, 0);
        }

        private Object value(Type type, int depth) {
            Class<?> raw = Wire.raw(type);
            boolean deeper = fullest && depth < MAX_DEPTH;
            if (raw == Optional.class) {
                return deeper ? Optional.of(value(argument(type, 0), depth + 1)) : Optional.empty();
            }
            if (raw == OptionalInt.class) {
                return deeper ? OptionalInt.of(next()) : OptionalInt.empty();
            }
            if (raw == OptionalLong.class) {
                return deeper ? OptionalLong.of(Integer.MAX_VALUE + (long) next()) : OptionalLong.empty();
            }
            if (raw == OptionalDouble.class) {
                return deeper ? OptionalDouble.of(next() + 0.25) : OptionalDouble.empty();
            }
            if (raw == List.class) {
                return deeper ? List.of(value(argument(type, 0), depth + 1)) : List.of();
            }
            if (raw == Set.class) {
                return deeper ? Set.of(value(argument(type, 0), depth + 1)) : Set.of();
            }
            if (raw == Map.class) {
                return deeper ? Map.of("k" + next(), value(argument(type, 1), depth + 1)) : Map.of();
            }
            if (raw == String.class) {
                return "s" + next();
            }
            if (raw == boolean.class || raw == Boolean.class) {
                return next() % 2 == 0;
            }
            if (raw == byte.class || raw == Byte.class) {
                return (byte) -(next() % 100);
            }
            if (raw == short.class || raw == Short.class) {
                return (short) (next() + 1000);
            }
            if (raw == int.class || raw == Integer.class) {
                return next();
            }
            if (raw == long.class || raw == Long.class) {
                return Integer.MAX_VALUE + (long) next();
            }
            if (raw == float.class || raw == Float.class) {
                if (fullest && !nanGiven) {
                    nanGiven = true;
                    return Float.NaN;
                }
                return next() + 0.5f;
            }
            if (raw == double.class || raw == Double.class) {
                return next() + 0.25;
            }
            if (raw.isEnum()) {
                Object[] constants = raw.getEnumConstants();
                return constants[next() % constants.length];
            }
            if (raw.isRecord()) {
                return record(raw, depth);
            }
            throw new IllegalArgumentException("No value for " + type);
        }

        private Object record(Class<?> type, int depth) {
            RecordComponent[] components = type.getRecordComponents();
            Class<?>[] types =
                    Arrays.stream(components).map(RecordComponent::getType).toArray(Class<?>[]::new);
            Object[] args = Arrays.stream(components)
                    .map(component -> value(component.getGenericType(), depth + 1))
                    .toArray();
            try {
                Constructor<?> canonical = type.getDeclaredConstructor(types);
                return canonical.newInstance(args);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot build " + type, e);
            }
        }

        private int next() {
            return ++counter;
        }

        private static Type argument(Type type, int index) {
            return ((ParameterizedType) type).getActualTypeArguments()[index];
        }
    }
}
