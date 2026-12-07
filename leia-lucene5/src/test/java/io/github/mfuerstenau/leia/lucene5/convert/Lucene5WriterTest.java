package io.github.mfuerstenau.leia.lucene5.convert;

import static io.github.mfuerstenau.leia.runtime.FakeSegmentSource.bytes;
import static io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType.BINARY;
import static io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType.NONE;
import static io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType.NUMERIC;
import static io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType.SORTED;
import static io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType.SORTED_NUMERIC;
import static io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType.SORTED_SET;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.runtime.Documents.Position;
import io.github.mfuerstenau.leia.runtime.Documents.VectorTerm;
import io.github.mfuerstenau.leia.runtime.FakeSegmentSource;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex.IndexOptions;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex.StoredValue;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.SegmentSource.FieldSpec;
import io.github.mfuerstenau.leia.runtime.SegmentSource.Selector;
import io.github.mfuerstenau.leia.runtime.SegmentSource.SortSpec;
import io.github.mfuerstenau.leia.runtime.SegmentSource.SortType;
import io.github.mfuerstenau.leia.runtime.Writer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.lucene.document.Document;
import org.apache.lucene.index.CheckIndex;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.LeafReader;
import org.apache.lucene.index.PostingsEnum;
import org.apache.lucene.index.SegmentInfos;
import org.apache.lucene.index.SortedDocValues;
import org.apache.lucene.index.SortedNumericDocValues;
import org.apache.lucene.index.SortedSetDocValues;
import org.apache.lucene.index.Term;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.search.DocIdSetIterator;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.BytesRef;
import org.apache.lucene.util.SmallFloat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class Lucene5WriterTest {

    private static final FieldSpec BODY =
            new FieldSpec("body", 0, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS, true, true, true, NONE);
    private static final FieldSpec ID = new FieldSpec("id", 1, IndexOptions.DOCS, false, false, false, SORTED);
    private static final FieldSpec RANK = new FieldSpec("rank", 2, IndexOptions.NONE, false, false, false, NUMERIC);
    private static final FieldSpec TAGS = new FieldSpec("tags", 3, IndexOptions.NONE, false, false, false, SORTED_SET);
    private static final FieldSpec NUMS =
            new FieldSpec("nums", 4, IndexOptions.NONE, false, false, false, SORTED_NUMERIC);
    private static final FieldSpec BIN = new FieldSpec("bin", 5, IndexOptions.NONE, false, false, false, BINARY);

    @TempDir
    Path temp;

    private static Position at(int position, int start, int end, String payload) {
        return new Position(position, start, end, bytes(payload));
    }

    /** Three documents, the middle one deleted, with what Lucene 5 keeps. */
    private static FakeSegmentSource everything() {
        FakeSegmentSource.Builder b = FakeSegmentSource.builder("_0", 3).luceneVersion("3.6.2");
        for (FieldSpec field : List.of(BODY, ID, RANK, TAGS, NUMS, BIN)) {
            b.field(field);
        }
        String[] ids = {"a", "b", "c"};
        for (int doc = 0; doc < 3; doc++) {
            b.stored(doc, "id", new StoredValue.Text(ids[doc]))
                    .stored(doc, "rank", new StoredValue.Numeric(doc * 10))
                    .stored(doc, "bin", new StoredValue.Binary(new byte[] {(byte) doc}))
                    .posting("id", ids[doc], doc, 1)
                    .sorted("id", doc, ids[doc])
                    .numeric("rank", doc, doc * 10L)
                    .sorted("tags", doc, "t" + doc, "all")
                    .sortedNumeric("nums", doc, 7, doc)
                    .binary("bin", doc, new byte[] {(byte) doc, 1})
                    .norm("body", doc, 100 + doc);
        }
        b.posting("body", "quick", 0, at(0, 0, 5, "p0"), at(3, 12, 17, "p1"))
                .posting("body", "quick", 2, at(1, 4, 9, ""))
                .posting("body", "fox", 2, at(0, 0, 3, "f"))
                .termVector(
                        2,
                        new SegmentSource.TermVectorField(
                                "body",
                                true,
                                true,
                                false,
                                List.of(
                                        new VectorTerm(bytes("fox"), 1, List.of(new Position(0, 0, 3, null))),
                                        new VectorTerm(bytes("quick"), 1, List.of(new Position(1, 4, 9, null))))))
                .delete(1);
        return b.build();
    }

    private Writer.Result write(List<SegmentSource> sources, Writer.Norms norms) throws IOException {
        return new Lucene5Writer()
                .write(
                        temp.resolve("out"),
                        sources,
                        new Writer.Options(Writer.Segments.KEEP, norms, Map.of("source", "test")),
                        (segment, phase, done) -> {});
    }

    private Directory out() throws IOException {
        return FSDirectory.open(temp.resolve("out"));
    }

    @Test
    void aSegmentIsWrittenOnceAsALucene5IndexWithoutItsDeletedDocuments() throws IOException {
        Writer.Result result = write(List.of(everything()), Writer.Norms.COPY);

        assertThat(result).isEqualTo(new Writer.Result(1, 2));
        try (Directory dir = out();
                DirectoryReader reader = DirectoryReader.open(dir)) {
            SegmentInfos infos = SegmentInfos.readLatestCommit(dir);
            assertThat(infos.getUserData()).containsEntry("source", "test");
            assertThat(infos.info(0).info.getVersion().major).isEqualTo(5);
            LeafReader leaf = reader.leaves().getFirst().reader();

            PostingsEnum quick = leaf.postings(new Term("body", "quick"), PostingsEnum.ALL);
            assertThat(quick.nextDoc()).isZero();
            assertThat(quick.freq()).isEqualTo(2);
            assertThat(quick.nextPosition()).isZero();
            assertThat(List.of(quick.startOffset(), quick.endOffset())).containsExactly(0, 5);
            assertThat(quick.getPayload()).isEqualTo(new BytesRef("p0"));
            assertThat(quick.nextPosition()).isEqualTo(3);
            assertThat(quick.nextDoc()).isEqualTo(1);
            assertThat(quick.nextDoc()).isEqualTo(DocIdSetIterator.NO_MORE_DOCS);
            assertThat(leaf.getNormValues("body").get(1)).isEqualTo(102);

            Document doc = reader.document(1);
            assertThat(doc.get("id")).isEqualTo("c");
            assertThat(doc.getField("rank").numericValue()).isEqualTo(20);
            assertThat(doc.getBinaryValue("bin")).isEqualTo(new BytesRef(new byte[] {2}));

            assertThat(leaf.getNumericDocValues("rank").get(1)).isEqualTo(20);
            assertThat(leaf.getDocsWithField("rank").get(1)).isTrue();
            SortedDocValues id = leaf.getSortedDocValues("id");
            assertThat(id.getValueCount()).isEqualTo(2);
            assertThat(id.lookupOrd(id.getOrd(1))).isEqualTo(new BytesRef("c"));
            SortedSetDocValues tags = leaf.getSortedSetDocValues("tags");
            tags.setDocument(0);
            assertThat(tags.lookupOrd(tags.nextOrd())).isEqualTo(new BytesRef("all"));
            assertThat(tags.lookupOrd(tags.nextOrd())).isEqualTo(new BytesRef("t0"));
            assertThat(tags.nextOrd()).isEqualTo(SortedSetDocValues.NO_MORE_ORDS);
            SortedNumericDocValues nums = leaf.getSortedNumericDocValues("nums");
            nums.setDocument(1);
            assertThat(List.of(nums.valueAt(0), nums.valueAt(1))).containsExactly(2L, 7L);
            assertThat(leaf.getBinaryDocValues("bin").get(1)).isEqualTo(new BytesRef(new byte[] {2, 1}));

            Terms vector = reader.getTermVector(1, "body");
            assertThat(vector.hasOffsets()).isTrue();
            assertThat(terms(vector)).containsExactly("fox", "quick");
            assertThat(check(dir)).isTrue();
        }
    }

    @Test
    void normsAreRecomputedAsLucene5sDefaultSimilarityDoes() throws IOException {
        FakeSegmentSource source = FakeSegmentSource.builder("_0", 1)
                .field(new FieldSpec("body", 0, IndexOptions.DOCS_AND_FREQS, true, false, false, NONE))
                .posting("body", "a", 0, 3)
                .posting("body", "b", 0, 1)
                .norm("body", 0, 1)
                .build();

        write(List.of(source), Writer.Norms.RECOMPUTE);

        try (Directory dir = out();
                DirectoryReader reader = DirectoryReader.open(dir)) {
            assertThat(reader.leaves().getFirst().reader().getNormValues("body").get(0))
                    .isEqualTo(SmallFloat.floatToByte315(0.5f));
        }
    }

    @Test
    void whatLucene5DoesntHaveIsAnError() {
        FieldSpec point =
                new FieldSpec("at", 0, IndexOptions.NONE, false, false, false, NONE, 1, 1, 4, null, false, false);
        FakeSegmentSource sorted = FakeSegmentSource.builder("_0", 1)
                .field(point)
                .sort(new SortSpec("at", SortType.INT, false, Selector.NONE, null, false))
                .build();

        Writer.Plan plan = new Lucene5Writer().plan(List.of(sorted));

        assertThat(plan.errors())
                .containsExactly(
                        Writer.PlanError.unsupported(Writer.PlanErrorKind.POINTS_UNSUPPORTED, "at"),
                        Writer.PlanError.unsupported(Writer.PlanErrorKind.INDEX_SORT_UNSUPPORTED, null));
        assertThatThrownBy(() -> write(List.of(sorted), Writer.Norms.COPY))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static List<String> terms(Terms terms) throws IOException {
        List<String> all = new ArrayList<>();
        TermsEnum it = terms.iterator();
        for (BytesRef term = it.next(); term != null; term = it.next()) {
            all.add(term.utf8ToString());
        }
        return all;
    }

    private static boolean check(Directory dir) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (CheckIndex check = new CheckIndex(dir)) {
            check.setInfoStream(new PrintStream(out, true, StandardCharsets.UTF_8), false);
            boolean clean = check.checkIndex().clean;
            if (!clean) {
                System.err.println(out.toString(StandardCharsets.UTF_8));
            }
            return clean;
        }
    }
}
