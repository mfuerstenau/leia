package io.github.mfuerstenau.leia.runtime;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The specification of {@link Search#queryTerms} that every runtime meets (ADR 0162): a query for the
 * classic parser with the standard analyzer and its leaves, each written by {@link #describe} as
 * {@code field KIND [terms] required|optional text}.
 */
public final class QueryLeaves {

    /**
     * A required term, an optional phrase, a prohibited term, an optional prefix and a required group
     * of optional terms, one capitalized; its default field is {@code body}.
     */
    public static final String QUERY = "+lamp title:\"Red lamp\" -dark lam* +(Foo bar)";

    /** The leaves of {@link #QUERY}: depth first, in the query's order, without the prohibited one. */
    public static final List<String> LEAVES = List.of(
            "body TERM [lamp] required body:lamp",
            "title PHRASE [red, lamp] optional title:\"red lamp\"",
            "body PATTERN [] optional body:lam*",
            "body TERM [foo] optional body:foo",
            "body TERM [bar] optional body:bar");

    private QueryLeaves() {}

    /** The leaves, each as one line. */
    public static List<String> describe(List<Search.QueryLeaf> leaves) {
        return leaves.stream().map(QueryLeaves::describe).toList();
    }

    private static String describe(Search.QueryLeaf leaf) {
        return leaf.field()
                + " "
                + leaf.kind()
                + " "
                + leaf.terms().stream()
                        .map(term -> new String(term, StandardCharsets.UTF_8))
                        .collect(Collectors.joining(", ", "[", "]"))
                + " "
                + (leaf.required() ? "required" : "optional")
                + " "
                + leaf.text();
    }
}
