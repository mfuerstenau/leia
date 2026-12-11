package io.github.mfuerstenau.leia.client.search;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.runtimes.FakeRepository;
import io.github.mfuerstenau.leia.client.search.ExplainComparison.Clause;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.analysis.Analyzer;
import io.github.mfuerstenau.leia.protocol.analysis.StandardAnalyzer;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.search.Bm25Similarity;
import io.github.mfuerstenau.leia.protocol.search.ClassicQuery;
import io.github.mfuerstenau.leia.protocol.search.Explanation;
import io.github.mfuerstenau.leia.protocol.search.ParserOptions;
import io.github.mfuerstenau.leia.protocol.search.QueryOperator;
import io.github.mfuerstenau.leia.protocol.search.SearchQuery;
import io.github.mfuerstenau.leia.protocol.search.Similarity;
import io.github.mfuerstenau.leia.protocol.search.StartExplainParams;
import io.github.mfuerstenau.leia.server.LeiaBackend;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Two explanations compared by clause (ADR 0161) as Lucene 3, 5 and 10 write them, through the real
 * backend; the runtimes stay loaded in the JVM, so it runs in one of its own ({@code runtimesTest}).
 */
@Tag("runtimes")
@Timeout(value = 120, unit = TimeUnit.SECONDS)
class ExplainComparisonIndexesTest {

    private static final Similarity BM25 =
            new Similarity(Optional.of(new Bm25Similarity(1.2f, 0.75f)), Optional.empty(), Optional.empty());

    private static LeiaBackend server;

    @BeforeAll
    static void start() throws Exception {
        server = LeiaBackend.start(FakeRepository.TEST_RUNTIMES, List.of());
    }

    @AfterAll
    static void stop() {
        server.close();
    }

    private static SearchQuery classic(String expression) {
        Analyzer standard = new Analyzer(
                Optional.of(new StandardAnalyzer()),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                List.of(),
                List.of());
        ParserOptions defaults =
                new ParserOptions(false, 0, 0, true, Optional.empty(), List.of(), Optional.empty(), Optional.empty());
        return new SearchQuery(
                Optional.of(
                        new ClassicQuery(expression, "body", QueryOperator.OR, defaults, 2, false, false, standard)),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    /** The explanations of {@code docs} for {@code expression} in test index {@code index}. */
    private static List<Explanation> explain(String index, String expression, int... docs) throws Exception {
        String path = Path.of(System.getProperty("leia.test.index." + index))
                .toAbsolutePath()
                .normalize()
                .toString();
        server.call(Methods.OPEN_INDEX, new OpenIndexParams(path)).get();
        try {
            List<Explanation> explained = new ArrayList<>();
            for (int doc : docs) {
                long job = server.call(Methods.START_EXPLAIN, new StartExplainParams(classic(expression), BM25, doc))
                        .get()
                        .jobId();
                Optional<Explanation> explanation = Optional.empty();
                while (explanation.isEmpty()) {
                    explanation = server.call(Methods.GET_EXPLAIN, new JobParams(job))
                            .get()
                            .explanation();
                    Thread.sleep(5);
                }
                explained.add(explanation.get());
            }
            return explained;
        } finally {
            server.call(Methods.CLOSE_INDEX, new CloseIndexParams()).get();
        }
    }

    @Test
    void lucene5sBooleanQueryAgainstADocumentWithOneTermOnly() throws Exception {
        List<Explanation> both = explain("lucene5", "alpha beta", 0, 3);

        ExplainComparison comparison = ExplainComparison.of(both.get(0), both.get(1));

        assertThat(comparison.clauses()).extracting(Clause::clause).containsExactly("body:alpha", "body:beta");
        assertThat(comparison.clauses().get(0).oneSided()).isFalse();
        assertThat(comparison.clauses().get(1).shown()).isNull();
        assertThat(comparison.difference()).startsWith("+");
    }

    @Test
    void lucene3sCoordAndARequiredClauseThatFails() throws Exception {
        List<Explanation> coord = explain("lucene3", "alpha beta", 0, 3);
        assertThat(ExplainComparison.of(coord.get(0), coord.get(1)).clauses())
                .extracting(Clause::clause)
                .containsExactly("body:alpha", "body:beta");

        List<Explanation> required = explain("lucene3", "+alpha +beta", 0, 3);
        ExplainComparison failed = ExplainComparison.of(required.get(0), required.get(1));
        assertThat(failed.shownScore()).isEqualTo("0.0");
        assertThat(failed.clauses()).extracting(Clause::clause).containsExactly("body:alpha", "body:beta");
        assertThat(failed.clauses().get(1).shown()).isNull();
    }

    @Test
    void lucene10sTermAgainstADocumentWithNoMatchingClause() throws Exception {
        List<Explanation> lamp = explain("demo", "lamp steel", 3, 0);

        ExplainComparison comparison = ExplainComparison.of(lamp.get(0), lamp.get(1));

        assertThat(comparison.clauses()).extracting(Clause::clause).containsExactly("body:lamp");
        assertThat(comparison.clauses().getFirst().shown()).isNull();
        assertThat(comparison.difference()).isEqualTo("+" + lamp.get(0).value());
    }
}
