package io.github.mfuerstenau.leia.tui.log;

import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.style.Style;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import io.github.mfuerstenau.leia.client.log.LogBuffer;
import io.github.mfuerstenau.leia.client.log.LogModel;
import io.github.mfuerstenau.leia.client.log.LogSession;
import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.app.log.LogLevel;
import io.github.mfuerstenau.leia.protocol.app.log.LogView;
import io.github.mfuerstenau.leia.tui.TestScreens;
import io.github.mfuerstenau.leia.tui.text.Words;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import org.junit.jupiter.api.Test;

/** The log window (ADR 0087), drawing the views of a real {@link LogSession} (ADR 0151) and turning its keys into operations. */
class LogWindowTest {

    private static final Instant NOON = Instant.parse("2026-10-18T12:00:00.123Z");

    private final ManualScheduler scheduler = new ManualScheduler();

    private static void log(LogBuffer buffer, Level level, String message) {
        LogRecord record = new LogRecord(level, message);
        record.setLoggerName("io.github.mfuerstenau.leia.server.LeiaBackend");
        record.setInstant(NOON);
        buffer.publish(record);
    }

    /** A window and its session, which perform the window's operations as the app's {@code Session} does. */
    private final class Play {
        final LogSession session;
        final LogWindow window = new LogWindow(Words.english());

        Play(LogBuffer buffer, Level level) {
            session = new LogSession(
                    1,
                    scheduler,
                    NotificationSink.NONE,
                    new LogModel(buffer, level, ZoneOffset.UTC),
                    LogWindow.WINDOW,
                    _ -> {});
            window.show(session.start());
        }

        /** {@code key}, its operation performed and answered; what the window asked for. */
        LogWindow.Input key(KeyEvent key) {
            LogWindow.Input input = window.handleKey(key);
            if (input instanceof LogWindow.Op op) {
                window.show(
                        switch (op) {
                            case LogWindow.Op.SetLevel set -> session.setLevel(set.level());
                            case LogWindow.Op.Scroll scroll -> session.scroll(scroll.top(), scroll.follow());
                            case LogWindow.Op.Copy _ -> session.copy();
                        });
            }
            return input;
        }

        /** The records that came meanwhile, as the session's next look finds them. */
        void refresh() {
            scheduler.advance(LogSession.REFRESH.toMillis());
            window.show(session.view());
        }

        String render(int width, int height) {
            return LogWindowTest.render(window, width, height);
        }
    }

    private static String render(LogWindow window, int width, int height) {
        return TestScreens.render(frame -> window.render(frame, frame.area()), width, height);
    }

    @Test
    void showsTheRecordsAtOrAboveTheLevel() {
        LogBuffer buffer = LogBuffer.detached();
        log(buffer, Level.FINE, "call getTerms");
        log(buffer, Level.INFO, "opened /data/idx");
        log(buffer, Level.WARNING, "no runtime");
        Play play = new Play(buffer, Level.INFO);

        assertThat(play.render(100, 12))
                .contains(" Log: INFO and above, lines 1–2 of 2 ")
                .contains("12:00:00.123 INFO    [LeiaBackend] opened /data/idx")
                .contains("12:00:00.123 WARNING [LeiaBackend] no runtime")
                .doesNotContain("call getTerms")
                .contains("-/+ level", "Esc close");
    }

    @Test
    void severeIsRedWarningYellowAndFineAndBelowDim() {
        assertThat(LogWindow.style(LogLevel.SEVERE)).isEqualTo(Style.EMPTY.red());
        assertThat(LogWindow.style(LogLevel.WARNING)).isEqualTo(Style.EMPTY.yellow());
        assertThat(LogWindow.style(LogLevel.INFO)).isEqualTo(Style.EMPTY);
        assertThat(LogWindow.style(LogLevel.CONFIG)).isEqualTo(Style.EMPTY);
        assertThat(LogWindow.style(LogLevel.FINE))
                .isNotEqualTo(Style.EMPTY)
                .isEqualTo(LogWindow.style(LogLevel.FINEST));
    }

    @Test
    void minusAndPlusAskForTheNextLevel() {
        LogBuffer buffer = LogBuffer.detached();
        log(buffer, Level.FINE, "call getTerms");
        log(buffer, Level.SEVERE, "broken");
        Play play = new Play(buffer, Level.INFO);

        assertThat(play.key(key('-'))).isEqualTo(new LogWindow.Op.SetLevel(LogLevel.CONFIG));
        assertThat(play.key(key('-'))).isEqualTo(new LogWindow.Op.SetLevel(LogLevel.FINE));
        // A detached buffer logs at INFO, which the title says.
        assertThat(play.render(100, 12))
                .contains(" Log: FINE and above, lines 1–2 of 2, logging at INFO ", "call getTerms");

        for (int i = 0; i < 10; i++) {
            play.key(key('+'));
        }
        assertThat(play.window.view().level()).isEqualTo(LogLevel.SEVERE);
        assertThat(play.key(key('+'))).isInstanceOf(LogWindow.Input.Consumed.class);
        assertThat(play.render(100, 12)).contains("broken").doesNotContain("call getTerms");
        for (int i = 0; i < 10; i++) {
            play.key(key('-'));
        }
        assertThat(play.window.view().level()).isEqualTo(LogLevel.FINEST);
        assertThat(play.key(key('='))).isEqualTo(new LogWindow.Op.SetLevel(LogLevel.FINER));
    }

    @Test
    void followsTheEndUntilScrolledUp() {
        LogBuffer buffer = LogBuffer.detached();
        for (int i = 1; i <= 30; i++) {
            log(buffer, Level.INFO, "record " + i);
        }
        Play play = new Play(buffer, Level.INFO);
        // 12 rows, less the borders, the window's margin and the legend: 7 records.
        assertThat(play.render(100, 12))
                .contains("lines 24–30 of 30", "record 30")
                .doesNotContain("record 23");

        log(buffer, Level.INFO, "record 31");
        play.refresh();
        assertThat(play.render(100, 12)).contains("lines 25–31 of 31", "record 31");

        assertThat(play.key(key(KeyCode.UP))).isEqualTo(new LogWindow.Op.Scroll(23, false));
        log(buffer, Level.INFO, "record 32");
        play.refresh();
        assertThat(play.render(100, 12)).contains("lines 24–30 of 32").doesNotContain("record 31");

        assertThat(play.key(key('G'))).isEqualTo(new LogWindow.Op.Scroll(25, true));
        assertThat(play.render(100, 12)).contains("lines 26–32 of 32", "record 32");
        play.key(key('g'));
        assertThat(play.render(100, 12)).contains("lines 1–7 of 32", "record 1 ");
        assertThat(play.key(key(KeyCode.UP))).isInstanceOf(LogWindow.Input.Consumed.class);
    }

    @Test
    void scrollsSidewaysOnItsOwn() {
        LogBuffer buffer = LogBuffer.detached();
        log(buffer, Level.INFO, "x".repeat(60) + "TAIL");
        Play play = new Play(buffer, Level.INFO);
        assertThat(play.render(60, 10)).contains("12:00:00.123").doesNotContain("TAIL");

        for (int i = 0; i < 3; i++) {
            assertThat(play.key(key(KeyCode.RIGHT))).isInstanceOf(LogWindow.Input.Consumed.class);
        }
        assertThat(play.render(60, 10)).contains("TAIL").doesNotContain("12:00:00.123");

        for (int i = 0; i < 3; i++) {
            play.key(key(KeyCode.LEFT));
        }
        assertThat(play.render(60, 10)).contains("12:00:00.123");
    }

    @Test
    void yAsksForTheCopyAndSaysWhatItHolds() {
        LogBuffer buffer = LogBuffer.detached();
        log(buffer, Level.INFO, "opened /data/idx");
        log(buffer, Level.WARNING, "no runtime");
        Play play = new Play(buffer, Level.INFO);

        assertThat(play.key(key('y'))).isEqualTo(new LogWindow.Op.Copy());

        assertThat(play.render(100, 12)).contains("Copied 2 records");
        play.key(key(KeyCode.DOWN));
        assertThat(play.render(100, 12)).doesNotContain("Copied");
    }

    @Test
    void yWithNothingShownAsksForNothing() {
        Play play = new Play(LogBuffer.detached(), Level.INFO);

        assertThat(play.key(key('y'))).isInstanceOf(LogWindow.Input.Consumed.class);
        assertThat(play.render(100, 12)).contains("Nothing to copy.", "No records at INFO and above yet");
    }

    @Test
    void theTitleCountsTheDroppedRecords() {
        LogBuffer buffer = LogBuffer.detached(2);
        for (int i = 1; i <= 5; i++) {
            log(buffer, Level.INFO, "record " + i);
        }
        Play play = new Play(buffer, Level.INFO);

        assertThat(play.render(120, 12)).contains(" Log: INFO and above, lines 1–2 of 2 (3 older records dropped) ");
    }

    @Test
    void anOlderViewIsNotShown() {
        LogBuffer buffer = LogBuffer.detached();
        Play play = new Play(buffer, Level.INFO);
        LogView first = play.window.view();
        log(buffer, Level.INFO, "newer");
        play.refresh();

        play.window.show(first);

        assertThat(play.render(100, 12)).contains("newer");
    }

    @Test
    void beforeItsFirstViewItSaysItReadsTheLog() {
        LogWindow window = new LogWindow(Words.english());

        assertThat(window.session()).isZero();
        assertThat(window.handleKey(key('-'))).isInstanceOf(LogWindow.Input.Consumed.class);
        assertThat(render(window, 100, 12)).contains(" Log ", "Reading the log…");
    }

    @Test
    void escClosesTheWindowAndOtherKeysDoNothing() {
        Play play = new Play(LogBuffer.detached(), Level.INFO);

        assertThat(play.key(key('q'))).isInstanceOf(LogWindow.Input.Consumed.class);
        assertThat(play.key(key(KeyCode.ESCAPE))).isInstanceOf(LogWindow.Input.Close.class);
    }
}
