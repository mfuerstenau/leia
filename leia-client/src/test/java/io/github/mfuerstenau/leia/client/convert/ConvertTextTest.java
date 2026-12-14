package io.github.mfuerstenau.leia.client.convert;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChangeKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesOutcome;
import io.github.mfuerstenau.leia.protocol.convert.ConvertError;
import io.github.mfuerstenau.leia.protocol.convert.ConvertErrorKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPart;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPhase;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarning;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarningKind;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/** How a copy is worded, alike on the command line and in a window (ADR 0134, ADR 0136, ADR 0155 §6). */
class ConvertTextTest {

    private static ConvertPlan plan(int documents, int segments, int deleted) {
        return new ConvertPlan(
                new ConvertTarget("lucene10", "10.6.0", 10),
                segments,
                documents,
                deleted,
                ConvertNorms.COPY,
                List.of(),
                List.of(),
                List.of());
    }

    private static ConvertChange postings(List<ConvertPart> dropped, IndexOptions kept) {
        return new ConvertChange("body", ConvertChangeKind.POSTINGS, "_0", "_1", dropped, kept);
    }

    private static String english(Message message) {
        return message.fallback();
    }

    private static ConvertError differ(ConvertErrorKind kind, String field, String value, String otherValue) {
        return new ConvertError(
                kind,
                Optional.ofNullable(field),
                List.of(),
                Optional.of("_0"),
                Optional.of("_2"),
                Optional.of(value),
                Optional.of(otherValue),
                OptionalInt.empty(),
                OptionalInt.empty());
    }

    private static ConvertError about(ConvertErrorKind kind, String field) {
        return new ConvertError(
                kind,
                Optional.ofNullable(field),
                List.of(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                OptionalInt.empty(),
                OptionalInt.empty());
    }

    private static ConvertError twoFields(ConvertErrorKind kind) {
        return new ConvertError(
                kind,
                Optional.empty(),
                List.of("a", "b"),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                OptionalInt.empty(),
                OptionalInt.empty());
    }

    private static ConvertError tooMany(ConvertErrorKind kind, int dimensions, int max) {
        return new ConvertError(
                kind,
                Optional.of("at"),
                List.of(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                OptionalInt.of(dimensions),
                OptionalInt.of(max));
    }

    @Test
    void whyACopyCantBeWritten() {
        String lucene = "7.7.3";
        assertThat(english(ConvertText.error(
                        differ(ConvertErrorKind.DOC_VALUES_DIFFER, "rank", "NUMERIC", "SORTED"), lucene)))
                .isEqualTo("rank: doc values NUMERIC in _0 but SORTED in _2");
        assertThat(english(ConvertText.error(differ(ConvertErrorKind.POINTS_DIFFER, "at", "1×8", "2×4/1"), lucene)))
                .isEqualTo("at: points of 1×8 in _0 but 2×4/1 in _2 (dimensions×bytes/indexed dimensions)");
        assertThat(english(ConvertText.error(
                        differ(ConvertErrorKind.VECTORS_DIFFER, "vec", "2 FLOAT32 COSINE", "3 FLOAT32 COSINE"),
                        lucene)))
                .isEqualTo("vec: vectors of 2 FLOAT32 COSINE in _0 but 3 FLOAT32 COSINE in _2");
        assertThat(english(ConvertText.error(
                        differ(ConvertErrorKind.INDEX_SORT_DIFFERS, null, "<long: \"id\">", "<int: \"rank\">!"),
                        lucene)))
                .isEqualTo("index sort <long: \"id\"> in _0 but <int: \"rank\">! in _2");
        assertThat(english(ConvertText.error(twoFields(ConvertErrorKind.TWO_SOFT_DELETES_FIELDS), lucene)))
                .isEqualTo("two soft-deletes fields: a, b");
        assertThat(english(ConvertText.error(twoFields(ConvertErrorKind.TWO_PARENT_FIELDS), lucene)))
                .isEqualTo("two parent fields: a, b");
        assertThat(english(ConvertText.error(about(ConvertErrorKind.POINTS_UNSUPPORTED, "at"), lucene)))
                .isEqualTo("at: points, which Lucene 7.7.3 doesn't have");
        assertThat(english(ConvertText.error(about(ConvertErrorKind.VECTORS_UNSUPPORTED, "vec"), lucene)))
                .isEqualTo("vec: KNN vectors, which Lucene 7.7.3 doesn't have");
        assertThat(english(ConvertText.error(about(ConvertErrorKind.SOFT_DELETES_UNSUPPORTED, "soft"), lucene)))
                .isEqualTo("soft: soft deletes, which Lucene 7.7.3 doesn't have");
        assertThat(english(ConvertText.error(about(ConvertErrorKind.PARENT_UNSUPPORTED, "parent"), lucene)))
                .isEqualTo("parent: a parent field of document blocks, which Lucene 7.7.3 doesn't record");
        assertThat(english(ConvertText.error(about(ConvertErrorKind.INDEX_SORT_UNSUPPORTED, null), lucene)))
                .isEqualTo("an index sort, which Lucene 7.7.3 doesn't have");
        assertThat(english(ConvertText.error(tooMany(ConvertErrorKind.TOO_MANY_POINT_DIMENSIONS, 9, 8), lucene)))
                .isEqualTo("at: points of 9 dimensions, more than Lucene 7.7.3's 8");
        assertThat(english(
                        ConvertText.error(tooMany(ConvertErrorKind.TOO_MANY_VECTOR_DIMENSIONS, 5000, 1024), "10.6.0")))
                .isEqualTo("at: vectors of 5,000 dimensions, more than Lucene 10.6.0's 1,024");
    }

    @Test
    void thePlanInOneLine() {
        assertThat(english(ConvertText.planSummary(plan(487, 3, 13))))
                .isEqualTo("487 documents in 3 segments; 13 deleted ones dropped");
        assertThat(english(ConvertText.planSummary(plan(2048, 3, 0)))).isEqualTo("2,048 documents in 3 segments");
        assertThat(english(ConvertText.planSummary(plan(1, 1, 1))))
                .isEqualTo("1 document in 1 segment; 1 deleted one dropped");
        assertThat(english(ConvertText.norms(ConvertNorms.COPY))).isEqualTo("copied");
        assertThat(english(ConvertText.norms(ConvertNorms.RECOMPUTE))).isEqualTo("computed anew");
    }

    @Test
    void whatAFieldLoses() {
        assertThat(english(ConvertText.change(postings(List.of(ConvertPart.POSITIONS), IndexOptions.DOCS_AND_FREQS))))
                .isEqualTo("body: positions dropped in _0 (only freqs in _1)");
        assertThat(english(ConvertText.change(postings(
                        List.of(ConvertPart.FREQS, ConvertPart.POSITIONS, ConvertPart.PAYLOADS), IndexOptions.DOCS))))
                .isEqualTo("body: freqs, positions and payloads dropped in _0 (only docs in _1)");
        assertThat(english(ConvertText.change(
                        postings(List.of(ConvertPart.OFFSETS), IndexOptions.DOCS_AND_FREQS_AND_POSITIONS))))
                .isEqualTo("body: offsets dropped in _0 (only positions in _1)");
        assertThat(english(ConvertText.change(
                        new ConvertChange("body", ConvertChangeKind.NORMS, "_0", "_1", List.of(), IndexOptions.NONE))))
                .isEqualTo("body: norms dropped in _0 (omitted in _1)");
    }

    @Test
    void everyCombinationOfDroppedPartsHasItsWords() {
        List<List<ConvertPart>> combinations = List.of(
                List.of(ConvertPart.FREQS),
                List.of(ConvertPart.FREQS, ConvertPart.POSITIONS),
                List.of(ConvertPart.FREQS, ConvertPart.POSITIONS, ConvertPart.OFFSETS),
                List.of(ConvertPart.FREQS, ConvertPart.POSITIONS, ConvertPart.PAYLOADS),
                List.of(ConvertPart.FREQS, ConvertPart.POSITIONS, ConvertPart.OFFSETS, ConvertPart.PAYLOADS),
                List.of(ConvertPart.POSITIONS),
                List.of(ConvertPart.POSITIONS, ConvertPart.OFFSETS),
                List.of(ConvertPart.POSITIONS, ConvertPart.PAYLOADS),
                List.of(ConvertPart.POSITIONS, ConvertPart.OFFSETS, ConvertPart.PAYLOADS),
                List.of(ConvertPart.OFFSETS));
        for (List<ConvertPart> dropped : combinations) {
            assertThat(english(ConvertText.change(postings(dropped, IndexOptions.DOCS))))
                    .as("%s", dropped)
                    .doesNotContain("-")
                    .contains(dropped.getLast().name().toLowerCase(java.util.Locale.ROOT) + " dropped");
        }
    }

    @Test
    void whatIsntCarriedOver() {
        assertThat(english(ConvertText.warning(
                        new ConvertWarning(ConvertWarningKind.DELETED_DROPPED, Optional.empty(), OptionalInt.of(13)),
                        "10.6.0")))
                .isEqualTo("13 deleted documents are dropped, so the documents after them get new numbers");
        assertThat(english(ConvertText.warning(new ConvertWarning(ConvertWarningKind.NORMS_RECOMPUTED), "10.6.0")))
                .isEqualTo("Norms are computed anew from each field's length, as Lucene 10.6.0 does; index-time"
                        + " boosts in the old norms are lost");
        assertThat(english(ConvertText.warning(new ConvertWarning(ConvertWarningKind.TRIE_NUMERICS), "10.6.0")))
                .isEqualTo("Numeric fields of Lucene before 6 are trie-encoded terms, and stay terms, not points");
        assertThat(english(ConvertText.warning(new ConvertWarning(ConvertWarningKind.PER_FIELD_FORMATS), "10.6.0")))
                .isEqualTo("Per-field formats, such as those of completion fields, become Lucene 10.6.0's defaults");
        assertThat(english(ConvertText.warning(
                        new ConvertWarning(ConvertWarningKind.UNSORTED_SEGMENT, Optional.of("_1"), OptionalInt.empty()),
                        "10.6.0")))
                .isEqualTo("_1 isn't sorted by the index sort and is sorted on write");
        assertThat(english(ConvertText.warning(
                        new ConvertWarning(ConvertWarningKind.HNSW_REBUILT, Optional.of("vec"), OptionalInt.empty()),
                        "10.6.0")))
                .isEqualTo("vec: the HNSW graph is built anew, with Lucene 10.6.0's default parameters and no"
                        + " quantization");
    }

    @Test
    void whereTheCopyIs() {
        assertThat(english(ConvertText.progress(new GetConvertResult(0, 3, Optional.empty(), 0, Optional.empty()))))
                .isEqualTo("Starting the copy…");
        assertThat(english(ConvertText.progress(
                        new GetConvertResult(1, 3, Optional.of(ConvertPhase.POSTINGS), 12, Optional.empty()))))
                .isEqualTo("Copying segment 2 of 3: terms and postings, 12 items");
        assertThat(english(ConvertText.progress(
                        new GetConvertResult(1, 3, Optional.of(ConvertPhase.NORMS), 0, Optional.empty()))))
                .isEqualTo("Copying segment 2 of 3: norms");
        assertThat(english(ConvertText.progress(
                        new GetConvertResult(0, 1, Optional.of(ConvertPhase.POINTS), 2048, Optional.empty()))))
                .isEqualTo("Copying segment 1 of 1: points, 2,048 items");
        assertThat(ConvertText.segmentPhase(
                                new GetConvertResult(2, 3, Optional.of(ConvertPhase.MERGE), 0, Optional.empty()))
                        .map(Message::fallback))
                .hasValue("segment 3 of 3: merging into one segment");
        assertThat(ConvertText.segmentPhase(new GetConvertResult(0, 3, Optional.empty(), 0, Optional.empty())))
                .isEmpty();
    }

    @Test
    void everyPhaseHasAName() {
        for (ConvertPhase phase : ConvertPhase.values()) {
            assertThat(english(ConvertText.segmentPhase(
                                    new GetConvertResult(0, 1, Optional.of(phase), 0, Optional.empty()))
                            .orElseThrow()))
                    .startsWith("segment 1 of 1: ")
                    .doesNotContain("{");
        }
    }

    @Test
    void whatWasWritten() {
        assertThat(english(ConvertText.written(new ConvertResult("/data/copy", "10.6.0", 1, 487, List.of()))))
                .isEqualTo("Wrote 487 documents in 1 segment with Lucene 10.6.0 to /data/copy");
    }

    private static ConvertWarning about(ConvertWarningKind kind, String field) {
        return new ConvertWarning(kind, Optional.of(field), OptionalInt.empty());
    }

    @Test
    void theDocValuesDerivedFromTerms() {
        assertThat(english(ConvertText.docValues(new ConvertDocValues("id", ConvertDocValuesKind.SORTED))))
                .isEqualTo("id: SORTED doc values from its terms");
        assertThat(english(ConvertText.docValues(new ConvertDocValues("price", ConvertDocValuesKind.INT, "price_dv"))))
                .isEqualTo("price: NUMERIC ints doc values from its terms, as price_dv");
        assertThat(english(ConvertText.docValues(new ConvertDocValues("id", ConvertDocValuesKind.SORTED, "id"))))
                .as("under its own name, named again")
                .isEqualTo("id: SORTED doc values from its terms");

        assertThat(english(ConvertText.docValuesOutcome(
                        new ConvertDocValuesOutcome("id", ConvertDocValuesKind.SORTED, 6, 0, 0))))
                .isEqualTo("id: 6 documents with a value");
        assertThat(english(ConvertText.docValuesOutcome(
                        new ConvertDocValuesOutcome("n", ConvertDocValuesKind.LONG, 1, 1, 2))))
                .isEqualTo("n: 1 document with a value, 1 with several terms, 2 terms not numbers");

        String lucene = "10.6.0";
        assertThat(english(ConvertText.warning(about(ConvertWarningKind.DOC_VALUES_SEVERAL, "tag"), lucene)))
                .isEqualTo("tag: a document with several terms gets the last in term order as its doc value");
        assertThat(english(ConvertText.warning(about(ConvertWarningKind.DOC_VALUES_UNCHECKED, "id"), lucene)))
                .isEqualTo("id: whether a document has several terms is counted only by the copy");
        assertThat(english(ConvertText.warning(about(ConvertWarningKind.DOC_VALUES_FIXED_SCHEMA, "id"), lucene)))
                .isEqualTo("id: Lucene 10.6.0 refuses a later document with id but without these doc values, so its"
                        + " writer must add them");
        assertThat(english(ConvertText.warning(about(ConvertWarningKind.DOC_VALUES_LATER_DOCS, "tag_dv"), lucene)))
                .isEqualTo("tag_dv: a document added later has no value unless its writer adds one");
    }

    @Test
    void whyDocValuesCantBeDerived() {
        String lucene = "10.6.0";
        assertThat(english(ConvertText.error(field(ConvertErrorKind.DOC_VALUES_NOT_INDEXED, "x"), lucene)))
                .isEqualTo("x: no segment indexes it, so it has no terms to derive doc values from");
        assertThat(english(ConvertText.error(field(ConvertErrorKind.DOC_VALUES_PRESENT, "rank"), lucene)))
                .isEqualTo("rank: has doc values already");
        assertThat(english(ConvertText.error(field(ConvertErrorKind.DOC_VALUES_NAME_TAKEN, "tag"), lucene)))
                .isEqualTo("tag: a field of the index already, so derived doc values can't go under it");
        assertThat(english(ConvertText.error(
                        new ConvertError(
                                ConvertErrorKind.DOC_VALUES_TWICE,
                                Optional.empty(),
                                List.of("x"),
                                Optional.empty(),
                                Optional.empty(),
                                Optional.empty(),
                                Optional.empty(),
                                OptionalInt.empty(),
                                OptionalInt.empty()),
                        lucene)))
                .isEqualTo("x: doc values derived into it twice");
        assertThat(english(ConvertText.error(
                        new ConvertError(
                                ConvertErrorKind.DOC_VALUES_KIND,
                                Optional.of("price"),
                                List.of(),
                                Optional.of("_0"),
                                Optional.empty(),
                                Optional.of("TRIE_INT"),
                                Optional.of("SORTED"),
                                OptionalInt.empty(),
                                OptionalInt.empty()),
                        lucene)))
                .isEqualTo("price: SORTED can't come from trie-encoded ints in _0");
    }

    private static ConvertError field(ConvertErrorKind kind, String field) {
        return new ConvertError(
                kind,
                Optional.of(field),
                List.of(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                OptionalInt.empty(),
                OptionalInt.empty());
    }
}
