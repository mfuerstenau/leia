package io.github.mfuerstenau.leia.client.search;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.search.ExplainComparison.Clause;
import io.github.mfuerstenau.leia.protocol.search.Explanation;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Two explanations compared by top-level clause (ADR 0161), over trees shaped as Lucene writes them. */
class ExplainComparisonTest {

    private static Explanation match(String value, String description, Explanation... details) {
        return new Explanation(true, value, description, List.of(details));
    }

    private static Explanation noMatch(String description, Explanation... details) {
        return new Explanation(false, "0.0", description, List.of(details));
    }

    /** A term's weight, as BM25 explains it from Lucene 5 on, with a detail below. */
    private static Explanation weight(String term, int doc, String value) {
        return match(
                value,
                "weight(" + term + " in " + doc + ") [BM25Similarity], result of:",
                match(value, "score(freq=1.0), computed as boost * idf * tf from:"));
    }

    @Test
    void aBooleanQuerysClausesAreComparedByTheirTerms() {
        Explanation pinned = match("0.9", "sum of:", weight("body:lamp", 3, "0.6"), weight("body:steel", 3, "0.3"));
        Explanation shown = match("0.7", "sum of:", weight("body:lamp", 40, "0.7"));

        ExplainComparison comparison = ExplainComparison.of(pinned, shown);

        assertThat(comparison.pinnedScore()).isEqualTo("0.9");
        assertThat(comparison.shownScore()).isEqualTo("0.7");
        assertThat(comparison.difference()).isEqualTo("+0.2");
        assertThat(comparison.clauses())
                .containsExactly(
                        new Clause("body:lamp", "0.6", "0.7", "-0.1"), new Clause("body:steel", "0.3", null, "+0.3"));
        assertThat(comparison.clauses().get(1).oneSided()).isTrue();
        assertThat(comparison.clauses().get(0).oneSided()).isFalse();
    }

    @Test
    void aTermQueryAloneIsItsOneClause() {
        ExplainComparison comparison =
                ExplainComparison.of(weight("body:beta", 0, "0.42774254"), weight("body:beta", 5, "0.42774254"));

        assertThat(comparison.difference()).isEqualTo("0");
        assertThat(comparison.clauses()).containsExactly(new Clause("body:beta", "0.42774254", "0.42774254", "0"));
    }

    @Test
    void aDocumentThatDoesntMatchHasNoValuesButItsScore() {
        Explanation pinned = match(
                "0.47572237", "sum of:", weight("body:alpha", 0, "0.047979824"), weight("body:beta", 0, "0.42774254"));
        Explanation shown = noMatch(
                "Failure to meet condition(s) of required/prohibited clause(s)",
                weight("body:alpha", 3, "0.06357526"),
                noMatch("no match on required clause (body:beta)", noMatch("no matching term")));

        ExplainComparison comparison = ExplainComparison.of(pinned, shown);

        assertThat(comparison.shownScore()).isEqualTo("0.0");
        assertThat(comparison.difference()).isEqualTo("+0.47572237");
        assertThat(comparison.clauses())
                .containsExactly(
                        new Clause("body:alpha", "0.047979824", "0.06357526", "-0.015595436"),
                        new Clause("body:beta", "0.42774254", null, "+0.42774254"));
    }

    @Test
    void noMatchingClausesLeavesOnlyThePinnedOnes() {
        Explanation pinned = match("0.70129967", "sum of:", weight("body:lamp", 3, "0.70129967"));
        Explanation shown = noMatch(
                "No matching clauses",
                noMatch("no match on optional clause (body:lamp)"),
                noMatch("no match on optional clause ((title:lamp)^2.0)"));

        assertThat(ExplainComparison.of(pinned, shown).clauses())
                .containsExactly(new Clause("body:lamp", "0.70129967", null, "+0.70129967"));
    }

    @Test
    void lucene3sCoordWrapsTheSumWhoseClausesAreCompared() {
        Explanation pinned = match(
                "0.69683826",
                "sum of:",
                match("0.20621957", "weight(body:alpha in 0), product of:"),
                match("0.49061868", "weight(body:beta in 0), product of:"));
        Explanation shown = match(
                "0.11783975",
                "product of:",
                match("0.2356795", "sum of:", match("0.2356795", "weight(body:alpha in 3), product of:")),
                match("0.5", "coord(1/2)"));

        ExplainComparison comparison = ExplainComparison.of(pinned, shown);

        assertThat(comparison.difference()).isEqualTo("+0.57899851");
        assertThat(comparison.clauses())
                .containsExactly(
                        new Clause("body:alpha", "0.20621957", "0.2356795", "-0.02945993"),
                        new Clause("body:beta", "0.49061868", null, "+0.49061868"));
    }

    @Test
    void lucene3sFieldWeightAndARequiredFilterClauseAreLabelledByTheirQueries() {
        Explanation pinned = match(
                "0.4332343",
                "sum of:",
                match("0.4332343", "fieldWeight(body:alpha in 3), product of:"),
                match(
                        "0.0",
                        "match on required clause, product of:",
                        match("0.0", "# clause"),
                        match("1.0", "body:gamma")));
        Explanation shown =
                match("0.5", "max plus 0.1 times others of:", match("0.5", "weight(body:alpha in 7), product of:"));

        assertThat(ExplainComparison.of(pinned, shown).clauses())
                .containsExactly(
                        new Clause("body:alpha", "0.4332343", "0.5", "-0.0667657"),
                        new Clause("body:gamma", "0.0", null, "0"));
    }

    @Test
    void aClauseTwiceOnOneSideIsAddedUp() {
        Explanation pinned = match("0.5", "sum of:", weight("body:a", 1, "0.2"), weight("body:a", 1, "0.3"));
        Explanation shown = match("0.4", "max of:", weight("body:a", 2, "0.4"));

        assertThat(ExplainComparison.of(pinned, shown).clauses())
                .containsExactly(new Clause("body:a", "0.5", "0.4", "+0.1"));
    }

    @Test
    void labelsOfOtherDescriptionsDropTheDocument() {
        assertThat(ExplainComparison.label(match("1.0", "ConstantScore(title:lamp in 12), product of:")))
                .isEqualTo("ConstantScore(title:lamp)");
        assertThat(ExplainComparison.label(
                        match("1.0", "weight(body:\"in the lamp\" in 12) [BM25Similarity], result of:")))
                .isEqualTo("body:\"in the lamp\"");
        assertThat(ExplainComparison.label(noMatch("match on prohibited clause (body:beta)")))
                .isEqualTo("body:beta");
    }
}
