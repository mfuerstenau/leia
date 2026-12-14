package io.github.mfuerstenau.leia.tui.app;

import static io.github.mfuerstenau.leia.tui.TestScreens.key;

import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.i18n.BrokenFile;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LangChoice;
import io.github.mfuerstenau.leia.i18n.LocaleLoader;
import io.github.mfuerstenau.leia.i18n.Locales;
import io.github.mfuerstenau.leia.i18n.Origin;
import io.github.mfuerstenau.leia.i18n.Reason;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChangeKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertError;
import io.github.mfuerstenau.leia.protocol.convert.ConvertErrorKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPart;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarning;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarningKind;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.StoredField;
import io.github.mfuerstenau.leia.protocol.document.StoredFields;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueCount;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueNumberCount;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesComparison;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesStats;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesComparisonResult;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesStatsResult;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.GetSchemaDifferencesResult;
import io.github.mfuerstenau.leia.protocol.index.IndexCommitStats;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.IndexSchemaDifferences;
import io.github.mfuerstenau.leia.protocol.index.ReaderSegment;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.terms.FieldTerms;
import io.github.mfuerstenau.leia.protocol.terms.TopTerm;
import io.github.mfuerstenau.leia.protocol.version.JavaRuntime;
import io.github.mfuerstenau.leia.protocol.version.VersionResult;
import io.github.mfuerstenau.leia.tui.FitScenes;
import io.github.mfuerstenau.leia.tui.TestScreens;
import io.github.mfuerstenau.leia.tui.widgets.Keys;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Every place of the TUI fits a terminal of 80 by 24 in every bundled language (ADR 0155): no word is
 * cut off by a border, a padded label or the screen's edge ({@link Fit}), and the footer's legend wraps
 * into the third of the screen that {@code App} gives it, with no entry wider than the screen.
 * German is the language that tests this, since its words are the longer ones.
 */
class GermanFitTest {

    private static final VersionResult VERSION =
            new VersionResult("leia-server", "1", "abc", "t", new JavaRuntime("25", "v", "/h"));

    private static final Locales LOCALES = LocaleLoader.bundled();

    /** The words of the scene's data, such as the fields' names. */
    private static final String[] DATA = {
        "id", "body", "title", "rank", "idx", "data", "and", "or", "not", "red", "blue", "green", "doc"
    };

    private FitScenes scenes;
    private ClientPlay play;
    private App app;

    private void use(String code) {
        Lang lang = new Lang(code);
        scenes = new FitScenes(lang, DATA);
        LangChoice choice = new LangChoice(lang, LangChoice.Source.FLAG, null);
        app = new App(VERSION, null).withLanguage(choice, LOCALES.tr(lang), LOCALES.languages());
        play = new ClientPlay(app);
    }

    /** Checks the whole terminal as it is: the tabs, the screen and the footer. */
    private void fits(String scene) {
        scenes.screen(scene, TestScreens.render(app::render, FitScenes.WIDTH, FitScenes.HEIGHT));
        scenes.footer(scene, app.footerKeys());
    }

    private void press(char c) {
        play.key(key(c));
    }

    private void press(KeyCode code) {
        play.key(key(code));
    }

    /** Each key of the shown screen's legend that a character names, pressed on its own, then Esc. */
    private void everyKey(String scene) {
        List<Character> characters = new ArrayList<>();
        for (Keys.Section section : app.footerKeys().sections()) {
            for (Keys.Key key : section.keys()) {
                if (key.key().length() == 1 && !characters.contains(key.key().charAt(0))) {
                    characters.add(key.key().charAt(0));
                }
            }
        }
        // Keys that leave the screen or the program, or change what every scene shows.
        characters.removeAll(List.of('q', 'T', 'N', 'D', 'X', 'o', 'L', 'W', 'E', 'g', '?'));
        for (char c : characters) {
            press(c);
            fits(scene + ", key " + c);
            press(KeyCode.ESCAPE);
            press(KeyCode.ESCAPE);
        }
    }

    private static IndexField field(String name, int number) {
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
                Optional.of(new TermStats(1, 1, 1)));
    }

    /** body differs across the segments in every way a field can, and the index in its own (ADR 0160). */
    private static final GetSchemaDifferencesResult SCHEMA =
            new GetSchemaDifferencesResult(List.of(new IndexSchemaDifferences(
                    "/data/idx",
                    List.of(
                            new ConvertChange(
                                    "body",
                                    ConvertChangeKind.POSTINGS,
                                    "_0",
                                    "_2",
                                    List.of(
                                            ConvertPart.FREQS,
                                            ConvertPart.POSITIONS,
                                            ConvertPart.OFFSETS,
                                            ConvertPart.PAYLOADS),
                                    IndexOptions.DOCS),
                            new ConvertChange(
                                    "body",
                                    ConvertChangeKind.POSTINGS,
                                    "_1",
                                    "_2",
                                    List.of(ConvertPart.FREQS),
                                    IndexOptions.DOCS),
                            new ConvertChange(
                                    "body", ConvertChangeKind.NORMS, "_0", "_1", List.of(), IndexOptions.NONE)),
                    List.of(new ConvertWarning(
                            ConvertWarningKind.UNSORTED_SEGMENT, Optional.of("_2"), OptionalInt.empty())),
                    List.of(
                            new ConvertError(
                                    ConvertErrorKind.DOC_VALUES_DIFFER,
                                    Optional.of("body"),
                                    List.of(),
                                    Optional.of("_0"),
                                    Optional.of("_1"),
                                    Optional.of("NUMERIC"),
                                    Optional.of("SORTED_NUMERIC"),
                                    OptionalInt.empty(),
                                    OptionalInt.empty()),
                            new ConvertError(
                                    ConvertErrorKind.TWO_SOFT_DELETES_FIELDS,
                                    Optional.empty(),
                                    List.of("id", "body"),
                                    Optional.empty(),
                                    Optional.empty(),
                                    Optional.empty(),
                                    Optional.empty(),
                                    OptionalInt.empty(),
                                    OptionalInt.empty())))));

    private static GetIndexStatsResult stats() {
        String path = "/data/idx";
        IndexCommitStats commit = new IndexCommitStats(
                path,
                0,
                "segments_1",
                1,
                1,
                1,
                10,
                10,
                10,
                "10.5.2",
                Optional.empty(),
                Map.of(),
                List.of(new ReaderSegment("_0", 0, 10, 10)));
        return new GetIndexStatsResult(
                path, "MMapDirectory", 1, 10, 10, List.of(commit), List.of(field("id", 0), field("body", 1)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void theStartScreenAndItsWindowsFit(String code) {
        use(code);

        fits("start");
        press('?');
        fits("keys");
        press(KeyCode.TAB);
        fits("about");
        press(KeyCode.ESCAPE);
        press('g');
        fits("go menu");
        press(KeyCode.ESCAPE);
        press('o');
        fits("open prompt");
        press(KeyCode.ESCAPE);
        press('D');
        fits("runtimes window");
        press(KeyCode.ESCAPE);
        press('X');
        fits("jars popup");
        press(KeyCode.ESCAPE);
        press('L');
        fits("log window");
        press(KeyCode.ESCAPE);
        scenes.assertFit();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void theNoticesOfTheLanguagesFit(String code) {
        Lang lang = new Lang(code);
        scenes = new FitScenes(lang, DATA);
        List<BrokenFile> leftOut = List.of(
                new BrokenFile("/home/u/.config/leia/locales/fr/tui.ftl", "fr", Origin.USER, 1204, Reason.NO_DEFAULT),
                new BrokenFile("/etc/xdg/leia/locales/German", "German", Origin.SYSTEM, 0, Reason.BAD_CODE));
        app = new App(VERSION, null)
                .withLanguage(
                        new LangChoice(lang, LangChoice.Source.FLAG, null),
                        LOCALES.tr(lang),
                        LOCALES.languages(),
                        leftOut);
        fits("start with language files left out");
        app = new App(VERSION, null)
                .withLanguage(
                        new LangChoice(lang, LangChoice.Source.SAVED, "pt"),
                        LOCALES.tr(lang),
                        LOCALES.languages(),
                        leftOut);
        fits("start with an unknown language");
        scenes.assertFit();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void theScreensOfAnOpenIndexFit(String code) {
        use(code);
        play.terms("body", "red", "blue", "green");
        play.open(stats());

        fits("overview");
        play.schemaDifferences(SCHEMA);
        fits("overview with schema differences");
        press(KeyCode.DOWN);
        press(KeyCode.ENTER);
        play.scanStarted();
        play.scanDone(
                new FieldTerms("body", 3, List.of(new TopTerm("red", true, 3, 3), new TopTerm("blue", true, 2, 2))));
        fits("overview with a scan");
        press('f');
        play.storedFieldsStarted();
        fits("overview scanning stored fields");
        play.storedFieldsDone(new StoredFields(List.of(new StoredField("id", 2, 3)), 1, 0, 4));
        fits("overview with stored fields");
        everyKey("overview");

        for (char screen : new char[] {'2', '3', '4', '5', '6', '7'}) {
            press(screen);
            fits("screen " + screen);
            press('?');
            fits("keys of screen " + screen);
            press(KeyCode.ESCAPE);
            everyKey("screen " + screen);
            press('1');
        }
        press('3');
        press(KeyCode.DOWN);
        press(KeyCode.ENTER);
        fits("terms of a field");
        press(KeyCode.TAB);
        fits("terms, other focus");
        scenes.assertFit();
    }

    private static IndexField docValuesField(String name, int number, IndexOptions options, DocValuesType type) {
        return new IndexField(
                name,
                number,
                options,
                false,
                false,
                false,
                type,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                options == IndexOptions.NONE ? Optional.empty() : Optional.of(new TermStats(1, 1, 1)));
    }

    /** The terms screen's doc values rows (ADR 0167): a sorted field's and a numeric one's, counted and compared. */
    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void theDocValuesRowsFit(String code) {
        use(code);
        GetIndexStatsResult stats = stats();
        play.terms("title", "red", "blue")
                .docValues("title", "Red", "Blue")
                .open(new GetIndexStatsResult(
                        stats.path(),
                        stats.directoryImpl(),
                        stats.segmentCount(),
                        stats.numDocs(),
                        stats.maxDoc(),
                        stats.indexes(),
                        List.of(
                                docValuesField("title", 0, IndexOptions.DOCS, DocValuesType.SORTED_SET),
                                docValuesField("rank", 1, IndexOptions.NONE, DocValuesType.SORTED_NUMERIC))));
        press('3');
        press(KeyCode.DOWN);
        fits("doc values of a sorted field");
        everyKey("doc values of a sorted field");
        press('s');
        fits("doc values counting");
        play.jobStarted(Methods.START_DOC_VALUES_STATS);
        play.answered(
                Methods.GET_DOC_VALUES_STATS,
                new GetDocValuesStatsResult(
                        12_345_678,
                        Optional.of(new DocValuesStats(
                                "title",
                                DocValuesType.SORTED_SET,
                                12_345_678,
                                1_234_567,
                                23_456_789,
                                2,
                                false,
                                List.of(
                                        new DocValueCount(new BytesValue("Red", false), 9_999_999),
                                        new DocValueCount(new BytesValue("Blue", false), 2_345_679)),
                                List.of(),
                                OptionalLong.empty(),
                                OptionalLong.empty(),
                                OptionalInt.empty(),
                                OptionalInt.empty()))));
        press('=');
        fits("doc values counted, comparing");
        play.jobStarted(Methods.START_DOC_VALUES_COMPARISON);
        play.answered(
                Methods.GET_DOC_VALUES_COMPARISON,
                new GetDocValuesComparisonResult(
                        4,
                        Optional.of(new DocValuesComparison(
                                "title",
                                0,
                                2,
                                2,
                                List.of(new BytesValue("blue", false), new BytesValue("red", false)),
                                List.of(new BytesValue("Blue", false), new BytesValue("Red", false)),
                                2,
                                0,
                                2,
                                1))));
        fits("doc values counted and compared");
        press(KeyCode.TAB);
        fits("doc values, other focus");
        press(KeyCode.LEFT);
        press(KeyCode.LEFT);
        press(KeyCode.DOWN);
        fits("doc values of a numeric field");
        everyKey("doc values of a numeric field");
        press('s');
        play.jobStarted(Methods.START_DOC_VALUES_STATS);
        play.answered(
                Methods.GET_DOC_VALUES_STATS,
                new GetDocValuesStatsResult(
                        10,
                        Optional.of(new DocValuesStats(
                                "rank",
                                DocValuesType.SORTED_NUMERIC,
                                10,
                                3,
                                14,
                                1_048_576,
                                true,
                                List.of(),
                                List.of(new DocValueNumberCount(Long.MIN_VALUE, 1_234_567)),
                                OptionalLong.of(Long.MIN_VALUE),
                                OptionalLong.of(Long.MAX_VALUE),
                                OptionalInt.empty(),
                                OptionalInt.empty()))));
        fits("doc values of a numeric field counted");
        press('t');
        fits("doc values of a numeric field as doubles");
        scenes.assertFit();
    }
}
