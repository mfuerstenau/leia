package io.github.mfuerstenau.leia.client.search;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHint;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHintJump;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHintKind;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.search.QueryLeaf;
import io.github.mfuerstenau.leia.protocol.search.QueryLeafKind;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsParams;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Why a document doesn't match (SE-15, ADR 0162), from the query's leaves, the index's fields, how
 * many documents hold each term and the document's own terms. Pure: the search screen's session
 * fetches what it needs, in the order {@link #plan}, {@link Plan#lookups}, {@link Plan#docFields} and
 * {@link Plan#hints}.
 */
final class WhyNot {

    /** The most leaves looked at; a hint counts the rest. */
    static final int MAX_LEAVES = 32;

    /** The most terms the rebuild of the document's terms may go through. */
    static final long MAX_REBUILD_TERMS = 1_000_000;

    /** The most terms like a lacking one that a hint names. */
    private static final int MAX_LIKE = 3;

    /** The shortest start two terms share to be alike. */
    private static final int MIN_SHARED = 3;

    /** How much shorter than the shorter term their shared start may be. */
    private static final int STEM_SLACK = 3;

    private static final Pattern NOT_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");

    private WhyNot() {}

    /**
     * The document's terms per field: those known, each a set, empty for a field the document has
     * none in; and the fields not checked, each with the terms the rebuild would have gone through, or
     * -1 if unknown.
     */
    record DocTerms(Map<String, Set<String>> known, Map<String, Long> unchecked) {}

    /** The first {@link #MAX_LEAVES} leaves, to look at with {@code fields}, the index's. */
    static Plan plan(List<QueryLeaf> leaves, List<IndexField> fields) {
        Map<String, IndexField> byName = new LinkedHashMap<>();
        fields.forEach(field -> byName.put(field.name(), field));
        List<QueryLeaf> looked = leaves.subList(0, Math.min(leaves.size(), MAX_LEAVES));
        return new Plan(List.copyOf(looked), leaves.size() - looked.size(), byName);
    }

    /**
     * The leaves looked at, how many weren't, and the index's fields by name.
     *
     * @param leaves the leaves looked at
     * @param skipped how many leaves beyond them weren't
     * @param fields the index's fields by name
     */
    record Plan(List<QueryLeaf> leaves, int skipped, Map<String, IndexField> fields) {

        /**
         * The terms to look up per field: each indexed field's distinct terms, in the leaves' order, at
         * most {@link GetTermDocFreqsParams#MAX_TERMS}.
         */
        Map<String, List<String>> lookups() {
            Map<String, Set<String>> terms = new LinkedHashMap<>();
            for (QueryLeaf leaf : leaves) {
                if (indexed(leaf.field()) && !leaf.terms().isEmpty()) {
                    terms.computeIfAbsent(leaf.field(), _ -> new LinkedHashSet<>())
                            .addAll(leaf.terms());
                }
            }
            Map<String, List<String>> lookups = new LinkedHashMap<>();
            terms.forEach((field, set) -> lookups.put(
                    field, List.copyOf(set).subList(0, Math.min(set.size(), GetTermDocFreqsParams.MAX_TERMS))));
            return lookups;
        }

        /**
         * The fields to rebuild the document's terms of: the indexed fields of the patterns and of the
         * terms, in the leaves' order; those of the terms no document holds too, for the terms the
         * document holds like them (ADR 0163).
         */
        List<String> docFields(Map<String, Map<String, Integer>> docFreqs) {
            Set<String> fields = new LinkedHashSet<>();
            for (QueryLeaf leaf : leaves) {
                if (indexed(leaf.field())
                        && (leaf.kind() == QueryLeafKind.PATTERN
                                || !leaf.terms().isEmpty())) {
                    fields.add(leaf.field());
                }
            }
            return List.copyOf(fields);
        }

        /**
         * The hints: of the required leaves the document lacks or may lack, else of the optional ones,
         * each thing named once, then how many leaves weren't looked at.
         */
        List<SearchHint> hints(Map<String, Map<String, Integer>> docFreqs, DocTerms docTerms) {
            List<Looked> required = new ArrayList<>();
            List<Looked> optional = new ArrayList<>();
            for (QueryLeaf leaf : leaves) {
                Looked looked = look(leaf, docFreqs, docTerms);
                if (looked.status != Status.PRESENT) {
                    (leaf.required() ? required : optional).add(looked);
                }
            }
            Map<String, SearchHint> hints = new LinkedHashMap<>();
            for (Looked looked : required.isEmpty() ? optional : required) {
                for (SearchHint hint : looked.hints) {
                    hints.putIfAbsent(
                            hint.kind() + "\u0000" + hint.field().orElse("") + "\u0000"
                                    + hint.term().orElse(""),
                            hint);
                }
            }
            List<SearchHint> all = new ArrayList<>(hints.values());
            if (skipped > 0) {
                all.add(hint(
                        SearchHintKind.NOT_CHECKED,
                        Messages.of("client-search-why-more", Arg.number("count", skipped)),
                        null,
                        null,
                        SearchHintJump.NONE));
            }
            return List.copyOf(all);
        }

        private boolean indexed(String field) {
            IndexField found = fields.get(field);
            return found != null && found.indexOptions() != IndexOptions.NONE;
        }

        /** What a leaf's field and terms say about the document. */
        private Looked look(QueryLeaf leaf, Map<String, Map<String, Integer>> docFreqs, DocTerms docTerms) {
            String field = leaf.field();
            IndexField indexField = fields.get(field);
            if (indexField == null) {
                return Looked.lacking(noField(field));
            }
            if (indexField.indexOptions() == IndexOptions.NONE) {
                return Looked.lacking(fieldHint(
                        SearchHintKind.NOT_INDEXED, "client-search-why-not-indexed", field, SearchHintJump.NONE));
            }
            if (leaf.kind() == QueryLeafKind.PHRASE && !hasPositions(indexField.indexOptions())) {
                return Looked.lacking(hint(
                        SearchHintKind.NO_POSITIONS,
                        Messages.of(
                                "client-search-why-no-positions",
                                Arg.text("field", field),
                                Arg.text("phrase", leaf.text())),
                        field,
                        null,
                        SearchHintJump.NONE));
            }
            Set<String> known = docTerms.known().get(field);
            Long unchecked = docTerms.unchecked().get(field);
            Map<String, Integer> found = docFreqs.getOrDefault(field, Map.of());
            if (known != null && known.isEmpty()) {
                List<SearchHint> hints = new ArrayList<>();
                for (String term : leaf.terms()) {
                    if (nowhere(found, term)) {
                        hints.add(nowhereHint(field, term));
                    }
                }
                hints.add(fieldHint(
                        SearchHintKind.FIELD_EMPTY,
                        "client-search-why-field-empty",
                        field,
                        SearchHintJump.DOCUMENT_FIELD));
                return new Looked(Status.LACKING, hints);
            }
            if (leaf.kind() == QueryLeafKind.PATTERN) {
                return unchecked != null ? Looked.maybe(notChecked(field, unchecked)) : Looked.maybe();
            }
            List<SearchHint> hints = new ArrayList<>();
            boolean lacking = false;
            boolean unknown = false;
            for (String term : leaf.terms()) {
                Integer docFreq = found.get(term);
                if (nowhere(found, term)) {
                    lacking = true;
                    hints.add(nowhereHint(field, term));
                    if (known != null) {
                        likeHint(field, term, known, Likeness.CASE, Likeness.WHOLE)
                                .ifPresent(hints::add);
                    }
                } else if (known == null) {
                    unknown = true;
                    if (unchecked != null) {
                        hints.add(notChecked(field, unchecked));
                    }
                } else if (!known.contains(term)) {
                    lacking = true;
                    hints.add(lacking(field, term, docFreq, known));
                }
            }
            if (lacking) {
                return new Looked(Status.LACKING, hints);
            }
            if (unknown) {
                return new Looked(Status.MAYBE, hints);
            }
            if (leaf.kind() == QueryLeafKind.PHRASE) {
                return Looked.maybe(hint(
                        SearchHintKind.PHRASE_APART,
                        Messages.of("client-search-why-phrase-apart", Arg.text("phrase", leaf.text())),
                        field,
                        null,
                        SearchHintJump.DOCUMENT_FIELD));
            }
            return new Looked(Status.PRESENT, List.of());
        }

        /** The index has no field {@code field}: one of the same name but for case, if there is one. */
        private SearchHint noField(String field) {
            Optional<String> similar = fields.keySet().stream()
                    .filter(name -> name.equalsIgnoreCase(field))
                    .findFirst();
            Message message = similar.isPresent()
                    ? Messages.of(
                            "client-search-why-no-field-case",
                            Arg.text("field", field),
                            Arg.text("similar", similar.get()))
                    : Messages.of("client-search-why-no-field", Arg.text("field", field));
            return hint(SearchHintKind.NO_FIELD, message, field, null, SearchHintJump.NONE);
        }
    }

    private enum Status {
        /** The document has what the leaf asks for, as far as leia can tell. */
        PRESENT,
        /** The document lacks it. */
        LACKING,
        /** The document may lack it: a pattern, a phrase whose terms are there, or terms not checked. */
        MAYBE
    }

    private record Looked(Status status, List<SearchHint> hints) {

        static Looked lacking(SearchHint hint) {
            return new Looked(Status.LACKING, List.of(hint));
        }

        static Looked maybe(SearchHint... hints) {
            return new Looked(Status.MAYBE, List.of(hints));
        }
    }

    private static boolean hasPositions(IndexOptions options) {
        return options == IndexOptions.DOCS_AND_FREQS_AND_POSITIONS
                || options == IndexOptions.DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS;
    }

    private static SearchHint notChecked(String field, long terms) {
        Message message = terms >= 0
                ? Messages.of("client-search-why-unchecked", Arg.text("field", field), Arg.number("terms", terms))
                : Messages.of("client-search-why-unchecked-field", Arg.text("field", field));
        return hint(SearchHintKind.NOT_CHECKED, message, field, null, SearchHintJump.NONE);
    }

    /** Whether no document holds {@code term}, as {@code found}, its field's lookups, says. */
    private static boolean nowhere(Map<String, Integer> found, String term) {
        Integer docFreq = found.get(term);
        return docFreq != null && docFreq == 0;
    }

    /** No document holds {@code term} in {@code field}. */
    private static SearchHint nowhereHint(String field, String term) {
        return hint(
                SearchHintKind.TERM_NOWHERE,
                Messages.of("client-search-why-nowhere", Arg.text("term", term), Arg.text("field", field)),
                field,
                term,
                SearchHintJump.TERM);
    }

    /**
     * The terms the document holds like {@code term}, by the first of {@code likenesses} that finds any:
     * for a term no document holds, only case and accents or a word of a field indexed whole, as a
     * shared start alone would find too many (ADR 0163).
     */
    private static Optional<SearchHint> likeHint(String field, String term, Set<String> known, Likeness... likenesses) {
        for (Likeness likeness : likenesses) {
            List<String> like = like(term, known, likeness);
            if (!like.isEmpty()) {
                return Optional.of(hint(
                        SearchHintKind.TERM_LIKE,
                        Messages.of(
                                likeness.key,
                                Arg.text("others", String.join(", ", like)),
                                Arg.text("field", field),
                                Arg.text("term", term)),
                        field,
                        term,
                        SearchHintJump.DOCUMENT_FIELD));
            }
        }
        return Optional.empty();
    }

    /** The document lacks {@code term}: the terms it has like it, or how many documents have it. */
    private static SearchHint lacking(String field, String term, @Nullable Integer docFreq, Set<String> known) {
        Optional<SearchHint> like = likeHint(field, term, known, Likeness.values());
        if (like.isPresent()) {
            return like.get();
        }
        return hint(
                SearchHintKind.TERM_LACKING,
                Messages.of(
                        "client-search-why-lacking",
                        Arg.text("term", term),
                        Arg.text("field", field),
                        Arg.number("docs", docFreq == null ? 0 : docFreq)),
                field,
                term,
                SearchHintJump.DOCUMENT_FIELD);
    }

    /** How a term of the document is like the one it lacks, in the order they are looked for. */
    private enum Likeness {
        /** The same but for case or accents. */
        CASE("client-search-why-like-case"),
        /** The term as a word inside a longer term. */
        WHOLE("client-search-why-like-whole"),
        /** A shared start, as a stemmer that differs leaves. */
        STEM("client-search-why-like-stem");

        final String key;

        Likeness(String key) {
            this.key = key;
        }
    }

    /** The document's terms like {@code term} in {@code likeness}, at most {@link #MAX_LIKE}, the likest first. */
    private static List<String> like(String term, Set<String> known, Likeness likeness) {
        String folded = fold(term);
        Comparator<String> order = switch (likeness) {
            case CASE, WHOLE -> Comparator.naturalOrder();
            case STEM ->
                Comparator.<String>comparingInt(other -> -shared(fold(other), folded))
                        .thenComparingInt(other -> Math.abs(other.length() - term.length()))
                        .thenComparing(Comparator.naturalOrder());
        };
        return known.stream()
                .filter(other -> !other.equals(term) && alike(fold(other), folded, likeness))
                .sorted(order)
                .limit(MAX_LIKE)
                .toList();
    }

    private static boolean alike(String other, String term, Likeness likeness) {
        return switch (likeness) {
            case CASE -> other.equals(term);
            case WHOLE -> {
                List<String> words = List.of(NOT_WORD.split(other));
                yield words.size() > 1 && words.contains(term);
            }
            case STEM -> {
                int shared = shared(other, term);
                yield shared >= MIN_SHARED && shared >= Math.min(other.length(), term.length()) - STEM_SLACK;
            }
        };
    }

    /** How many characters {@code a} and {@code b} start with alike. */
    private static int shared(String a, String b) {
        int length = Math.min(a.length(), b.length());
        int i = 0;
        while (i < length && a.charAt(i) == b.charAt(i)) {
            i++;
        }
        return i;
    }

    /** {@code text} in lower case, without accents. */
    private static String fold(String text) {
        return MARKS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD))
                .replaceAll("")
                .toLowerCase(Locale.ROOT);
    }

    private static SearchHint fieldHint(SearchHintKind kind, String key, String field, SearchHintJump jump) {
        return hint(kind, Messages.of(key, Arg.text("field", field)), field, null, jump);
    }

    private static SearchHint hint(
            SearchHintKind kind, Message message, @Nullable String field, @Nullable String term, SearchHintJump jump) {
        return new SearchHint(kind, message, Optional.ofNullable(field), Optional.ofNullable(term), jump);
    }
}
