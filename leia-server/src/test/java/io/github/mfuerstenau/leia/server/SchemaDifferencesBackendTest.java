package io.github.mfuerstenau.leia.server;

import static io.github.mfuerstenau.leia.server.RealBackend.testIndex;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChangeKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPart;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetSchemaDifferencesParams;
import io.github.mfuerstenau.leia.protocol.index.GetSchemaDifferencesResult;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.IndexSchemaDifferences;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * {@code getSchemaDifferences} through the backend (ADR 0160): the converter's unification over the
 * open index's segments, without a target, on the test index of every runtime.
 */
class SchemaDifferencesBackendTest {

    private static final GetSchemaDifferencesParams PARAMS = new GetSchemaDifferencesParams();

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

    private OpenIndexResult open(Path index) throws Exception {
        return backend.call(Methods.OPEN_INDEX, new OpenIndexParams(index.toString()));
    }

    private GetSchemaDifferencesResult differences() throws Exception {
        return backend.call(Methods.GET_SCHEMA_DIFFERENCES, PARAMS);
    }

    /** What lucene6schema's segments differ in: body's postings and title's norms. */
    private static final List<ConvertChange> LUCENE6SCHEMA = List.of(
            new ConvertChange("title", ConvertChangeKind.NORMS, "_0", "_1", List.of(), IndexOptions.NONE),
            new ConvertChange("title", ConvertChangeKind.NORMS, "_2", "_1", List.of(), IndexOptions.NONE),
            new ConvertChange(
                    "body",
                    ConvertChangeKind.POSTINGS,
                    "_0",
                    "_2",
                    List.of(ConvertPart.FREQS, ConvertPart.POSITIONS, ConvertPart.OFFSETS),
                    IndexOptions.DOCS),
            new ConvertChange(
                    "body", ConvertChangeKind.POSTINGS, "_1", "_2", List.of(ConvertPart.FREQS), IndexOptions.DOCS));

    @Test
    void aLucene6IndexWhoseSegmentsDifferSaysWhere() throws Exception {
        Path index = testIndex("lucene6schema");
        OpenIndexResult opened = open(index);
        assertThat(opened.features()).contains(Feature.SCHEMA_DIFFERENCES);

        GetSchemaDifferencesResult result = differences();

        assertThat(result.indexes()).hasSize(1);
        IndexSchemaDifferences differences = result.indexes().getFirst();
        assertThat(differences.path()).isEqualTo(index.toString());
        assertThat(differences.changes()).containsExactlyInAnyOrderElementsOf(LUCENE6SCHEMA);
        assertThat(differences.warnings()).isEmpty();
        assertThat(differences.errors()).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "demo",
                "lucene9",
                "lucene24",
                "lucene3",
                "lucene4",
                "lucene5",
                "lucene6",
                "lucene7",
                "lucene6completion",
                "lucene8",
                "lucene8to9",
                "lucene8completion"
            })
    void theOtherTestIndexesAgreeAcrossTheirSegments(String name) throws Exception {
        Path index = testIndex(name);
        assertThat(open(index).features()).contains(Feature.SCHEMA_DIFFERENCES);

        assertThat(differences().indexes())
                .containsExactly(new IndexSchemaDifferences(index.toString(), List.of(), List.of(), List.of()));
    }

    @Test
    void severalIndexesAreCheckedEachOnItsOwn() throws Exception {
        Path schema = copy(testIndex("lucene6schema"), temp.resolve("a"));
        Path plain = copy(testIndex("lucene6"), temp.resolve("b"));
        open(temp);

        List<IndexSchemaDifferences> indexes = differences().indexes();

        assertThat(indexes)
                .extracting(IndexSchemaDifferences::path)
                .containsExactly(schema.toString(), plain.toString());
        assertThat(indexes.get(0).changes()).containsExactlyInAnyOrderElementsOf(LUCENE6SCHEMA);
        // The segments _0 to _2 of a don't meet those of b, which agree among themselves.
        assertThat(indexes.get(1).changes()).isEmpty();
    }

    @Test
    void needsAnIndexWithAReader() throws Exception {
        backend.fails(Methods.GET_SCHEMA_DIFFERENCES, PARAMS, ErrorCode.NO_INDEX_OPEN);

        OpenIndexResult opened = backend.call(
                Methods.OPEN_INDEX,
                new OpenIndexParams(
                        testIndex("lucene6schema").toString(), Optional.empty(), Optional.of(OpenMode.DIRECTORY_ONLY)));
        assertThat(opened.features()).doesNotContain(Feature.SCHEMA_DIFFERENCES);

        backend.fails(Methods.GET_SCHEMA_DIFFERENCES, PARAMS, ErrorCode.NO_READER);
    }

    private static Path copy(Path from, Path to) throws IOException {
        Files.createDirectories(to);
        try (Stream<Path> files = Files.list(from)) {
            for (Path file : files.toList()) {
                Files.copy(file, to.resolve(file.getFileName()));
            }
        }
        return to;
    }
}
