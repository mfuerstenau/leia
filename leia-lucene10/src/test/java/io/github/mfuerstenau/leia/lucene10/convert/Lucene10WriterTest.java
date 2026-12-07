package io.github.mfuerstenau.leia.lucene10.convert;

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
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.IntPoint;
import org.apache.lucene.index.BinaryDocValues;
import org.apache.lucene.index.CheckIndex;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.FloatVectorValues;
import org.apache.lucene.index.KnnVectorValues;
import org.apache.lucene.index.LeafReader;
import org.apache.lucene.index.NumericDocValues;
import org.apache.lucene.index.PostingsEnum;
import org.apache.lucene.index.SegmentInfos;
import org.apache.lucene.index.SortedDocValues;
import org.apache.lucene.index.SortedNumericDocValues;
import org.apache.lucene.index.SortedSetDocValues;
import org.apache.lucene.index.Term;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.search.DocIdSetIterator;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.BytesRef;
import org.apache.lucene.util.SmallFloat;
import org.apache.lucene.util.Version;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class Lucene10WriterTest {

    private static final FieldSpec BODY =
            new FieldSpec("body", 0, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS, true, true, true, NONE);
    private static final FieldSpec ID = new FieldSpec("id", 1, IndexOptions.DOCS, false, false, false, SORTED);
    private static final FieldSpec RANK =
            new FieldSpec("rank", 2, IndexOptions.NONE, false, false, false, NUMERIC, 1, 1, 4, null, false, false);
    private static final FieldSpec TAGS = new FieldSpec("tags", 3, IndexOptions.NONE, false, false, false, SORTED_SET);
    private static final FieldSpec NUMS =
            new FieldSpec("nums", 4, IndexOptions.NONE, false, false, false, SORTED_NUMERIC);
    private static final FieldSpec BIN = new FieldSpec("bin", 5, IndexOptions.NONE, false, false, false, BINARY);
    private static final FieldSpec VEC = new FieldSpec(
            "vec",
            6,
            IndexOptions.NONE,
            false,
            false,
            false,
            NONE,
            0,
            0,
            0,
            new RuntimeIndex.VectorFormat(
                    2, RuntimeIndex.VectorEncoding.FLOAT32, RuntimeIndex.VectorSimilarity.EUCLIDEAN),
            false,
            false);

    @TempDir
    Path temp;

    private final List<String> reports = new ArrayList<>();
    private final Writer.Progress progress = (segment, phase, done) -> reports.add(segment + " " + phase + " " + done);

    private static Position at(int position, int start, int end, String payload) {
        return new Position(position, start, end, bytes(payload));
    }

    /** Three documents, the middle one deleted, with every kind of data. */
    private static FakeSegmentSource everything() {
        FakeSegmentSource.Builder b = FakeSegmentSource.builder("_0", 3).luceneVersion("3.6.2");
        for (FieldSpec field : List.of(BODY, ID, RANK, TAGS, NUMS, BIN, VEC)) {
            b.field(field);
        }
        String[] ids = {"a", "b", "c"};
        for (int doc = 0; doc < 3; doc++) {
            b.stored(doc, "id", new StoredValue.Text(ids[doc]))
                    .stored(doc, "rank", new StoredValue.Numeric(doc * 10))
                    .stored(doc, "bin", new StoredValue.Binary(new byte[] {(byte) doc}))
                    .stored(doc, "nums", new StoredValue.Numeric((long) doc))
                    .stored(doc, "tags", new StoredValue.Numeric(doc + 0.5f))
                    .stored(doc, "vec", new StoredValue.Numeric(doc + 0.25d))
                    .posting("id", ids[doc], doc, 1)
                    .sorted("id", doc, ids[doc])
                    .numeric("rank", doc, doc * 10L)
                    .point("rank", doc, IntPoint.pack(doc * 10).bytes)
                    .sorted("tags", doc, "t" + doc, "all")
                    .sortedNumeric("nums", doc, 7, doc)
                    .binary("bin", doc, new byte[] {(byte) doc, 1})
                    .vector("vec", doc, new RuntimeIndex.Vector.Floats(new float[] {doc, 1}))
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

    private Writer.Result write(List<SegmentSource> sources, Writer.Options options) throws IOException {
        return new Lucene10Writer().write(temp.resolve("out"), sources, options, progress);
    }

    private static Writer.Options keep() {
        return new Writer.Options(Writer.Segments.KEEP, Writer.Norms.COPY, Map.of("source", "test"));
    }

    private Directory out() throws IOException {
        return FSDirectory.open(temp.resolve("out"));
    }

    @Test
    void aSegmentIsWrittenOnceAsALucene10IndexWithoutItsDeletedDocuments() throws IOException {
        Writer.Result result = write(List.of(everything()), keep());

        assertThat(result).isEqualTo(new Writer.Result(1, 2));
        try (Directory dir = out()) {
            SegmentInfos infos = SegmentInfos.readLatestCommit(dir);
            assertThat(infos.getIndexCreatedVersionMajor()).isEqualTo(Version.LATEST.major);
            assertThat(infos.getUserData()).containsEntry("source", "test");
            assertThat(check(dir)).isTrue();
        }
    }

    @Test
    void postingsKeepTheirPositionsOffsetsAndPayloads() throws IOException {
        write(List.of(everything()), keep());

        try (Directory dir = out();
                DirectoryReader reader = DirectoryReader.open(dir)) {
            LeafReader leaf = reader.leaves().getFirst().reader();
            PostingsEnum quick = leaf.postings(new Term("body", "quick"), PostingsEnum.OFFSETS | PostingsEnum.PAYLOADS);
            assertThat(quick.nextDoc()).isZero();
            assertThat(quick.freq()).isEqualTo(2);
            assertThat(quick.nextPosition()).isZero();
            assertThat(List.of(quick.startOffset(), quick.endOffset())).containsExactly(0, 5);
            assertThat(quick.getPayload()).isEqualTo(new BytesRef("p0"));
            assertThat(quick.nextPosition()).isEqualTo(3);
            assertThat(quick.getPayload()).isEqualTo(new BytesRef("p1"));
            // The deleted document 1 is gone, so document 2 is now 1.
            assertThat(quick.nextDoc()).isEqualTo(1);
            assertThat(quick.nextPosition()).isEqualTo(1);
            assertThat(quick.getPayload()).isNull();
            assertThat(quick.nextDoc()).isEqualTo(DocIdSetIterator.NO_MORE_DOCS);
            assertThat(terms(leaf.terms("id"))).containsExactly("a", "c");
            assertThat(leaf.getNormValues("body").advanceExact(1)).isTrue();
        }
    }

    @Test
    void storedFieldsKeepTheirTypes() throws IOException {
        write(List.of(everything()), keep());

        try (Directory dir = out();
                DirectoryReader reader = DirectoryReader.open(dir)) {
            Document doc = reader.storedFields().document(1);
            assertThat(doc.get("id")).isEqualTo("c");
            assertThat(doc.getField("rank").numericValue()).isEqualTo(20);
            assertThat(doc.getField("nums").numericValue()).isEqualTo(2L);
            assertThat(doc.getField("tags").numericValue()).isEqualTo(2.5f);
            assertThat(doc.getField("vec").numericValue()).isEqualTo(2.25d);
            assertThat(doc.getBinaryValue("bin")).isEqualTo(new BytesRef(new byte[] {2}));
        }
    }

    @Test
    void docValuesPointsAndVectorsAreCarriedOver() throws IOException {
        write(List.of(everything()), keep());

        try (Directory dir = out();
                DirectoryReader reader = DirectoryReader.open(dir)) {
            LeafReader leaf = reader.leaves().getFirst().reader();
            NumericDocValues rank = leaf.getNumericDocValues("rank");
            assertThat(rank.advanceExact(1)).isTrue();
            assertThat(rank.longValue()).isEqualTo(20);
            SortedDocValues id = leaf.getSortedDocValues("id");
            assertThat(id.getValueCount()).isEqualTo(2);
            assertThat(id.advanceExact(1)).isTrue();
            assertThat(id.lookupOrd(id.ordValue())).isEqualTo(new BytesRef("c"));
            SortedSetDocValues tags = leaf.getSortedSetDocValues("tags");
            assertThat(tags.advanceExact(0)).isTrue();
            assertThat(tags.docValueCount()).isEqualTo(2);
            assertThat(tags.lookupOrd(tags.nextOrd())).isEqualTo(new BytesRef("all"));
            assertThat(tags.lookupOrd(tags.nextOrd())).isEqualTo(new BytesRef("t0"));
            SortedNumericDocValues nums = leaf.getSortedNumericDocValues("nums");
            assertThat(nums.advanceExact(1)).isTrue();
            assertThat(List.of(nums.nextValue(), nums.nextValue())).containsExactly(2L, 7L);
            BinaryDocValues bin = leaf.getBinaryDocValues("bin");
            assertThat(bin.advanceExact(1)).isTrue();
            assertThat(bin.binaryValue()).isEqualTo(new BytesRef(new byte[] {2, 1}));
            IndexSearcher searcher = new IndexSearcher(reader);
            assertThat(searcher.count(IntPoint.newRangeQuery("rank", 0, 15))).isEqualTo(1);
            assertThat(searcher.count(IntPoint.newExactQuery("rank", 20))).isEqualTo(1);
            FloatVectorValues vectors = leaf.getFloatVectorValues("vec");
            KnnVectorValues.DocIndexIterator it = vectors.iterator();
            assertThat(it.nextDoc()).isZero();
            assertThat(it.nextDoc()).isEqualTo(1);
            assertThat(vectors.vectorValue(it.index())).containsExactly(2, 1);
        }
    }

    @Test
    void termVectorsAreCarriedOver() throws IOException {
        write(List.of(everything()), keep());

        try (Directory dir = out();
                DirectoryReader reader = DirectoryReader.open(dir)) {
            Terms vector = reader.termVectors().get(1, "body");
            assertThat(vector.hasOffsets()).isTrue();
            assertThat(terms(vector)).containsExactly("fox", "quick");
            assertThat(reader.termVectors().get(0)).isNull();
        }
    }

    @Test
    void eachSourceSegmentBecomesASegmentInOrder() throws IOException {
        Writer.Result result = write(List.of(single("_0", "a"), single("_1", "b")), keep());

        assertThat(result).isEqualTo(new Writer.Result(2, 2));
        try (Directory dir = out();
                DirectoryReader reader = DirectoryReader.open(dir)) {
            assertThat(reader.storedFields().document(0).get("id")).isEqualTo("a");
            assertThat(reader.storedFields().document(1).get("id")).isEqualTo("b");
        }
    }

    @Test
    void oneSegmentMergesThemAll() throws IOException {
        Writer.Result result = write(
                List.of(single("_0", "a"), single("_1", "b")),
                new Writer.Options(Writer.Segments.ONE, Writer.Norms.COPY, Map.of()));

        assertThat(result).isEqualTo(new Writer.Result(1, 2));
        assertThat(reports).contains("1 MERGE 0");
    }

    private static FakeSegmentSource single(String name, String id) {
        return FakeSegmentSource.builder(name, 1)
                .field(new FieldSpec("id", 0, IndexOptions.NONE, false, false, false, NONE))
                .stored(0, "id", new StoredValue.Text(id))
                .build();
    }

    @Test
    void segmentsThatIndexAFieldDifferentlyAreWrittenWithTheLeast() throws IOException {
        FakeSegmentSource positions = FakeSegmentSource.builder("_0", 1)
                .field(new FieldSpec("body", 0, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS, true, false, false, NONE))
                .posting("body", "x", 0, new Position(0, null, null, null), new Position(4, null, null, null))
                .norm("body", 0, 120)
                .build();
        FakeSegmentSource freqs = FakeSegmentSource.builder("_1", 1)
                .field(new FieldSpec("body", 0, IndexOptions.DOCS_AND_FREQS, true, false, false, NONE))
                .posting("body", "x", 0, 3)
                .norm("body", 0, 121)
                .build();
        Writer.Plan plan = new Lucene10Writer().plan(List.of(positions, freqs));
        assertThat(plan.changes())
                .containsExactly(Writer.Change.postings(
                        "body", "_0", "_1", List.of(Writer.Part.POSITIONS), IndexOptions.DOCS_AND_FREQS));

        write(List.of(positions, freqs), keep());

        try (Directory dir = out();
                DirectoryReader reader = DirectoryReader.open(dir)) {
            FieldInfo body = reader.leaves().getFirst().reader().getFieldInfos().fieldInfo("body");
            assertThat(body.getIndexOptions()).isEqualTo(org.apache.lucene.index.IndexOptions.DOCS_AND_FREQS);
            assertThat(reader.totalTermFreq(new Term("body", "x"))).isEqualTo(5);
            assertThat(check(dir)).isTrue();
        }
    }

    @Test
    void normsAreRecomputedFromTheFieldsLength() throws IOException {
        FakeSegmentSource source = FakeSegmentSource.builder("_0", 1)
                .luceneVersion("3.6.2")
                .field(new FieldSpec("body", 0, IndexOptions.DOCS_AND_FREQS, true, false, false, NONE))
                .posting("body", "a", 0, 3)
                .posting("body", "b", 0, 2)
                .norm("body", 0, 124)
                .build();

        write(List.of(source), new Writer.Options(Writer.Segments.KEEP, Writer.Norms.RECOMPUTE, Map.of()));

        try (Directory dir = out();
                DirectoryReader reader = DirectoryReader.open(dir)) {
            NumericDocValues norms = reader.leaves().getFirst().reader().getNormValues("body");
            assertThat(norms.advanceExact(0)).isTrue();
            assertThat(norms.longValue()).isEqualTo(SmallFloat.intToByte4(5));
        }
    }

    @Test
    void theIndexSortIsKeptAndAnUnsortedSegmentIsSortedOnWrite() throws IOException {
        SortSpec byRank = new SortSpec("rank", SortType.LONG, false, Selector.NONE, null, false);
        FieldSpec rank = new FieldSpec("rank", 0, IndexOptions.NONE, false, false, false, NUMERIC);
        FakeSegmentSource sorted = FakeSegmentSource.builder("_0", 2)
                .field(rank)
                .sort(byRank)
                .numeric("rank", 0, 1)
                .numeric("rank", 1, 2)
                .build();
        FakeSegmentSource unsorted = FakeSegmentSource.builder("_1", 2)
                .field(rank)
                .numeric("rank", 0, 9)
                .numeric("rank", 1, 3)
                .stored(0, "rank", new StoredValue.Numeric(9L))
                .stored(1, "rank", new StoredValue.Numeric(3L))
                .build();

        write(List.of(sorted, unsorted), keep());

        try (Directory dir = out();
                DirectoryReader reader = DirectoryReader.open(dir)) {
            assertThat(reader.leaves().getFirst().reader().getMetaData().sort().toString())
                    .isEqualTo("<long: \"rank\">");
            LeafReader second = reader.leaves().get(1).reader();
            assertThat(second.storedFields().document(0).getField("rank").numericValue())
                    .isEqualTo(3L);
            assertThat(check(dir)).isTrue();
        }
    }

    @Test
    void aTargetWithFilesIsRefusedAndLeftAsItIs() throws IOException {
        Path out = Files.createDirectories(temp.resolve("out"));
        Files.writeString(out.resolve("keep.txt"), "mine");

        assertThatThrownBy(() -> write(List.of(single("_0", "a")), keep()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("isn't empty");
        try (var files = Files.list(out)) {
            assertThat(files).containsExactly(out.resolve("keep.txt"));
        }
    }

    @Test
    void aPlanWithErrorsIsNotWritten() {
        FakeSegmentSource numeric = FakeSegmentSource.builder("_0", 1)
                .field(new FieldSpec("rank", 0, IndexOptions.NONE, false, false, false, NUMERIC))
                .build();
        FakeSegmentSource sorted = FakeSegmentSource.builder("_1", 1)
                .field(new FieldSpec("rank", 0, IndexOptions.NONE, false, false, false, SORTED))
                .build();

        assertThatThrownBy(() -> write(List.of(numeric, sorted), keep()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("DOC_VALUES_DIFFER");
        assertThat(temp.resolve("out")).doesNotExist();
    }

    @Test
    void vectorsOfMoreDimensionsThanLuceneTakesAreAnError() {
        FieldSpec wide = new FieldSpec(
                "vec",
                0,
                IndexOptions.NONE,
                false,
                false,
                false,
                NONE,
                0,
                0,
                0,
                new RuntimeIndex.VectorFormat(
                        5000, RuntimeIndex.VectorEncoding.FLOAT32, RuntimeIndex.VectorSimilarity.EUCLIDEAN),
                false,
                false);

        Writer.Plan plan = new Lucene10Writer()
                .plan(List.of(FakeSegmentSource.builder("_0", 1).field(wide).build()));

        assertThat(plan.errors())
                .containsExactly(Writer.PlanError.tooManyDimensions(
                        Writer.PlanErrorKind.TOO_MANY_VECTOR_DIMENSIONS, "vec", 5000, 1024));
    }

    @Test
    void aProgressThatThrowsStopsTheWriteWithoutACommit() {
        Writer.Progress stop = (segment, phase, done) -> {
            if (phase == Writer.Phase.STORED_FIELDS) {
                throw new CancellationException("stopped");
            }
        };

        assertThatThrownBy(() -> new Lucene10Writer().write(temp.resolve("out"), List.of(everything()), keep(), stop))
                .isInstanceOf(CancellationException.class);
        assertThat(temp.resolve("out").resolve("segments_1")).doesNotExist();
    }

    @Test
    void progressIsReportedPerSegmentAndPhase() throws IOException {
        write(List.of(everything()), keep());

        assertThat(reports)
                .contains("0 POSTINGS 0", "0 STORED_FIELDS 0", "0 DOC_VALUES 0", "0 POINTS 0", "0 VECTORS 0")
                .endsWith("0 COMMIT 0");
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
            check.setInfoStream(new PrintStream(out, true, StandardCharsets.UTF_8));
            boolean clean = check.checkIndex().clean;
            if (!clean) {
                System.err.println(out.toString(StandardCharsets.UTF_8));
            }
            return clean;
        }
    }
}
