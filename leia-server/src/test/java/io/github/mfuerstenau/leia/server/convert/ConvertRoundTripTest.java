package io.github.mfuerstenau.leia.server.convert;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.lucene10.Lucene10Runtime;
import io.github.mfuerstenau.leia.runtime.Check;
import io.github.mfuerstenau.leia.runtime.DirectoryKind;
import io.github.mfuerstenau.leia.runtime.LuceneRuntime;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.SourceComparison;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.server.runtime.RuntimeFolders;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Each test index of an old Lucene, read by its runtime in a class loader of its own (ADR 0073) and
 * written once by a newer runtime's (ADR 0134): the copy, read by that runtime, holds what the
 * source's live documents hold, checks clean, and the source is left as it was.
 */
class ConvertRoundTripTest {

    @TempDir
    Path temp;

    @BeforeAll
    static void loadTheFolders() {
        RuntimeFolders.load(Path.of(System.getProperty("leia.test.runtimes")));
    }

    private static Path index(String name) {
        String dir = System.getProperty("leia.test.index." + name);
        if (dir == null) {
            throw new IllegalStateException("System property leia.test.index." + name + " is not set");
        }
        return Path.of(dir);
    }

    private static LuceneRuntime runtime(String version) {
        return RuntimeFolders.runtimes().stream()
                .filter(runtime -> runtime.luceneVersion().equals(version))
                .findFirst()
                .orElseThrow();
    }

    @ParameterizedTest(name = "{0} through {1} to {2}")
    @CsvSource({
        "lucene24, 3.6.2, 10",
        "lucene24, 3.6.2, 9.12.3",
        "lucene24, 3.6.2, 7.7.3",
        "lucene24, 3.6.2, 5.5.5",
        "lucene3, 3.6.2, 10",
        "lucene3, 3.6.2, 9.12.3",
        "lucene3, 3.6.2, 7.7.3",
        "lucene3, 3.6.2, 5.5.5",
        "lucene4, 5.5.5, 10",
        "lucene4, 5.5.5, 9.12.3",
        "lucene4, 5.5.5, 7.7.3",
        "lucene4, 5.5.5, 5.5.5",
        "lucene5, 5.5.5, 10",
        "lucene5, 5.5.5, 9.12.3",
        "lucene5, 5.5.5, 7.7.3",
        "lucene5, 5.5.5, 5.5.5",
        "lucene6, 7.7.3, 10",
        "lucene6, 7.7.3, 9.12.3",
        "lucene6, 7.7.3, 7.7.3",
        "lucene7, 7.7.3, 10",
        "lucene7, 7.7.3, 9.12.3",
        "lucene7, 7.7.3, 7.7.3",
        "lucene6completion, 7.7.3, 10",
        "lucene6completion, 7.7.3, 9.12.3",
        "lucene6completion, 7.7.3, 7.7.3",
        "lucene8, 9.12.3, 10",
        "lucene8, 9.12.3, 9.12.3",
        "lucene8to9, 9.12.3, 10",
        "lucene8to9, 9.12.3, 9.12.3",
        "lucene8completion, 9.12.3, 10",
        "lucene8completion, 9.12.3, 9.12.3",
    })
    void anOldIndexIsWrittenOnceByANewerLucene(String name, String version, String to) throws IOException {
        Path source = index(name);
        Map<String, String> before = hashes(source);
        LuceneRuntime target = to.equals("10") ? new Lucene10Runtime() : runtime(to);
        int targetMajor = target.writer().orElseThrow().major();
        Path out = temp.resolve("out");

        List<String> expected;
        Writer.Norms norms;
        try (RuntimeIndex index = runtime(version).open(List.of(source), DirectoryKind.FS)) {
            List<SegmentSource> segments =
                    SourceComparison.segments(index.copy().orElseThrow());
            int created = index.stats().indexes().getFirst().createdMajor();
            norms = created < 7 && targetMajor >= 7 ? Writer.Norms.RECOMPUTE : Writer.Norms.COPY;
            SourceComparison.Options options = new SourceComparison.Options(norms == Writer.Norms.COPY, _ -> true);
            expected = SourceComparison.describe(segments, options);
            Writer writer = target.writer().orElseThrow();
            Writer.Plan plan = writer.plan(segments);
            assertThat(plan.errors()).isEmpty();
            assertThat(plan.changes()).isEmpty();
            Writer.Result result = writer.write(
                    out,
                    segments,
                    new Writer.Options(
                            Writer.Segments.KEEP,
                            norms,
                            index.stats().indexes().getFirst().userData()),
                    (segment, phase, done) -> {});
            assertThat(result.docs()).isEqualTo(index.stats().numDocs());
        }

        try (RuntimeIndex copy = target.open(List.of(out), DirectoryKind.FS)) {
            assertThat(copy.stats().indexes().getFirst().createdMajor()).isEqualTo(targetMajor);
            SourceComparison.Options options = new SourceComparison.Options(norms == Writer.Norms.COPY, _ -> true);
            assertThat(SourceComparison.describe(
                            SourceComparison.segments(copy.copy().orElseThrow()), options))
                    .isEqualTo(expected);
        }
        Check.CheckResult check =
                target.check().orElseThrow().check(out, DirectoryKind.FS, Check.Options.atLevel(3), _ -> {}, _ -> {});
        assertThat(check.clean()).as(String.valueOf(check.error())).isTrue();
        assertThat(hashes(source)).as("the source is unchanged").isEqualTo(before);
    }

    /** The SHA-256 and modification time of every file of {@code dir}. */
    private static Map<String, String> hashes(Path dir) throws IOException {
        Map<String, String> hashes = new TreeMap<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.toList()) {
                hashes.put(file.getFileName().toString(), sha256(file) + " " + Files.getLastModifiedTime(file));
            }
        }
        return hashes;
    }

    private static String sha256(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            for (int n = in.read(buffer); n > 0; n = in.read(buffer)) {
                digest.update(buffer, 0, n);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
