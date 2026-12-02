package io.github.mfuerstenau.leia.client.log;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import org.junit.jupiter.api.Test;

/**
 * The log window's model (ADR 0087, ADR 0136): the level shown, the records at or above it with
 * their lines, and the text a copy puts on the clipboard; the scroll and the colours are the
 * frontend's.
 */
class LogModelTest {

    private static final Instant NOON = Instant.parse("2026-10-18T12:00:00.123Z");

    private static void log(LogBuffer buffer, Level level, String message, Throwable thrown) {
        LogRecord record = new LogRecord(level, message);
        record.setLoggerName("io.github.mfuerstenau.leia.server.LeiaBackend");
        record.setInstant(NOON);
        record.setThrown(thrown);
        buffer.publish(record);
    }

    private static void log(LogBuffer buffer, Level level, String message) {
        log(buffer, level, message, null);
    }

    @Test
    void showsTheRecordsAtOrAboveTheLevel() {
        LogBuffer buffer = LogBuffer.detached();
        log(buffer, Level.FINE, "call getTerms");
        log(buffer, Level.WARNING, "no runtime");
        LogModel model = new LogModel(buffer, Level.INFO, ZoneOffset.UTC);

        assertThat(model.entries()).extracting(LogBuffer.Entry::message).containsExactly("no runtime");
        assertThat(model.lines())
                .containsExactly(new LogModel.Line("12:00:00.123 WARNING [LeiaBackend] no runtime", Level.WARNING));
    }

    @Test
    void setsTheLevelToTheStepThatShowsIt() {
        LogBuffer buffer = LogBuffer.detached();
        log(buffer, Level.INFO, "opened");
        log(buffer, Level.WARNING, "no runtime");
        LogModel model = new LogModel(buffer, Level.INFO, ZoneOffset.UTC);

        model.setFilter(Level.CONFIG);
        assertThat(model.filter()).isEqualTo(Level.CONFIG);
        assertThat(model.entries()).hasSize(2);
        model.setFilter(Level.WARNING);
        assertThat(model.entries()).extracting(LogBuffer.Entry::message).containsExactly("no runtime");
        model.setFilter(Level.OFF);
        assertThat(model.filter()).isEqualTo(Level.SEVERE);
        assertThat(model.entries()).isEmpty();
        assertThat(model.widest()).isZero();
        model.setFilter(Level.ALL);
        assertThat(model.filter()).isEqualTo(Level.FINEST);
        assertThat(model.widest()).isEqualTo("12:00:00.123 WARNING [LeiaBackend] no runtime".length());
    }

    @Test
    void aLevelBetweenTheStepsShowsAsTheNextLessVerbose() {
        assertThat(LogModel.nearest(Level.ALL)).isEqualTo(Level.FINEST);
        assertThat(LogModel.nearest(Level.OFF)).isEqualTo(Level.SEVERE);
        assertThat(LogModel.nearest(Level.parse("850"))).isEqualTo(Level.INFO);
    }

    @Test
    void aTraceContinuesTheRecordIndented() {
        LogBuffer buffer = LogBuffer.detached();
        log(buffer, Level.SEVERE, "failed\nbadly", new IllegalStateException("boom"));
        LogModel model = new LogModel(buffer, Level.INFO, ZoneOffset.UTC);

        assertThat(model.lines().get(0).text()).endsWith("[LeiaBackend] failed");
        assertThat(model.lines().get(1).text()).isEqualTo("    badly");
        assertThat(model.lines().get(2).text()).startsWith("    java.lang.IllegalStateException: boom");
        assertThat(model.lines()).extracting(LogModel.Line::level).containsOnly(Level.SEVERE);
    }

    @Test
    void copiesAsTheLogFileHasThemWithTheLoggersFullNames() {
        LogBuffer buffer = LogBuffer.detached();
        log(buffer, Level.INFO, "opened");
        LogModel model = new LogModel(buffer, Level.INFO, ZoneOffset.UTC);

        assertThat(model.copyText(model.entries()))
                .isEqualTo("12:00:00.123 INFO    [io.github.mfuerstenau.leia.server.LeiaBackend] opened\n");
    }
}
