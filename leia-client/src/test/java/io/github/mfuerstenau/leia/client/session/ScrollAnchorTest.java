package io.github.mfuerstenau.leia.client.session;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Where a frontend scrolled a list to, apart from its selection (ADR 0153). */
class ScrollAnchorTest {

    @Test
    void aListNotScrolledIsAroundItsSelection() {
        assertThat(new ScrollAnchor().centre(1, 5)).isEqualTo(5);
    }

    @Test
    void aScrolledListIsAroundTheRowShownWhileTheSelectionStays() {
        ScrollAnchor anchor = new ScrollAnchor();
        anchor.scrolled(1, 5, 240);

        assertThat(anchor.centre(1, 5)).isEqualTo(240);
    }

    @Test
    void anotherSelectionOrAnotherListDropsTheScroll() {
        ScrollAnchor anchor = new ScrollAnchor();
        anchor.scrolled(1, 5, 240);

        assertThat(anchor.centre(1, 6)).isEqualTo(6);
        assertThat(anchor.centre(2, 5)).isEqualTo(5);
    }

    @Test
    void aSelectionThatMovesAwayAndBackDoesntBringTheScrollBack() {
        ScrollAnchor anchor = new ScrollAnchor();
        anchor.scrolled(1, 0, 99);

        assertThat(anchor.centre(1, 1)).isEqualTo(1);
        assertThat(anchor.centre(1, 0)).isEqualTo(0);
    }
}
