package io.github.mfuerstenau.leia.i18n;

import io.github.mfuerstenau.leia.i18n.Ftl.Element;
import io.github.mfuerstenau.leia.i18n.Ftl.Expression;
import io.github.mfuerstenau.leia.i18n.Ftl.FunctionReference;
import io.github.mfuerstenau.leia.i18n.Ftl.MessageReference;
import io.github.mfuerstenau.leia.i18n.Ftl.Nested;
import io.github.mfuerstenau.leia.i18n.Ftl.NumberLiteral;
import io.github.mfuerstenau.leia.i18n.Ftl.Pattern;
import io.github.mfuerstenau.leia.i18n.Ftl.Placeable;
import io.github.mfuerstenau.leia.i18n.Ftl.Select;
import io.github.mfuerstenau.leia.i18n.Ftl.StringLiteral;
import io.github.mfuerstenau.leia.i18n.Ftl.TermReference;
import io.github.mfuerstenau.leia.i18n.Ftl.Text;
import io.github.mfuerstenau.leia.i18n.Ftl.VariableReference;
import io.github.mfuerstenau.leia.i18n.Ftl.Variant;
import org.jspecify.annotations.Nullable;

/** What leia's subset refuses of what Fluent parses (ADR 0155 §3), in document order. */
final class Subset {

    private Subset() {}

    /** The first construct of the pattern that the subset refuses, or null. */
    static @Nullable Reason check(Pattern pattern) {
        for (Element element : pattern.elements()) {
            if (element instanceof Placeable(Expression expression)) {
                Reason refused = check(expression, false);
                if (refused != null) {
                    return refused;
                }
            }
        }
        return null;
    }

    private static @Nullable Reason check(Expression expression, boolean selector) {
        return switch (expression) {
            case FunctionReference _ -> Reason.FUNCTION;
            case NumberLiteral _ -> Reason.NUMBER_LITERAL;
            case TermReference term ->
                term.arguments()
                        ? Reason.TERM_ARGUMENTS
                        : selector && term.attribute() != null ? Reason.TERM_ATTRIBUTE : null;
            case StringLiteral literal ->
                unescape(literal.raw()) == null ? Reason.SYNTAX : selector ? Reason.SELECTOR : null;
            case VariableReference _, MessageReference _ -> null;
            case Nested nested -> check(nested.expression(), false);
            case Select select -> check(select);
        };
    }

    private static @Nullable Reason check(Select select) {
        Reason refused = check(select.selector(), true);
        if (refused != null) {
            return refused;
        }
        if (select.variants().stream().noneMatch(Variant::fallback)) {
            return Reason.NO_DEFAULT;
        }
        for (Variant variant : select.variants()) {
            if (variant.number() && integer(variant.key()) == null) {
                return Reason.NUMBER_LITERAL;
            }
            refused = check(variant.value());
            if (refused != null) {
                return refused;
            }
        }
        return null;
    }

    /**
     * An integer's value: {@code -?[0-9]+} that a long holds, or null. No plus sign and no digits but
     * ASCII's, as leia-egui reads them too; a variant key and an argument's value alike.
     */
    static @Nullable Long integer(String text) {
        int start = text.startsWith("-") ? 1 : 0;
        if (start == text.length()) {
            return null;
        }
        for (int i = start; i < text.length(); i++) {
            if (text.charAt(i) < '0' || text.charAt(i) > '9') {
                return null;
            }
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * A string literal's value, or null for an escape the subset doesn't take: a braces' escape, which Fluent
     * still parses, and a code point that is a surrogate or beyond Unicode. The parser has already refused
     * every other escape.
     */
    static @Nullable String unescape(String raw) {
        StringBuilder value = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c != '\\') {
                value.append(c);
                continue;
            }
            char escaped = raw.charAt(++i);
            switch (escaped) {
                case '\\', '"' -> value.append(escaped);
                case 'u', 'U' -> {
                    int digits = escaped == 'u' ? 4 : 6;
                    int codePoint = Integer.parseInt(raw, i + 1, i + 1 + digits, 16);
                    if (codePoint > Character.MAX_CODE_POINT
                            || (codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE)) {
                        return null;
                    }
                    value.appendCodePoint(codePoint);
                    i += digits;
                }
                default -> {
                    return null;
                }
            }
        }
        return value.toString();
    }

    /**
     * Whether a {@code language-plural-*} is a rule of its category (ADR 0155 §5): {@code other} is
     * ignored, and any other category than CLDR's, a value with a placeable, or a rule that doesn't parse
     * breaks the file.
     */
    static @Nullable Reason checkPluralRule(String category, @Nullable Pattern value) {
        if (category.equals(PluralRules.OTHER)) {
            return null;
        }
        if (!PluralRules.CATEGORIES.contains(category) || value == null) {
            return Reason.PLURAL_RULE;
        }
        String rule = text(value);
        return rule == null || PluralRules.parse(rule) == null ? Reason.PLURAL_RULE : null;
    }

    /** A pattern of text alone as its text, or null if it has a placeable. */
    static @Nullable String text(Pattern pattern) {
        StringBuilder text = new StringBuilder();
        for (Element element : pattern.elements()) {
            if (!(element instanceof Text(String value))) {
                return null;
            }
            text.append(value);
        }
        return text.toString();
    }
}
