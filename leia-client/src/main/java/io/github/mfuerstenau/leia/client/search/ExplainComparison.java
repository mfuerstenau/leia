package io.github.mfuerstenau.leia.client.search;

import io.github.mfuerstenau.leia.protocol.search.Explanation;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Two explanations of one query compared by top-level clause (ADR 0161): each document's score, the
 * difference, and a row per clause, matched by its label. The values are Lucene's texts, and the
 * differences are computed in decimal from them, so that neither gains digits.
 *
 * @param pinnedScore the pinned document's score, as its explanation writes it
 * @param shownScore the shown document's score
 * @param difference {@code pinned − shown}, with a {@code +} when positive
 * @param clauses a row per top-level clause, in the pinned explanation's order, then the shown one's
 */
public record ExplainComparison(String pinnedScore, String shownScore, String difference, List<Clause> clauses) {

    public ExplainComparison {
        clauses = List.copyOf(clauses);
    }

    /**
     * A top-level clause on either side.
     *
     * @param clause its label: the query it stands for, such as {@code body:lamp}
     * @param pinned its value in the pinned explanation; null if it doesn't match there
     * @param shown its value in the shown explanation; null if it doesn't match there
     * @param difference {@code pinned − shown}, a missing value counting as 0
     */
    public record Clause(
            String clause,
            @Nullable String pinned,
            @Nullable String shown,
            String difference) {

        /** Whether the clause matches on one side only. */
        public boolean oneSided() {
            return pinned == null || shown == null;
        }
    }

    /** A weight's query and document, Lucene 3's {@code fieldWeight} too: the query is what is before the last {@code in N}. */
    private static final Pattern WEIGHT = Pattern.compile("^(?:field)?[wW]eight\\((.*) in -?\\d+\\).*", Pattern.DOTALL);

    /** A boolean query's clause that decided a failure, or Lucene 10's optional clause that didn't match. */
    private static final Pattern CLAUSE = Pattern.compile(
            "^(?:no match on required clause|no match on optional clause|match on prohibited clause) \\((.*)\\)$",
            Pattern.DOTALL);

    private static final Pattern DOCUMENT = Pattern.compile(" in -?\\d+(?=\\))");

    /** {@code pinned} against {@code shown}: their scores, and their top-level clauses side by side. */
    public static ExplainComparison of(Explanation pinned, Explanation shown) {
        Map<String, String> pinnedClauses = values(pinned);
        Map<String, String> shownClauses = values(shown);
        List<String> labels = new ArrayList<>(pinnedClauses.keySet());
        shownClauses.keySet().stream().filter(label -> !labels.contains(label)).forEach(labels::add);
        List<Clause> clauses = labels.stream()
                .map(label -> {
                    String p = pinnedClauses.get(label);
                    String s = shownClauses.get(label);
                    return new Clause(label, p, s, difference(p, s));
                })
                .toList();
        return new ExplainComparison(pinned.value(), shown.value(), difference(pinned.value(), shown.value()), clauses);
    }

    /** The values of the matching top-level clauses of {@code root} by their labels, the same label's added up. */
    private static Map<String, String> values(Explanation root) {
        Map<String, String> values = new LinkedHashMap<>();
        for (Explanation clause : clauses(root)) {
            if (clause.match()) {
                values.merge(label(clause), clause.value(), ExplainComparison::sum);
            }
        }
        return values;
    }

    /** The top-level clauses of {@code root}: its details if it combines clauses, else itself. */
    static List<Explanation> clauses(Explanation root) {
        String description = root.description();
        if (description.equals("product of:")
                && root.details().size() == 2
                && root.details().get(0).description().equals("sum of:")
                && root.details().get(1).description().startsWith("coord(")) {
            // Lucene before 7: the sum of the clauses times the share of them that matched.
            return root.details().get(0).details();
        }
        boolean combines = description.equals("sum of:")
                || description.equals("max of:")
                || (description.startsWith("max plus ") && description.endsWith(" of:"))
                || description.startsWith("Failure to meet condition(s)")
                || description.startsWith("Failure to match minimum number")
                || description.equals("No matching clauses");
        return combines ? root.details() : List.of(root);
    }

    /** What {@code clause} is labelled by: the query it stands for, without the document. */
    static String label(Explanation clause) {
        String description = clause.description();
        Matcher weight = WEIGHT.matcher(description);
        if (weight.matches()) {
            return weight.group(1);
        }
        Matcher decided = CLAUSE.matcher(description);
        if (decided.matches()) {
            return decided.group(1);
        }
        if (description.startsWith("match on required clause")
                && !clause.details().isEmpty()) {
            return label(clause.details().getLast());
        }
        String label = DOCUMENT.matcher(description).replaceAll("");
        for (String tail : List.of(", result of:", ", product of:")) {
            if (label.endsWith(tail)) {
                label = label.substring(0, label.length() - tail.length());
            }
        }
        return label;
    }

    /** {@code pinned − shown} in decimal, with a {@code +} when positive; a missing value counts as 0. */
    static String difference(@Nullable String pinned, @Nullable String shown) {
        try {
            BigDecimal difference = decimal(pinned).subtract(decimal(shown));
            String text = difference.signum() == 0
                    ? "0"
                    : difference.stripTrailingZeros().toPlainString();
            return difference.signum() > 0 ? "+" + text : text;
        } catch (NumberFormatException _) {
            // NaN or infinite values, which a broken similarity may give.
            return "?";
        }
    }

    private static BigDecimal decimal(@Nullable String value) {
        return value == null ? BigDecimal.ZERO : new BigDecimal(value);
    }

    private static String sum(String a, String b) {
        try {
            return decimal(a).add(decimal(b)).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException _) {
            return a;
        }
    }
}
