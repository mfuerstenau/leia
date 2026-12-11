package io.github.mfuerstenau.leia.client.overview;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChangeKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertError;
import io.github.mfuerstenau.leia.protocol.convert.ConvertErrorKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPart;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarning;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarningKind;
import io.github.mfuerstenau.leia.protocol.index.GetSchemaDifferencesResult;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.IndexSchemaDifferences;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** How the overview words where the schema differs across segments (ADR 0160). */
class SchemaTextTest {

    private static final String PATH = "/data/index";

    private static ConvertChange postings(
            String field, String segment, String other, IndexOptions kept, ConvertPart... dropped) {
        return new ConvertChange(field, ConvertChangeKind.POSTINGS, segment, other, List.of(dropped), kept);
    }

    private static ConvertChange norms(String field, String segment, String other) {
        return new ConvertChange(field, ConvertChangeKind.NORMS, segment, other, List.of(), IndexOptions.NONE);
    }

    private static ConvertError differ(
            ConvertErrorKind kind, String field, String value, String segment, String otherValue, String other) {
        return new ConvertError(
                kind,
                Optional.ofNullable(field),
                List.of(),
                Optional.of(segment),
                Optional.of(other),
                Optional.of(value),
                Optional.of(otherValue),
                OptionalInt.empty(),
                OptionalInt.empty());
    }

    private static ConvertError twoFields(ConvertErrorKind kind, String... fields) {
        return new ConvertError(
                kind,
                Optional.empty(),
                List.of(fields),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                OptionalInt.empty(),
                OptionalInt.empty());
    }

    private static SchemaText.Words words(IndexSchemaDifferences... indexes) {
        return SchemaText.of(new GetSchemaDifferencesResult(List.of(indexes)), PATH);
    }

    private static List<String> english(List<Message> messages) {
        return messages.stream().map(Messages::english).toList();
    }

    @Test
    void anIndexWhoseSegmentsAgreeHasNoFindings() {
        SchemaText.Words words = words(new IndexSchemaDifferences(PATH, List.of(), List.of(), List.of()));

        assertThat(words.fields()).isEmpty();
        assertThat(words.index()).isEmpty();
        assertThat(words.count()).isZero();
    }

    @Test
    void aFieldsChangesAreGroupedByWhatTheySay() {
        SchemaText.Words words = words(new IndexSchemaDifferences(
                PATH,
                List.of(
                        norms("title", "_0", "_1"),
                        norms("title", "_2", "_1"),
                        postings(
                                "body",
                                "_0",
                                "_2",
                                IndexOptions.DOCS,
                                ConvertPart.FREQS,
                                ConvertPart.POSITIONS,
                                ConvertPart.OFFSETS),
                        postings("body", "_1", "_2", IndexOptions.DOCS, ConvertPart.FREQS),
                        postings("body", "_3", "_2", IndexOptions.DOCS, ConvertPart.FREQS)),
                List.of(),
                List.of()));

        assertThat(words.count()).isEqualTo(2);
        assertThat(english(words.fields().get("body")))
                .containsExactly(
                        "freqs, positions and offsets in _0, only docs in _2", "freqs in _1, _3, only docs in _2");
        assertThat(english(words.fields().get("title"))).containsExactly("norms in _0, _2, omitted in _1");
        assertThat(words.index()).isEmpty();
    }

    @Test
    void manySegmentsAreCutShort() {
        List<ConvertChange> changes = IntStream.range(0, 7)
                .mapToObj(i -> norms("title", "_" + i, "_9"))
                .toList();

        SchemaText.Words words = words(new IndexSchemaDifferences(PATH, changes, List.of(), List.of()));

        assertThat(english(words.fields().get("title")))
                .containsExactly("norms in _0, _1, _2 and 4 more, omitted in _9");
    }

    @Test
    void aFieldsErrorsAreItsFindingsTooAndTheRestAreTheIndexs() {
        SchemaText.Words words = words(new IndexSchemaDifferences(
                PATH,
                List.of(),
                List.of(
                        new ConvertWarning(ConvertWarningKind.UNSORTED_SEGMENT, Optional.of("_1"), OptionalInt.empty()),
                        new ConvertWarning(
                                ConvertWarningKind.UNSORTED_SEGMENT, Optional.of("_2"), OptionalInt.empty())),
                List.of(
                        differ(ConvertErrorKind.DOC_VALUES_DIFFER, "price", "NUMERIC", "_0", "SORTED", "_1"),
                        differ(ConvertErrorKind.POINTS_DIFFER, "loc", "2×4", "_0", "1×8", "_2"),
                        differ(
                                ConvertErrorKind.VECTORS_DIFFER,
                                "vec",
                                "4 FLOAT32 COSINE",
                                "_0",
                                "8 FLOAT32 COSINE",
                                "_1"),
                        new ConvertError(
                                ConvertErrorKind.INDEX_SORT_DIFFERS,
                                Optional.empty(),
                                List.of(),
                                Optional.of("_0"),
                                Optional.of("_1"),
                                Optional.of("<long: \"id\">"),
                                Optional.of("<string: \"name\">"),
                                OptionalInt.empty(),
                                OptionalInt.empty()),
                        twoFields(ConvertErrorKind.TWO_SOFT_DELETES_FIELDS, "a", "b"),
                        twoFields(ConvertErrorKind.TWO_PARENT_FIELDS, "p", "q"))));

        assertThat(words.count()).isEqualTo(3);
        assertThat(english(words.fields().get("price"))).containsExactly("doc values NUMERIC in _0, SORTED in _1");
        assertThat(english(words.fields().get("loc")))
                .containsExactly("points of 2×4 in _0, 1×8 in _2 (dimensions×bytes/indexed dimensions)");
        assertThat(english(words.fields().get("vec")))
                .containsExactly("vectors of 4 FLOAT32 COSINE in _0, 8 FLOAT32 COSINE in _1");
        assertThat(english(words.index()))
                .containsExactly(
                        "index sort <long: \"id\"> in _0, <string: \"name\"> in _1",
                        "two soft-deletes fields: a, b",
                        "two parent fields: p, q",
                        "not sorted by the index sort: _1, _2");
    }

    @Test
    void severalIndexesNameTheirDirectoriesWithTheSegments() {
        SchemaText.Words words = words(
                new IndexSchemaDifferences(
                        PATH + "/a",
                        List.of(norms("title", "_0", "_1")),
                        List.of(),
                        List.of(twoFields(ConvertErrorKind.TWO_PARENT_FIELDS, "p", "q"))),
                new IndexSchemaDifferences(PATH + "/b", List.of(), List.of(), List.of()),
                new IndexSchemaDifferences(
                        PATH + "/c/d",
                        List.of(postings("title", "_4", "_5", IndexOptions.DOCS_AND_FREQS, ConvertPart.POSITIONS)),
                        List.of(),
                        List.of()));

        assertThat(words.count()).isEqualTo(1);
        assertThat(english(words.fields().get("title")))
                .containsExactly("norms in a/_0, omitted in a/_1", "positions in c/d/_4, only freqs in c/d/_5");
        assertThat(english(words.index())).containsExactly("two parent fields in a: p, q");
    }
}
