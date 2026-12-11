package io.github.mfuerstenau.leia.tui.search;

import static io.github.mfuerstenau.leia.tui.TestScreens.key;

import dev.tamboui.tui.event.KeyCode;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.tui.FitScenes;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The search screen, its modes and its forms fit 80 by 24 in every bundled language (ADR 0155). */
class SearchFitTest {

    private static IndexField field(String name, IndexOptions options, DocValuesType docValues) {
        return new IndexField(
                name,
                0,
                options,
                false,
                false,
                false,
                docValues,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                options == IndexOptions.NONE ? Optional.empty() : Optional.of(new TermStats(1, 1, 1)));
    }

    private static List<IndexField> fields() {
        return List.of(
                field("title", IndexOptions.DOCS_AND_FREQS_AND_POSITIONS, DocValuesType.NONE),
                field("body", IndexOptions.DOCS_AND_FREQS_AND_POSITIONS, DocValuesType.NONE),
                field("rank", IndexOptions.NONE, DocValuesType.NUMERIC),
                field("id", IndexOptions.DOCS, DocValuesType.SORTED));
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void everyModeAndFormFits(String code) {
        FitScenes scenes =
                new FitScenes(new Lang(code), "title", "body", "rank", "id", "and", "or", "not", "begin", "end");
        SearchPlay search = new SearchPlay(scenes.words(), fields(), 500);

        for (int mode = 0; mode < 8; mode++) {
            scenes.body("mode " + mode, frame -> search.render(frame, frame.area()));
            scenes.footer("mode " + mode, search.keys());
            for (char form : new char[] {'p', 's', 'l'}) {
                search.handleKey(key(form));
                scenes.popup("mode " + mode + " form " + form, frame -> search.render(frame, frame.area()));
                search.handleKey(key(KeyCode.ESCAPE));
            }
            search.handleKey(key('/'));
            scenes.popup("mode " + mode + " query line", frame -> search.render(frame, frame.area()));
            search.handleKey(key(KeyCode.ESCAPE));
            search.handleKey(key('m'));
        }
        scenes.assertFit();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void whyADocumentDoesntMatchFits(String code) {
        FitScenes scenes = new FitScenes(new Lang(code), "title", "red", "lampx", "Red", "no", "matching", "term");
        SearchPlay search = SearchTest.searched(new SearchPlay(scenes.words(), fields(), 500), 2, 2);
        SearchTest.whyNot(search);
        scenes.body("why not", frame -> search.render(frame, frame.area()));
        scenes.footer("why not", search.keys());
        scenes.assertFit();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de"})
    void aPinnedExplanationAndItsComparisonFit(String code) {
        FitScenes scenes = new FitScenes(new Lang(code), "title", "body", "red", "sum", "of", "weight", "score");
        SearchPlay search = SearchTest.searched(new SearchPlay(scenes.words(), fields(), 500), 2, 2);
        SearchTest.explained(search, SearchTest.redIn(0, "1.5"));
        search.handleKey(key('P'));
        scenes.body("pinned", frame -> search.render(frame, frame.area()));
        scenes.footer("pinned", search.keys());
        search.handleKey(key(KeyCode.DOWN));
        SearchTest.explained(search, SearchTest.redIn(1, "0.5"));
        scenes.body("compared", frame -> search.render(frame, frame.area()));
        scenes.footer("compared", search.keys());
        scenes.assertFit();
    }
}
