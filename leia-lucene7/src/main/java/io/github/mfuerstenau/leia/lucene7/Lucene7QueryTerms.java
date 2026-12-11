package io.github.mfuerstenau.leia.lucene7;

import io.github.mfuerstenau.leia.runtime.Search.LeafKind;
import io.github.mfuerstenau.leia.runtime.Search.QueryLeaf;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanClause.Occur;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.BoostQuery;
import org.apache.lucene.search.ConstantScoreQuery;
import org.apache.lucene.search.DisjunctionMaxQuery;
import org.apache.lucene.search.MultiPhraseQuery;
import org.apache.lucene.search.MultiTermQuery;
import org.apache.lucene.search.PhraseQuery;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.SynonymQuery;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.util.BytesRef;

/**
 * The leaves of a query (ADR 0162), depth first in the query's order, through the query classes the
 * parsers of Lucene 7.7 make; 7.7 has no {@code QueryVisitor}. A query it doesn't know gives none.
 */
final class Lucene7QueryTerms {

    private Lucene7QueryTerms() {}

    static List<QueryLeaf> leaves(Query query) {
        List<QueryLeaf> leaves = new ArrayList<>();
        walk(query, true, leaves);
        return leaves;
    }

    private static void walk(Query query, boolean required, List<QueryLeaf> leaves) {
        if (query instanceof BooleanQuery bool) {
            walkClauses(bool, required, leaves);
        } else if (query instanceof BoostQuery boost) {
            walk(boost.getQuery(), required, leaves);
        } else if (query instanceof ConstantScoreQuery constant) {
            walk(constant.getQuery(), required, leaves);
        } else if (query instanceof DisjunctionMaxQuery max) {
            List<Query> disjuncts = max.getDisjuncts();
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
                        Arrays.stream(terms).map(t -> bytes(t.bytes())).toList(),
                        phrase.toString(),
                        required));
            }
        } else if (query instanceof SynonymQuery synonyms) {
            List<Term> terms = synonyms.getTerms();
            for (Term term : terms) {
                leaves.add(term(term, new TermQuery(term), required && terms.size() == 1));
            }
        } else if (query instanceof MultiPhraseQuery multi) {
            for (Term[] position : multi.getTermArrays()) {
                for (Term term : position) {
                    leaves.add(term(term, new TermQuery(term), false));
                }
            }
        } else if (query instanceof MultiTermQuery pattern) {
            leaves.add(new QueryLeaf(pattern.getField(), LeafKind.PATTERN, List.of(), pattern.toString(), required));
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
            if (clause.getOccur() == Occur.SHOULD) {
                optional++;
            } else if (clause.getOccur() != Occur.MUST_NOT) {
                anyRequired = true;
            }
        }
        boolean optionalRequired = !anyRequired && optional <= Math.max(1, bool.getMinimumNumberShouldMatch());
        for (BooleanClause clause : bool.clauses()) {
            if (clause.getOccur() == Occur.SHOULD) {
                walk(clause.getQuery(), required && optionalRequired, leaves);
            } else if (clause.getOccur() != Occur.MUST_NOT) {
                walk(clause.getQuery(), required, leaves);
            }
        }
    }

    private static QueryLeaf term(Term term, Query query, boolean required) {
        return new QueryLeaf(term.field(), LeafKind.TERM, List.of(bytes(term.bytes())), query.toString(), required);
    }

    private static byte[] bytes(BytesRef ref) {
        return Arrays.copyOfRange(ref.bytes, ref.offset, ref.offset + ref.length);
    }
}
