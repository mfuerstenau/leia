package io.github.mfuerstenau.leia.server;

import static io.github.mfuerstenau.leia.server.RealBackend.testIndex;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueCount;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueEntry;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesComparison;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesStats;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesComparisonResult;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesParams;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesResult;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesStatsResult;
import io.github.mfuerstenau.leia.protocol.docvalues.StartDocValuesComparisonParams;
import io.github.mfuerstenau.leia.protocol.docvalues.StartDocValuesStatsParams;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The doc values methods through the backend (ADR 0167), on the test index of each runtime with doc
 * values, which it reads in its own class loader, and on the demo index.
 */
class DocValuesBackendTest {

    private RealBackend backend;

    @BeforeEach
    void start() throws Exception {
        backend = RealBackend.start();
    }

    @AfterEach
    void close() {
        backend.close();
    }

    private void open(String name) throws Exception {
        backend.call(Methods.OPEN_INDEX, new OpenIndexParams(testIndex(name).toString()));
    }

    private static BytesValue text(String value) {
        return new BytesValue(value, false);
    }

    @ParameterizedTest
    @ValueSource(strings = {"lucene4", "lucene5", "lucene6", "lucene7", "lucene8"})
    void eachRuntimeBrowsesCountsAndComparesItsDocValues(String name) throws Exception {
        open(name);

        GetDocValuesResult page = backend.call(
                Methods.GET_DOC_VALUES,
                new GetDocValuesParams("dv_set", Optional.of(text("y3")), 2, OptionalInt.of(1)));
        assertThat(page.type()).isEqualTo(DocValuesType.SORTED_SET);
        assertThat(page.values()).extracting(DocValueEntry::value).containsExactly(text("y2"), text("y3"), text("y4"));
        assertThat(page.before()).isEqualTo(1);
        assertThat(page.next()).contains(text("y5"));

        DocValuesStats stats = backend.job(
                Methods.START_DOC_VALUES_STATS,
                new StartDocValuesStatsParams("dv_set", 1),
                Methods.GET_DOC_VALUES_STATS,
                GetDocValuesStatsResult::stats);
        assertThat(stats.top()).containsExactly(new DocValueCount(text("x"), stats.documents()));

        DocValuesComparison comparison = backend.job(
                Methods.START_DOC_VALUES_COMPARISON,
                new StartDocValuesComparisonParams("dv_sorted", 1),
                Methods.GET_DOC_VALUES_COMPARISON,
                GetDocValuesComparisonResult::comparison);
        assertThat(comparison.onlyDocValues())
                .as("no terms in a doc values field")
                .isEqualTo(3);
        assertThat(comparison.both()).isZero();
        assertThat(comparison.firstOnlyDocValues()).containsExactly(text("s0"));

        backend.fails(
                Methods.GET_DOC_VALUES,
                new GetDocValuesParams("dv_num", Optional.empty(), 10),
                ErrorCode.INVALID_PARAMS);
    }

    @Test
    void lucene3HasNoDocValues() throws Exception {
        open("lucene3");

        backend.fails(
                Methods.START_DOC_VALUES_STATS, new StartDocValuesStatsParams("body", 1), ErrorCode.NOT_SUPPORTED);
    }

    @Test
    void theDemoIndexsCategoryIsItsTerms() throws Exception {
        open("demo");

        GetDocValuesResult page =
                backend.call(Methods.GET_DOC_VALUES, new GetDocValuesParams("category", Optional.empty(), 100));
        assertThat(page.values()).hasSize(6);

        DocValuesComparison comparison = backend.job(
                Methods.START_DOC_VALUES_COMPARISON,
                new StartDocValuesComparisonParams("category", 10),
                Methods.GET_DOC_VALUES_COMPARISON,
                GetDocValuesComparisonResult::comparison);
        assertThat(comparison)
                .isEqualTo(new DocValuesComparison("category", 6, 0, 0, List.of(), List.of(), 0, 0, 0, 0));
    }

    /** The demo's {@code city}: the city as written in the terms, its sort key lowercased in the doc values. */
    @Test
    void theDemoIndexsCityHasItsSortKeyLowercased() throws Exception {
        open("demo");

        GetDocValuesResult page =
                backend.call(Methods.GET_DOC_VALUES, new GetDocValuesParams("city", Optional.empty(), 100));
        assertThat(page.values())
                .extracting(entry -> entry.value().value())
                .containsExactly("berlin", "hamburg", "köln", "münchen", "wien", "zürich");

        DocValuesComparison comparison = backend.job(
                Methods.START_DOC_VALUES_COMPARISON,
                new StartDocValuesComparisonParams("city", 10),
                Methods.GET_DOC_VALUES_COMPARISON,
                GetDocValuesComparisonResult::comparison);
        assertThat(comparison)
                .isEqualTo(new DocValuesComparison(
                        "city",
                        0,
                        6,
                        6,
                        texts("berlin", "hamburg", "köln", "münchen", "wien", "zürich"),
                        texts("Berlin", "Hamburg", "Köln", "München", "Wien", "Zürich"),
                        6,
                        0,
                        6,
                        6));
    }

    private static List<BytesValue> texts(String... values) {
        return java.util.Arrays.stream(values)
                .map(value -> new BytesValue(value, false))
                .toList();
    }
}
