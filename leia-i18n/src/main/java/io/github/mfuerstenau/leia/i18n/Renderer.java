package io.github.mfuerstenau.leia.i18n;

import io.github.mfuerstenau.leia.i18n.Ftl.Element;
import io.github.mfuerstenau.leia.i18n.Ftl.Expression;
import io.github.mfuerstenau.leia.i18n.Ftl.Message;
import io.github.mfuerstenau.leia.i18n.Ftl.MessageReference;
import io.github.mfuerstenau.leia.i18n.Ftl.Nested;
import io.github.mfuerstenau.leia.i18n.Ftl.Pattern;
import io.github.mfuerstenau.leia.i18n.Ftl.Placeable;
import io.github.mfuerstenau.leia.i18n.Ftl.Select;
import io.github.mfuerstenau.leia.i18n.Ftl.StringLiteral;
import io.github.mfuerstenau.leia.i18n.Ftl.Term;
import io.github.mfuerstenau.leia.i18n.Ftl.TermReference;
import io.github.mfuerstenau.leia.i18n.Ftl.Text;
import io.github.mfuerstenau.leia.i18n.Ftl.VariableReference;
import io.github.mfuerstenau.leia.i18n.Ftl.Variant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Renders a message in a language (ADR 0155 §4, §5): a key and each reference it makes are looked up in
 * the language, then in English; the plural category comes from the rule of the language the message
 * came from, and numbers, sizes and dates are written as the chosen language writes them.
 */
final class Renderer {

    /** How deep references nest: a deeper one shows as {@code {id}}, as a cycle does. */
    static final int MAX_DEPTH = 10;

    private final Locales locales;
    private final List<String> chain;
    private final Format format;

    Renderer(Locales locales, Lang lang, Format format) {
        this.locales = locales;
        this.chain = lang.equals(Lang.EN) ? List.of(Lang.EN.code()) : List.of(lang.code(), Lang.EN.code());
        this.format = format;
    }

    /** A pattern found, and the language it came from. */
    private record Found(Pattern pattern, String code) {}

    /** The key's text, {@code id} or {@code id.attribute}, or empty if neither language has it. */
    Optional<String> render(String key, List<Arg> args) {
        Found found = message(key);
        if (found == null) {
            return Optional.empty();
        }
        Map<String, Arg> named = new LinkedHashMap<>();
        for (Arg arg : args) {
            named.putIfAbsent(arg.name(), arg);
        }
        Deque<String> stack = new ArrayDeque<>();
        stack.push(key);
        StringBuilder text = new StringBuilder();
        pattern(text, found, named, stack);
        return Optional.of(text.toString());
    }

    private @Nullable Found message(String key) {
        int dot = key.indexOf('.');
        String id = dot < 0 ? key : key.substring(0, dot);
        String attribute = dot < 0 ? null : key.substring(dot + 1);
        for (String code : chain) {
            Message message = locales.messages(code).get(id);
            if (message != null) {
                Pattern pattern = attribute == null
                        ? message.value()
                        : message.attributes().get(attribute);
                if (pattern != null) {
                    return new Found(pattern, code);
                }
            }
        }
        return null;
    }

    private @Nullable Found term(String id) {
        for (String code : chain) {
            Term term = locales.terms(code).get(id);
            if (term != null) {
                return new Found(term.value(), code);
            }
        }
        return null;
    }

    private void pattern(StringBuilder text, Found found, Map<String, Arg> args, Deque<String> stack) {
        for (Element element : found.pattern().elements()) {
            switch (element) {
                case Text(String value) -> text.append(value);
                case Placeable(Expression expression) -> expression(text, expression, found.code(), args, stack);
            }
        }
    }

    private void expression(
            StringBuilder text, Expression expression, String code, Map<String, Arg> args, Deque<String> stack) {
        switch (expression) {
            case StringLiteral literal -> text.append(Objects.requireNonNull(Subset.unescape(literal.raw())));
            case VariableReference(String name) -> {
                Arg arg = args.get(name);
                text.append(arg == null ? "{$" + name + "}" : argument(arg));
            }
            case MessageReference reference -> {
                String attribute = reference.attribute();
                String key = attribute == null ? reference.id() : reference.id() + "." + attribute;
                reference(text, key, message(key), args, stack);
            }
            case TermReference term -> reference(text, "-" + term.id(), term(term.id()), Map.of(), stack);
            case Nested nested -> expression(text, nested.expression(), code, args, stack);
            case Select select -> {
                Variant variant = variant(select, code, args);
                pattern(text, new Found(variant.value(), code), args, stack);
            }
            // Refused by the subset before a resource is kept.
            default -> throw new IllegalStateException("not in the subset: " + expression);
        }
    }

    private void reference(
            StringBuilder text, String key, @Nullable Found found, Map<String, Arg> args, Deque<String> stack) {
        if (found == null || stack.contains(key) || stack.size() > MAX_DEPTH) {
            text.append('{').append(key).append('}');
            return;
        }
        stack.push(key);
        pattern(text, found, args, stack);
        stack.pop();
    }

    /** As the language shows an argument; a number that isn't an integer verbatim. */
    String argument(Arg arg) {
        Long number = integer(arg.value());
        return switch (arg.kind()) {
            case TEXT -> arg.value();
            case NUMBER -> number == null ? arg.value() : format.count(number);
            case SIZE -> number == null ? arg.value() : format.size(number);
            case DATE -> number == null ? arg.value() : format.date(number);
            case KEY -> render(arg.value(), List.of()).orElse(arg.value());
        };
    }

    /**
     * The variant a select takes: on a number or size, the integer key equal to it, then its category by
     * the rule of the message's language; on anything else, the key as written equal to it; then the
     * default.
     */
    private Variant variant(Select select, String code, Map<String, Arg> args) {
        Variant fallback =
                select.variants().stream().filter(Variant::fallback).findFirst().orElseThrow();
        Arg arg = select.selector() instanceof VariableReference(String name) ? args.get(name) : null;
        if (arg == null) {
            return fallback;
        }
        Long number = arg.kind() == ArgKind.NUMBER || arg.kind() == ArgKind.SIZE ? integer(arg.value()) : null;
        if (number != null) {
            for (Variant variant : select.variants()) {
                if (variant.number() && number.equals(Subset.integer(variant.key()))) {
                    return variant;
                }
            }
            String category = locales.plural(new Lang(code)).category(number);
            for (Variant variant : select.variants()) {
                if (!variant.number() && variant.key().equals(category)) {
                    return variant;
                }
            }
            return fallback;
        }
        for (Variant variant : select.variants()) {
            if (variant.key().equals(arg.value())) {
                return variant;
            }
        }
        return fallback;
    }

    private static @Nullable Long integer(String value) {
        return Subset.integer(value);
    }
}
