package io.github.mfuerstenau.leia.client.platform;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The index folders that leia never writes in (hard rule 1). */
class IndexFoldersTest {

    @TempDir
    Path dir;

    @Test
    void aFolderAtOrBelowAnIndexFolderIsInIt() throws IOException {
        Path index = Files.createDirectories(dir.resolve("index"));
        Path below = Files.createDirectories(index.resolve("sub"));
        Path beside = Files.createDirectories(dir.resolve("index-copy"));
        List<String> indexDirs = List.of(index.toString());

        assertThat(IndexFolders.containing(index.toRealPath(), indexDirs)).contains(index.toString());
        assertThat(IndexFolders.containing(below.toRealPath(), indexDirs)).contains(index.toString());
        assertThat(IndexFolders.containing(beside.toRealPath(), indexDirs)).isEmpty();
        assertThat(IndexFolders.containing(dir.toRealPath(), indexDirs)).isEmpty();
    }

    @Test
    void aLinkToAnIndexFolderIsCaughtByItsRealPath() throws IOException {
        Path index = Files.createDirectories(dir.resolve("index"));
        Path link = Files.createSymbolicLink(dir.resolve("link"), index);

        assertThat(IndexFolders.containing(link.toRealPath(), List.of(index.toString())))
                .contains(index.toString());
        assertThat(IndexFolders.containing(index.toRealPath(), List.of(link.toString())))
                .contains(link.toString());
    }
}
