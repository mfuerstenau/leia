package io.github.mfuerstenau.leia.client.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import io.github.mfuerstenau.leia.client.i18n.InvalidInput;
import io.github.mfuerstenau.leia.protocol.app.i18n.MessageArg;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

/**
 * What is wrong with a value typed into the analyzer's form comes as {@link InvalidInput}, its words a
 * message that the frontend renders in its language, and its English the message for MCP and the log
 * (ADR 0155 §6).
 */
class AnalyzerSettingsInputTest {

    @Test
    void aWordListWithoutItsPath() {
        InvalidInput error = invalid(() -> AnalyzerSettings.parseWordSet(" @ "));

        assertThat(error.words().key()).isEqualTo("client-analyzer-input-word-file");
        assertThat(error.getMessage()).isEqualTo("Write the word list file's path after @.");
    }

    @Test
    void aDictionaryWithoutItsPathAndAnOverrideWithoutItsStem() {
        assertThat(invalid(() -> AnalyzerSettings.parseStemDictionary("@"))
                        .words()
                        .key())
                .isEqualTo("client-analyzer-input-stem-file");

        InvalidInput error = invalid(() -> AnalyzerSettings.parseStemDictionary("running=run, walking"));

        assertThat(error.words().key()).isEqualTo("client-analyzer-input-stem-pair");
        assertThat(error.getMessage()).isEqualTo("Write each override as word=stem.");
    }

    @Test
    void aNumberOutsideItsBoundsNamesThem() {
        InvalidInput error = invalid(() -> AnalyzerSettings.parseNumber("0", 1, 10_000));

        assertThat(error.words().key()).isEqualTo("client-analyzer-input-whole-number");
        assertThat(error.words().args().stream().map(MessageArg::value).toList())
                .isEqualTo(List.of("1", "10000"));
        assertThat(error.getMessage()).isEqualTo("Write a whole number from 1 to 10,000.");
        assertThat(invalid(() -> AnalyzerSettings.parseNumber("x", 1, 3))
                        .words()
                        .key())
                .isEqualTo("client-analyzer-input-whole-number");
    }

    @Test
    void aShingleSizeThatIsNoRangeKeepsItsCause() {
        InvalidInput error = invalid(() -> AnalyzerSettings.parseShingleSize("1-3"));

        assertThat(error.words().key()).isEqualTo("client-analyzer-input-shingle-size");
        assertThat(error.getCause()).isInstanceOf(InvalidInput.class);
        assertThat(invalid(() -> AnalyzerSettings.parseShingleSize("3-2"))
                        .words()
                        .key())
                .isEqualTo("client-analyzer-input-shingle-size");
    }

    private static InvalidInput invalid(ThrowingCallable parse) {
        InvalidInput error = catchThrowableOfType(InvalidInput.class, parse);
        assertThat(error).as("an InvalidInput").isNotNull();
        return error;
    }
}
