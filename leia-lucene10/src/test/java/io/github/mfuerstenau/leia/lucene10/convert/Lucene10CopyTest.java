package io.github.mfuerstenau.leia.lucene10.convert;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.runtime.Copy;
import io.github.mfuerstenau.leia.runtime.DirectoryKind;
import io.github.mfuerstenau.leia.runtime.LuceneRuntime;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.Writer;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.apache.lucene.index.CheckIndex;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.SegmentInfos;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.Version;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The indexes Lucene 10 reads, copied through {@link Lucene10Copy} and written by {@link
 * Lucene10Writer} (ADR 0134): the copy holds what the source's live documents hold, and the source
 * is left as it was.
 */
class Lucene10CopyTest {

    @TempDir
    Path temp;

    private static Path index(String name) {
        String dir = System.getProperty("leia.test.index." + name);
        if (dir == null) {
            throw new IllegalStateException("System property leia.test.index." + name + " is not set");
        }
        return Path.of(dir);
    }

    private static LuceneRuntime runtime() {
        return ServiceLoader.load(LuceneRuntime.class).findFirst().orElseThrow();
    }

    @ParameterizedTest
    @ValueSource(strings = {"demo", "lucene9"})
    void aCopyHoldsWhatTheSourcesLiveDocumentsHold(String name) throws IOException {
        Path source = index(name);
        Map<String, String> before = hashes(source);
        Path out = temp.resolve("out");

        Writer.Result result;
        try (RuntimeIndex index = runtime().open(List.of(source), DirectoryKind.FS)) {
            Copy copy = index.copy().orElseThrow();
            List<SegmentSource> segments = new ArrayList<>();
            for (int i = 0; i < copy.segments(); i++) {
                segments.add(copy.segment(i));
            }
            Writer writer = runtime().writer().orElseThrow();
            assertThat(writer.plan(segments).errors()).isEmpty();
            result = writer.write(
                    out,
                    segments,
                    new Writer.Options(Writer.Segments.KEEP, Writer.Norms.COPY, Map.of()),
                    (segment, phase, done) -> {});
        }

        try (Directory from = FSDirectory.open(source);
                Directory to = FSDirectory.open(out);
                DirectoryReader sourceReader = DirectoryReader.open(from);
                DirectoryReader copyReader = DirectoryReader.open(to)) {
            assertThat(result.docs()).isEqualTo(sourceReader.numDocs());
            IndexComparison.assertSameContent(sourceReader, copyReader, true);
            assertThat(SegmentInfos.readLatestCommit(to).getIndexCreatedVersionMajor())
                    .isEqualTo(Version.LATEST.major);
            try (CheckIndex check = new CheckIndex(to)) {
                assertThat(check.checkIndex().clean).isTrue();
            }
        }
        assertThat(hashes(source)).as("the source is unchanged").isEqualTo(before);
    }

    /** The SHA-256 and modification time of every file of {@code dir}. */
    static Map<String, String> hashes(Path dir) throws IOException {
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
