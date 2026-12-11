package io.github.mfuerstenau.leia.tui.commits;

import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.tamboui.style.Style;
import dev.tamboui.text.CharWidth;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.tui.event.KeyModifiers;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.values.Optionals;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsJump;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsView;
import io.github.mfuerstenau.leia.protocol.app.commits.DiskUsage;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.commits.CodecFormats;
import io.github.mfuerstenau.leia.protocol.commits.Commit;
import io.github.mfuerstenau.leia.protocol.commits.CommitFile;
import io.github.mfuerstenau.leia.protocol.commits.FieldFormats;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsResult;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import io.github.mfuerstenau.leia.protocol.commits.UnreadableCommit;
import io.github.mfuerstenau.leia.tui.TestScreens;
import io.github.mfuerstenau.leia.tui.text.Words;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** The tests of {@code commits.rs}, ported, and what the asynchronous calls add. */
class CommitsTest {

    static Commit commit(long generation, boolean current) {
        return new Commit(
                generation,
                "segments_" + generation,
                current,
                generation * 3,
                2,
                500,
                current ? 13 : 0,
                "10.5.2",
                current ? Map.of("writer", "demo") : Map.of());
    }

    private static Segment segment(String name, int docBase, int maxDoc) {
        return segment(name, docBase, maxDoc, 2048);
    }

    private static Segment segment(String name, int docBase, int maxDoc, long size) {
        return segment(
                name,
                docBase,
                maxDoc,
                size,
                List.of(
                        new FieldFormats("body", Optional.of("Lucene104"), Optional.empty(), Optional.empty()),
                        new FieldFormats(
                                "category", Optional.of("Lucene104"), Optional.of("Lucene90"), Optional.empty()),
                        new FieldFormats(
                                "embedding",
                                Optional.empty(),
                                Optional.empty(),
                                Optional.of("Lucene99HnswVectorsFormat")),
                        new FieldFormats("id", Optional.of("FST50"), Optional.empty(), Optional.empty()),
                        new FieldFormats("stored", Optional.empty(), Optional.empty(), Optional.empty())),
                null);
    }

    private static Segment segment(
            String name,
            int docBase,
            int maxDoc,
            long size,
            List<FieldFormats> fieldFormats,
            @Nullable String fieldInfosError) {
        return segment(name, docBase, maxDoc, size, fieldFormats, fieldInfosError, "10.5.2");
    }

    private static Segment segment(
            String name,
            int docBase,
            int maxDoc,
            long size,
            List<FieldFormats> fieldFormats,
            @Nullable String fieldInfosError,
            String luceneVersion) {
        return segment(name, docBase, maxDoc, size, fieldFormats, fieldInfosError, luceneVersion, 0, 0);
    }

    private static Segment segment(
            String name,
            int docBase,
            int maxDoc,
            long size,
            List<FieldFormats> fieldFormats,
            @Nullable String fieldInfosError,
            String luceneVersion,
            int overlayFields,
            int overlayLayers) {
        return new Segment(
                name,
                Optional.of("ab52725f4ed21286179cc2af33ded2b1"),
                maxDoc,
                docBase,
                3,
                0,
                OptionalLong.of(1),
                OptionalLong.empty(),
                OptionalLong.empty(),
                overlayFields,
                overlayLayers,
                luceneVersion,
                Optional.of(luceneVersion),
                Optional.of("Lucene104"),
                Optional.of(new CodecFormats(
                        "PerField40",
                        "PerFieldDV40",
                        "Lucene90StoredFieldsFormat",
                        "Lucene90TermVectorsFormat",
                        "Lucene90NormsFormat",
                        Optional.of("Lucene90PointsFormat"),
                        Optional.of("PerFieldVectors90"),
                        "Lucene94FieldInfosFormat",
                        "Lucene99SegmentInfoFormat",
                        "Lucene90LiveDocsFormat",
                        "Lucene90CompoundFormat")),
                fieldFormats,
                Optional.ofNullable(fieldInfosError),
                name.equals("_0"),
                false,
                Optional.empty(),
                OptionalLong.of(size),
                Map.of("source", "flush", "timestamp", "1000000000000"),
                Map.of());
    }

    private static CommitFile file(String name, @Nullable String segment, @Nullable Long size) {
        return new CommitFile(name, Optional.ofNullable(segment), Optionals.optionalLong(size));
    }

    static GetCommitResult details(long generation, boolean current) {
        return new GetCommitResult(
                commit(generation, current),
                List.of(segment("_0", 0, 400), segment("_1", 400, 100)),
                List.of(
                        file("_0.cfs", "_0", 1024L),
                        file("_0.si", "_0", 1024L),
                        file("_1.fdt", "_1", null),
                        file("segments_" + generation, null, 300L)));
    }

    /** The lines of {@link #diskUsage}'s files in the commit's details, which follow its disk usage. */
    static final int DISK_USAGE_FILES = 18;

    /** The lines of {@code _1}'s files in its details, which follow its disk usage. */
    static final int DISK_USAGE_SEGMENT_FILES = 15;

    /** Scrolls the focused details up by {@code lines}, from where a render at 80 by 24 put them. */
    static void scrollUp(CommitsPlay play, int lines) {
        render(play, 80, 24);
        for (int i = 0; i < lines; i++) {
            play.press(key(KeyCode.UP));
        }
    }

    /**
     * Commit {@code generation} with a file of every group of the disk usage (CO-5): {@code _0} in a
     * compound file, {@code _1} with a file of each other group, one of them without a size.
     */
    static GetCommitResult diskUsage(long generation) {
        return new GetCommitResult(
                commit(generation, true),
                List.of(segment("_0", 0, 400), segment("_1", 400, 100)),
                List.of(
                        file("_0.cfe", "_0", 400L),
                        file("_0.cfs", "_0", 900_000L),
                        file("_0.si", "_0", 500L),
                        file("_1.doc", "_1", 300_000L),
                        file("_1.fdt", "_1", 1_048_000L),
                        file("_1.fdx", "_1", null),
                        file("_1.fnm", "_1", 700L),
                        file("_1.kdd", "_1", 70_000L),
                        file("_1.nvd", "_1", 9_000L),
                        file("_1.si", "_1", 500L),
                        file("_1.tim", "_1", 200_000L),
                        file("_1.tvd", "_1", 40_000L),
                        file("_1.vec", "_1", 600_000L),
                        file("_1_1.liv", "_1", 60L),
                        file("_1_Lucene90_0.dvd", "_1", 120_000L),
                        file("segments_" + generation, null, 300L)));
    }

    /** Commit {@code generation} with {@code count} segments of falling sizes, more than a bar has cells for. */
    static GetCommitResult manySegments(long generation, int count) {
        List<Segment> segments = java.util.stream.IntStream.range(0, count)
                .mapToObj(i -> segment("_" + Integer.toString(i, 36), i * 100, 100, 1L << Math.max(0, 30 - i)))
                .toList();
        return new GetCommitResult(commit(generation, true), segments, List.of());
    }

    /** {@code segment} with {@code deleted} of its documents deleted. */
    private static Segment withDeleted(Segment s, int deleted) {
        return new Segment(
                s.name(),
                s.id(),
                s.maxDoc(),
                s.docBase(),
                deleted,
                s.softDelCount(),
                s.delGen(),
                s.fieldInfosGen(),
                s.docValuesGen(),
                s.overlayFields(),
                s.overlayLayers(),
                s.luceneVersion(),
                s.minLuceneVersion(),
                s.codec(),
                s.formats(),
                s.fieldFormats(),
                s.fieldInfosError(),
                s.compound(),
                s.hasBlocks(),
                s.indexSort(),
                s.sizeInBytes(),
                s.diagnostics(),
                s.attributes());
    }

    /**
     * Commit {@code generation} with every merge hint (CO-4): 12 small segments of 100 documents, 30
     * of each deleted but 90 of {@code _1}'s.
     */
    static GetCommitResult mergeHints(long generation) {
        List<Segment> segments = java.util.stream.IntStream.range(0, 12)
                .mapToObj(i -> segment("_" + Integer.toString(i, 36), i * 100, 100, 100_000L))
                .map(s -> withDeleted(s, s.name().equals("_1") ? 90 : 30))
                .toList();
        return new GetCommitResult(commit(generation, true), segments, List.of());
    }

    static GetCommitsResult list(Commit... commits) {
        return new GetCommitsResult(List.of(commits), List.of());
    }

    private static final KeyEvent BACK_TAB = KeyEvent.ofKey(KeyCode.TAB, KeyModifiers.SHIFT);

    private static final Commits.Input SHOW_DOCUMENTS = new Commits.Input.ShowDocuments();

    /** The commits 4 (opened) and 3 of {@code index}, with commit 4 read. */
    private static CommitsPlay loaded() {
        CommitsPlay play = new CommitsPlay(List.of("index"), true);
        play.listed(0, list(commit(4, true), commit(3, false)));
        play.read(0, details(4, true));
        return play;
    }

    private static String render(CommitsPlay play, int width, int height) {
        return render(play.screen, width, height);
    }

    private static String render(Commits commits, int width, int height) {
        return TestScreens.render(frame -> commits.render(frame, frame.area()), width, height);
    }

    @Test
    void fetchesTheCommitsThenTheSelectedOne() {
        CommitsPlay play = new CommitsPlay(List.of("index"), true);
        assertThat(play.calls()).containsExactly("getCommits");
        play.listed(0, list(commit(4, true), commit(3, false)));
        assertThat(play.readsCommit(0, 4)).isTrue();
        play.read(0, details(4, true));

        play.press(key(KeyCode.DOWN));
        assertThat(play.readsCommit(0, 3)).isTrue();
        play.readFailed(0, 3, "gone");
        // A failed commit is not fetched again by moving back to it.
        play.press(key(KeyCode.UP));
        play.press(key(KeyCode.DOWN));
        assertThat(play.calls()).containsExactly("getCommits", "getCommit", "getCommit");
    }

    @Test
    void aCommitIsNotFetchedAgainWhileItsFetchIsUnderWay() {
        CommitsPlay play = loaded();
        play.press(key(KeyCode.DOWN));
        // Back and forth before the reply is in.
        play.press(key(KeyCode.UP));
        play.press(key(KeyCode.DOWN));
        assertThat(play.calls()).containsExactly("getCommits", "getCommit", "getCommit");
        assertThat(render(play, 120, 24)).contains("Reading the commit…");

        play.read(0, details(3, false));
        assertThat(render(play, 120, 24)).contains("Segments of segments_3 (2)");
    }

    @Test
    void selectsTheOpenedCommitFirst() {
        CommitsPlay play = new CommitsPlay(List.of("index"), true);
        play.listed(0, list(commit(5, false), commit(4, true)));
        assertThat(play.readsCommit(0, 4)).isTrue();
    }

    @Test
    void readsTheCommitsAgainAndKeepsTheSelection() {
        CommitsPlay play = loaded();
        play.press(key(KeyCode.DOWN));
        play.read(0, details(3, false));

        play.press(key('r'));
        assertThat(play.lists(0)).isTrue();
        // A newer commit came in; the selection stays on commit 3 and fetches it again.
        play.listed(0, list(commit(5, false), commit(4, true), commit(3, false)));
        assertThat(play.readsCommit(0, 3)).isTrue();
    }

    @Test
    void showsTheCommitsAndTheSegments() {
        String screen = render(loaded(), 120, 24);

        assertThat(screen)
                .contains("Commits (2; ● opened, r reads again)")
                .contains("●    4  segments_4")
                .contains("writer=demo")
                .contains("Segments of segments_4 (2)")
                .contains("_1     100   400")
                .contains("Lucene104");
    }

    @Test
    void theSegmentsShowAsABarBySizeAboveTheirTable() {
        CommitsPlay play = loaded();
        play.press(key(KeyCode.ENTER));
        play.press(key(KeyCode.DOWN));
        dev.tamboui.buffer.Buffer buffer =
                TestScreens.buffer(frame -> play.screen.render(frame, frame.area()), 120, 24);
        List<String> rows = TestScreens.text(buffer).lines().toList();
        int title = rows.indexOf(rows.stream()
                .filter(row -> row.contains("Segments of segments_4 (2)"))
                .findFirst()
                .orElseThrow());

        // The two segments are alike in size; _0's 3 deleted of 400 and _1's of 100 each shade a cell.
        String bar = rows.get(title + 1);
        assertThat(bar).contains("█░").contains("░").doesNotContain("Name");
        assertThat(rows.get(title + 2)).contains("Name").contains("Docs");
        // _1 is selected, in the focused table's selection.
        assertThat(TestScreens.stylesOf(buffer, "▓"))
                .isNotEmpty()
                .containsOnly(io.github.mfuerstenau.leia.tui.widgets.Panels.highlight(true));
        assertThat(TestScreens.stylesOf(buffer, "░"))
                .contains(io.github.mfuerstenau.leia.tui.widgets.Panels.highlight(true));
        assertThat(TestScreens.stylesOf(buffer, "█"))
                .containsOnly(
                        io.github.mfuerstenau.leia.tui.theme.Palette.current().accent());
    }

    @Test
    void aShortSegmentsPanelLeavesTheBarOut() {
        String screen = render(loaded(), 120, 10);
        assertThat(screen).contains("Segments of segments_4 (2)").doesNotContain("░");
    }

    @Test
    void theDetailsShowTheCommitOrTheSegment() {
        CommitsPlay play = loaded();
        String screen = render(play, 140, 30);
        assertThat(screen)
                .contains("Generation 4 · version 12")
                .contains("The opened commit.")
                .contains("Files (4, size unknown)")
                .contains("_1.fdt      missing  _1");

        play.press(key(KeyCode.ENTER));
        play.press(key(KeyCode.DOWN));
        screen = render(play, 140, 50);
        assertThat(screen)
                .contains("Segment _1")
                .contains("Documents 400–499 · 3 deleted")
                .contains("timestamp  1000000000000 (2001-09-09 01:46:40 UTC)")
                .contains("postings       PerField40")
                .contains("KNN vectors  Lucene99HnswVectorsFormat")
                // Only the segment's own files.
                .contains("Files (1, size unknown)");

        // Tab to the details keeps the segment.
        play.press(key(KeyCode.TAB));
        assertThat(render(play, 140, 40)).contains("Segment _1");
    }

    @Test
    void enterOnASegmentShowsItsDocuments() {
        CommitsPlay play = loaded();
        assertThat(play.screen.keys().text()).contains("⏎ segments");
        play.press(key(KeyCode.ENTER));
        play.press(key(KeyCode.DOWN));
        assertThat(play.screen.keys().text()).contains("⏎ documents");
        assertThat(play.press(key(KeyCode.ENTER))).contains(SHOW_DOCUMENTS);
        assertThat(play.screen.documents())
                .hasValue(CommitsJump.to(0, "_1", Messages.of("client-commits-documents", Arg.text("segment", "_1"))));

        // Without a reader, there are no documents to show.
        CommitsPlay withoutReader = new CommitsPlay(List.of("index"), false);
        withoutReader.listed(0, list(commit(4, false)));
        withoutReader.read(0, details(4, false));
        withoutReader.press(key(KeyCode.ENTER));
        assertThat(withoutReader.press(key(KeyCode.ENTER))).isEmpty();
        assertThat(withoutReader.screen.keys().text()).doesNotContain("⏎");
        assertThat(withoutReader.screen.jumps()).isEmpty();
    }

    @Test
    void showSegmentSelectsTheOpenedCommitAndTheSegment() {
        CommitsPlay play = loaded();
        play.press(key(KeyCode.DOWN));
        play.read(0, details(3, false));

        // Commit 4 is in already: the segment is selected at once, with its details.
        play.apply(play.screen.showSegment(0, "_1"));
        assertThat(render(play, 140, 40)).contains("Segments of segments_4").contains("Segment _1");
        assertThat(play.screen.keys().text()).contains("⏎ documents");
        assertThat(play.press(key(KeyCode.ENTER))).contains(SHOW_DOCUMENTS);
        assertThat(play.screen.documents())
                .hasValue(CommitsJump.to(0, "_1", Messages.of("client-commits-documents", Arg.text("segment", "_1"))));
    }

    @Test
    void showSegmentWaitsForTheCommitsOfItsIndex() {
        CommitsPlay play = new CommitsPlay(List.of("a", "b"), true);
        play.apply(play.screen.showSegment(1, "_1"));
        assertThat(play.lists(1)).isTrue();
        // The opened commit, not the first one, though nothing was selected yet.
        play.listed(1, list(commit(7, false), commit(6, true)));
        assertThat(play.readsCommit(1, 6)).isTrue();
        play.read(1, details(6, true));
        assertThat(render(play, 140, 40)).contains("Segments of segments_6").contains("Segment _1");
    }

    @Test
    void showSegmentOverridesTheSelectionWhileTheCommitsAreReadAgain() {
        CommitsPlay play = loaded();
        play.press(key(KeyCode.DOWN));
        play.press(key('r'));
        // The list is still the old one; commit 4 is fetched again after r.
        play.apply(play.screen.showSegment(0, "_1"));
        assertThat(play.readsCommit(0, 4)).isTrue();
        // The new list keeps the opened commit selected, not commit 3.
        play.listed(0, list(commit(5, true), commit(4, false), commit(3, false)));
        assertThat(play.readsCommit(0, 5)).isTrue();
        play.read(0, details(4, false));
        play.read(0, details(5, true));
        assertThat(render(play, 140, 40)).contains("Segments of segments_5").contains("Segment _1");
    }

    @Test
    void restoreSelectsWhatTheMarkLeft() {
        CommitsPlay play = loaded();
        play.apply(play.screen.showSegment(0, "_0"));
        Commits.Mark mark = play.screen.mark(1);
        play.apply(new Commits.Op.Mark(mark.id()));
        play.apply(play.screen.showSegment(0, "_1"));
        assertThat(render(play, 140, 40)).contains("Segment _1");

        play.apply(play.screen.restore(mark));
        assertThat(render(play, 140, 40)).contains("Segment _0").doesNotContain("Segment _1");
        assertThat(play.press(key(KeyCode.ENTER))).contains(SHOW_DOCUMENTS);
        assertThat(play.screen.documents())
                .hasValue(CommitsJump.to(0, "_0", Messages.of("client-commits-documents", Arg.text("segment", "_0"))));
    }

    @Test
    void aSegmentSaysItsDocumentsInWordsOfItsCount() {
        assertThat(firstLine(segment("_0", 0, 0))).startsWith("No documents · ");
        assertThat(firstLine(segment("_0", 400, 1))).startsWith("Document 400 · ");
        assertThat(firstLine(segment("_0", 400, 100))).startsWith("Documents 400–499 · ");
    }

    private static String firstLine(Segment segment) {
        GetCommitResult details = new GetCommitResult(commit(4, true), List.of(segment), List.of());
        return Commits.segmentLines(Words.english(), segment, details, List.of(), null, 80)
                .getFirst()
                .rawContent();
    }

    /** The first lines of the details of a segment that Lucene {@code version} wrote. */
    private static List<String> segmentHead(String version) {
        return segmentHead(version, 0, 0);
    }

    private static List<String> segmentHead(String version, int overlayFields, int overlayLayers) {
        Segment segment = segment("_0", 0, 400, 2048, List.of(), null, version, overlayFields, overlayLayers);
        GetCommitResult details = new GetCommitResult(commit(4, true), List.of(segment), List.of());
        return Commits.segmentLines(Words.english(), segment, details, List.of(), null, 80).stream()
                .map(Line::rawContent)
                .limit(5)
                .toList();
    }

    @Test
    void theSegmentDetailsLeaveOutWhatItsLuceneDidNotHave() {
        // Soft deletes came with 7.4, index sorting with 6.2, and blocks with 9.10.
        assertThat(segmentHead("4.10.4"))
                .containsExactly(
                        "Documents 0–399 · 3 deleted",
                        "Lucene 4.10.4 · codec Lucene104",
                        "Compound file yes · size 2.0 KiB",
                        "Generations: deletes 1 · field infos – · doc values –",
                        "Id ab52725f4ed21286179cc2af33ded2b1");
        assertThat(segmentHead("6.6.6"))
                .contains("Documents 0–399 · 3 deleted", "Sorted by document id (no index sort)")
                .doesNotContain("Compound file yes · blocks no · size 2.0 KiB");
        assertThat(segmentHead("7.7.3"))
                .contains("Documents 0–399 · 3 deleted · 0 soft-deleted", "Compound file yes · size 2.0 KiB");
        assertThat(segmentHead("9.9.2")).contains("Compound file yes · size 2.0 KiB");
        assertThat(segmentHead("10.5.2"))
                .contains(
                        "Documents 0–399 · 3 deleted · 0 soft-deleted",
                        "Compound file yes · blocks no · size 2.0 KiB",
                        "Sorted by document id (no index sort)");
    }

    @Test
    void theSegmentDetailsShowTheDocValuesOverlaysFromLucene10_6() {
        // Lucene 10.6 writes overlays only if its writer is set to (ADR 0132).
        assertThat(segmentHead("10.5.2")).contains("Generations: deletes 1 · field infos – · doc values –");
        assertThat(segmentHead("10.6.0"))
                .contains("Generations: deletes 1 · field infos – · doc values – · overlays –");
        assertThat(segmentHead("10.6.0", 2, 4))
                .contains("Generations: deletes 1 · field infos – · doc values – · overlays 2 fields, 4 layers");
        assertThat(segmentHead("10.6.0", 1, 1))
                .contains("Generations: deletes 1 · field infos – · doc values – · overlays 1 field, 1 layer");
    }

    @Test
    void withoutAReaderNoCommitIsMarkedOpened() {
        CommitsPlay play = new CommitsPlay(List.of("index"), false);
        play.listed(0, list(commit(4, false), commit(3, false)));
        assertThat(render(play, 120, 24)).contains("Commits (2; r reads again)").doesNotContain("● opened");
    }

    @Test
    void theMergeHintsFollowWhereTheCommitStands() {
        CommitsPlay play = new CommitsPlay(List.of("index"), true);
        play.listed(0, list(commit(4, true)));
        play.read(0, mergeHints(4));

        String commit = render(play, 160, 40);

        assertThat(commit)
                .contains("Merge hints")
                .contains("420 of 1,200 documents deleted (35%)")
                .contains("12 segments more than 20% deleted")
                .contains("12 segments for 1.1 MiB");
        play.press(key(KeyCode.ENTER));
        play.press(key(KeyCode.DOWN));
        assertThat(render(play, 160, 40)).doesNotContain("Merge hints").contains("90 of 100 documents deleted (90%)");
    }

    @Test
    void theCommitsHintsComeBeforeItsUserData() {
        List<Message> hints = List.of(Messages.of(
                "client-commits-merge-segments-deletes", Arg.number("count", 2), Arg.number("allowed", 20)));

        List<String> lines = Commits.commitLines(Words.english(), details(4, true), hints, null, true, 80).stream()
                .map(Line::rawContent)
                .toList();

        assertThat(lines)
                .containsSubsequence(
                        "The opened commit.",
                        "",
                        "Merge hints",
                        "2 segments more than 20% deleted, which TieredMergePolicy favours for merging",
                        "",
                        "User data");
        assertThat(Commits.commitLines(Words.english(), details(4, true), List.of(), null, true, 80))
                .extracting(Line::rawContent)
                .doesNotContain("Merge hints");
    }

    @Test
    void aSegmentsHintComesUnderItsDeletions() {
        GetCommitResult details = mergeHints(4);
        List<Message> hints = List.of(Messages.of(
                "client-commits-merge-segment-deletes",
                Arg.number("deleted", 90),
                Arg.number("docs", 100),
                Arg.number("percent", 90),
                Arg.number("soft", 0),
                Arg.number("allowed", 20)));

        List<Line> lines =
                Commits.segmentLines(Words.english(), details.segments().get(1), details, hints, null, 80);

        assertThat(lines.get(0).rawContent()).startsWith("Documents 100–199 · 90 deleted");
        assertThat(lines.get(1).rawContent()).startsWith("90 of 100 documents deleted (90%)");
    }

    @Test
    void withoutAReaderACommitIsNotSaidToBeOpenedOrNot() {
        assertThat(Commits.commitLines(Words.english(), details(4, true), List.of(), null, false, 80))
                .extracting(Line::rawContent)
                .noneMatch(line -> line.contains("opened commit"));
        assertThat(Commits.commitLines(Words.english(), details(3, false), List.of(), null, false, 80))
                .extracting(Line::rawContent)
                .noneMatch(line -> line.contains("opened commit"));
        assertThat(Commits.commitLines(Words.english(), details(3, false), List.of(), null, true, 80))
                .extracting(Line::rawContent)
                .contains("Not the opened commit: its documents are not shown on the other screens.");
    }

    @Test
    void theSegmentDetailsGroupTheFieldsByFormat() {
        GetCommitResult details = details(4, true);
        assertThat(Commits.segmentLines(Words.english(), details.segments().getFirst(), details, List.of(), null, 80))
                .extracting(Line::rawContent)
                .containsSubsequence(
                        "Field formats",
                        "postings     FST50",
                        "  id",
                        "postings     Lucene104",
                        "  body, category",
                        "doc values   Lucene90",
                        "  category",
                        "KNN vectors  Lucene99HnswVectorsFormat",
                        "  embedding",
                        "",
                        "Files (2, 2.0 KiB)");
    }

    /** Commit 4 with a long file name, as Lucene's HNSW format writes them. */
    private static GetCommitResult longNames() {
        return new GetCommitResult(
                commit(4, true),
                List.of(segment("_0", 0, 400), segment("_2", 400, 100)),
                List.of(
                        file("_0.cfe", "_0", 842L),
                        file("_2_Lucene99HnswVectorsFormat_0.vemf", "_2", 1234L),
                        file("_2.si", "_2", 400L),
                        file("segments_4", null, 300L)));
    }

    private static List<String> rows(List<Line> lines) {
        List<String> texts = lines.stream().map(Line::rawContent).toList();
        int heading = texts.size() - 1;
        while (!texts.get(heading).startsWith("Files (")) {
            heading--;
        }
        return texts.subList(heading + 1, texts.size());
    }

    @Test
    void theFilesKeepTheirSizeOnTheirRow() {
        GetCommitResult details = longNames();
        // Wide enough for every column.
        assertThat(rows(Commits.commitLines(Words.english(), details, List.of(), null, true, 80)))
                .containsExactly(
                        "_0.cfe" + " ".repeat(29) + "    842 B  _0",
                        "_2_Lucene99HnswVectorsFormat_0.vemf  1.2 KiB  _2",
                        "_2.si" + " ".repeat(30) + "    400 B  _2",
                        "segments_4" + " ".repeat(25) + "    300 B");
        // Too narrow for the segments, which the names start with anyway.
        assertThat(rows(Commits.commitLines(Words.english(), details, List.of(), null, true, 45)))
                .containsExactly(
                        "_0.cfe" + " ".repeat(29) + "    842 B",
                        "_2_Lucene99HnswVectorsFormat_0.vemf  1.2 KiB",
                        "_2.si" + " ".repeat(30) + "    400 B",
                        "segments_4" + " ".repeat(25) + "    300 B");
        // Too narrow for the long name, which wraps in its column.
        List<String> narrow = rows(Commits.commitLines(Words.english(), details, List.of(), null, true, 38));
        assertThat(narrow)
                .containsExactly(
                        "_0.cfe" + " ".repeat(23) + "    842 B",
                        "_2_Lucene99HnswVectorsFormat_  1.2 KiB",
                        "0.vemf",
                        "_2.si" + " ".repeat(24) + "    400 B",
                        "segments_4" + " ".repeat(19) + "    300 B");
        assertThat(narrow).allMatch(row -> row.length() <= 38);
        assertThat(rows(Commits.segmentLines(
                        Words.english(), details.segments().getLast(), details, List.of(), null, 38)))
                .containsExactly(
                        "_2_Lucene99HnswVectorsFormat_  1.2 KiB", "0.vemf", "_2.si" + " ".repeat(24) + "    400 B");

        // At 100 columns the details are 38 wide inside: no size breaks off its row.
        CommitsPlay play = new CommitsPlay(List.of("index"), true);
        play.listed(0, list(commit(4, true)));
        play.read(0, details);
        String screen = render(play, 100, 30);
        assertThat(screen).contains("_0.cfe" + " ".repeat(23) + "    842 B").doesNotContain("│B ");
    }

    @Test
    void theFieldsOfAFormatWrapUnderTheirIndent() {
        List<FieldFormats> fields = List.of("author", "body", "category", "published", "tags", "title", "url").stream()
                .map(name -> new FieldFormats(name, Optional.of("Lucene104"), Optional.empty(), Optional.empty()))
                .toList();
        Segment segment = segment("_0", 0, 1, 2048, fields, null);
        GetCommitResult details = new GetCommitResult(commit(4, true), List.of(segment), List.of());
        List<String> lines = Commits.segmentLines(Words.english(), segment, details, List.of(), null, 24).stream()
                .map(Line::rawContent)
                .toList();
        int header = lines.indexOf("postings  Lucene104");
        List<String> fieldLines = lines.subList(header + 1, lines.indexOf("Files (0, 0 B)") - 1);
        assertThat(fieldLines)
                .containsExactly("  author, body,", "  category, published,", "  tags, title, url")
                .allSatisfy(line -> assertThat(line).hasSizeLessThanOrEqualTo(24));
    }

    @Test
    void theKindOfAFormatIsBoldAndTheFormatCyan() {
        GetCommitResult details = details(4, true);
        List<Line> lines =
                Commits.segmentLines(Words.english(), details.segments().getFirst(), details, List.of(), null, 80);
        int header = lines.stream().map(Line::rawContent).toList().indexOf("KNN vectors  Lucene99HnswVectorsFormat");
        assertThat(lines.get(header).spans())
                .extracting(Span::content, Span::style)
                .containsExactly(
                        tuple("KNN vectors", Style.EMPTY.bold()),
                        tuple("  ", Style.EMPTY),
                        tuple("Lucene99HnswVectorsFormat", Style.EMPTY.cyan()));
        assertThat(lines.get(header + 1).spans()).extracting(Span::style).containsOnly(Style.EMPTY);
    }

    @Test
    void theSegmentDetailsSayWhenNoFieldHasAFormat() {
        Segment segment = segment(
                "_0",
                0,
                1,
                2048,
                List.of(new FieldFormats("stored", Optional.empty(), Optional.empty(), Optional.empty())),
                null);
        GetCommitResult details = new GetCommitResult(commit(4, true), List.of(segment), List.of());
        assertThat(Commits.segmentLines(Words.english(), segment, details, List.of(), null, 80))
                .extracting(Line::rawContent)
                .containsSubsequence("Field formats", "none", "", "Files (0, 0 B)");
    }

    @Test
    void theSegmentDetailsSayWhyTheFieldInfosCouldNotBeRead() {
        Segment segment = segment("_0", 0, 1, 2048, List.of(), "Corrupt index, missing file: _0.fnm");
        GetCommitResult details = new GetCommitResult(commit(4, true), List.of(segment), List.of());
        List<Line> lines = Commits.segmentLines(Words.english(), segment, details, List.of(), null, 80);
        Line error = lines.get(lines.indexOf(Line.styled("Field formats", Style.EMPTY.bold())) + 1);
        assertThat(error.rawContent()).isEqualTo("Could not be read: Corrupt index, missing file: _0.fnm");
        assertThat(error.spans()).extracting(Span::style).containsOnly(Style.EMPTY.red());
    }

    @Test
    void showsWhyACommitCouldNotBeRead() {
        CommitsPlay play = loaded();
        play.press(key(KeyCode.DOWN));
        play.readFailed(0, 3, "Corrupt commit");

        assertThat(render(play, 120, 20)).contains("Cannot read the commit: Corrupt commit");
    }

    @Test
    void showsTheCommitsThatCouldNotBeRead() {
        CommitsPlay play = new CommitsPlay(List.of("index"), true);
        GetCommitsResult result = new GetCommitsResult(
                List.of(), List.of(new UnreadableCommit("segments_2", "Corrupt index, missing file: _0.si")));
        play.listed(0, result);
        assertThat(play.calls()).containsExactly("getCommits");

        String screen = render(play, 120, 24);
        assertThat(screen)
                .contains("Commits (0, 1 unreadable; ● opened, r reads again)")
                .contains("segments_2")
                .contains("unreadable: Corrupt index, missing file: _0.si")
                // The selection is on it, and the details say why, whole and with its line breaks.
                .contains("segments_2 could not be read.")
                .contains("Could not be read:");
        play.press(key(KeyCode.DOWN));
        assertThat(play.calls()).containsExactly("getCommits");
    }

    @Test
    void theDetailsShowAnUnreadableCommitWhole() {
        CommitsPlay play = new CommitsPlay(List.of("index"), true);
        String message = "Corrupt index, missing file: /data/products/broken/_0.si "
                + "(resource=MMapIndexInput(path=\"/data/products/broken/_0.si\"))\n"
                + "Suppressed: checksum failed";
        List<UnreadableCommit> unreadable = List.of(new UnreadableCommit("segments_5", message));
        play.listed(0, new GetCommitsResult(List.of(commit(4, true), commit(3, false)), unreadable));
        play.read(0, details(4, true));
        // Past the two commits to the unreadable one, which needs nothing fetched.
        play.press(key(KeyCode.DOWN));
        assertThat(play.readsCommit(0, 3)).isTrue();
        play.press(key(KeyCode.DOWN));
        play.press(key(KeyCode.DOWN));
        assertThat(play.calls()).containsExactly("getCommits", "getCommit", "getCommit");

        String screen = render(play, 100, 24);
        assertThat(screen)
                .contains("┌ segments_5 ")
                // Wrapped in the details, not cut at their width, and the line break kept.
                // The long word breaks at the width, as ratatui broke it.
                .contains("││roducts/broken/_0.si\"))")
                .contains("││Suppressed: checksum failed");

        // Reading the commits again keeps the selection on it.
        play.press(key('r'));
        play.listed(0, new GetCommitsResult(List.of(commit(6, false), commit(4, true)), unreadable));
        assertThat(render(play, 100, 24)).contains("┌ segments_5 ");
        // Back up to the commits.
        play.press(key(KeyCode.UP));
        assertThat(play.readsCommit(0, 4)).isTrue();
    }

    @Test
    void showsTheCommitsOfTheSelectedIndex() {
        CommitsPlay play = new CommitsPlay(List.of("a", "b"), true);
        play.listed(0, list(commit(4, true)));
        play.press(BACK_TAB);
        play.press(key(KeyCode.DOWN));
        assertThat(play.lists(1)).isTrue();
        play.listed(1, list(commit(7, false), commit(6, true)));
        assertThat(play.readsCommit(1, 6)).isTrue();
        play.read(1, details(6, true));
        String screen = render(play, 120, 30);
        assertThat(screen).contains("Indexes (2)").contains("Segments of segments_6");

        // Back to the first, whose commit is still being fetched (in Rust: was not fetched yet, so
        // it was asked for here).
        play.press(key(KeyCode.UP));
        assertThat(render(play, 120, 30)).contains("Reading the commit…");
        play.read(0, details(4, true));
        // Tab goes round the four panels, back to the indexes; b has all it needs.
        for (int i = 0; i < 4; i++) {
            play.press(key(KeyCode.TAB));
        }
        int calls = play.calls().size();
        play.press(key(KeyCode.DOWN));
        assertThat(play.calls()).hasSize(calls);
        assertThat(render(play, 120, 30)).contains("Segments of segments_6");
    }

    @Test
    void theDetailsScrollNoFurtherThanTheirLastLine() {
        CommitsPlay play = loaded();
        Commits commits = play.screen;
        // From the commits back to the details, which keep showing the commit; its 19 lines, with the
        // disk usage, need 2 scrolled away in a panel 17 lines high.
        play.press(BACK_TAB);
        play.press(key('G'));
        String screen = render(commits, 140, 24);
        assertThat(screen)
                .doesNotContain("2 segments · 500 docs")
                .contains("The opened commit.")
                .contains("segments_4    300 B");
        // The next key moves at once.
        play.press(key(KeyCode.UP));
        assertThat(render(commits, 140, 24))
                .contains("2 segments · 500 docs")
                .doesNotContain("Generation 4 · version 12");
        play.press(key('g'));
        assertThat(render(commits, 140, 24)).contains("Generation 4 · version 12");
    }

    /** The commit 4 with one segment of {@code size} bytes, read. */
    private static Commits withSegmentOfSize(long size) {
        CommitsPlay play = new CommitsPlay(List.of("index"), true);
        play.listed(0, list(commit(4, true)));
        play.read(0, new GetCommitResult(commit(4, true), List.of(segment("_0", 0, 400, size)), List.of()));
        return play.screen;
    }

    @Test
    void leavesOutTheColumnsOnTheRightInsteadOfCuttingTheSize() {
        // 508.2 KiB, as in the demo index.
        Commits commits = withSegmentOfSize(520_397);

        assertThat(render(commits, 140, 30))
                .contains("508.2 KiB")
                .contains("Lucene")
                .contains("Codec")
                .contains("CFS");
        assertThat(render(commits, 100, 30))
                .contains("Size")
                .contains("508.2 KiB")
                .contains("Codec")
                .doesNotContain("CFS");
        // Too narrow for the size: it is left out whole.
        assertThat(render(commits, 60, 30))
                .contains("Deleted")
                .doesNotContain("Size")
                .doesNotContain("508")
                .doesNotContain("KiB");
    }

    @Test
    void showsAGenerationOfFourDigitsWhole() {
        CommitsPlay play = new CommitsPlay(List.of("index"), true);
        play.listed(0, list(commit(1234, true)));

        assertThat(render(play, 120, 24)).contains("●  1234  segments_1234");
    }

    @Test
    void theDiskUsageComesBeforeTheFilesWithItsGroupsAndNotes() {
        CommitsPlay play = new CommitsPlay(List.of("index"), true);
        play.listed(0, list(commit(4, true)));
        play.read(0, diskUsage(4));

        List<String> lines = Commits.commitLines(
                        Words.english(),
                        diskUsage(4),
                        List.of(),
                        play.view().diskUsage().orElseThrow(),
                        true,
                        80)
                .stream()
                .map(Line::rawContent)
                .toList();

        assertThat(lines)
                .containsSubsequence(
                        "User data",
                        "",
                        "Disk usage",
                        "stored fields   1,023.4 KiB  32%  ██████",
                        "compound files    879.3 KiB  27%  █████",
                        "KNN vectors       585.9 KiB  18%  ████",
                        "postings          488.3 KiB  15%  ███",
                        "doc values        117.2 KiB   4%  █",
                        "points             68.4 KiB   2%  █",
                        "term vectors       39.1 KiB   1%  █",
                        "norms               8.8 KiB  <1%  █",
                        "deletions              60 B  <1%  █",
                        "other               2.0 KiB  <1%  █",
                        "1 of 2 segments in compound files, whose parts can't be told apart",
                        "1 file without a size, left out",
                        "",
                        "Files (16, size unknown)");
        assertThat(Commits.commitLines(Words.english(), diskUsage(4), List.of(), null, true, 80))
                .extracting(Line::rawContent)
                .doesNotContain("Disk usage");
    }

    @Test
    void aNarrowDiskUsageDropsTheBarThenCutsTheNames() {
        CommitsPlay play = new CommitsPlay(List.of("index"), true);
        play.listed(0, list(commit(4, true)));
        play.read(0, diskUsage(4));
        DiskUsage usage = play.view().diskUsage().orElseThrow();

        List<String> narrow = Commits.commitLines(Words.english(), diskUsage(4), List.of(), usage, true, 32).stream()
                .map(Line::rawContent)
                .toList();
        List<String> narrower = Commits.commitLines(Words.english(), diskUsage(4), List.of(), usage, true, 24).stream()
                .map(Line::rawContent)
                .toList();

        assertThat(narrow).contains("compound files    879.3 KiB  27%").noneMatch(line -> line.contains("█"));
        assertThat(narrower).contains("compo…    879.3 KiB  27%");
        assertThat(narrower.stream().filter(line -> line.contains("KiB"))).allMatch(line -> CharWidth.of(line) <= 24);
    }

    @Test
    void aSegmentsDiskUsageIsItsOwn() {
        CommitsPlay play = new CommitsPlay(List.of("index"), true);
        play.listed(0, list(commit(4, true)));
        play.read(0, diskUsage(4));
        play.press(key(KeyCode.ENTER));
        CommitsView compound = play.view();
        play.press(key(KeyCode.DOWN));
        CommitsView plain = play.view();

        List<String> ofCompound = Commits.segmentLines(
                        Words.english(),
                        diskUsage(4).segments().get(0),
                        diskUsage(4),
                        List.of(),
                        compound.segmentDiskUsage().orElseThrow(),
                        80)
                .stream()
                .map(Line::rawContent)
                .toList();
        List<String> ofPlain = Commits.segmentLines(
                        Words.english(),
                        diskUsage(4).segments().get(1),
                        diskUsage(4),
                        List.of(),
                        plain.segmentDiskUsage().orElseThrow(),
                        80)
                .stream()
                .map(Line::rawContent)
                .toList();

        assertThat(ofCompound)
                .containsSubsequence(
                        "Disk usage",
                        "compound files  879.3 KiB  100%  ████████████████████",
                        "other               500 B   <1%  █",
                        "in a compound file, whose parts can't be told apart",
                        "",
                        "Files (3, 879.8 KiB)");
        assertThat(ofPlain)
                .contains("1 file without a size, left out")
                .noneMatch(line -> line.startsWith("compound files"));
    }

    @Test
    void aBarHasACellForAnyBytes() {
        assertThat(Commits.barCells(1, 1_000_000, 20)).isEqualTo(1);
        assertThat(Commits.barCells(500, 1000, 20)).isEqualTo(10);
        assertThat(Commits.barCells(0, 1000, 20)).isZero();
        assertThat(Commits.barCells(1000, 1000, 20)).isEqualTo(20);
    }

    @Test
    void theDiskUsageShowsAtTheEndOfTheDetails() {
        CommitsPlay play = new CommitsPlay(List.of("index"), true);
        play.listed(0, list(commit(4, true)));
        play.read(0, diskUsage(4));
        play.press(BACK_TAB);
        play.press(key('G'));
        scrollUp(play, DISK_USAGE_FILES);

        assertThat(render(play, 80, 24)).contains("Disk usage").contains("1 file without a size");
        play.press(key(KeyCode.TAB));
        play.press(key(KeyCode.ENTER));
        play.press(key(KeyCode.DOWN));
        play.press(key(KeyCode.TAB));
        play.press(key('G'));
        scrollUp(play, DISK_USAGE_SEGMENT_FILES);
        assertThat(render(play, 80, 24))
                .contains(" _1 ")
                .contains("Disk usage")
                .contains("1 file without a size")
                .doesNotContain("compound files");
    }
}
