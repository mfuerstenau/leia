package io.github.mfuerstenau.leia.i18n;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * A language's plural rule, from its {@code language.ftl} (ADR 0155 §5): CLDR's syntax, restricted to
 * integers, so that a rule copied from CLDR's chart works. For an integer, the operands {@code n} and
 * {@code i} are its absolute value and the others 0; everything from {@code @} on, CLDR's samples, is
 * ignored.
 */
final class PluralRules {

    /** The categories a rule can be given for, in the order they are tried. */
    static final List<String> CATEGORIES = List.of("zero", "one", "two", "few", "many");

    /** The category of every number no rule takes. */
    static final String OTHER = "other";

    /** A language without rules, which knows {@link #OTHER} alone. */
    static final PluralRules NONE = new PluralRules(Map.of());

    private static final Set<String> OPERANDS = Set.of("n", "i", "v", "w", "f", "t", "c", "e");

    private final Map<String, Condition> rules;

    private PluralRules(Map<String, Condition> rules) {
        this.rules = rules;
    }

    /** The rules of the categories given, each already checked by {@link #parse}. */
    static PluralRules of(Map<String, String> rules) {
        Map<String, Condition> parsed = new LinkedHashMap<>();
        for (String category : CATEGORIES) {
            String rule = rules.get(category);
            Condition condition = rule == null ? null : parse(rule);
            if (condition != null) {
                parsed.put(category, condition);
            }
        }
        return new PluralRules(parsed);
    }

    /** The category of an integer: the first whose rule holds, else {@link #OTHER}. */
    String category(long number) {
        // The absolute value, unsigned, so that Long.MIN_VALUE's is 2^63.
        long n = number < 0 ? -number : number;
        for (Map.Entry<String, Condition> rule : rules.entrySet()) {
            if (rule.getValue().test(n)) {
                return rule.getKey();
            }
        }
        return OTHER;
    }

    /** A condition over an integer's absolute value, as an unsigned long. */
    interface Condition {
        boolean test(long n);
    }

    /** A rule's condition, or null if it isn't one of the grammar. */
    static @Nullable Condition parse(String rule) {
        int samples = rule.indexOf('@');
        List<String> tokens = tokens(samples < 0 ? rule : rule.substring(0, samples));
        if (tokens == null || tokens.isEmpty()) {
            return null;
        }
        RuleParser parser = new RuleParser(tokens);
        Condition condition = parser.condition();
        return condition != null && parser.done() ? condition : null;
    }

    private static @Nullable List<String> tokens(String rule) {
        List<String> tokens = new ArrayList<>();
        int i = 0;
        while (i < rule.length()) {
            char c = rule.charAt(i);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                i++;
            } else if (c >= '0' && c <= '9') {
                int start = i;
                while (i < rule.length() && rule.charAt(i) >= '0' && rule.charAt(i) <= '9') {
                    i++;
                }
                tokens.add(rule.substring(start, i));
            } else if (c >= 'a' && c <= 'z') {
                int start = i;
                while (i < rule.length() && rule.charAt(i) >= 'a' && rule.charAt(i) <= 'z') {
                    i++;
                }
                tokens.add(rule.substring(start, i));
            } else if (rule.startsWith("..", i) || rule.startsWith("!=", i)) {
                tokens.add(rule.substring(i, i + 2));
                i += 2;
            } else if (c == ',' || c == '%' || c == '=') {
                tokens.add(String.valueOf(c));
                i++;
            } else {
                return null;
            }
        }
        return tokens;
    }

    /** condition = and ('or' and)*; and = relation ('and' relation)*. */
    private static final class RuleParser {

        private final List<String> tokens;
        private int at;

        RuleParser(List<String> tokens) {
            this.tokens = tokens;
        }

        boolean done() {
            return at == tokens.size();
        }

        @Nullable
        Condition condition() {
            List<Condition> any = new ArrayList<>();
            do {
                List<Condition> all = new ArrayList<>();
                do {
                    Condition relation = relation();
                    if (relation == null) {
                        return null;
                    }
                    all.add(relation);
                } while (take("and"));
                any.add(n -> all.stream().allMatch(c -> c.test(n)));
            } while (take("or"));
            return n -> any.stream().anyMatch(c -> c.test(n));
        }

        /** relation = operand ('%' value)? ('=' | '!=') range (',' range)*. */
        private @Nullable Condition relation() {
            String operand = next();
            if (operand == null || !OPERANDS.contains(operand)) {
                return null;
            }
            boolean integer = operand.equals("n") || operand.equals("i");
            long modulus = 0;
            if (take("%")) {
                Long value = value();
                if (value == null || value == 0) {
                    return null;
                }
                modulus = value;
            }
            boolean equal;
            if (take("=")) {
                equal = true;
            } else if (take("!=")) {
                equal = false;
            } else {
                return null;
            }
            List<long[]> ranges = new ArrayList<>();
            do {
                Long from = value();
                if (from == null) {
                    return null;
                }
                Long to = from;
                if (take("..")) {
                    to = value();
                    if (to == null) {
                        return null;
                    }
                }
                ranges.add(new long[] {from, to});
            } while (take(","));
            long mod = modulus;
            return n -> {
                long x = integer ? n : 0;
                if (mod != 0) {
                    x = Long.remainderUnsigned(x, mod);
                }
                long value = x;
                boolean in = ranges.stream()
                        .anyMatch(
                                r -> Long.compareUnsigned(value, r[0]) >= 0 && Long.compareUnsigned(value, r[1]) <= 0);
                return in == equal;
            };
        }

        private @Nullable Long value() {
            String token = next();
            if (token == null || !Character.isDigit(token.charAt(0))) {
                return null;
            }
            try {
                return Long.parseLong(token);
            } catch (NumberFormatException e) {
                return null;
            }
        }

        private @Nullable String next() {
            return at < tokens.size() ? tokens.get(at++) : null;
        }

        private boolean take(String token) {
            if (at < tokens.size() && tokens.get(at).equals(token)) {
                at++;
                return true;
            }
            return false;
        }
    }
}
