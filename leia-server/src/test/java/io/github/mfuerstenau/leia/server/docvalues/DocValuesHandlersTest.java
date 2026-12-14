package io.github.mfuerstenau.leia.server.docvalues;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueCount;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueEntry;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueNumberCount;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesComparison;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesStats;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesParams;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesResult;
import io.github.mfuerstenau.leia.protocol.docvalues.StartDocValuesComparisonParams;
import io.github.mfuerstenau.leia.protocol.docvalues.StartDocValuesStatsParams;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.server.TestIndexes;
import io.github.mfuerstenau.leia.server.filter.Filters;
import io.github.mfuerstenau.leia.server.index.CurrentIndex;
import io.github.mfuerstenau.leia.server.job.Jobs;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.NumericDocValuesField;
import org.apache.lucene.document.SortedDocValuesField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.NoMergePolicy;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.BytesRef;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The doc values methods' handlers (ADR 0167) over an index of two segments whose {@code brand} has
 * its terms lowercased and its doc values as written, a sort key set apart.
 */
class DocValuesHandlersTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    @TempDir
    Path tmp;

    private final Jobs jobs = new Jobs();
    private final CurrentIndex currentIndex = new CurrentIndex(jobs, new Filters());
    private final GetDocValuesHandler values = new GetDocValuesHandler(currentIndex);
    private final StartDocValuesStatsHandler startStats = new StartDocValuesStatsHandler(currentIndex, jobs);
    private final GetDocValuesStatsHandler getStats = new GetDocValuesStatsHandler(jobs);
    private final StartDocValuesComparisonHandler startComparison =
            new StartDocValuesComparisonHandler(currentIndex, jobs);
    private final GetDocValuesComparisonHandler getComparison = new GetDocValuesComparisonHandler(jobs);

    @BeforeEach
    void openIndex() throws Exception {
        Path dir = tmp.resolve("index");
        IndexWriterConfig config = new IndexWriterConfig().setMergePolicy(NoMergePolicy.INSTANCE);
        try (FSDirectory directory = FSDirectory.open(dir);
                IndexWriter writer = new IndexWriter(directory, config)) {
            List<List<String>> segments = List.of(List.of("Acme", "Bolt"), List.of("Bolt", "Cyan", "zeta"));
            long number = 1;
            for (List<String> segment : segments) {
                for (String brand : segment) {
                    Document doc = new Document();
                    doc.add(new StringField("brand", brand.toLowerCase(java.util.Locale.ROOT), Field.Store.NO));
                    doc.add(new SortedDocValuesField("brand", new BytesRef(brand)));
                    doc.add(new NumericDocValuesField("n", number++ % 3));
                    doc.add(new TextField("body", "some text", Field.Store.NO));
                    writer.addDocument(doc);
                }
                writer.commit();
            }
        }
        currentIndex.replace(TestIndexes.open(dir));
    }

    private static DocValueEntry entry(String value, int segments) {
        return new DocValueEntry(new BytesValue(value, false), segments);
    }

    @Test
    void pagesTheValuesWithThoseBefore() throws Exception {
        assertThat(values.handle(new GetDocValuesParams("brand", Optional.empty(), 2)))
                .isEqualTo(new GetDocValuesResult(
                        DocValuesType.SORTED,
                        List.of(entry("Acme", 1), entry("Bolt", 2)),
                        Optional.of(new BytesValue("Cyan", false)),
                        0));
        assertThat(values.handle(new GetDocValuesParams(
                        "brand", Optional.of(new BytesValue("Bu", false)), 1, OptionalInt.of(5))))
                .isEqualTo(new GetDocValuesResult(
                        DocValuesType.SORTED,
                        List.of(entry("Acme", 1), entry("Bolt", 2), entry("Cyan", 1)),
                        Optional.of(new BytesValue("zeta", false)),
                        2));
    }

    @Test
    void refusesAFieldWithoutSortedDocValues() {
        assertFails(() -> values.handle(new GetDocValuesParams("n", Optional.empty(), 10)), ErrorCode.INVALID_PARAMS);
        assertFails(
                () -> values.handle(new GetDocValuesParams("body", Optional.empty(), 10)), ErrorCode.INVALID_PARAMS);
        assertFails(
                () -> values.handle(new GetDocValuesParams("nope", Optional.empty(), 10)), ErrorCode.FIELD_NOT_FOUND);
        assertFails(
                () -> values.handle(new GetDocValuesParams("brand", Optional.empty(), 0)), ErrorCode.INVALID_PARAMS);
        assertFails(
                () -> values.handle(new GetDocValuesParams(
                        "brand", Optional.of(new BytesValue("a", false)), 1, OptionalInt.of(101))),
                ErrorCode.INVALID_PARAMS);
    }

    @Test
    void countsSortedAndNumericDocValues() throws Exception {
        DocValuesStats brand = await(
                startStats.handle(new StartDocValuesStatsParams("brand", 2)).jobId(),
                id -> getStats.handle(new JobParams(id)).stats());
        assertThat(brand.type()).isEqualTo(DocValuesType.SORTED);
        assertThat(brand.documents()).isEqualTo(5);
        assertThat(brand.distinct()).isEqualTo(4);
        assertThat(brand.top())
                .containsExactly(
                        new DocValueCount(new BytesValue("Bolt", false), 2),
                        new DocValueCount(new BytesValue("Acme", false), 1));
        assertThat(brand.min()).isEmpty();

        DocValuesStats n = await(
                startStats.handle(new StartDocValuesStatsParams("n", 1)).jobId(),
                id -> getStats.handle(new JobParams(id)).stats());
        assertThat(n.type()).isEqualTo(DocValuesType.NUMERIC);
        assertThat(n.topNumbers()).containsExactly(new DocValueNumberCount(1, 2));
        assertThat(n.min()).isEqualTo(OptionalLong.of(0));
        assertThat(n.max()).isEqualTo(OptionalLong.of(2));
        assertThat(n.shortest()).isEmpty();

        assertFails(() -> startStats.handle(new StartDocValuesStatsParams("body", 1)), ErrorCode.INVALID_PARAMS);
        assertFails(() -> startStats.handle(new StartDocValuesStatsParams("n", 101)), ErrorCode.INVALID_PARAMS);
    }

    @Test
    void comparesTheValuesWithTheTerms() throws Exception {
        DocValuesComparison comparison = await(
                startComparison
                        .handle(new StartDocValuesComparisonParams("brand", 2))
                        .jobId(),
                id -> getComparison.handle(new JobParams(id)).comparison());

        assertThat(comparison)
                .isEqualTo(new DocValuesComparison(
                        "brand",
                        1,
                        3,
                        3,
                        List.of(new BytesValue("Acme", false), new BytesValue("Bolt", false)),
                        List.of(new BytesValue("acme", false), new BytesValue("bolt", false)),
                        3,
                        3,
                        3,
                        0));
        assertFails(() -> startComparison.handle(new StartDocValuesComparisonParams("n", 2)), ErrorCode.INVALID_PARAMS);
        assertFails(
                () -> startComparison.handle(new StartDocValuesComparisonParams("brand", 101)),
                ErrorCode.INVALID_PARAMS);
    }

    @FunctionalInterface
    private interface Poll<T> {
        Optional<T> outcome(long jobId) throws RpcException;
    }

    private static <T> T await(long jobId, Poll<T> poll) throws Exception {
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        while (System.nanoTime() < deadline) {
            Optional<T> outcome = poll.outcome(jobId);
            if (outcome.isPresent()) {
                return outcome.get();
            }
            Thread.sleep(5);
        }
        throw new AssertionError("job " + jobId + " did not finish");
    }

    private static void assertFails(ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        RpcException.class,
                        e -> assertThat(e.code()).as(e.getMessage()).isEqualTo(code));
    }
}
