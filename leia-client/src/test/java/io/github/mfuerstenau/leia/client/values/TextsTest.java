package io.github.mfuerstenau.leia.client.values;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextsTest {

    @Test
    void cutsTextAtCharactersNotCodeUnits() {
        assertThat(Texts.firstChars("abc", 3)).isEqualTo("abc");
        assertThat(Texts.firstChars("abcd", 3)).isEqualTo("abc…");
        assertThat(Texts.firstChars("🦀🦀🦀", 2)).isEqualTo("🦀🦀…");
    }

    @Test
    void showsBytesAsEscapedTextOrHex() {
        assertThat(Texts.bytesText("a\nb", false)).isEqualTo("a\\nb");
        assertThat(Texts.bytesText("00ff", true)).isEqualTo("0x00ff");
    }
}
