package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.app.paths.CompletePathParams;
import io.github.mfuerstenau.leia.protocol.app.paths.CompletePathResult;
import io.github.mfuerstenau.leia.protocol.app.paths.PathCandidate;
import io.github.mfuerstenau.leia.protocol.app.paths.PathFileKind;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** {@code completePath} (ADR 0147): a typed path completed on the client's machine. */
class PathsHandlerTest {

    @TempDir
    Path dir;

    private String typed(String rest) {
        return dir + File.separator + rest;
    }

    @Test
    void severalDirectoriesAreCompletedToTheirCommonPrefixAndListed() throws IOException {
        Files.createDirectories(dir.resolve("index-a"));
        Files.createDirectories(dir.resolve("index-b"));
        Files.writeString(dir.resolve("index-c.jar"), "");

        CompletePathResult result = PathsHandler.complete(new CompletePathParams(typed("in")), null);

        assertThat(result.input()).isEqualTo(typed("index-"));
        assertThat(result.base()).isEqualTo(dir + File.separator);
        assertThat(result.candidates())
                .containsExactly(
                        new PathCandidate("index-a", true, "index-a" + File.separator),
                        new PathCandidate("index-b", true, "index-b" + File.separator));
    }

    @Test
    void jarsAreOfferedWhenAskedFor() throws IOException {
        Files.createDirectories(dir.resolve("lib"));
        Files.writeString(dir.resolve("lucene.jar"), "");
        Files.writeString(dir.resolve("lucene.txt"), "");

        CompletePathResult result = PathsHandler.complete(new CompletePathParams(typed("l"), PathFileKind.JAR), null);

        assertThat(result.candidates())
                .containsExactly(
                        new PathCandidate("lib", true, "lib" + File.separator),
                        new PathCandidate("lucene.jar", false, "lucene.jar"));
    }

    @Test
    void oneMatchIsCompletedAndTheHomeIsWhereTildeIs() throws IOException {
        Files.createDirectories(dir.resolve("only"));

        CompletePathResult result = PathsHandler.complete(new CompletePathParams("~/o"), dir);

        assertThat(result.input()).isEqualTo("~/only" + File.separator);
        assertThat(result.candidates()).isEmpty();
    }
}
