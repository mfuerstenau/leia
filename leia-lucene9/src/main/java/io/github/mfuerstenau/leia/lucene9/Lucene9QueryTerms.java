package io.github.mfuerstenau.leia.lucene9;

import io.github.mfuerstenau.leia.runtime.Search.LeafKind;
import io.github.mfuerstenau.leia.runtime.Search.QueryLeaf;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;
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
import org.apache.lucene.search.QueryVisitor;
import org.apache.lucene.search.SynonymQuery;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.util.BytesRef;
import org.apache.lucene.util.automaton.ByteRunAutomaton;

/**
 * The leaves of a query (ADR 0162), depth first in the query's order. A boolean query is walked
 * through its clauses, since its {@code visit} goes through sets without order; what the walk
 * doesn't know, it visits. {@code Query.visit} is there from Lucene 8.0, so in every 9.x of {@code
 * --server} (ADR 0091).
 */
final class Lucene9QueryTerms {

    private Lucene9QueryTerms() {}

    static List<QueryLeaf> leaves(Query query) {
        List<QueryLeaf> leaves = new ArrayList<>();
        walk(query, true, leaves);
        return leaves;
    }

    private static void walk(Query query, boolean required, List<QueryLeaf> leaves) {
        switch (query) {
            case BooleanQuery bool -> walkClauses(bool, required, leaves);
            case BoostQuery boost -> walk(boost.getQuery(), required, leaves);
            case ConstantScoreQuery constant -> walk(constant.getQuery(), required, leaves);
            case DisjunctionMaxQuery max -> {
                Collection<Query> disjuncts = max.getDisjuncts();
                for (Query disjunct : disjuncts) {
                    walk(disjunct, required && disjuncts.size() == 1, leaves);
                }
            }
            case TermQuery term -> leaves.add(term(term.getTerm(), term, required));
            case PhraseQuery phrase -> {
                Term[] terms = phrase.getTerms();
                if (terms.length > 0) {
                    leaves.add(new QueryLeaf(
                            phrase.getField(),
                            LeafKind.PHRASE,
                            Arrays.stream(terms).map(t -> bytes(t.bytes())).toList(),
                            phrase.toString(),
                            required));
                }
            }
            case SynonymQuery synonyms -> {
                List<Term> terms = synonyms.getTerms();
                for (Term term : terms) {
                    leaves.add(term(term, new TermQuery(term), required && terms.size() == 1));
                }
            }
            case MultiPhraseQuery multi -> {
                for (Term[] position : multi.getTermArrays()) {
                    for (Term term : position) {
                        leaves.add(term(term, new TermQuery(term), false));
                    }
                }
            }
            case MultiTermQuery pattern -> leaves.add(pattern(pattern.getField(), pattern, required));
            default -> query.visit(new Visitor(required, leaves));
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
            switch (clause.getOccur()) {
                case MUST, FILTER -> anyRequired = true;
                case SHOULD -> optional++;
                case MUST_NOT -> {}
            }
        }
        boolean optionalRequired = !anyRequired && optional <= Math.max(1, bool.getMinimumNumberShouldMatch());
        for (BooleanClause clause : bool.clauses()) {
            switch (clause.getOccur()) {
                case MUST, FILTER -> walk(clause.getQuery(), required, leaves);
                case SHOULD -> walk(clause.getQuery(), required && optionalRequired, leaves);
                case MUST_NOT -> {}
            }
        }
    }

    private static QueryLeaf term(Term term, Query query, boolean required) {
        return new QueryLeaf(term.field(), LeafKind.TERM, List.of(bytes(term.bytes())), query.toString(), required);
    }

    private static QueryLeaf pattern(String field, Query query, boolean required) {
        return new QueryLeaf(field, LeafKind.PATTERN, List.of(), query.toString(), required);
    }

    private static byte[] bytes(BytesRef ref) {
        return Arrays.copyOfRange(ref.bytes, ref.offset, ref.offset + ref.length);
    }

    /** The leaves of a query the walk doesn't know, as it visits them. */
    private static final class Visitor extends QueryVisitor {

        private final boolean required;
        private final List<QueryLeaf> leaves;

        Visitor(boolean required, List<QueryLeaf> leaves) {
            this.required = required;
            this.leaves = leaves;
        }

        @Override
        public void consumeTerms(Query query, Term... terms) {
            if (query instanceof PhraseQuery phrase) {
                walk(phrase, required, leaves);
                return;
            }
            for (Term term : terms) {
                leaves.add(term(term, new TermQuery(term), required && terms.length == 1));
            }
        }

        @Override
        public void consumeTermsMatching(Query query, String field, Supplier<ByteRunAutomaton> automaton) {
            leaves.add(pattern(field, query, required));
        }

        @Override
        public QueryVisitor getSubVisitor(Occur occur, Query parent) {
            return switch (occur) {
                case MUST, FILTER -> this;
                case SHOULD -> required ? new Visitor(false, leaves) : this;
                case MUST_NOT -> EMPTY_VISITOR;
            };
        }
    }
}
