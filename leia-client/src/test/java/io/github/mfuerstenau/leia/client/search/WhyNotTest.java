package io.github.mfuerstenau.leia.client.search;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHint;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHintJump;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHintKind;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.search.QueryLeaf;
import io.github.mfuerstenau.leia.protocol.search.QueryLeafKind;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Why a document doesn't match, from the query's leaves and what the index says (ADR 0162). */
class WhyNotTest {

    private static final List<IndexField> FIELDS = List.of(
            field("body", IndexOptions.DOCS_AND_FREQS_AND_POSITIONS),
            field("title", IndexOptions.DOCS_AND_FREQS_AND_POSITIONS),
            field("id", IndexOptions.DOCS),
            field("Category", IndexOptions.DOCS),
            field("price", IndexOptions.NONE));

    private static IndexField field(String name, IndexOptions options) {
        return new IndexField(
                name,
                0,
                options,
                false,
                false,
                false,
                options == IndexOptions.NONE ? DocValuesType.NUMERIC : DocValuesType.NONE,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    private static QueryLeaf term(String field, String term, boolean required) {
        return new QueryLeaf(field, QueryLeafKind.TERM, List.of(term), field + ":" + term, required);
    }

    private static QueryLeaf phrase(String field, boolean required, String... terms) {
        return new QueryLeaf(
                field, QueryLeafKind.PHRASE, List.of(terms), field + ":\"" + String.join(" ", terms) + "\"", required);
    }

    private static QueryLeaf pattern(String field, String text, boolean required) {
        return new QueryLeaf(field, QueryLeafKind.PATTERN, List.of(), field + ":" + text, required);
    }

    /** Each hint as its kind, field, term, jump and English words. */
    private static List<String> describe(List<SearchHint> hints) {
        return hints.stream()
                .map(hint -> hint.kind()
                        + " " + hint.field().orElse("-")
                        + " " + hint.term().orElse("-")
                        + " " + hint.jump()
                        + " | " + Messages.english(hint.message()))
                .toList();
    }

    private static List<String> hints(
            List<QueryLeaf> leaves, Map<String, Map<String, Integer>> docFreqs, WhyNot.DocTerms docTerms) {
        return describe(WhyNot.plan(leaves, FIELDS).hints(docFreqs, docTerms));
    }

    private static WhyNot.DocTerms known(Map<String, Set<String>> terms) {
        return new WhyNot.DocTerms(terms, Map.of());
    }

    @Test
    void looksUpTheTermsOfIndexedFieldsOnly() {
        WhyNot.Plan plan = WhyNot.plan(
                List.of(
                        term("body", "lamp", true),
                        phrase("body", false, "red", "lamp"),
                        term("nope", "x", false),
                        term("price", "3", false),
                        pattern("title", "la*", false)),
                FIELDS);

        assertThat(plan.lookups()).containsExactly(Map.entry("body", List.of("lamp", "red")));
        assertThat(plan.docFields(Map.of("body", Map.of("lamp", 2, "red", 0))))
                .as("a pattern's field, and the fields of terms some document has")
                .containsExactly("body", "title");
        assertThat(plan.docFields(Map.of("body", Map.of("lamp", 0, "red", 0))))
                .as("also of terms no document has, for the terms the document has like them")
                .containsExactly("body", "title");
    }

    @Test
    void namesAFieldTheIndexLacks() {
        assertThat(hints(List.of(term("nope", "x", true), term("category", "lamps", true)), Map.of(), known(Map.of())))
                .containsExactly(
                        "NO_FIELD nope - NONE | The index has no field nope.",
                        "NO_FIELD category - NONE | The index has no field category, but Category.");
    }

    @Test
    void namesAFieldThatIsntIndexed() {
        assertThat(hints(List.of(term("price", "3", true)), Map.of(), known(Map.of())))
                .containsExactly("NOT_INDEXED price - NONE | price isn't indexed: it has no terms to match.");
    }

    @Test
    void namesAPhraseOverAFieldWithoutPositions() {
        assertThat(hints(List.of(phrase("id", true, "a", "b")), Map.of(), known(Map.of())))
                .containsExactly("NO_POSITIONS id - NONE | id has no positions, which id:\"a b\" needs.");
    }

    @Test
    void namesATermInNoDocumentWithAJumpToIt() {
        assertThat(hints(
                        List.of(term("body", "lamp", true)),
                        Map.of("body", Map.of("lamp", 0)),
                        known(Map.of("body", Set.of("lamps")))))
                .as("a shared start alone isn't like enough for a term no document has")
                .containsExactly("TERM_NOWHERE body lamp TERM | No document has lamp in body:"
                        + " the index may be analyzed otherwise.");
    }

    @Test
    void namesATermInNoDocumentAndTheOneTheDocumentHoldsLikeIt() {
        Map<String, Map<String, Integer>> docFreqs = Map.of("title", Map.of("Lamp", 0, "cafe", 0, "lamp", 0));

        assertThat(hints(List.of(term("title", "Lamp", true)), docFreqs, known(Map.of("title", Set.of("lamp", "red")))))
                .containsExactly(
                        "TERM_NOWHERE title Lamp TERM | No document has Lamp in title:"
                                + " the index may be analyzed otherwise.",
                        "TERM_LIKE title Lamp DOCUMENT_FIELD | The document has lamp in title, not Lamp:"
                                + " they differ in case or accents only.");
        assertThat(hints(List.of(term("title", "cafe", true)), docFreqs, known(Map.of("title", Set.of("café")))))
                .extracting(hint -> hint.substring(0, hint.indexOf(" |")))
                .containsExactly("TERM_NOWHERE title cafe TERM", "TERM_LIKE title cafe DOCUMENT_FIELD");
        assertThat(hints(List.of(term("title", "lamp", true)), docFreqs, known(Map.of("title", Set.of("Red Lamp")))))
                .containsExactly(
                        "TERM_NOWHERE title lamp TERM | No document has lamp in title:"
                                + " the index may be analyzed otherwise.",
                        "TERM_LIKE title lamp DOCUMENT_FIELD | The document has Red Lamp in title, not lamp:"
                                + " the field looks indexed whole.");
    }

    @Test
    void namesATermInNoDocumentBesidesAFieldTheDocumentHasNoTermsIn() {
        assertThat(hints(
                        List.of(term("title", "Lamp", true)),
                        Map.of("title", Map.of("Lamp", 0)),
                        known(Map.of("title", Set.of()))))
                .extracting(hint -> hint.substring(0, hint.indexOf(" |")))
                .containsExactly("TERM_NOWHERE title Lamp TERM", "FIELD_EMPTY title - DOCUMENT_FIELD");
    }

    @Test
    void namesATermInNoDocumentAloneWhereTheFieldWasntChecked() {
        assertThat(hints(
                        List.of(term("title", "Lamp", true)),
                        Map.of("title", Map.of("Lamp", 0)),
                        new WhyNot.DocTerms(Map.of(), Map.of("title", 2_500_000L))))
                .extracting(hint -> hint.substring(0, hint.indexOf(" |")))
                .containsExactly("TERM_NOWHERE title Lamp TERM");
    }

    @Test
    void namesTermsLikeTheOneLacking() {
        Map<String, Map<String, Integer>> docFreqs = Map.of("body", Map.of("lamp", 4, "cafe", 2, "run", 7));

        assertThat(hints(
                        List.of(term("body", "lamp", true)),
                        docFreqs,
                        known(Map.of("body", Set.of("Lamp", "lamps", "table")))))
                .as("case before stem")
                .containsExactly("TERM_LIKE body lamp DOCUMENT_FIELD | The document has Lamp in body, not lamp:"
                        + " they differ in case or accents only.");
        assertThat(hints(List.of(term("body", "cafe", true)), docFreqs, known(Map.of("body", Set.of("café")))))
                .containsExactly("TERM_LIKE body cafe DOCUMENT_FIELD | The document has café in body, not cafe:"
                        + " they differ in case or accents only.");
        assertThat(hints(
                        List.of(term("body", "lamp", true)),
                        docFreqs,
                        known(Map.of("body", Set.of("Red Lamp", "table")))))
                .containsExactly("TERM_LIKE body lamp DOCUMENT_FIELD | The document has Red Lamp in body, not lamp:"
                        + " the field looks indexed whole.");
        assertThat(hints(
                        List.of(term("body", "run", true)),
                        docFreqs,
                        known(Map.of("body", Set.of("runner", "running", "runs", "rung", "ruin")))))
                .as("at most 3, the longest shared start first")
                .containsExactly("TERM_LIKE body run DOCUMENT_FIELD | The document has rung, runs, runner in body,"
                        + " not run: the stemming may differ.");
    }

    @Test
    void namesATermLackingWithoutOneLikeIt() {
        assertThat(hints(
                        List.of(term("body", "lamp", true)),
                        Map.of("body", Map.of("lamp", 1)),
                        known(Map.of("body", Set.of("car", "cat", "la")))))
                .containsExactly("TERM_LACKING body lamp DOCUMENT_FIELD | The document has no lamp in body,"
                        + " which one other document has.");
        assertThat(hints(
                        List.of(term("body", "lamp", true)),
                        Map.of("body", Map.of("lamp", 12)),
                        known(Map.of("body", Set.of("table")))))
                .containsExactly("TERM_LACKING body lamp DOCUMENT_FIELD | The document has no lamp in body,"
                        + " which 12 other documents have.");
    }

    @Test
    void namesAPhraseWhoseTermsAreThereApart() {
        assertThat(hints(
                        List.of(phrase("body", true, "red", "lamp")),
                        Map.of("body", Map.of("red", 3, "lamp", 4)),
                        known(Map.of("body", Set.of("lamp", "red")))))
                .containsExactly("PHRASE_APART body - DOCUMENT_FIELD | The document has every term of"
                        + " body:\"red lamp\", though not as the phrase.");
    }

    @Test
    void namesAFieldTheDocumentHasNoTermsIn() {
        assertThat(hints(
                        List.of(term("title", "lamp", true), phrase("title", true, "red", "lamp")),
                        Map.of("title", Map.of("lamp", 4, "red", 3)),
                        known(Map.of("title", Set.of()))))
                .containsExactly("FIELD_EMPTY title - DOCUMENT_FIELD | The document has no terms in title.");
        assertThat(hints(List.of(pattern("title", "la*", true)), Map.of(), known(Map.of("title", Set.of()))))
                .containsExactly("FIELD_EMPTY title - DOCUMENT_FIELD | The document has no terms in title.");
    }

    @Test
    void namesTheRequiredLeavesTheDocumentLacksBeforeTheOptionalOnes() {
        Map<String, Map<String, Integer>> docFreqs = Map.of("body", Map.of("lamp", 4, "red", 3, "blue", 2));

        assertThat(hints(
                        List.of(term("body", "red", false), term("body", "lamp", true), term("body", "blue", false)),
                        docFreqs,
                        known(Map.of("body", Set.of("table")))))
                .as("only the required one")
                .extracting(hint -> hint.substring(0, hint.indexOf(" |")))
                .containsExactly("TERM_LACKING body lamp DOCUMENT_FIELD");
        assertThat(hints(
                        List.of(term("body", "red", false), term("body", "lamp", true), term("body", "blue", false)),
                        docFreqs,
                        known(Map.of("body", Set.of("lamp")))))
                .as("the required one is there: the optional ones")
                .extracting(hint -> hint.substring(0, hint.indexOf(" |")))
                .containsExactly("TERM_LACKING body red DOCUMENT_FIELD", "TERM_LACKING body blue DOCUMENT_FIELD");
        assertThat(hints(List.of(term("body", "lamp", true)), docFreqs, known(Map.of("body", Set.of("lamp")))))
                .as("everything there")
                .isEmpty();
    }

    @Test
    void namesTheFieldsNotChecked() {
        assertThat(hints(
                        List.of(term("body", "lamp", true), term("body", "red", true), term("title", "x", true)),
                        Map.of("body", Map.of("lamp", 4, "red", 0), "title", Map.of("x", 1)),
                        new WhyNot.DocTerms(Map.of(), Map.of("body", 2_500_000L, "title", -1L))))
                .containsExactly(
                        "NOT_CHECKED body - NONE | The document's terms in body weren't checked:"
                                + " 2,500,000 terms to go through.",
                        "TERM_NOWHERE body red TERM | No document has red in body: the index may be analyzed"
                                + " otherwise.",
                        "NOT_CHECKED title - NONE | The document's terms in title weren't checked.");
    }

    @Test
    void looksAtTheFirstLeavesOnly() {
        List<QueryLeaf> leaves = new ArrayList<>();
        for (int i = 0; i < WhyNot.MAX_LEAVES + 3; i++) {
            leaves.add(term("nope" + i, "x", true));
        }

        List<String> hints = hints(leaves, Map.of(), known(Map.of()));
        assertThat(hints).hasSize(WhyNot.MAX_LEAVES + 1);
        assertThat(hints.getLast()).isEqualTo("NOT_CHECKED - - NONE | 3 more parts of the query weren't checked.");
    }

    @Test
    void namesEachThingOnce() {
        assertThat(hints(
                        List.of(term("nope", "x", true), term("nope", "y", true), term("body", "lamp", true)),
                        Map.of("body", Map.of("lamp", 0)),
                        known(Map.of())))
                .extracting(hint -> hint.substring(0, hint.indexOf(" |")))
                .containsExactly("NO_FIELD nope - NONE", "TERM_NOWHERE body lamp TERM");
        assertThat(hints(
                        List.of(term("body", "lamp", true), phrase("body", true, "red", "lamp")),
                        Map.of("body", Map.of("lamp", 0, "red", 1)),
                        known(Map.of("body", Set.of("red")))))
                .extracting(hint -> hint.substring(0, hint.indexOf(" |")))
                .containsExactly("TERM_NOWHERE body lamp TERM");
        assertThat(WhyNot.plan(List.of(), FIELDS).hints(Map.of(), known(Map.of())))
                .as("no leaves")
                .isEmpty();
    }

    @Test
    void hintsJumpWithoutATermToTheirField() {
        SearchHint hint = WhyNot.plan(List.of(term("title", "x", true)), FIELDS)
                .hints(Map.of("title", Map.of("x", 1)), known(Map.of("title", Set.of())))
                .getFirst();

        assertThat(hint.jump()).isEqualTo(SearchHintJump.DOCUMENT_FIELD);
        assertThat(hint.kind()).isEqualTo(SearchHintKind.FIELD_EMPTY);
        assertThat(hint.field()).contains("title");
        assertThat(hint.term()).isEmpty();
    }
}
