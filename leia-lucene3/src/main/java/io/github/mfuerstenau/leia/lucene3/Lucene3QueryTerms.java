package io.github.mfuerstenau.leia.lucene3;

import io.github.mfuerstenau.leia.runtime.Search.LeafKind;
import io.github.mfuerstenau.leia.runtime.Search.QueryLeaf;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.ConstantScoreQuery;
import org.apache.lucene.search.DisjunctionMaxQuery;
import org.apache.lucene.search.FilteredQuery;
import org.apache.lucene.search.FuzzyQuery;
import org.apache.lucene.search.MultiPhraseQuery;
import org.apache.lucene.search.NumericRangeQuery;
import org.apache.lucene.search.PhraseQuery;
import org.apache.lucene.search.PrefixQuery;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TermRangeQuery;
import org.apache.lucene.search.WildcardQuery;
import org.jspecify.annotations.Nullable;

/**
 * The leaves of a query (ADR 0162), depth first in the query's order, through the query classes the
 * parser of Lucene 3.6 makes; 3.6 has no {@code QueryVisitor}. A query it doesn't know gives none. A
 * term of 3.6 is text, which a leaf has as UTF-8.
 */
final class Lucene3QueryTerms {

    private Lucene3QueryTerms() {}

    static List<QueryLeaf> leaves(Query query) {
        List<QueryLeaf> leaves = new ArrayList<>();
        walk(query, true, leaves);
        return leaves;
    }

    private static void walk(@Nullable Query query, boolean required, List<QueryLeaf> leaves) {
        if (query == null) {
            // A ConstantScoreQuery over a filter.
            return;
        }
        if (query instanceof BooleanQuery bool) {
            walkClauses(bool, required, leaves);
        } else if (query instanceof ConstantScoreQuery constant) {
            walk(constant.getQuery(), required, leaves);
        } else if (query instanceof FilteredQuery filtered) {
            walk(filtered.getQuery(), required, leaves);
        } else if (query instanceof DisjunctionMaxQuery max) {
            List<Query> disjuncts = new ArrayList<>();
            max.iterator().forEachRemaining(disjuncts::add);
            for (Query disjunct : disjuncts) {
                walk(disjunct, required && disjuncts.size() == 1, leaves);
            }
        } else if (query instanceof TermQuery term) {
            leaves.add(term(term.getTerm(), term, required));
        } else if (query instanceof PhraseQuery phrase) {
            Term[] terms = phrase.getTerms();
            if (terms.length > 0) {
                leaves.add(new QueryLeaf(
                        terms[0].field(),
                        LeafKind.PHRASE,
                        Arrays.stream(terms).map(Lucene3QueryTerms::bytes).toList(),
                        phrase.toString(),
                        required));
            }
        } else if (query instanceof MultiPhraseQuery multi) {
            for (Term[] position : multi.getTermArrays()) {
                for (Term term : position) {
                    leaves.add(term(term, new TermQuery(term), false));
                }
            }
        } else if (query instanceof WildcardQuery wildcard) {
            leaves.add(pattern(wildcard.getTerm().field(), wildcard, required));
        } else if (query instanceof PrefixQuery prefix) {
            leaves.add(pattern(prefix.getPrefix().field(), prefix, required));
        } else if (query instanceof FuzzyQuery fuzzy) {
            leaves.add(pattern(fuzzy.getTerm().field(), fuzzy, required));
        } else if (query instanceof TermRangeQuery range) {
            leaves.add(pattern(range.getField(), range, required));
        } else if (query instanceof NumericRangeQuery<?> range) {
            leaves.add(pattern(range.getField(), range, required));
        }
    }

    /**
     * The clauses in order, without the prohibited ones. A required clause keeps {@code required}; an
     * optional one is required only when the query has no required clause and needs every optional
     * one.
     */
    private static void walkClauses(BooleanQuery bool, boolean required, List<QueryLeaf> leaves) {
        int optional = 0;
        boolean anyRequired = false;
        for (BooleanClause clause : bool.clauses()) {
            if (clause.isRequired()) {
                anyRequired = true;
            } else if (!clause.isProhibited()) {
                optional++;
            }
        }
        boolean optionalRequired = !anyRequired && optional <= Math.max(1, bool.getMinimumNumberShouldMatch());
        for (BooleanClause clause : bool.clauses()) {
            if (clause.isRequired()) {
                walk(clause.getQuery(), required, leaves);
            } else if (!clause.isProhibited()) {
                walk(clause.getQuery(), required && optionalRequired, leaves);
            }
        }
    }

    private static QueryLeaf term(Term term, Query query, boolean required) {
        return new QueryLeaf(term.field(), LeafKind.TERM, List.of(bytes(term)), query.toString(), required);
    }

    private static QueryLeaf pattern(String field, Query query, boolean required) {
        return new QueryLeaf(field, LeafKind.PATTERN, List.of(), query.toString(), required);
    }

    private static byte[] bytes(Term term) {
        return term.text().getBytes(StandardCharsets.UTF_8);
    }
}
