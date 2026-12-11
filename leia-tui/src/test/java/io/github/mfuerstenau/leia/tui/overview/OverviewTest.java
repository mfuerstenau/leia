package io.github.mfuerstenau.leia.tui.overview;

import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.buffer.Buffer;
import dev.tamboui.text.Line;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.tui.event.KeyModifiers;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.overview.FieldTerm;
import io.github.mfuerstenau.leia.client.overview.OverviewModel;
import io.github.mfuerstenau.leia.client.overview.OverviewViews;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChangeKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPart;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarning;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarningKind;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.GetStoredFieldsScanResult;
import io.github.mfuerstenau.leia.protocol.document.StoredField;
import io.github.mfuerstenau.leia.protocol.document.StoredFields;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.GetSchemaDifferencesResult;
import io.github.mfuerstenau.leia.protocol.index.IndexCommitStats;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.IndexSchemaDifferences;
import io.github.mfuerstenau.leia.protocol.index.ReaderSegment;
import io.github.mfuerstenau.leia.protocol.index.SkippedIndex;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.terms.FieldTerms;
import io.github.mfuerstenau.leia.protocol.terms.GetFieldTermScanResult;
import io.github.mfuerstenau.leia.protocol.terms.TopTerm;
import io.github.mfuerstenau.leia.tui.TestScreens;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * The tests of {@code overview.rs}, ported: the overview draws the view of its session (ADR 0140),
 * which a model stands in for here, and turns keys into the session's operations.
 */
class OverviewTest {

    /**
     * An overview over a model in place of its session: each input of a key is applied to the model,
     * and every read shows the model's view first, as a session's answer would.
     */
    private static final class Shown {
        private final OverviewModel model;
        private final Overview overview;
        private long version = 1;

        Shown(OverviewModel model) {
            this(model, null);
        }

        private Shown(OverviewModel model, @org.jspecify.annotations.Nullable Overview reopenedFrom) {
            this.model = model;
            this.overview = reopenedFrom == null
                    ? new Overview(Words.english(), OverviewViews.of(model, 1, version))
                    : reopenedFrom.reopened(OverviewViews.of(model, 1, version));
        }

        OverviewModel model() {
            return model;
        }

        private Overview shown() {
            overview.show(OverviewViews.of(model, 1, ++version));
            return overview;
        }

        /** Whether the key was used. */
        boolean handleKey(KeyEvent key) {
            Optional<Overview.Input> input = shown().handleKey(key);
            input.ifPresent(this::apply);
            return input.isPresent();
        }

        private void apply(Overview.Input input) {
            switch (input) {
                case Overview.Input.SelectField select -> model.selectRow(select.row());
                case Overview.Input.SelectTerm select -> model.selectTopTerm(select.row());
                case Overview.Input.Sort sort -> model.sort(sort.sort(), sort.descending());
                case Overview.Input.Consumed _ -> {
                    // The focus moved.
                }
            }
        }

        Optional<IndexField> selectedField() {
            return shown().selectedField();
        }

        Optional<FieldTerm> selectedTopTerm() {
            return shown().selectedTopTerm();
        }

        List<String> fieldsToScan() {
            return shown().fieldsToScan();
        }

        List<IndexField> fields() {
            return shown().fields();
        }

        boolean scanningStoredFields() {
            return shown().scanningStoredFields();
        }

        Shown reopened(GetIndexStatsResult stats) {
            return new Shown(model.reopened(stats), shown());
        }

        void render(dev.tamboui.terminal.Frame frame, dev.tamboui.layout.Rect area) {
            shown().render(frame, area);
        }
    }

    private static IndexField field(String name, int number) {
        return new IndexField(
                name,
                number,
                IndexOptions.NONE,
                false,
                false,
                false,
                DocValuesType.NONE,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    private static IndexField indexed(String name, int number) {
        return new IndexField(
                name,
                number,
                IndexOptions.DOCS,
                false,
                false,
                false,
                DocValuesType.NONE,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.of(new TermStats(3, 3, 3)));
    }

    private static TopTerm top(String term, boolean binary, int docFreq) {
        return new TopTerm(term, binary, docFreq, docFreq + 1L);
    }

    private static FieldTerms terms(String field, long uniqueTerms, List<TopTerm> topTerms) {
        return new FieldTerms(field, uniqueTerms, topTerms);
    }

    private static GetIndexStatsResult stats(List<IndexField> fields) {
        return new GetIndexStatsResult(
                "/data/products",
                "MMapDirectory",
                1,
                2,
                3,
                List.of(new IndexCommitStats(
                        "/data/products",
                        0,
                        "segments_2",
                        2,
                        7,
                        1,
                        2,
                        3,
                        9,
                        "9.12.3",
                        Optional.of("9.12.3"),
                        Map.of("writer", "test"),
                        List.of(new ReaderSegment("_0", 0, 3, 2)))),
                fields);
    }

    @Test
    void aLineOfTheIndexPanelThatIsWiderThanThePanelEndsInAnEllipsis() {
        GetIndexStatsResult stats = stats(List.of(field("id", 0)));
        IndexCommitStats index = stats.indexes().getFirst();
        IndexCommitStats withUserData = new IndexCommitStats(
                index.path(),
                index.docBase(),
                index.segmentsFile(),
                index.generation(),
                index.version(),
                index.segmentCount(),
                index.numDocs(),
                index.maxDoc(),
                index.createdVersionMajor(),
                index.commitLuceneVersion(),
                index.minSegmentLuceneVersion(),
                Map.of("source", "demo product catalogue", "writer", "a writer with a rather long name"),
                index.segments());
        GetIndexStatsResult wide = new GetIndexStatsResult(
                stats.path(), stats.directoryImpl(), 1, 2, 3, List.of(withUserData), stats.fields());

        List<String> lines = Overview.summaryLines(Words.english(), wide, List.of(), Optional.empty(), 60).stream()
                .map(Line::rawContent)
                .toList();

        assertThat(lines).allSatisfy(line -> assertThat(line.length()).isLessThanOrEqualTo(60));
        assertThat(lines).anyMatch(line -> line.startsWith("User data") && line.endsWith("…"));
        assertThat(lines).noneMatch(line -> line.startsWith("Documents") && line.endsWith("…"));
    }

    private static Shown overview(List<IndexField> fields, int topN) {
        return new Shown(new OverviewModel(
                stats(fields), List.of(), topN, new java.util.concurrent.atomic.AtomicLong(1)::getAndIncrement));
    }

    private static String render(Shown overview, int width, int height) {
        return TestScreens.render(frame -> overview.render(frame, frame.area()), width, height);
    }

    /** The row of the fields table that holds {@code name}. */
    private static String row(String screen, String name) {
        // The name cell is padded; a panel title is followed by its border.
        return screen.lines()
                .filter(line -> line.contains(" " + name + "  "))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no row " + name + " in\n" + screen));
    }

    /** The field names in table order. */
    private static List<String> names(Shown overview) {
        List<String> names = new java.util.ArrayList<>();
        overview.handleKey(key(KeyCode.HOME));
        for (int i = 0; i < overview.fields().size(); i++) {
            names.add(overview.selectedField().orElseThrow().name());
            overview.handleKey(key(KeyCode.DOWN));
        }
        return names;
    }

    private static void done(Shown overview, String field, long uniqueTerms) {
        scanned(overview, terms(field, uniqueTerms, List.of()));
    }

    /** Scans a field to its outcome through the model, as the backend would answer. */
    private static void scanned(Shown overview, FieldTerms terms) {
        OverviewModel model = overview.model();
        long id = start(model.requestScans(List.of(terms.field())));
        model.scanStarted(id, id);
        model.scanProgress(id, new GetFieldTermScanResult(terms.uniqueTerms(), Optional.of(terms)));
    }

    /** The id of the scan that {@code request} starts. */
    private static long start(Optional<OverviewModel.Request> request) {
        return ((OverviewModel.Request.StartScan) request.orElseThrow()).id();
    }

    /** Starts the stored fields scan through the model, and reports {@code docsScanned} so far. */
    private static long storedFieldsRunning(Shown overview, long docsScanned) {
        OverviewModel model = overview.model();
        long id = ((OverviewModel.Request.StartStoredFields)
                        model.requestStoredFields().orElseThrow())
                .id();
        model.storedFieldsStarted(id, id);
        model.storedFieldsProgress(id, new GetStoredFieldsScanResult(docsScanned, Optional.empty()));
        return id;
    }

    private static Optional<String> selected(Shown overview) {
        return overview.selectedField().map(IndexField::name);
    }

    @Test
    void theSummaryHasNoLogo() {
        Shown overview = overview(List.of(field("id", 0)), 50);

        String screen = render(overview, 140, 40);
        List<String> lines = screen.lines().toList();
        assertThat(lines.get(0)).contains(" Index ");
        assertThat(lines.get(1)).contains("Path");
        // The panel ends after the summary: border, its seven rows, border.
        int bottom = IntStream.range(1, lines.size())
                .filter(i -> lines.get(i).startsWith("└"))
                .findFirst()
                .orElseThrow();
        assertThat(bottom).isEqualTo(8);
    }

    @Test
    void showsSummaryAndFields() {
        IndexField body = new IndexField(
                "body",
                1,
                IndexOptions.DOCS_AND_FREQS_AND_POSITIONS,
                true,
                false,
                true,
                DocValuesType.NONE,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.of(new TermStats(3, 6, 9)));
        IndexField price = new IndexField(
                "price",
                2,
                IndexOptions.NONE,
                false,
                false,
                false,
                DocValuesType.SORTED_NUMERIC,
                1,
                4,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
        Shown overview = overview(List.of(field("id", 0), body, price), 50);

        String screen = render(overview, 120, 20);

        assertThat(screen)
                .contains(
                        "Path       /data/products",
                        "Commit     segments_2 (generation 2, version 7)",
                        "Segments   1 (fully merged)",
                        "Documents  2 live, 1 deleted, 3 max",
                        "Lucene     created by 9, commit written by 9.12.3, oldest segment by 9.12.3",
                        "User data  writer=test",
                        "Fields (3)");
        assertThat(row(screen, "body")).contains("positions", "NV-", "3", "6", "9");
        assertThat(row(screen, "price")).contains("sorted numeric", "1×4B");
    }

    @Test
    void movesTheSelectionWithinTheFields() {
        Shown overview =
                overview(IntStream.range(0, 30).mapToObj(i -> field("f" + i, i)).toList(), 50);
        assertThat(selected(overview)).hasValue("f0");

        assertThat(overview.handleKey(key(KeyCode.DOWN))).isTrue();
        assertThat(selected(overview)).hasValue("f1");
        overview.handleKey(key(KeyCode.UP));
        overview.handleKey(key(KeyCode.UP));
        assertThat(selected(overview)).hasValue("f0");
        overview.handleKey(key(KeyCode.PAGE_DOWN));
        assertThat(selected(overview)).hasValue("f10");
        overview.handleKey(key('G'));
        assertThat(selected(overview)).hasValue("f29");
        overview.handleKey(key(KeyCode.DOWN));
        assertThat(selected(overview)).hasValue("f29");
        overview.handleKey(key('g'));
        assertThat(selected(overview)).hasValue("f0");
        assertThat(overview.handleKey(key('x'))).isFalse();

        // The selected row is scrolled into view.
        overview.handleKey(key(KeyCode.END));
        assertThat(render(overview, 120, 30)).contains(" f29  ");
    }

    @Test
    void dropsWholeColumnsFromTheRightWhenNarrow() {
        // "#" 1, "Name" 20 (counts as 16), then 9 and 5, with 2 cells between columns.
        int[] widths = {1, 20, 9, 5};
        assertThat(Overview.shownColumns(widths, 40)).isEqualTo(4);
        assertThat(Overview.shownColumns(widths, 1 + 2 + 16 + 2 + 9 + 2 + 5)).isEqualTo(4);
        assertThat(Overview.shownColumns(widths, 1 + 2 + 16 + 2 + 9 + 2 + 4)).isEqualTo(3);
        assertThat(Overview.shownColumns(widths, 1 + 2 + 16 + 2 + 8)).isEqualTo(2);
        // The number and the name stay, however narrow.
        assertThat(Overview.shownColumns(widths, 5)).isEqualTo(2);
    }

    @Test
    void hidesColumnsThatDoNotFit() {
        String screen = render(overview(List.of(field("id", 0)), 50), 60, 15);

        assertThat(screen).contains("Postings").doesNotContain("Σ term freq");
    }

    @Test
    void handlesAnIndexWithoutFields() {
        Shown overview = overview(List.of(), 50);

        assertThat(render(overview, 80, 15)).contains("Fields (0)");
        assertThat(overview.selectedField()).isEmpty();
        overview.handleKey(key(KeyCode.DOWN));
        assertThat(overview.selectedField()).isEmpty();
    }

    @Test
    void showsTermCountAndTopTermsNextToTheFields() {
        Shown overview = overview(List.of(indexed("body", 0), field("price", 1)), 50);
        scanned(
                overview,
                terms("body", 1234, List.of(top("red", false, 7), top("ff0041", true, 2), top("a\nb", false, 1))));

        String screen = render(overview, 140, 30);

        assertThat(row(screen, "body")).contains("1234");
        assertThat(screen)
                .contains(
                        "Fields (2, 1,234 terms)",
                        "body: 1,234 terms, top 3",
                        "#  Docs  Freq  Term",
                        "1     7     8  red",
                        "2     2     3  0xff0041",
                        "3     1     2  a\\nb");
    }

    @Test
    void putsTheTermsBelowTheFieldsWhenNarrow() {
        List<String> lines = render(overview(List.of(indexed("body", 0)), 50), 100, 30)
                .lines()
                .toList();

        int fields = IntStream.range(0, lines.size())
                .filter(i -> lines.get(i).contains("Fields (1)"))
                .findFirst()
                .orElseThrow();
        int terms = IntStream.range(0, lines.size())
                .filter(i -> lines.get(i).contains("Terms: body"))
                .findFirst()
                .orElseThrow();
        assertThat(fields).isLessThan(terms);
    }

    @Test
    void theTermsColumnShowsTheScan() {
        Shown overview = overview(
                List.of(
                        indexed("none", 0),
                        indexed("queued", 1),
                        indexed("running", 2),
                        indexed("failed", 3),
                        field("price", 4)),
                50);
        OverviewModel model = overview.model();
        long failed = start(model.requestScans(List.of("failed", "running", "queued")));
        long running = start(model.scanFailed(failed, Messages.verbatim("boom")));
        model.scanStarted(running, running);
        model.scanProgress(running, new GetFieldTermScanResult(1024, Optional.empty()));

        String screen = render(overview, 140, 30);

        assertThat(row(screen, "none")).contains("?");
        assertThat(row(screen, "queued")).contains("queued");
        assertThat(row(screen, "running")).contains("1024…");
        assertThat(row(screen, "failed")).contains("failed");
        assertThat(row(screen, "price")).contains("-");
        // Not every field has been counted.
        assertThat(screen).contains("Fields (5)");
    }

    @Test
    void theTermsPanelSaysWhatToDo() {
        Shown overview = overview(List.of(indexed("body", 0), field("price", 1)), 50);
        assertThat(render(overview, 140, 30)).contains("Enter counts the terms and finds the top 50.");

        OverviewModel model = overview.model();
        long scan = start(model.requestScans(List.of("body")));
        model.scanStarted(scan, scan);
        model.scanProgress(scan, new GetFieldTermScanResult(2048, Optional.empty()));
        assertThat(render(overview, 140, 30)).contains("Scanning… 2,048 terms so far.");

        model.scanFailed(scan, Messages.verbatim("Cannot read"));
        assertThat(render(overview, 140, 30)).contains("The scan failed: Cannot read");

        overview.handleKey(key(KeyCode.DOWN));
        assertThat(render(overview, 140, 30)).contains("No postings: the field is not indexed.");
    }

    @Test
    void tabMovesTheFocusToTheTopTerms() {
        Shown overview = overview(List.of(indexed("body", 0), indexed("id", 1)), 50);
        scanned(overview, terms("body", 3, List.of(top("a", false, 3), top("b", false, 2), top("c", false, 1))));
        assertThat(overview.selectedTopTerm()).isEmpty();

        assertThat(overview.handleKey(key(KeyCode.TAB))).isTrue();
        overview.handleKey(key(KeyCode.DOWN));
        overview.handleKey(key(KeyCode.DOWN));
        overview.handleKey(key(KeyCode.DOWN));

        assertThat(overview.selectedTopTerm()).hasValue(new FieldTerm("body", new BytesValue("c", false)));
        assertThat(selected(overview)).hasValue("body");

        overview.handleKey(key(KeyCode.TAB));
        overview.handleKey(key(KeyCode.DOWN));
        assertThat(selected(overview)).hasValue("id");
        assertThat(overview.selectedTopTerm()).isEmpty();
        overview.handleKey(key(KeyCode.UP));
        overview.handleKey(key(KeyCode.TAB));
        assertThat(overview.selectedTopTerm()).hasValue(new FieldTerm("body", new BytesValue("c", false)));

        // Two panels: Shift+Tab switches back as Tab does (ADR 0120).
        assertThat(overview.handleKey(KeyEvent.ofKey(KeyCode.TAB, KeyModifiers.SHIFT)))
                .isTrue();
        assertThat(overview.selectedTopTerm()).isEmpty();
    }

    @Test
    void listsTheFieldsToScan() {
        Shown overview = overview(
                List.of(indexed("a", 0), field("b", 1), indexed("c", 2), indexed("d", 3), indexed("e", 4)), 50);
        done(overview, "c", 0);
        // d failed, then e started.
        OverviewModel model = overview.model();
        model.scanFailed(start(model.requestScans(List.of("d", "e"))), Messages.verbatim("boom"));

        assertThat(overview.fieldsToScan()).containsExactly("a", "d");
    }

    @Test
    void sortsByNumberNameAndTermCount() {
        Shown overview = overview(
                List.of(indexed("c", 0), indexed("a", 1), field("d", 2), indexed("b", 3), indexed("e", 4)), 50);
        done(overview, "c", 5);
        done(overview, "a", 9);
        done(overview, "e", 5);
        assertThat(names(overview)).containsExactly("c", "a", "d", "b", "e");
        assertThat(render(overview, 140, 30)).contains("# ▲");
        // Only the marker has the theme's sort marker colour, not the column's title (ADR 0130).
        Buffer screen = TestScreens.buffer(frame -> overview.render(frame, frame.area()), 140, 30);
        assertThat(TestScreens.stylesOf(screen, "▲"))
                .singleElement()
                .satisfies(style -> assertThat(style.fg())
                        .isEqualTo(Palette.current().sortMarker().fg()));
        assertThat(TestScreens.stylesOf(screen, "#"))
                .allSatisfy(style -> assertThat(style.fg())
                        .isNotEqualTo(Palette.current().sortMarker().fg()));

        overview.handleKey(key('S'));
        assertThat(names(overview)).containsExactly("e", "b", "d", "a", "c");

        overview.handleKey(key('s'));
        assertThat(names(overview)).containsExactly("a", "b", "c", "d", "e");
        assertThat(render(overview, 140, 30)).contains("Name ▲");

        // The largest count first; equal counts by number; fields without a count last.
        overview.handleKey(key('s'));
        assertThat(names(overview)).containsExactly("a", "c", "e", "d", "b");
        assertThat(render(overview, 140, 30)).contains("Terms ▼");
        overview.handleKey(key('S'));
        assertThat(names(overview)).containsExactly("c", "e", "a", "d", "b");

        // A new count moves its field.
        done(overview, "b", 1);
        assertThat(names(overview)).containsExactly("b", "c", "e", "a", "d");

        // By the stored count, which none has before the scan: by number.
        overview.handleKey(key('s'));
        assertThat(names(overview)).containsExactly("c", "a", "d", "b", "e");
        assertThat(render(overview, 220, 30)).contains("Stored ▼");

        overview.handleKey(key('s'));
        assertThat(names(overview)).containsExactly("c", "a", "d", "b", "e");
        assertThat(render(overview, 140, 30)).contains("# ▲");
    }

    @Test
    void theStoredColumnShowsTheScanOfTheStoredFields() {
        Shown overview = overview(List.of(field("id", 0), field("body", 1), field("tag", 2)), 50);
        assertThat(render(overview, 220, 30)).contains("Stored", " Fields (3) ");

        long scan = storedFieldsRunning(overview, 2);
        assertThat(overview.scanningStoredFields()).isTrue();
        assertThat(render(overview, 220, 30)).contains("Fields (3, stored fields 2/3 docs…)");

        overview.model()
                .storedFieldsProgress(
                        scan,
                        new GetStoredFieldsScanResult(
                                3,
                                Optional.of(new StoredFields(
                                        List.of(new StoredField("body", 2, 3), new StoredField("id", 1, 3)),
                                        1,
                                        0,
                                        5))));
        String screen = render(overview, 220, 30);
        assertThat(screen).contains("Fields (3, 2 stored)");
        assertThat(row(screen, "body")).containsPattern(" 2┃");
        assertThat(row(screen, "tag")).containsPattern(" -┃");

        // The most live documents first, a field that stores nothing last.
        overview.handleKey(key('s'));
        overview.handleKey(key('s'));
        overview.handleKey(key('s'));
        assertThat(names(overview)).containsExactly("body", "id", "tag");

        overview.model().storedFieldsFailed(storedFieldsRunning(overview, 0), Messages.verbatim("Cannot read"));
        assertThat(render(overview, 220, 30)).contains("stored fields failed");
    }

    @Test
    void theSelectionStaysOnItsFieldWhenTheRowsMove() {
        Shown overview = overview(List.of(indexed("b", 0), indexed("a", 1)), 50);
        overview.handleKey(key(KeyCode.DOWN));
        assertThat(selected(overview)).hasValue("a");

        overview.handleKey(key('s'));

        assertThat(selected(overview)).hasValue("a");
        // Now in the first row.
        overview.handleKey(key(KeyCode.UP));
        assertThat(selected(overview)).hasValue("a");
    }

    @Test
    void reopeningKeepsTheSortAndTheSelectedFieldButNotTheScans() {
        Shown overview = overview(List.of(indexed("b", 0), indexed("a", 1), indexed("c", 2)), 50);
        done(overview, "a", 3);
        // Sorted by name, the selection stays on b, in the second row.
        overview.handleKey(key('s'));
        assertThat(selected(overview)).hasValue("b");

        Shown reopened =
                overview.reopened(stats(List.of(indexed("c", 0), indexed("b", 1), indexed("a", 2), indexed("d", 3))));

        assertThat(selected(reopened)).hasValue("b");
        assertThat(reopened.model().scan("a")).isEmpty();
        assertThat(names(reopened)).containsExactly("a", "b", "c", "d");

        // A field that is gone leaves the selection on the first row.
        reopened.handleKey(key(KeyCode.DOWN));
        Shown again = reopened.reopened(stats(List.of(indexed("x", 0), indexed("a", 1))));
        assertThat(selected(again)).hasValue("a");
    }

    @Test
    void showsTheShareOfAllTermsOnceEveryFieldIsCounted() {
        Shown overview = overview(List.of(indexed("body", 0), indexed("id", 1), field("price", 2)), 50);
        done(overview, "body", 3);
        assertThat(row(render(overview, 140, 30), "body")).contains("  3  ?  ");

        done(overview, "id", 1);
        String screen = render(overview, 140, 30);
        assertThat(row(screen, "body")).contains("  3  75.00  ");
        assertThat(row(screen, "id")).contains("  1  25.00  ");
        assertThat(row(screen, "price")).contains("  -      -  ");
    }

    @Test
    void stepsTheNumberOfTopTerms() {
        assertThat(OverviewModel.stepTopTerms(50, true)).isEqualTo(100);
        assertThat(OverviewModel.stepTopTerms(50, false)).isEqualTo(20);
        assertThat(OverviewModel.stepTopTerms(10, false)).isEqualTo(10);
        assertThat(OverviewModel.stepTopTerms(1000, true)).isEqualTo(1000);
    }

    @Test
    void showsAtMostTheTopNAndRescansForMore() {
        List<TopTerm> fifteen = IntStream.range(0, 15)
                .mapToObj(i -> top("t" + i, false, 100 - i))
                .toList();
        Shown overview = overview(List.of(indexed("body", 0), indexed("id", 1)), 20);
        scanned(overview, terms("body", 30, fifteen));
        // Every term of the field is in.
        scanned(overview, terms("id", 15, fifteen));
        assertThat(overview.fieldsToScan()).isEmpty();

        overview.model().stepTopN(false);
        String screen = render(overview, 140, 30);
        assertThat(screen).contains("body: 30 terms, top 10 ").doesNotContain("t10");
        assertThat(overview.fieldsToScan()).isEmpty();

        overview.model().stepTopN(true);
        overview.model().stepTopN(true);
        assertThat(render(overview, 140, 30)).contains("body: 30 terms, top 15 (⏎ top 50)");
        assertThat(overview.fieldsToScan()).containsExactly("body");
    }

    @Test
    void wrapsWhyAnIndexWasSkipped() {
        String longMessage = "Corrupt index, missing file: /data/products/broken/_0.si "
                + "(resource=MMapIndexInput(path=\"/data/products/broken/_0.si\")) "
                + "and the rest of a message that is far too long to be shown whole";
        Shown overview = new Shown(new OverviewModel(
                stats(List.of(field("id", 0))),
                List.of(
                        new SkippedIndex("/data/products/broken", longMessage),
                        new SkippedIndex("/data/products/old", "Unsupported\nformat")),
                50,
                () -> 1));

        List<String> lines = render(overview, 72, 30).lines().toList();
        int at = indexOf(lines, "broken  skipped: Corrupt index, missing file:");
        // Under the start of the message, cut after three lines.
        assertThat(lines.get(at + 1)).startsWith("│                   /data/products/broken/_0.si");
        assertThat(lines.get(at + 2).stripTrailing()).endsWith("…│");
        // Line breaks are escaped.
        assertThat(lines.get(at + 3)).contains("old     skipped: Unsupported\\nformat");

        // Too narrow to wrap under the message: under the name instead.
        lines = render(overview, 44, 30).lines().toList();
        at = indexOf(lines, "broken  skipped: Corrupt");
        assertThat(lines.get(at + 1)).startsWith("│    ").doesNotStartWith("│     ");
    }

    private static int indexOf(List<String> lines, String text) {
        return IntStream.range(0, lines.size())
                .filter(i -> lines.get(i).contains(text))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no line with " + text + " in\n" + String.join("\n", lines)));
    }

    /** The overview's model with the schema checked: {@code body} differs, and a segment is unsorted (ADR 0160). */
    private static Shown schemaDiffers() {
        Shown overview = overview(List.of(indexed("id", 0), indexed("body", 1)), 10);
        long check = overview.model().requestSchema();
        overview.model()
                .schemaChecked(
                        check,
                        new GetSchemaDifferencesResult(List.of(new IndexSchemaDifferences(
                                "/data/products",
                                List.of(
                                        new ConvertChange(
                                                "body",
                                                ConvertChangeKind.POSTINGS,
                                                "_0",
                                                "_1",
                                                List.of(ConvertPart.FREQS),
                                                IndexOptions.DOCS),
                                        new ConvertChange(
                                                "body",
                                                ConvertChangeKind.NORMS,
                                                "_1",
                                                "_2",
                                                List.of(),
                                                IndexOptions.NONE)),
                                List.of(new ConvertWarning(
                                        ConvertWarningKind.UNSORTED_SEGMENT, Optional.of("_2"), OptionalInt.empty())),
                                List.of()))));
        return overview;
    }

    @Test
    void theIndexPanelSaysHowManyFieldsDifferAcrossSegmentsAndTheIndexsOwnFindings() {
        String screen = render(schemaDiffers(), 80, 30);

        assertThat(screen).contains("Schema     1 field differs across segments");
        assertThat(screen).contains("not sorted by the index sort: _2");
    }

    @Test
    void aFieldThatDiffersIsMarkedAndItsFindingsStandBeforeItsTerms() {
        Shown overview = schemaDiffers();
        assertThat(lineWith(render(overview, 80, 30), " id")).doesNotContain("≠");

        overview.model().selectRow(1);
        String screen = render(overview, 80, 30);

        assertThat(lineWith(screen, "body ≠")).isNotNull();
        int finding = lines(screen).indexOf(lineWith(screen, "freqs in _0, only docs in _1"));
        int norms = lines(screen).indexOf(lineWith(screen, "norms in _1, omitted in _2"));
        int counts = lines(screen).indexOf(lineWith(screen, "counts the terms"));
        assertThat(finding).isLessThan(norms);
        assertThat(norms).isLessThan(counts);
    }

    @Test
    void anIndexWhoseSegmentsAgreeCostsNoLine() {
        Shown overview = overview(List.of(indexed("id", 0), indexed("body", 1)), 10);
        long check = overview.model().requestSchema();
        overview.model()
                .schemaChecked(
                        check,
                        new GetSchemaDifferencesResult(List.of(
                                new IndexSchemaDifferences("/data/products", List.of(), List.of(), List.of()))));

        String screen = render(overview, 80, 30);

        assertThat(screen).doesNotContain("Schema").doesNotContain("≠");
    }

    @Test
    void aFailedCheckSaysSoInTheIndexPanel() {
        Shown overview = overview(List.of(indexed("id", 0)), 10);
        long check = overview.model().requestSchema();
        overview.model().schemaFailed(check, Messages.verbatim("boom"));

        assertThat(render(overview, 80, 30)).contains("Schema     check failed: boom");
    }

    private static List<String> lines(String screen) {
        return List.of(screen.split("\n"));
    }

    private static String lineWith(String screen, String text) {
        return lines(screen).stream()
                .filter(line -> line.contains(text))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no line with " + text + " in\n" + screen));
    }
}
