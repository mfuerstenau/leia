package io.github.mfuerstenau.leia.client.convert;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.convert.ConvertSegments;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.server.LeiaBackend;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** {@code leia --convert} through the backend (ADR 0134), on leia-core's demo index and Lucene 10. */
class ConsoleConvertTest {

    @TempDir
    Path temp;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();
    private LeiaBackend backend;
    private Path demo;

    @BeforeEach
    void start() throws Exception {
        backend = LeiaBackend.start(null, List.of());
        demo = Path.of(System.getProperty("leia.test.index.demo")).toAbsolutePath();
    }

    @AfterEach
    void stop() {
        backend.close();
    }

    private int run(Path target, String runtime, ConvertSegments segments) {
        return ConsoleConvert.run(
                backend,
                new ConsoleConvert.Request(demo.toString(), DirectoryImpl.FS, target, runtime, segments, null),
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
    }

    private String out() {
        return out.toString(StandardCharsets.UTF_8);
    }

    private String err() {
        return err.toString(StandardCharsets.UTF_8);
    }

    @Test
    void printsThePlanAndTheProgressAndWritesTheCopy() throws Exception {
        Path target = temp.resolve("copy");

        assertThat(run(target, "lucene10", ConvertSegments.ONE)).as(err()).isZero();

        assertThat(out())
                .contains(
                        "Copy of " + demo + " with Lucene 10.",
                        "487 documents in 3 segments; 13 deleted ones dropped; norms copied",
                        "warning: 13 deleted documents are dropped",
                        // Which phases show depends on when the polls come.
                        " of 3: ",
                        "Wrote 487 documents in 1 segment with Lucene 10.");
        try (var files = Files.list(target)) {
            assertThat(files).anyMatch(file -> file.getFileName().toString().startsWith("segments_"));
        }
    }

    @Test
    void aFolderWithFilesIsAWrongCommandLine() throws Exception {
        Path full = Files.createDirectories(temp.resolve("full"));
        Files.writeString(full.resolve("mine.txt"), "mine");

        assertThat(run(full, "lucene10", null)).isEqualTo(2);

        assertThat(err()).contains("leia: The folder isn't empty");
        assertThat(full.resolve("mine.txt")).hasContent("mine");
    }

    @Test
    void aRuntimeThatIsntLoadedFails() {
        assertThat(run(temp.resolve("copy"), "lucene9", null)).isEqualTo(1);

        assertThat(err()).contains("leia: No runtime lucene9 that writes is loaded");
        assertThat(temp.resolve("copy")).doesNotExist();
    }

    @Test
    void anIndexThatDoesntOpenFails() {
        demo = temp.resolve("missing");

        assertThat(run(temp.resolve("copy"), "lucene10", null)).isEqualTo(1);

        assertThat(err()).startsWith("leia: ");
    }
}
