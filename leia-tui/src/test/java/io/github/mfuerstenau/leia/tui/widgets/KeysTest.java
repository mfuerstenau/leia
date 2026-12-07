package io.github.mfuerstenau.leia.tui.widgets;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.tui.text.Words;
import java.util.List;
import org.junit.jupiter.api.Test;

class KeysTest {

    @Test
    void theGroupsComeInTheirOrderWhateverTheOrderOfTheKeys() {
        Keys keys = Keys.builder(Words.english())
                .key(Keys.Group.DO, "E", "tui-key-export")
                .key(Keys.Group.MOVE, "←→", "tui-key-doc")
                .key(Keys.Group.SORT, "s/S", "tui-key-sort")
                .build();

        assertThat(keys.sections().stream().map(Keys.Section::group))
                .containsExactly(Keys.Group.MOVE, Keys.Group.SORT, Keys.Group.DO);
    }

    @Test
    void plusKeepsTheOrderAndJoinsAGroupThatMeets() {
        Keys stop = Keys.builder(Words.english())
                .key(Keys.Group.DO, "Esc", "tui-key-cancel")
                .build();
        Keys screen = Keys.builder(Words.english())
                .key(Keys.Group.MOVE, "←→", "tui-key-doc")
                .key(Keys.Group.DO, "E", "tui-key-export")
                .build();
        Keys tail = Keys.builder(Words.english())
                .key(Keys.Group.DO, "x", "tui-key-count")
                .key(Keys.Group.APP, "?", "tui-key-keys")
                .build();

        Keys all = stop.plus(screen).plus(tail);

        assertThat(all.text()).isEqualTo(" Esc cancel  │  ←→ doc  │  E export   x count  │  ? keys");
        assertThat(all.merged().text()).isEqualTo(" ←→ doc  │  Esc cancel   E export   x count  │  ? keys");
    }

    @Test
    void theFooterLeavesOutTheOtherKeysAndTheGroupsLeftEmpty() {
        Keys keys = Keys.builder(Words.english())
                .key(Keys.Group.MOVE, "←→", "tui-key-doc")
                .more(Keys.Group.SHOW, "n", "tui-key-number-format")
                .keyIf(false, Keys.Group.DO, "E", "tui-key-export")
                .moreIf(true, Keys.Group.DO, "I", "tui-key-indexed-terms")
                .build();

        assertThat(keys.text()).isEqualTo(" ←→ doc");
        assertThat(keys.footer()).hasSize(1);
        assertThat(keys.shows("←→")).isTrue();
        assertThat(keys.shows("n")).isFalse();
        assertThat(keys.sections().stream()
                        .flatMap(section -> section.keys().stream())
                        .map(Keys.Key::text))
                .isEqualTo(List.of("←→ doc", "n number format", "I indexed terms"));
    }
}
