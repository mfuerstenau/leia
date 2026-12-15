package io.github.mfuerstenau.leia.client.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.client.platform.DirectoryListing.Entry;
import io.github.mfuerstenau.leia.client.platform.DirectoryListing.Listing;
import io.github.mfuerstenau.leia.client.platform.DirectoryListing.Resolved;
import io.github.mfuerstenau.leia.client.platform.DirectoryListing.Unreachable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A folder of the client's machine as a path browser lists it (ADR 0156). */
class DirectoryListingTest {

    @TempDir
    Path dir;

    private static String names(Listing listing) {
        return String.join(",", listing.entries().stream().map(Entry::name).toList());
    }

    @Test
    void foldersComeFirstThenTheFilesAskedForEachByNameWhateverTheCase() throws IOException {
        Files.createDirectories(dir.resolve("b-index"));
        Files.createDirectories(dir.resolve("A-index"));
        Files.writeString(dir.resolve("lucene.jar"), "jar");
        Files.writeString(dir.resolve("Analysis.jar"), "");
        Files.writeString(dir.resolve("notes.txt"), "");

        assertThat(names(DirectoryListing.list(dir, name -> false, false, 100))).isEqualTo("A-index,b-index");
        assertThat(names(DirectoryListing.list(dir, DefaultJars::isJarName, false, 100)))
                .isEqualTo("A-index,b-index,Analysis.jar,lucene.jar");
        assertThat(names(DirectoryListing.list(dir, name -> true, false, 100)))
                .isEqualTo("A-index,b-index,Analysis.jar,lucene.jar,notes.txt");
    }

    @Test
    void aFileHasItsSizeAndAFolderNone() throws IOException {
        Files.createDirectories(dir.resolve("index"));
        Files.writeString(dir.resolve("lucene.jar"), "jar");

        Listing listing = DirectoryListing.list(dir, name -> true, false, 100);

        Entry folder = listing.entries().get(0);
        Entry file = listing.entries().get(1);
        assertThat(folder.directory()).isTrue();
        assertThat(folder.size()).isEqualTo(-1);
        assertThat(file.directory()).isFalse();
        assertThat(file.size()).isEqualTo(3);
        assertThat(file.modified()).isPositive();
    }

    @Test
    void hiddenEntriesOnlyWhenAskedFor() throws IOException {
        Files.createDirectories(dir.resolve(".git"));
        Files.createDirectories(dir.resolve("index"));

        assertThat(names(DirectoryListing.list(dir, name -> false, false, 100))).isEqualTo("index");
        Listing all = DirectoryListing.list(dir, name -> false, true, 100);
        assertThat(names(all)).isEqualTo(".git,index");
        assertThat(all.entries().get(0).hidden()).isTrue();
        assertThat(all.entries().get(1).hidden()).isFalse();
    }

    @Test
    void aLongFolderIsCutAfterItsFirstEntries() throws IOException {
        for (int i = 0; i < 5; i++) {
            Files.createDirectories(dir.resolve("d" + i));
        }

        Listing listing = DirectoryListing.list(dir, name -> false, false, 3);

        assertThat(names(listing)).isEqualTo("d0,d1,d2");
        assertThat(listing.truncated()).isTrue();
        assertThat(DirectoryListing.list(dir, name -> false, false, 5).truncated())
                .isFalse();
    }

    @Test
    void aFolderThatIsNotThereCannotBeListed() {
        assertThatThrownBy(() -> DirectoryListing.list(dir.resolve("gone"), name -> false, false, 10))
                .isInstanceOf(NoSuchFileException.class);
    }

    @Test
    void aFolderTypedIsListed() throws IOException {
        Path index = Files.createDirectories(dir.resolve("index"));

        assertThat(DirectoryListing.resolve(index.toString(), null)).isEqualTo(new Resolved(index, null));
        assertThat(DirectoryListing.resolve(index + File.separator + ".." + File.separator + "index", null))
                .isEqualTo(new Resolved(index, null));
    }

    @Test
    void aFileOrNewNameTypedListsTheFolderItIsInAndProposesItsName() {
        assertThat(DirectoryListing.resolve(dir.resolve("terms.txt").toString(), null))
                .isEqualTo(new Resolved(dir, "terms.txt"));
    }

    @Test
    void withoutAFolderToShowTheHomeIsListed() {
        Path home = dir;
        assertThat(DirectoryListing.resolve("  ", home)).isEqualTo(new Resolved(home, null));
        assertThat(DirectoryListing.resolve(dir.resolve("gone/away").toString(), home))
                .isEqualTo(new Resolved(home, "away"));
    }

    @Test
    void aTildeIsTheHome() throws IOException {
        Files.createDirectories(dir.resolve("indexes"));

        assertThat(DirectoryListing.resolve("~", dir)).isEqualTo(new Resolved(dir, null));
        assertThat(DirectoryListing.resolve("~/indexes", dir)).isEqualTo(new Resolved(dir.resolve("indexes"), null));
        assertThat(DirectoryListing.resolve("~/out.json", dir)).isEqualTo(new Resolved(dir, "out.json"));
    }

    @Test
    void aPathThatCanBeNoneListsTheHome() {
        assertThat(DirectoryListing.resolve("a\0b", dir)).isEqualTo(new Resolved(dir, null));
    }

    @Test
    void aBrokenLinkIsLeftOut() throws IOException {
        Files.createDirectories(dir.resolve("index"));
        try {
            Files.createSymbolicLink(dir.resolve("broken"), dir.resolve("gone"));
        } catch (UnsupportedOperationException | IOException e) {
            Assumptions.abort("no symbolic links here: " + e);
        }

        assertThat(names(DirectoryListing.list(dir, name -> true, true, 100))).isEqualTo("index");
    }

    @Test
    void theRootsAreThere() {
        assertThat(DirectoryListing.roots()).isNotEmpty();
        assertThat(DirectoryListing.roots(dir)).isEqualTo(DirectoryListing.roots());
    }

    @Test
    void aRootThatIsNoneOfTheFileSystemsJoinsThem() {
        List<String> drives = List.of("C:\\", "D:\\");
        assertThat(DirectoryListing.withRoot(drives, "\\\\srv\\share\\"))
                .containsExactly("C:\\", "D:\\", "\\\\srv\\share\\");
        assertThat(DirectoryListing.withRoot(drives, "D:\\")).isSameAs(drives);
        assertThat(DirectoryListing.withRoot(drives, null)).isSameAs(drives);
    }

    @Test
    void aPathThatIsNoneIsUnreachableWithJavasReason() {
        Unreachable unreachable = DirectoryListing.unreachable("a\0b", dir);
        assertThat(unreachable).isNotNull();
        assertThat(unreachable.path()).isEqualTo("a\0b");
        assertThat(unreachable.invalid()).isNotBlank();
    }

    @Test
    void aPathBelowARootThatIsNotThereIsUnreachable() {
        Path typed = dir.resolve("gone/away");
        Path root = typed.getRoot();
        Unreachable unreachable = DirectoryListing.unreachable(typed.toString(), dir, path -> !path.equals(root));
        assertThat(unreachable).isEqualTo(new Unreachable(root.toString(), null));
    }

    @Test
    void aPathMissingBelowARootThatIsThereIsListedAsBefore() {
        assertThat(DirectoryListing.unreachable(dir.resolve("gone/away").toString(), dir))
                .isNull();
        assertThat(DirectoryListing.unreachable("  ", dir)).isNull();
        assertThat(DirectoryListing.unreachable("~/x", dir)).isNull();
    }
}
