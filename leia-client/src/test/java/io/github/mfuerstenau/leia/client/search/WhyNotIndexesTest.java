package io.github.mfuerstenau.leia.client.search;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.runtimes.FakeRepository;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.analysis.Analyzer;
import io.github.mfuerstenau.leia.protocol.analysis.StandardAnalyzer;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHint;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.GetReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.ReconstructedField;
import io.github.mfuerstenau.leia.protocol.document.StartReconstructParams;
import io.github.mfuerstenau.leia.protocol.document.TermVectorTerm;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsParams;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.search.Bm25Similarity;
import io.github.mfuerstenau.leia.protocol.search.ClassicQuery;
import io.github.mfuerstenau.leia.protocol.search.Explanation;
import io.github.mfuerstenau.leia.protocol.search.GetQueryTermsParams;
import io.github.mfuerstenau.leia.protocol.search.ParserOptions;
import io.github.mfuerstenau.leia.protocol.search.QueryOperator;
import io.github.mfuerstenau.leia.protocol.search.SearchQuery;
import io.github.mfuerstenau.leia.protocol.search.Similarity;
import io.github.mfuerstenau.leia.protocol.search.StartExplainParams;
import io.github.mfuerstenau.leia.protocol.search.TermQuery;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsParams;
import io.github.mfuerstenau.leia.protocol.terms.TermDocFreq;
import io.github.mfuerstenau.leia.server.LeiaBackend;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Why a document doesn't match (ADR 0162) in the test indexes of Lucene 3, 5 and 10, through the real
 * backend, by the steps of {@link WhyNotCheck}; the runtimes stay loaded in the JVM, so it runs in one
 * of its own ({@code runtimesTest}).
 */
@Tag("runtimes")
@Timeout(value = 120, unit = TimeUnit.SECONDS)
class WhyNotIndexesTest {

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

    private static SearchQuery term(String field, String term) {
        return new SearchQuery(
                Optional.empty(),
                Optional.empty(),
                Optional.of(new TermQuery(field, new BytesValue(term, false))),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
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

    /**
     * The hints for document {@code doc}, which doesn't match {@code expression} in test index {@code
     * index}, each as its kind, field and term, then its English words.
     */
    private static List<String> whyNot(String index, String expression, int doc) throws Exception {
        return whyNot(index, classic(expression), doc);
    }

    /** The hints for document {@code doc}, which doesn't match {@code query} in test index {@code index}. */
    private static List<String> whyNot(String index, SearchQuery query, int doc) throws Exception {
        String path = Path.of(System.getProperty("leia.test.index." + index))
                .toAbsolutePath()
                .normalize()
                .toString();
        server.call(Methods.OPEN_INDEX, new OpenIndexParams(path)).get();
        try {
            assertThat(explain(query, doc).match()).as("a miss").isFalse();
            List<IndexField> fields = server.call(Methods.GET_INDEX_STATS, new GetIndexStatsParams())
                    .get()
                    .fields();
            WhyNot.Plan plan = WhyNot.plan(
                    server.call(Methods.GET_QUERY_TERMS, new GetQueryTermsParams(query))
                            .get()
                            .leaves(),
                    fields);
            Map<String, Map<String, Integer>> docFreqs = new LinkedHashMap<>();
            for (Map.Entry<String, List<String>> lookup : plan.lookups().entrySet()) {
                Map<String, Integer> found = new LinkedHashMap<>();
                for (TermDocFreq term : server.call(
                                Methods.GET_TERM_DOC_FREQS,
                                new GetTermDocFreqsParams(lookup.getKey(), lookup.getValue()))
                        .get()
                        .terms()) {
                    found.put(term.term(), term.docFreq());
                }
                docFreqs.put(lookup.getKey(), found);
            }
            Map<String, Set<String>> known = new LinkedHashMap<>();
            List<String> docFields = plan.docFields(docFreqs);
            if (!docFields.isEmpty()) {
                for (ReconstructedField field : rebuild(doc, docFields)) {
                    Set<String> terms = new HashSet<>();
                    for (TermVectorTerm term : field.terms()) {
                        terms.add(term.term());
                    }
                    known.put(field.field(), terms);
                }
            }
            List<SearchHint> hints = plan.hints(docFreqs, new WhyNot.DocTerms(known, Map.of()));
            return hints.stream()
                    .map(hint -> hint.kind() + " " + hint.field().orElse("-") + " "
                            + hint.term().orElse("-") + " | " + Messages.english(hint.message()))
                    .toList();
        } finally {
            server.call(Methods.CLOSE_INDEX, new CloseIndexParams()).get();
        }
    }

    private static Explanation explain(SearchQuery query, int doc) throws Exception {
        long job = server.call(Methods.START_EXPLAIN, new StartExplainParams(query, BM25, doc))
                .get()
                .jobId();
        while (true) {
            Optional<Explanation> explanation =
                    server.call(Methods.GET_EXPLAIN, new JobParams(job)).get().explanation();
            if (explanation.isPresent()) {
                return explanation.get();
            }
            Thread.sleep(5);
        }
    }

    private static List<ReconstructedField> rebuild(int doc, List<String> fields) throws Exception {
        long job = server.call(Methods.START_RECONSTRUCT, new StartReconstructParams(doc, Optional.of(fields)))
                .get()
                .jobId();
        while (true) {
            GetReconstructResult result =
                    server.call(Methods.GET_RECONSTRUCT, new JobParams(job)).get();
            if (result.result().isPresent()) {
                return result.result().get().fields();
            }
            Thread.sleep(5);
        }
    }

    @Test
    void lucene10sDemoIndex() throws Exception {
        assertThat(whyNot("demo", "+lamp", 0))
                .as("document 0 has only its id")
                .containsExactly("FIELD_EMPTY body - | The document has no terms in body.");
        assertThat(whyNot("demo", "+lamp +lampzzz", 3))
                .containsExactly("TERM_NOWHERE body lampzzz | No document has lampzzz in body:"
                        + " the index may be analyzed otherwise.");
        assertThat(whyNot("demo", "+lamp +Body:lamp +price:3", 3))
                .containsExactly(
                        "NO_FIELD Body - | The index has no field Body, but body.",
                        "NOT_INDEXED price - | price isn't indexed: it has no terms to match.");
        assertThat(whyNot("demo", term("title", "Lamp"), 344))
                .as("document 344's title is \"Lamp sport small\", indexed in lower case")
                .containsExactly(
                        "TERM_NOWHERE title Lamp | No document has Lamp in title:"
                                + " the index may be analyzed otherwise.",
                        "TERM_LIKE title Lamp | The document has lamp in title, not Lamp:"
                                + " they differ in case or accents only.");
    }

    @Test
    void lucene5sIndex() throws Exception {
        assertThat(whyNot("lucene5", "+alpha +beta", 3))
                .singleElement()
                .satisfies(hint -> assertThat(hint).startsWith("TERM_LACKING body beta | "));
    }

    @Test
    void lucene3sIndex() throws Exception {
        assertThat(whyNot("lucene3", "+alpha +beta", 3))
                .singleElement()
                .satisfies(hint -> assertThat(hint).startsWith("TERM_LACKING body beta | "));
    }
}
