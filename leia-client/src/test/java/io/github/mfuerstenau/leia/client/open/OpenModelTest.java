package io.github.mfuerstenau.leia.client.open;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.app.open.OpenWindowState;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The open window's model (ADR 0020, ADR 0021, ADR 0136, ADR 0150): the path, the recent paths that
 * the history steps through, the {@code Directory} and whether a reader is opened, where the open
 * is, and why the last one failed; the line editor, the completion and the drawing are the
 * frontend's.
 */
class OpenModelTest {

    static final OpenIndexResult OPENED = new OpenIndexResult(
            "/data",
            OpenMode.READER,
            OptionalInt.of(1),
            OptionalInt.of(1),
            List.of(),
            List.of(),
            Set.of(),
            "10.5.2",
            Optional.empty());

    @Test
    void stepsThroughTheRecentPathsLikeAShellsHistory() {
        OpenModel model = new OpenModel("/typed").withRecent(List.of("/a", "/typed", "/b"));

        model.browse(true, "/typed");
        assertThat(model.path()).isEqualTo("/a");
        model.browse(true, "/a");
        assertThat(model.path()).isEqualTo("/b");
        // At the oldest it stays.
        model.browse(true, "/b");
        assertThat(model.path()).isEqualTo("/b");
        model.browse(false, "/b");
        model.browse(false, "/a");
        // Down past the newest brings back what was typed.
        assertThat(model.path()).isEqualTo("/typed");
        model.browse(false, "/typed");
        assertThat(model.path()).isEqualTo("/typed");
    }

    @Test
    void aTypedPathStartsTheHistoryAnew() {
        OpenModel model = new OpenModel("").withRecent(List.of("/a", "/b"));
        model.browse(true, "");
        model.browse(true, "/a");

        model.browse(true, "/b/x");

        assertThat(model.path()).isEqualTo("/a");
        model.browse(false, "/a");
        assertThat(model.path()).isEqualTo("/b/x");
    }

    @Test
    void canBrowseWhileARecentPathIsAnotherThanThePath() {
        assertThat(new OpenModel("/a").withRecent(List.of("/a")).canBrowse()).isFalse();
        assertThat(new OpenModel("/a").withRecent(List.of("/a", "/b")).canBrowse())
                .isTrue();
        assertThat(new OpenModel("").canBrowse()).isFalse();
    }

    @Test
    void clearingTheRecentPathsKeepsThePathAndEndsTheSteps() {
        OpenModel model = new OpenModel("/typed").withRecent(List.of("/a", "/b"));
        model.browse(true, "/typed");

        model.clearRecent();

        assertThat(model.recent()).isEmpty();
        assertThat(model.path()).isEqualTo("/a");
        assertThat(model.canBrowse()).isFalse();
        model.browse(false, "/a");
        assertThat(model.path()).isEqualTo("/a");
    }

    @Test
    void forgetsOneRecentPathAndEndsTheSteps() {
        OpenModel model = new OpenModel("/typed").withRecent(List.of("/a", "/b", "/c"));
        model.browse(true, "/typed");

        model.forgetRecent("/b");

        assertThat(model.recent()).containsExactly("/a", "/c");
        assertThat(model.path()).isEqualTo("/a");
        // The steps start anew from the path: the older one now is /c.
        model.browse(true, "/a");
        assertThat(model.path()).isEqualTo("/c");
    }

    @Test
    void opensANonBlankPathAsTyped() {
        OpenModel model = new OpenModel("");

        assertThat(model.open("  ")).isEmpty();
        assertThat(model.state()).isEqualTo(OpenWindowState.FORM);

        assertThat(model.open(" /data ")).hasValue(" /data ");
        assertThat(model.path()).isEqualTo(" /data ");
        assertThat(model.state()).isEqualTo(OpenWindowState.OPENING);
        // Not while it opens.
        assertThat(model.open("/other")).isEmpty();
        assertThat(model.path()).isEqualTo(" /data ");
    }

    @Test
    void setsTheOptionsAbsolutelyOnlyInTheForm() {
        OpenModel model = new OpenModel("").withDirectory(DirectoryImpl.NIO);

        model.setOptions(DirectoryImpl.MMAP, null);
        assertThat(model.directory()).isEqualTo(DirectoryImpl.MMAP);
        assertThat(model.mode()).isEqualTo(OpenMode.READER);
        model.setOptions(null, OpenMode.DIRECTORY_ONLY);
        assertThat(model.directory()).isEqualTo(DirectoryImpl.MMAP);
        assertThat(model.mode()).isEqualTo(OpenMode.DIRECTORY_ONLY);

        model.open("/data");
        model.setOptions(DirectoryImpl.FS, OpenMode.READER);
        assertThat(model.directory()).isEqualTo(DirectoryImpl.MMAP);
        assertThat(model.mode()).isEqualTo(OpenMode.DIRECTORY_ONLY);
    }

    @Test
    void aFailedOpenWithAReaderOffersOneWithout() {
        OpenModel model = new OpenModel("");
        model.open("/data");

        model.failed(Messages.verbatim("no segments* file (CORRUPT_INDEX -32003)"), ErrorCode.CORRUPT_INDEX, false);

        assertThat(model.state()).isEqualTo(OpenWindowState.FORM);
        assertThat(Objects.requireNonNull(model.error()).fallback())
                .isEqualTo("no segments* file (CORRUPT_INDEX -32003)");
        assertThat(model.errorCode()).isEqualTo(ErrorCode.CORRUPT_INDEX);
        assertThat(model.offerNoReader()).isTrue();
        assertThat(model.indexClosed()).isFalse();
    }

    @Test
    void offersNoReaderOnlyWhereItHelps() {
        OpenModel other = new OpenModel("");
        other.open("/data");
        other.failed(Messages.verbatim("not found"), ErrorCode.INDEX_NOT_FOUND, false);
        assertThat(other.offerNoReader()).isFalse();

        OpenModel without = new OpenModel("").withMode(OpenMode.DIRECTORY_ONLY);
        without.open("/data");
        without.failed(Messages.verbatim("unreadable"), ErrorCode.CORRUPT_INDEX, false);
        assertThat(without.offerNoReader()).isFalse();

        OpenModel closed = new OpenModel("");
        closed.open("/data");
        closed.failed(Messages.verbatim("cannot read the index statistics: …"), ErrorCode.MISSING_CODEC, true);
        assertThat(closed.offerNoReader()).isFalse();
        assertThat(closed.indexClosed()).isTrue();
    }

    @Test
    void anotherPathClearsTheErrorAndTheNextOpenTheClosedIndex() {
        OpenModel model = new OpenModel("").withRecent(List.of("/a"));
        model.open("/data");
        model.failed(Messages.verbatim("unreadable"), ErrorCode.CORRUPT_INDEX, true);

        model.browse(true, "/data");
        assertThat(model.error()).isNull();
        assertThat(model.errorCode()).isNull();
        assertThat(model.offerNoReader()).isFalse();
        // No index is open still, until another opens.
        assertThat(model.indexClosed()).isTrue();

        model.open("/a");
        assertThat(model.indexClosed()).isFalse();
    }

    @Test
    void theSamePathAgainKeepsTheError() {
        OpenModel model = new OpenModel("");
        model.open("/data");
        model.failed(Messages.verbatim("unreadable"), ErrorCode.CORRUPT_INDEX, false);

        model.browse(true, "/data");

        assertThat(Objects.requireNonNull(model.error()).fallback()).isEqualTo("unreadable");
    }

    @Test
    void isOpenedOnce() {
        OpenModel model = new OpenModel("");
        model.open("/data");

        model.opened(OPENED);

        assertThat(model.state()).isEqualTo(OpenWindowState.OPENED);
        assertThat(model.opened()).isEqualTo(OPENED);
        assertThat(model.open("/other")).isEmpty();
        model.browse(true, "/x");
        assertThat(model.path()).isEqualTo("/data");
    }
}
