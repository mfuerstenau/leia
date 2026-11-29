package io.github.mfuerstenau.leia.server;

import static io.github.mfuerstenau.leia.server.RealBackend.testIndex;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitParams;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsParams;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.StartConvertParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import java.nio.file.Path;
import java.util.OptionalInt;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A fake server on Lucene 10.2 (ADR 0090), read with leia's Lucene 10 adapter and leia-core, in a
 * class loader of their own beside the jar chain's Lucene 10. A server is loaded once per JVM, so
 * this runs in a JVM of its own, from serverTest.
 */
@Tag("server")
class Server10BackendTest {

    @Test
    void readsTheIndexesOfLucene9And10WithTheServersLucene() throws Exception {
        ServerBackends.missesTheServersFormat("10");

        try (RealBackend backend = ServerBackends.readsWithTheServer("10", "10.2.2")) {
            // Lucene 9.x, through the server's backward codecs.
            OpenIndexResult lucene9 = backend.call(
                    Methods.OPEN_INDEX, new OpenIndexParams(testIndex("lucene9").toString()));
            assertThat(lucene9.luceneRuntime()).isEqualTo("10.2.2");
            assertThat(lucene9.server()).hasValue(ServerBackends.label("10"));

            // A Lucene before 10.6 has no doc values overlays to ask for (ADR 0132).
            long generation = backend.call(Methods.GET_COMMITS, new GetCommitsParams())
                    .commits()
                    .getFirst()
                    .generation();
            assertThat(backend.call(Methods.GET_COMMIT, new GetCommitParams(generation, OptionalInt.empty()))
                            .segments())
                    .allSatisfy(segment -> {
                        assertThat(segment.overlayFields()).isZero();
                        assertThat(segment.overlayLayers()).isZero();
                    });

            // Lucene 8.x isn't the server's: leia's Lucene 9 reads it.
            assertThat(backend.call(
                                    Methods.OPEN_INDEX,
                                    new OpenIndexParams(testIndex("lucene8").toString()))
                            .luceneRuntime())
                    .startsWith("9.12");
        }
    }

    @Test
    void writesAnIndexOfTheServersOwnFormatAsAPlainLuceneIndex(@TempDir Path temp) throws Exception {
        try (RealBackend backend = ServerBackends.readsWithTheServer("10", "10.2.2")) {
            // Its postings format is the server's: only the server's Lucene reads it (ADR 0090).
            backend.call(Methods.OPEN_INDEX, new OpenIndexParams(ServerBackends.index("10")));
            int documents = backend.call(Methods.GET_INDEX_STATS, new GetIndexStatsParams())
                    .numDocs();
            Path out = temp.resolve("plain");

            ConvertResult result = backend.job(
                    Methods.START_CONVERT,
                    new StartConvertParams(out.toString(), "lucene10"),
                    Methods.GET_CONVERT,
                    GetConvertResult::result);

            assertThat(result.documents()).isEqualTo(documents);
            // leia's own Lucene 10 reads the copy, in its own default formats.
            OpenIndexResult copy = backend.call(Methods.OPEN_INDEX, new OpenIndexParams(out.toString()));
            assertThat(copy.luceneRuntime()).isNotEqualTo("10.2.2");
            assertThat(copy.server()).isEmpty();
            assertThat(backend.call(Methods.GET_INDEX_STATS, new GetIndexStatsParams())
                            .numDocs())
                    .isEqualTo(documents);
        }
    }
}
