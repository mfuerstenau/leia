package io.github.mfuerstenau.leia.server.convert;

import static io.github.mfuerstenau.leia.server.convert.TrieTermsTest.intTerm;
import static io.github.mfuerstenau.leia.server.convert.TrieTermsTest.longTerm;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.convert.ConvertDerivable;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertError;
import io.github.mfuerstenau.leia.protocol.convert.ConvertErrorKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTermEncoding;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTermValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarning;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarningKind;
import io.github.mfuerstenau.leia.runtime.FakeSegmentSource;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.server.job.ScanProgress;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class DocValuesDerivationTest {

    private static SegmentSource.FieldSpec indexed(String name, int number) {
        return new SegmentSource.FieldSpec(
                name, number, RuntimeIndex.IndexOptions.DOCS, false, false, false, DocValuesType.NONE);
    }

    private static SegmentSource.FieldSpec withDocValues(String name, int number, DocValuesType type) {
        return new SegmentSource.FieldSpec(name, number, RuntimeIndex.IndexOptions.NONE, false, false, false, type);
    }

    /**
     * {@code id} single strings, {@code tag} several strings, {@code price} trie ints, {@code big} trie
     * longs, {@code rank} doc values alone, {@code title} indexed with doc values.
     */
    private static SegmentSource first() {
        return FakeSegmentSource.builder("_0", 2)
                .field(indexed("id", 0))
                .field(indexed("tag", 1))
                .field(indexed("price", 2))
                .field(indexed("big", 3))
                .field(withDocValues("rank", 4, DocValuesType.NUMERIC))
                .field(new SegmentSource.FieldSpec(
                        "title", 5, RuntimeIndex.IndexOptions.DOCS, false, false, false, DocValuesType.SORTED))
                .posting("id", "1", 0, 1)
                .posting("id", "2", 1, 1)
                .posting("tag", "a", 0, 1)
                .posting("tag", "b", 0, 1)
                .posting("price", intTerm(10, 0), 0, 1)
                .posting("big", longTerm(10, 0), 0, 1)
                .posting("title", "t", 0, 1)
                .numeric("rank", 0, 3)
                .sorted("title", 0, "t")
                .build();
    }

    /** {@code id} again, and {@code legacy}, of a Lucene before 4. */
    private static SegmentSource second() {
        return FakeSegmentSource.builder("_1", 1)
                .withoutTermStats()
                .field(indexed("id", 0))
                .field(indexed("legacy", 1))
                .posting("id", "3", 0, 1)
                .posting("legacy", "x", 0, 1)
                .build();
    }

    private static List<SegmentSource> sources() {
        return List.of(first(), second());
    }

    private static ConvertError error(ConvertErrorKind kind, String field) {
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

    private static ConvertWarning warning(ConvertWarningKind kind, String field) {
        return new ConvertWarning(kind, Optional.of(field), OptionalInt.empty());
    }

    @Test
    void theDerivableFieldsAreIndexedWithoutDocValues() throws IOException {
        assertThat(DocValuesDerivation.derivable(sources()))
                .containsExactly(
                        new ConvertDerivable("id", ConvertTermEncoding.TEXT, ConvertTermValues.UNKNOWN),
                        new ConvertDerivable("tag", ConvertTermEncoding.TEXT, ConvertTermValues.SEVERAL),
                        new ConvertDerivable("price", ConvertTermEncoding.TRIE_INT, ConvertTermValues.UNKNOWN),
                        new ConvertDerivable("big", ConvertTermEncoding.TRIE_LONG, ConvertTermValues.UNKNOWN),
                        new ConvertDerivable("legacy", ConvertTermEncoding.TEXT, ConvertTermValues.UNKNOWN));
        assertThat(DocValuesDerivation.derivable(List.of(first())))
                .first()
                .as("with every segment's statistics")
                .isEqualTo(new ConvertDerivable("id", ConvertTermEncoding.TEXT, ConvertTermValues.SINGLE));
    }

    @Test
    void nothingAskedIsNothingChecked() throws IOException {
        DocValuesDerivation.Checked checked = DocValuesDerivation.check(sources(), List.of(), 10);

        assertThat(checked.errors()).isEmpty();
        assertThat(checked.warnings()).isEmpty();
    }

    @Test
    void theRequestsAreChecked() throws IOException {
        DocValuesDerivation.Checked checked = DocValuesDerivation.check(
                sources(),
                List.of(
                        new ConvertDocValues("missing", ConvertDocValuesKind.SORTED),
                        new ConvertDocValues("rank", ConvertDocValuesKind.LONG),
                        new ConvertDocValues("title", ConvertDocValuesKind.SORTED),
                        new ConvertDocValues("id", ConvertDocValuesKind.SORTED, "tag"),
                        new ConvertDocValues("price", ConvertDocValuesKind.SORTED),
                        new ConvertDocValues("big", ConvertDocValuesKind.INT)),
                10);

        assertThat(checked.errors())
                .containsExactly(
                        error(ConvertErrorKind.DOC_VALUES_NOT_INDEXED, "missing"),
                        error(ConvertErrorKind.DOC_VALUES_NOT_INDEXED, "rank"),
                        error(ConvertErrorKind.DOC_VALUES_PRESENT, "title"),
                        error(ConvertErrorKind.DOC_VALUES_NAME_TAKEN, "tag"),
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
                        new ConvertError(
                                ConvertErrorKind.DOC_VALUES_KIND,
                                Optional.of("big"),
                                List.of(),
                                Optional.of("_0"),
                                Optional.empty(),
                                Optional.of("TRIE_LONG"),
                                Optional.of("INT"),
                                OptionalInt.empty(),
                                OptionalInt.empty()));
    }

    @Test
    void twoRequestsMayNotWriteOneField() throws IOException {
        DocValuesDerivation.Checked checked = DocValuesDerivation.check(
                sources(),
                List.of(
                        new ConvertDocValues("id", ConvertDocValuesKind.SORTED, "x"),
                        new ConvertDocValues("legacy", ConvertDocValuesKind.SORTED, "x"),
                        new ConvertDocValues("id", ConvertDocValuesKind.LONG, "id_number")),
                10);

        assertThat(checked.errors())
                .containsExactly(new ConvertError(
                        ConvertErrorKind.DOC_VALUES_TWICE,
                        Optional.empty(),
                        List.of("x"),
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty(),
                        OptionalInt.empty(),
                        OptionalInt.empty()));
    }

    @Test
    void theWarningsSayWhatTheWriterOfTheCopyMustDo() throws IOException {
        List<ConvertDocValues> requests = List.of(
                new ConvertDocValues("tag", ConvertDocValuesKind.SORTED),
                new ConvertDocValues("legacy", ConvertDocValuesKind.SORTED, "legacy_dv"),
                new ConvertDocValues("price", ConvertDocValuesKind.INT, "price"));

        assertThat(DocValuesDerivation.check(sources(), requests, 9).warnings())
                .containsExactly(
                        warning(ConvertWarningKind.DOC_VALUES_SEVERAL, "tag"),
                        warning(ConvertWarningKind.DOC_VALUES_FIXED_SCHEMA, "tag"),
                        warning(ConvertWarningKind.DOC_VALUES_UNCHECKED, "legacy"),
                        warning(ConvertWarningKind.DOC_VALUES_LATER_DOCS, "legacy_dv"),
                        warning(ConvertWarningKind.DOC_VALUES_UNCHECKED, "price"),
                        warning(ConvertWarningKind.DOC_VALUES_FIXED_SCHEMA, "price"));
        assertThat(DocValuesDerivation.check(sources(), requests, 7).warnings())
                .as("before Lucene 9, a field's doc values may be missing from a later document")
                .contains(warning(ConvertWarningKind.DOC_VALUES_LATER_DOCS, "tag"))
                .doesNotContain(warning(ConvertWarningKind.DOC_VALUES_FIXED_SCHEMA, "tag"));
    }

    @Test
    void derivingDecoratesEverySegment() throws IOException {
        DerivingSegment.Tally tally = new DerivingSegment.Tally();
        List<SegmentSource> derived = DocValuesDerivation.derive(
                sources(),
                List.of(new ConvertDocValues("id", ConvertDocValuesKind.LONG, "id_n")),
                tally,
                ScanProgress.NONE);

        assertThat(derived).hasSize(2);
        for (SegmentSource segment : derived) {
            SegmentSource.NumericCursor cursor = segment.numericDocValues("id_n");
            assertThat(cursor).isNotNull();
            while (cursor.nextDoc() != SegmentSource.NO_MORE_DOCS) {
                cursor.longValue();
            }
        }
        assertThat(tally.counts("id_n")).isEqualTo(new TermValues.Counts(3, 0, 0));
        List<SegmentSource> plain = sources();
        assertThat(DocValuesDerivation.derive(plain, List.of(), tally, ScanProgress.NONE))
                .as("nothing asked leaves the sources as they are")
                .isSameAs(plain);
    }
}
