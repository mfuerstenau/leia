package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.paths.CompletePathParams;
import io.github.mfuerstenau.leia.protocol.app.paths.CompletePathResult;
import io.github.mfuerstenau.leia.protocol.app.paths.CreateDirectoryParams;
import io.github.mfuerstenau.leia.protocol.app.paths.CreateDirectoryResult;
import io.github.mfuerstenau.leia.protocol.app.paths.DirectoryEntry;
import io.github.mfuerstenau.leia.protocol.app.paths.ListDirectoryParams;
import io.github.mfuerstenau.leia.protocol.app.paths.ListDirectoryResult;
import io.github.mfuerstenau.leia.protocol.app.paths.PathCandidate;
import io.github.mfuerstenau.leia.protocol.app.paths.PathFileKind;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code completePath} (ADR 0147), {@code listDirectory} and {@code createDirectory} (ADR 0156):
 * paths on the client's machine.
 */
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

    @Test
    void everyFileIsOfferedForAFileToWrite() throws IOException {
        Files.writeString(dir.resolve("terms.txt"), "");
        Files.writeString(dir.resolve("terms.json"), "");

        CompletePathResult result =
                PathsHandler.complete(new CompletePathParams(typed("terms."), PathFileKind.ALL), null);

        assertThat(result.candidates()).extracting(PathCandidate::name).containsExactly("terms.json", "terms.txt");
    }

    @Test
    void aFolderIsListedWithItsParentTheRootsAndTheHome() throws IOException {
        Path index = Files.createDirectories(dir.resolve("index"));
        Files.createDirectories(index.resolve("segments"));
        Files.writeString(index.resolve("lucene.jar"), "jar");

        ListDirectoryResult result =
                PathsHandler.list(new ListDirectoryParams("~/index", PathFileKind.JAR, false), dir);

        assertThat(result.path()).isEqualTo(index.toString());
        assertThat(result.name()).isEmpty();
        assertThat(result.parent()).contains(dir.toString());
        assertThat(result.entries())
                .extracting(DirectoryEntry::name, DirectoryEntry::directory)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("segments", true),
                        org.assertj.core.groups.Tuple.tuple("lucene.jar", false));
        assertThat(result.entries().get(1).size()).hasValue(3);
        assertThat(result.entries().get(0).size()).isEmpty();
        assertThat(result.truncated()).isFalse();
        assertThat(result.roots()).isNotEmpty();
        assertThat(result.home()).contains(dir.toString());
        assertThat(result.error()).isEmpty();
    }

    @Test
    void aNewFileTypedListsItsFolderAndProposesItsName() {
        ListDirectoryResult result = PathsHandler.list(new ListDirectoryParams(typed("export.json")), null);

        assertThat(result.path()).isEqualTo(dir.toString());
        assertThat(result.name()).contains("export.json");
    }

    @Test
    void aPathThatIsNoneSaysWhyInsteadOfListingTheHome() {
        ListDirectoryResult result = PathsHandler.list(new ListDirectoryParams("a\0b"), dir);

        assertThat(result.path()).isEqualTo("a\0b");
        assertThat(result.entries()).isEmpty();
        assertThat(result.parent()).isEmpty();
        assertThat(result.error()).map(Message::key).contains("client-path-invalid");
    }

    @Test
    void aFolderIsListedWithItsOwnRoot() {
        ListDirectoryResult result = PathsHandler.list(new ListDirectoryParams(dir.toString()), null);

        assertThat(result.roots()).contains(dir.getRoot().toString());
    }

    @Test
    void aFolderThatCannotBeReadSaysWhy() throws IOException {
        Path locked = Files.createDirectories(dir.resolve("locked"));
        if (!locked.toFile().setReadable(false) || Files.isReadable(locked)) {
            return; // root, or a file system without the permission
        }
        try {
            ListDirectoryResult result = PathsHandler.list(new ListDirectoryParams(locked.toString()), null);

            assertThat(result.path()).isEqualTo(locked.toString());
            assertThat(result.entries()).isEmpty();
            assertThat(result.error()).map(Message::key).contains("client-paths-cannot-list");
        } finally {
            locked.toFile().setReadable(true);
        }
    }

    @Test
    void aFolderIsCreated() {
        CreateDirectoryResult result =
                PathsHandler.createDirectory(new CreateDirectoryParams(dir.toString(), "copy"), null, List.of());

        assertThat(result.path()).contains(dir.resolve("copy").toString());
        assertThat(result.refused()).isEmpty();
        assertThat(dir.resolve("copy")).isDirectory();
    }

    @Test
    void aFolderIsCreatedInTheHome() {
        CreateDirectoryResult result =
                PathsHandler.createDirectory(new CreateDirectoryParams("~", "copy"), dir, List.of());

        assertThat(result.path()).contains(dir.resolve("copy").toString());
    }

    private Optional<String> refused(String parent, String name, List<String> indexDirs) {
        return PathsHandler.createDirectory(new CreateDirectoryParams(parent, name), null, indexDirs)
                .refused()
                .map(Message::key);
    }

    @Test
    void aNameThatIsNoFoldersIsRefused() {
        for (String name : List.of("", "  ", ".", "..", "a/b", "a" + File.separator + "b")) {
            assertThat(refused(dir.toString(), name, List.of())).as(name).contains("client-paths-bad-name");
        }
    }

    @Test
    void anEntryThatIsThereIsRefused() throws IOException {
        Files.createDirectories(dir.resolve("copy"));
        Files.writeString(dir.resolve("file"), "");

        assertThat(refused(dir.toString(), "copy", List.of())).contains("client-paths-exists");
        assertThat(refused(dir.toString(), "file", List.of())).contains("client-paths-exists");
    }

    @Test
    void aParentThatIsNoFolderIsRefused() {
        assertThat(refused(dir.resolve("gone").toString(), "copy", List.of())).contains("client-paths-no-folder");
        assertThat(refused("relative", "copy", List.of())).contains("client-paths-no-folder");
    }

    @Test
    void noFolderIsCreatedInAnIndexFolder() throws IOException {
        Path index = Files.createDirectories(dir.resolve("index"));
        Path below = Files.createDirectories(index.resolve("sub"));
        List<String> indexDirs = List.of(index.toString());

        assertThat(refused(index.toString(), "copy", indexDirs)).contains("client-paths-index-folder");
        assertThat(refused(below.toString(), "copy", indexDirs)).contains("client-paths-index-folder");
        assertThat(index.resolve("copy")).doesNotExist();
        assertThat(refused(dir.toString(), "copy", indexDirs)).isEmpty();
    }
}
