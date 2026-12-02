package io.github.mfuerstenau.leia.client.values;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ControlCharsTest {

    @Test
    void escapesControlCharactersAsRustDoes() {
        assertThat(ControlChars.escape("a\tb\nc\rd\u0001\u007f")).isEqualTo("a\\tb\\nc\\rd\\u{1}\\u{7f}");
    }

    @Test
    void leavesOtherTextAsItIs() {
        assertThat(ControlChars.escape("grüße 🦀")).isEqualTo("grüße 🦀");
    }
}
