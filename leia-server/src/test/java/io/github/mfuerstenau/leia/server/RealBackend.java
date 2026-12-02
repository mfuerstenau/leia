package io.github.mfuerstenau.leia.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.analysis.Analyzer;
import io.github.mfuerstenau.leia.protocol.analysis.StandardAnalyzer;
import io.github.mfuerstenau.leia.protocol.document.GetReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.GetStoredFieldsScanResult;
import io.github.mfuerstenau.leia.protocol.document.ReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.StartReconstructParams;
import io.github.mfuerstenau.leia.protocol.document.StartStoredFieldsScanParams;
import io.github.mfuerstenau.leia.protocol.document.StoredFields;
import io.github.mfuerstenau.leia.protocol.filter.FilterResult;
import io.github.mfuerstenau.leia.protocol.filter.GetFilterResult;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.search.Bm25Similarity;
import io.github.mfuerstenau.leia.protocol.search.ClassicQuery;
import io.github.mfuerstenau.leia.protocol.search.DocValuesQuery;
import io.github.mfuerstenau.leia.protocol.search.DocumentHighlight;
import io.github.mfuerstenau.leia.protocol.search.Explanation;
import io.github.mfuerstenau.leia.protocol.search.GetExplainResult;
import io.github.mfuerstenau.leia.protocol.search.GetHighlightResult;
import io.github.mfuerstenau.leia.protocol.search.GetSearchResult;
import io.github.mfuerstenau.leia.protocol.search.GetStoredScanParams;
import io.github.mfuerstenau.leia.protocol.search.GetStoredScanResult;
import io.github.mfuerstenau.leia.protocol.search.MoreLikeThisQuery;
import io.github.mfuerstenau.leia.protocol.search.ParserOptions;
import io.github.mfuerstenau.leia.protocol.search.PointField;
import io.github.mfuerstenau.leia.protocol.search.QueryOperator;
import io.github.mfuerstenau.leia.protocol.search.SearchQuery;
import io.github.mfuerstenau.leia.protocol.search.SearchResults;
import io.github.mfuerstenau.leia.protocol.search.Similarity;
import io.github.mfuerstenau.leia.protocol.search.StandardQuery;
import io.github.mfuerstenau.leia.protocol.search.StartExplainParams;
import io.github.mfuerstenau.leia.protocol.search.StartHighlightParams;
import io.github.mfuerstenau.leia.protocol.search.StartSearchParams;
import io.github.mfuerstenau.leia.protocol.search.StartStoredScanParams;
import io.github.mfuerstenau.leia.protocol.search.StoredScanHit;
import io.github.mfuerstenau.leia.protocol.search.StoredScanResult;
import io.github.mfuerstenau.leia.runtime.support.Optionals;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * A {@link LeiaBackend} as the UI starts it, for the tests that go through it with the indexes and
 * jars that leia-core's build writes (see build.gradle.kts). These took over what the Rust TUI's
 * tests against the real server checked (ADR 0034).
 */
final class RealBackend implements AutoCloseable {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    static final Analyzer STANDARD = new Analyzer(
            Optional.of(new StandardAnalyzer()),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            List.of(),
            List.of());
    static final Similarity BM25 =
            new Similarity(Optional.of(new Bm25Similarity(1.2f, 0.75f)), Optional.empty(), Optional.empty());
    /** Lucene's defaults, as the search screen starts with them. */
    static final ParserOptions DEFAULTS =
            new ParserOptions(false, 0, 0, true, Optional.empty(), List.of(), Optional.empty(), Optional.empty());

    private final LeiaBackend backend;

    private RealBackend(LeiaBackend backend) {
        this.backend = backend;
    }

    /** A backend with the runtimes' folders that the build puts together (ADR 0073). */
    static RealBackend start() throws RpcException {
        return start(List.of());
    }

    static RealBackend start(List<Path> jars) throws RpcException {
        return start(testFile("leia.test.runtimes"), jars);
    }

    static RealBackend start(@Nullable Path runtimesDir, List<Path> jars) throws RpcException {
        return new RealBackend(LeiaBackend.start(runtimesDir, jars));
    }

    /** A backend with the servers {@code servers} too (ADR 0090). */
    static RealBackend start(@Nullable Path runtimesDir, List<Path> jars, List<Path> servers) throws RpcException {
        return new RealBackend(LeiaBackend.start(runtimesDir, jars, servers));
    }

    /** A backend with the runtimes' folders and a cache of the stored fields in {@code cacheDir} (ADR 0113). */
    static RealBackend startWithCache(Path cacheDir) throws RpcException {
        return new RealBackend(LeiaBackend.start(testFile("leia.test.runtimes"), List.of(), List.of(), cacheDir));
    }

    /** A test index that leia-core's build writes, given by the system property {@code leia.test.index.<name>}. */
    static Path testIndex(String name) {
        return testFile("leia.test.index." + name);
    }

    /** A file that the build passes as the system property {@code property}. */
    static Path testFile(String property) {
        String path = System.getProperty(property);
        if (path == null) {
            throw new IllegalStateException("System property " + property + " is not set");
        }
        return Path.of(path).toAbsolutePath().normalize();
    }

    /** Calls {@code method} and waits for its result. */
    <P, R> R call(RpcMethod<P, R> method, P params) throws Exception {
        try {
            return backend.call(method, params).get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof Exception cause) {
                throw cause;
            }
            throw e;
        }
    }

    /** Asserts that {@code method} fails with {@code code}, and returns the failure. */
    <P> RpcException fails(RpcMethod<P, ?> method, P params, ErrorCode code) {
        List<RpcException> failure = new ArrayList<>();
        assertThatThrownBy(() -> call(method, params)).isInstanceOfSatisfying(RpcException.class, e -> {
            assertThat(e.code()).as(e.getMessage()).isEqualTo(code);
            failure.add(e);
        });
        return failure.getFirst();
    }

    /** Starts a job and polls it, as the UI does, until {@code done} gives its outcome. */
    <P, G, T> T job(
            RpcMethod<P, JobStarted> start, P params, RpcMethod<JobParams, G> get, Function<G, Optional<T>> done)
            throws Exception {
        long jobId = call(start, params).jobId();
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        while (System.nanoTime() < deadline) {
            Optional<T> outcome = done.apply(call(get, new JobParams(jobId)));
            if (outcome.isPresent()) {
                return outcome.get();
            }
            Thread.sleep(5);
        }
        throw new AssertionError("job " + jobId + " did not finish");
    }

    SearchResults search(StartSearchParams params) throws Exception {
        return job(Methods.START_SEARCH, params, Methods.GET_SEARCH, GetSearchResult::results);
    }

    /** The first {@code limit} hits of {@code query} with BM25, with an exact total and no stored fields. */
    SearchResults search(SearchQuery query, int limit) throws Exception {
        return search(new StartSearchParams(
                query, BM25, List.of(), 0, limit, true, Optional.of(List.of()), Optional.empty()));
    }

    Explanation explain(SearchQuery query, Similarity similarity, int docId) throws Exception {
        return job(
                Methods.START_EXPLAIN,
                new StartExplainParams(query, similarity, docId),
                Methods.GET_EXPLAIN,
                GetExplainResult::explanation);
    }

    DocumentHighlight highlight(StartHighlightParams params) throws Exception {
        return job(Methods.START_HIGHLIGHT, params, Methods.GET_HIGHLIGHT, GetHighlightResult::highlight);
    }

    ReconstructResult reconstruct(int docId, @Nullable List<String> fields) throws Exception {
        return job(
                Methods.START_RECONSTRUCT,
                new StartReconstructParams(docId, Optional.ofNullable(fields)),
                Methods.GET_RECONSTRUCT,
                GetReconstructResult::result);
    }

    FilterResult filter(StartFilterParams params) throws Exception {
        return job(Methods.START_FILTER, params, Methods.GET_FILTER, GetFilterResult::result);
    }

    StoredFields storedFields(boolean ignoreCache) throws Exception {
        return job(
                Methods.START_STORED_FIELDS_SCAN,
                new StartStoredFieldsScanParams(ignoreCache),
                Methods.GET_STORED_FIELDS_SCAN,
                GetStoredFieldsScanResult::fields);
    }

    /** The hits and the outcome of a stored-values scan, polled as the search screen does. */
    record StoredScan(List<StoredScanHit> hits, StoredScanResult result) {}

    StoredScan storedScan(StartStoredScanParams params) throws Exception {
        long jobId = call(Methods.START_STORED_SCAN, params).jobId();
        List<StoredScanHit> hits = new ArrayList<>();
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        while (System.nanoTime() < deadline) {
            GetStoredScanResult poll = call(Methods.GET_STORED_SCAN, new GetStoredScanParams(jobId, hits.size()));
            hits.addAll(poll.hits());
            assertThat(poll.hitCount()).isEqualTo(hits.size());
            if (poll.result().isPresent()) {
                return new StoredScan(hits, poll.result().get());
            }
            Thread.sleep(5);
        }
        throw new AssertionError("job " + jobId + " did not finish");
    }

    /** The classic parser on {@code expression}, with {@code body} as the default field. */
    static SearchQuery classic(String expression) {
        return classic(expression, DEFAULTS);
    }

    /** The classic parser on {@code expression} with {@code analyzer}, with {@code body} as the default field. */
    static SearchQuery classic(String expression, Analyzer analyzer) {
        return new SearchQuery(
                Optional.of(
                        new ClassicQuery(expression, "body", QueryOperator.OR, DEFAULTS, 2, false, false, analyzer)),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    static SearchQuery classic(String expression, ParserOptions options) {
        return new SearchQuery(
                Optional.of(new ClassicQuery(expression, "body", QueryOperator.OR, options, 2, false, false, STANDARD)),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    /** The standard parser on {@code expression}, with {@code body} as the default field. */
    static SearchQuery standard(String expression, QueryOperator operator, List<PointField> points) {
        return new SearchQuery(
                Optional.empty(),
                Optional.of(new StandardQuery(expression, "body", operator, DEFAULTS, points, STANDARD)),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    /**
     * More-Like-This with Lucene's defaults but minimum frequencies of 1, like {@code docId} or {@code
     * text}, from {@code body}.
     */
    static SearchQuery moreLikeThis(@Nullable Integer docId, @Nullable String text) {
        return new SearchQuery(
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.of(new MoreLikeThisQuery(
                        Optionals.optionalInt(docId),
                        Optional.ofNullable(text),
                        List.of("body"),
                        1,
                        1,
                        OptionalInt.empty(),
                        25,
                        false,
                        STANDARD,
                        0,
                        OptionalInt.empty(),
                        List.of())),
                Optional.empty(),
                Optional.empty());
    }

    static SearchQuery docValues(DocValuesQuery query) {
        return new SearchQuery(
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.of(query),
                Optional.empty());
    }

    @Override
    public void close() {
        backend.close();
    }
}
