package io.github.mfuerstenau.leia.client.open;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The open prompt's model (ADR 0020, ADR 0021, ADR 0136): the path, the recent paths that Up and
 * Down step through, the {@code Directory} and whether a reader is opened, and why the last open
 * failed; the line editor, the completion list and the drawing are the frontend's.
 */
class OpenModelTest {

    @Test
    void stepsThroughTheRecentPathsLikeAShellsHistory() {
        OpenModel model = new OpenModel("/typed").withRecent(List.of("/a", "/typed", "/b"));

        model.browse(true);
        assertThat(model.path()).isEqualTo("/a");
        model.browse(true);
        assertThat(model.path()).isEqualTo("/b");
        // At the oldest it stays.
        model.browse(true);
        assertThat(model.path()).isEqualTo("/b");
        model.browse(false);
        model.browse(false);
        // Down past the newest brings back what was typed.
        assertThat(model.path()).isEqualTo("/typed");
        model.browse(false);
        assertThat(model.path()).isEqualTo("/typed");
    }

    @Test
    void anEditStartsTheHistoryAnew() {
        OpenModel model = new OpenModel("").withRecent(List.of("/a", "/b"));
        model.browse(true);
        model.browse(true);

        model.setPath("/b/x");
        model.browse(true);

        assertThat(model.path()).isEqualTo("/a");
    }

    @Test
    void submitsANonBlankPathAsTyped() {
        OpenModel model = new OpenModel("  ");
        assertThat(model.submit()).isEmpty();

        model.setPath(" /data ");
        assertThat(model.submit()).hasValue(" /data ");
    }

    @Test
    void cyclesTheDirectoryAndSwitchesTheReader() {
        OpenModel model = new OpenModel("").withDirectory(DirectoryImpl.NIO);

        model.nextDirectory();
        assertThat(model.directory()).isEqualTo(DirectoryImpl.FS);
        model.nextDirectory();
        assertThat(model.directory()).isEqualTo(DirectoryImpl.MMAP);
        model.toggleMode();
        assertThat(model.mode()).isEqualTo(OpenMode.DIRECTORY_ONLY);
    }

    @Test
    void aFailedOpenWithAReaderOffersOneWithout() {
        OpenModel model = new OpenModel("/data");
        model.setBusy();
        assertThat(model.busy()).isTrue();

        model.setErrorOfferingNoReader("no segments* file");

        assertThat(model.busy()).isFalse();
        assertThat(model.error()).isEqualTo("no segments* file\n^N and Enter open it without a reader.");
        model.toggleMode();
        model.setErrorOfferingNoReader("unreadable");
        assertThat(model.error()).isEqualTo("unreadable");
        // An edit clears it.
        model.setPath("/other");
        assertThat(model.error()).isNull();
    }
}
