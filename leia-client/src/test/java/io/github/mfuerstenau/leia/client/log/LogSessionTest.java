package io.github.mfuerstenau.leia.client.log;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.log.LogCopy;
import io.github.mfuerstenau.leia.protocol.app.log.LogLevel;
import io.github.mfuerstenau.leia.protocol.app.log.LogLine;
import io.github.mfuerstenau.leia.protocol.app.log.LogView;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import org.junit.jupiter.api.Test;

/**
 * The log window's session (ADR 0087, ADR 0140, ADR 0151): it shows the records of a {@link
 * LogBuffer} from a level on, as a window of lines around an anchor, looks for new records on the
 * client's timer and notifies once they changed its view, and hands out the records for the
 * clipboard once.
 */
class LogSessionTest {

    private static final Instant NOON = Instant.parse("2026-10-18T12:00:00.123Z");

    private final RecordingSink sink = new RecordingSink();
    private final ManualScheduler scheduler = new ManualScheduler();
    private final LogBuffer buffer = LogBuffer.detached();
    private final List<Level> chosen = new ArrayList<>();

    private static void log(LogBuffer buffer, Level level, String message) {
        LogRecord record = new LogRecord(level, message);
        record.setLoggerName("io.github.mfuerstenau.leia.server.LeiaBackend");
        record.setInstant(NOON);
        buffer.publish(record);
    }

    private void log(Level level, String message) {
        log(buffer, level, message);
    }

    private LogSession session(LogBuffer buffer, Level level, int window) {
        return new LogSession(7, scheduler, sink, new LogModel(buffer, level, ZoneOffset.UTC), window, chosen::add);
    }

    private LogSession session(Level level) {
        return session(buffer, level, 100);
    }

    private static List<String> texts(LogView view) {
        return view.lines().stream().map(LogLine::text).toList();
    }

    @Test
    void theFirstViewShowsTheRecordsFromTheLevelOnAndFollowsTheEnd() {
        log(Level.FINE, "call getTerms");
        log(Level.INFO, "opened /data/idx");
        log(Level.WARNING, "no runtime");

        LogView first = session(Level.INFO).start();

        assertThat(first.session()).isEqualTo(7);
        assertThat(first.version()).isEqualTo(1);
        assertThat(first.level()).isEqualTo(LogLevel.INFO);
        assertThat(first.logged()).isEqualTo(LogLevel.INFO);
        assertThat(first.dropped()).isZero();
        assertThat(first.lineCount()).isEqualTo(2);
        assertThat(first.follow()).isTrue();
        assertThat(first.anchor()).isEqualTo(1);
        assertThat(first.offset()).isZero();
        assertThat(first.lines())
                .containsExactly(
                        new LogLine("12:00:00.123 INFO    [LeiaBackend] opened /data/idx", LogLevel.INFO),
                        new LogLine("12:00:00.123 WARNING [LeiaBackend] no runtime", LogLevel.WARNING));
        assertThat(first.widest()).isEqualTo("12:00:00.123 INFO    [LeiaBackend] opened /data/idx".length());
        assertThat(first.copy()).isEmpty();
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void aLevelBetweenTheStepsShowsAsTheNextVerboseStep() {
        log(Level.parse("850"), "between INFO and WARNING");

        LogView view = session(Level.parse("850")).start();

        assertThat(view.level()).isEqualTo(LogLevel.INFO);
        assertThat(view.lines()).extracting(LogLine::level).containsExactly(LogLevel.INFO);
    }

    @Test
    void newRecordsAreNoticedOnTheTimerAndNotifiedOnceUntilTheViewIsTaken() {
        LogSession session = session(Level.INFO);
        session.start();

        log(Level.INFO, "record 1");
        assertThat(sink.changes()).isEmpty();
        scheduler.advance(LogSession.REFRESH.toMillis());
        assertThat(sink.changes()).containsExactly(new SessionChanged(7, 2, false));

        log(Level.INFO, "record 2");
        scheduler.advance(LogSession.REFRESH.toMillis());
        // Coalesced: the frontend hasn't taken the view announced.
        assertThat(sink.changes()).hasSize(1);

        LogView taken = session.view();
        assertThat(taken.version()).isEqualTo(3);
        assertThat(texts(taken)).hasSize(2).last().asString().endsWith("record 2");

        log(Level.INFO, "record 3");
        scheduler.advance(LogSession.REFRESH.toMillis());
        assertThat(sink.changes()).containsExactly(new SessionChanged(7, 2, false), new SessionChanged(7, 4, false));
    }

    @Test
    void recordsBelowTheLevelChangeNothing() {
        LogSession session = session(Level.INFO);
        session.start();

        log(Level.FINE, "call getTerms");
        scheduler.advance(LogSession.REFRESH.toMillis());

        assertThat(sink.changes()).isEmpty();
        assertThat(session.view().version()).isEqualTo(1);
    }

    @Test
    void theLevelIsAbsoluteAndChosenForTheNextWindow() {
        log(Level.FINE, "call getTerms");
        log(Level.SEVERE, "broken");
        LogSession session = session(Level.INFO);
        session.start();

        LogView fine = session.setLevel(LogLevel.FINE);

        assertThat(fine.version()).isEqualTo(2);
        assertThat(fine.level()).isEqualTo(LogLevel.FINE);
        assertThat(texts(fine)).hasSize(2).first().asString().endsWith("call getTerms");
        assertThat(fine.lines()).extracting(LogLine::level).containsExactly(LogLevel.FINE, LogLevel.SEVERE);
        // A detached buffer logs at INFO, which the view says.
        assertThat(fine.logged()).isEqualTo(LogLevel.INFO);
        assertThat(chosen).containsExactly(Level.FINE);

        LogView severe = session.setLevel(LogLevel.SEVERE);
        assertThat(texts(severe)).hasSize(1).first().asString().endsWith("broken");
        assertThat(chosen).containsExactly(Level.FINE, Level.SEVERE);

        assertThat(session.setLevel(LogLevel.SEVERE).version()).isEqualTo(severe.version());
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void theLinesComeAsAWindowAroundTheAnchor() {
        for (int i = 0; i < 30; i++) {
            log(Level.INFO, "record " + i);
        }
        LogSession session = session(buffer, Level.INFO, 5);

        LogView following = session.start();
        assertThat(following.lineCount()).isEqualTo(30);
        assertThat(following.anchor()).isEqualTo(29);
        assertThat(following.offset()).isEqualTo(24);
        assertThat(texts(following)).hasSize(6).last().asString().endsWith("record 29");

        LogView scrolled = session.scroll(10, false);
        assertThat(scrolled.follow()).isFalse();
        assertThat(scrolled.anchor()).isEqualTo(10);
        assertThat(scrolled.offset()).isEqualTo(5);
        assertThat(texts(scrolled)).hasSize(11).first().asString().endsWith("record 5");

        // A record that comes meanwhile leaves the window where it is.
        log(Level.INFO, "record 30");
        scheduler.advance(LogSession.REFRESH.toMillis());
        LogView grown = session.view();
        assertThat(grown.lineCount()).isEqualTo(31);
        assertThat(grown.anchor()).isEqualTo(10);

        assertThat(session.scroll(1000, false).anchor()).isEqualTo(30);
        assertThat(session.scroll(-4, false).anchor()).isZero();

        LogView back = session.scroll(0, true);
        assertThat(back.follow()).isTrue();
        assertThat(back.anchor()).isEqualTo(30);
        assertThat(texts(back)).last().asString().endsWith("record 30");
    }

    @Test
    void messagesAndTracesContinueOnIndentedLines() {
        LogRecord record = new LogRecord(Level.SEVERE, "Cannot open\nsecond line");
        record.setLoggerName("leia.Main");
        record.setInstant(NOON);
        record.setThrown(new IllegalStateException("broken"));
        buffer.publish(record);

        LogView view = session(Level.INFO).start();

        assertThat(texts(view))
                .startsWith(
                        "12:00:00.123 SEVERE  [Main] Cannot open",
                        "    second line",
                        "    java.lang.IllegalStateException: broken");
        assertThat(view.lines().get(3).text()).startsWith("        at ");
        assertThat(view.lines()).extracting(LogLine::level).containsOnly(LogLevel.SEVERE);
    }

    @Test
    void theCopyIsInTheAnswerOfCopyLogAndInNoneAfter() {
        log(Level.FINE, "call getTerms");
        log(Level.INFO, "opened /data/idx");
        LogRecord failed = new LogRecord(Level.SEVERE, "failed");
        failed.setLoggerName("leia.Main");
        failed.setInstant(NOON);
        failed.setThrown(new IllegalStateException("broken"));
        buffer.publish(failed);
        LogSession session = session(Level.INFO);
        session.start();

        LogView copied = session.copy();

        assertThat(copied.version()).isEqualTo(2);
        LogCopy copy = copied.copy().orElseThrow();
        assertThat(copy.records()).isEqualTo(2);
        assertThat(copy.text())
                .startsWith("12:00:00.123 INFO    [io.github.mfuerstenau.leia.server.LeiaBackend] opened /data/idx\n"
                        + "12:00:00.123 SEVERE  [leia.Main] failed\n"
                        + "java.lang.IllegalStateException: broken\n\tat ")
                .endsWith("\n")
                .doesNotContain("getTerms");

        LogView after = session.view();
        assertThat(after.copy()).isEmpty();
        assertThat(after.version()).isEqualTo(3);
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void aCopyOfNothingHasNoRecords() {
        LogView copied = session(Level.INFO).copy();

        assertThat(copied.copy()).hasValue(new LogCopy("", 0));
        assertThat(copied.lineCount()).isZero();
        assertThat(copied.lines()).isEmpty();
        assertThat(copied.anchor()).isZero();
    }

    @Test
    void theViewCountsTheDroppedRecords() {
        LogBuffer small = LogBuffer.detached(2);
        for (int i = 1; i <= 5; i++) {
            log(small, Level.INFO, "record " + i);
        }

        LogView view = session(small, Level.INFO, 100).start();

        assertThat(view.dropped()).isEqualTo(3);
        assertThat(view.lineCount()).isEqualTo(2);
    }

    @Test
    void aClosedSessionLooksNoMoreAndNotifiesNothing() {
        LogSession session = session(Level.INFO);
        session.start();
        assertThat(scheduler.waiting()).isEqualTo(1);

        session.close();
        log(Level.INFO, "after");
        scheduler.advance(10 * LogSession.REFRESH.toMillis());

        assertThat(sink.changes()).isEmpty();
        assertThat(scheduler.waiting()).isZero();
    }

    @Test
    void theWindowIsChecked() {
        assertThatThrownBy(() -> LogSession.checkWindow(0))
                .isInstanceOfSatisfying(
                        RpcException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_PARAMS));
        assertThatThrownBy(() -> LogSession.checkWindow(1001)).isInstanceOf(RpcException.class);
    }
}
