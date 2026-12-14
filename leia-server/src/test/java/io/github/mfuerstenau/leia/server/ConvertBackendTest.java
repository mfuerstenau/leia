package io.github.mfuerstenau.leia.server;

import static io.github.mfuerstenau.leia.server.RealBackend.testIndex;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDerivable;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesOutcome;
import io.github.mfuerstenau.leia.protocol.convert.ConvertErrorKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertSegments;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTermEncoding;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTermValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarning;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarningKind;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertParams;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.StartConvertParams;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.DocValues;
import io.github.mfuerstenau.leia.protocol.document.DocumentField;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentParams;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.search.SearchResults;
import io.github.mfuerstenau.leia.protocol.search.SortMissing;
import io.github.mfuerstenau.leia.protocol.search.SortSelector;
import io.github.mfuerstenau.leia.protocol.search.SortType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Stream;
import org.apache.lucene.util.Version;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The converter through the backend, as the UI and {@code --convert} use it (ADR 0134). */
class ConvertBackendTest {

    private static final String LUCENE10 = "lucene10";

    @TempDir
    Path temp;

    private RealBackend backend;

    @BeforeEach
    void start() throws Exception {
        backend = RealBackend.start();
    }

    @AfterEach
    void close() {
        backend.close();
    }

    private void open(Path index) throws Exception {
        backend.call(Methods.OPEN_INDEX, new OpenIndexParams(index.toString()));
    }

    private ConvertResult convert(StartConvertParams params) throws Exception {
        return backend.job(Methods.START_CONVERT, params, Methods.GET_CONVERT, GetConvertResult::result);
    }

    @Test
    void theDemoIndexGoesToLucene10WithoutItsDeletedDocuments() throws Exception {
        open(testIndex("demo"));

        PlanConvertResult planned = backend.call(Methods.PLAN_CONVERT, new PlanConvertParams(LUCENE10));
        assertThat(planned.targets())
                .containsExactly(new ConvertTarget(LUCENE10, Version.LATEST.toString(), Version.LATEST.major));
        ConvertPlan plan = planned.plan().orElseThrow();
        assertThat(plan.segments()).isEqualTo(3);
        assertThat(plan.documents()).isEqualTo(487);
        assertThat(plan.deletedDocuments()).isEqualTo(13);
        assertThat(plan.norms()).isEqualTo(ConvertNorms.COPY);
        assertThat(plan.errors()).isEmpty();
        assertThat(plan.warnings())
                .contains(new ConvertWarning(ConvertWarningKind.DELETED_DROPPED, Optional.empty(), OptionalInt.of(13)))
                .contains(new ConvertWarning(ConvertWarningKind.PER_FIELD_FORMATS));

        Path out = temp.resolve("demo-lucene10");
        ConvertResult result = convert(new StartConvertParams(out.toString(), LUCENE10));

        assertThat(result.path()).isEqualTo(out.toString());
        assertThat(result.segments()).isEqualTo(3);
        assertThat(result.documents()).isEqualTo(487);
        open(out);
        GetIndexStatsResult stats = backend.call(Methods.GET_INDEX_STATS, new GetIndexStatsParams());
        assertThat(stats.numDocs()).isEqualTo(487);
        assertThat(stats.maxDoc()).isEqualTo(487);
    }

    @Test
    void aLucene3IndexGoesToLucene10WithItsNormsComputedAnew() throws Exception {
        open(testIndex("lucene3"));

        ConvertPlan plan = backend.call(Methods.PLAN_CONVERT, new PlanConvertParams(LUCENE10))
                .plan()
                .orElseThrow();
        assertThat(plan.norms()).isEqualTo(ConvertNorms.RECOMPUTE);
        assertThat(plan.warnings())
                .contains(
                        new ConvertWarning(ConvertWarningKind.TRIE_NUMERICS),
                        new ConvertWarning(ConvertWarningKind.NORMS_RECOMPUTED));

        Path out = temp.resolve("lucene3-lucene10");
        ConvertResult result = convert(
                new StartConvertParams(out.toString(), LUCENE10, Optional.of(ConvertSegments.ONE), Optional.empty()));

        assertThat(result.segments()).isEqualTo(1);
        assertThat(result.documents()).isEqualTo(plan.documents());
        open(out);
        assertThat(backend.call(Methods.GET_INDEX_STATS, new GetIndexStatsParams())
                        .numDocs())
                .isEqualTo(plan.documents());
    }

    @Test
    void theTargetsAreListedWithoutAPlan() throws Exception {
        open(testIndex("lucene5"));

        PlanConvertResult planned = backend.call(Methods.PLAN_CONVERT, new PlanConvertParams());

        assertThat(planned.plan()).isEmpty();
        assertThat(planned.targets()).extracting(ConvertTarget::runtime).contains(LUCENE10);
    }

    @Test
    void aCopyNeverGoesIntoTheIndexFolderNorAroundIt() throws Exception {
        Path index = testIndex("lucene9");
        open(index);

        backend.fails(
                Methods.START_CONVERT,
                new StartConvertParams(index.resolve("copy").toString(), LUCENE10),
                ErrorCode.OUTPUT_NOT_WRITABLE);
        backend.fails(
                Methods.START_CONVERT,
                new StartConvertParams(index.getParent().toString(), LUCENE10),
                ErrorCode.OUTPUT_NOT_WRITABLE);
        assertThat(index.resolve("copy")).doesNotExist();
    }

    @Test
    void aFolderWithFilesOrARelativePathOrAnUnknownRuntimeIsRefused() throws Exception {
        open(testIndex("lucene9"));
        Path full = Files.createDirectories(temp.resolve("full"));
        Files.writeString(full.resolve("mine.txt"), "mine");

        backend.fails(
                Methods.START_CONVERT,
                new StartConvertParams(full.toString(), LUCENE10),
                ErrorCode.OUTPUT_NOT_WRITABLE);
        backend.fails(Methods.START_CONVERT, new StartConvertParams("relative", LUCENE10), ErrorCode.INVALID_PARAMS);
        backend.fails(
                Methods.START_CONVERT,
                new StartConvertParams(temp.resolve("out").toString(), "lucene99"),
                ErrorCode.MISSING_RUNTIME);
        assertThat(full.resolve("mine.txt")).hasContent("mine");
    }

    @Test
    void anEmptyFolderIsWrittenIntoAndKept() throws Exception {
        open(testIndex("lucene9"));
        Path empty = Files.createDirectories(temp.resolve("empty"));

        convert(new StartConvertParams(empty.toString(), LUCENE10));

        try (Stream<Path> files = Files.list(empty)) {
            assertThat(files).anyMatch(file -> file.getFileName().toString().startsWith("segments_"));
        }
    }

    @Test
    void aCancelledConversionLeavesNothingBehind() throws Exception {
        open(testIndex("demo"));
        Path out = temp.resolve("cancelled");

        long jobId = backend.call(Methods.START_CONVERT, new StartConvertParams(out.toString(), LUCENE10))
                .jobId();
        boolean cancelled =
                backend.call(Methods.CANCEL_JOB, new JobParams(jobId)).cancelled();

        if (cancelled) {
            assertThat(out).doesNotExist();
        } else {
            // It finished first: then it is whole.
            assertThat(out.resolve("segments_1")).exists();
        }
    }

    /** The fields of {@code docId} by name. */
    private java.util.Map<String, DocumentField> fields(int docId) throws Exception {
        return backend.call(Methods.GET_DOCUMENT, new GetDocumentParams(docId)).fields().stream()
                .collect(java.util.stream.Collectors.toMap(DocumentField::name, field -> field));
    }

    @Test
    void aLucene3IndexSortsAgainOnItsDerivedDocValues() throws Exception {
        open(testIndex("lucene3"));
        List<ConvertDocValues> docValues = List.of(
                new ConvertDocValues("id", ConvertDocValuesKind.SORTED),
                new ConvertDocValues("tag", ConvertDocValuesKind.SORTED, "tag_dv"),
                new ConvertDocValues("price", ConvertDocValuesKind.INT));

        ConvertPlan plan = backend.call(Methods.PLAN_CONVERT, new PlanConvertParams(LUCENE10, docValues))
                .plan()
                .orElseThrow();
        assertThat(plan.errors()).isEmpty();
        assertThat(plan.docValues()).isEqualTo(docValues);
        assertThat(plan.derivable())
                .contains(
                        new ConvertDerivable("id", ConvertTermEncoding.TEXT, ConvertTermValues.UNKNOWN),
                        new ConvertDerivable("price", ConvertTermEncoding.TRIE_INT, ConvertTermValues.UNKNOWN));
        assertThat(plan.warnings())
                .contains(
                        new ConvertWarning(
                                ConvertWarningKind.DOC_VALUES_FIXED_SCHEMA, Optional.of("id"), OptionalInt.empty()),
                        new ConvertWarning(
                                ConvertWarningKind.DOC_VALUES_LATER_DOCS, Optional.of("tag_dv"), OptionalInt.empty()),
                        new ConvertWarning(
                                ConvertWarningKind.DOC_VALUES_UNCHECKED, Optional.of("price"), OptionalInt.empty()));

        Path out = temp.resolve("lucene3-sorted");
        ConvertResult result = convert(
                new StartConvertParams(out.toString(), LUCENE10, Optional.empty(), Optional.empty(), docValues));

        assertThat(result.docValues())
                .containsExactly(
                        new ConvertDocValuesOutcome("id", ConvertDocValuesKind.SORTED, 6, 0, 0),
                        new ConvertDocValuesOutcome("tag_dv", ConvertDocValuesKind.SORTED, 6, 0, 0),
                        new ConvertDocValuesOutcome("price", ConvertDocValuesKind.INT, 6, 0, 0));
        open(out);
        for (int docId = 0; docId < result.documents(); docId++) {
            java.util.Map<String, DocumentField> fields = fields(docId);
            String id = fields.get("id").stored().getFirst().value();
            int number = Integer.parseInt(id);
            assertThat(fields.get("id").docValues().orElseThrow())
                    .isEqualTo(new DocValues(DocValuesType.SORTED, List.of(), List.of(new BytesValue(id, false))));
            assertThat(fields.get("tag_dv").docValues().orElseThrow().values())
                    .containsExactly(new BytesValue(number % 2 == 0 ? "even" : "odd", false));
            assertThat(fields.get("tag").docValues())
                    .as("the field derived from keeps its schema")
                    .isEmpty();
            assertThat(fields.get("price").docValues().orElseThrow())
                    .isEqualTo(new DocValues(DocValuesType.NUMERIC, List.of(number * 10L), List.of()));
        }

        SearchResults byPrice = backend.search(RuntimeScorings.sorted(
                RealBackend.BM25,
                RuntimeScorings.field("price", SortType.INT, true, SortSelector.MIN, SortMissing.DEFAULT)));
        assertThat(byPrice.hits().stream()
                        .map(hit -> hit.sortValues().getFirst().number().orElseThrow())
                        .toList())
                .containsExactly("70", "60", "50", "40", "30", "10");
        SearchResults byId = backend.search(RuntimeScorings.sorted(
                RealBackend.BM25,
                RuntimeScorings.field("id", SortType.STRING, false, SortSelector.MIN, SortMissing.DEFAULT)));
        assertThat(byId.hits()).hasSize(6);
    }

    @Test
    void derivedDocValuesThatDontFitAreRefusedBeforeTheStart() throws Exception {
        open(testIndex("lucene3"));
        List<ConvertDocValues> docValues = List.of(new ConvertDocValues("price", ConvertDocValuesKind.SORTED));

        ConvertPlan plan = backend.call(Methods.PLAN_CONVERT, new PlanConvertParams(LUCENE10, docValues))
                .plan()
                .orElseThrow();

        assertThat(plan.errors()).singleElement().satisfies(error -> {
            assertThat(error.kind()).isEqualTo(ConvertErrorKind.DOC_VALUES_KIND);
            assertThat(error.field()).contains("price");
            assertThat(error.value()).contains("TRIE_INT");
            assertThat(error.otherValue()).contains("SORTED");
        });
        Path out = temp.resolve("refused");
        backend.fails(
                Methods.START_CONVERT,
                new StartConvertParams(out.toString(), LUCENE10, Optional.empty(), Optional.empty(), docValues),
                ErrorCode.INVALID_PARAMS);
        assertThat(out).doesNotExist();
    }
}
