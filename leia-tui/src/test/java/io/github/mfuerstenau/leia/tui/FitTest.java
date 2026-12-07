package io.github.mfuerstenau.leia.tui;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.i18n.Lang;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** {@link Fit}, the detector that the fit tests of every language use. */
class FitTest {

    private static final Set<String> VOCABULARY = Set.of("segmente", "dokumente", "felder", "gespeichert");

    @Test
    void aWordThatABorderCutIsFound() {
        String screen = "│Segmen│\n│Felder │";

        assertThat(Fit.cuts(screen, VOCABULARY, Set.of()))
                .extracting(Fit.Cut::token)
                .containsExactly("Segmen");
    }

    @Test
    void aWholeWordIsNoCut() {
        assertThat(Fit.cuts("Segmente  Dokumente\nFelder", VOCABULARY, Set.of()))
                .isEmpty();
    }

    @Test
    void aWordShortenedOnPurposeIsNoCut() {
        assertThat(Fit.cuts("Dokume… Felder", VOCABULARY, Set.of())).isEmpty();
    }

    @Test
    void aWordThatIsNoWordOfTheLanguageIsNoCut() {
        assertThat(Fit.cuts("Zufall 42 xyz", VOCABULARY, Set.of())).isEmpty();
    }

    @Test
    void aUrlAndAnOptionsNameAreNoProse() {
        assertThat(Fit.cuts("https://example.com/segmen  --segmen", VOCABULARY, Set.of()))
                .isEmpty();
        assertThat(Fit.cuts("segmen https://example.com", VOCABULARY, Set.of()))
                .extracting(Fit.Cut::token)
                .containsExactly("segmen");
    }

    @Test
    void theRowIsReported() {
        Fit.Cut cut = Fit.cuts("ok\n  gespeich", VOCABULARY, Set.of()).getFirst();

        assertThat(cut.row()).isEqualTo(2);
        assertThat(cut.line()).isEqualTo("  gespeich");
    }

    @Test
    void theWordsOfTheScenesDataAreWordsToo() {
        assertThat(Fit.cuts("Titel auth", Lang.EN, "author"))
                .extracting(Fit.Cut::token)
                .containsExactly("auth");
        assertThat(Fit.cuts("author", Lang.EN, "author")).isEmpty();
    }

    @Test
    void theVocabularyHoldsTheWordsOfTheValuesAndNotOfTheKeys() {
        Set<String> german = Fit.vocabulary(new Lang("de"));

        assertThat(german).contains("beenden", "sprache");
        assertThat(german).doesNotContain("tui");
        assertThat(Fit.vocabulary(Lang.EN)).contains("quit", "language");
    }
}
