package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.log.LogBuffer;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.history.GetHistoryParams;
import io.github.mfuerstenau.leia.protocol.app.log.LogLevel;
import io.github.mfuerstenau.leia.protocol.app.log.LogLevelParams;
import io.github.mfuerstenau.leia.protocol.app.log.LogLine;
import io.github.mfuerstenau.leia.protocol.app.log.LogScrollParams;
import io.github.mfuerstenau.leia.protocol.app.log.LogView;
import io.github.mfuerstenau.leia.protocol.app.log.StartLogWindowParams;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.session.SessionParams;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexParams;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexResult;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * The log window's session through {@link AppBackend} (ADR 0151): it needs no index and outlives
 * each, looks for new records on the client's timer, and the next window starts with the level chosen
 * last.
 */
class AppBackendLogTest {

    private final ScriptedBackend server = new ScriptedBackend();
    private final LogBuffer buffer = LogBuffer.detached();
    private final BlockingQueue<SessionChanged> changes = new LinkedBlockingQueue<>();
    private final AppBackend app;

    AppBackendLogTest() {
        server.answer(
                Methods.OPEN_INDEX,
                _ -> new OpenIndexResult(
                        "/data",
                        OpenMode.READER,
                        OptionalInt.of(1),
                        OptionalInt.of(1),
                        List.of(),
                        List.of(),
                        Feature.all(),
                        "10",
                        Optional.empty()));
        server.answer(
                Methods.GET_INDEX_STATS,
                _ -> new GetIndexStatsResult("/data", "FSDirectory", 1, 1, 1, List.of(), List.of()));
        server.answer(Methods.CLOSE_INDEX, _ -> new CloseIndexResult(Optional.of("/data")));
        app = AppBackend.start(server, new AppBackend.Services(History.inMemory()).withLog(buffer));
        app.listen(new NotificationSink() {
            @Override
            public <P> void notify(RpcNotification<P> notification, P params) {
                changes.add((SessionChanged) params);
            }
        });
    }

    @AfterEach
    void close() {
        app.close();
    }

    private void log(Level level, String message) {
        LogRecord record = new LogRecord(level, message);
        record.setLoggerName("leia.Test");
        buffer.publish(record);
    }

    private static <R> R get(CompletableFuture<R> future) throws Exception {
        return future.get(10, TimeUnit.SECONDS);
    }

    private static ErrorCode failure(CompletableFuture<?> future) {
        ExecutionException failed = org.junit.jupiter.api.Assertions.assertThrows(
                ExecutionException.class, () -> future.get(10, TimeUnit.SECONDS));
        assertThat(failed.getCause()).isInstanceOf(RpcException.class);
        return ((RpcException) failed.getCause()).code();
    }

    private LogView start() throws Exception {
        return get(app.call(AppMethods.START_LOG_WINDOW, new StartLogWindowParams()));
    }

    private LogView view(long session) throws Exception {
        return get(app.call(AppMethods.GET_LOG_WINDOW, new SessionParams(session)));
    }

    private static List<String> texts(LogView view) {
        return view.lines().stream().map(LogLine::text).toList();
    }

    @Test
    void theLogWindowNeedsNoIndexAndOutlivesEach() throws Exception {
        log(Level.INFO, "leia started");
        assertThat(failure(app.call(AppMethods.START_LOG_WINDOW, new StartLogWindowParams(0))))
                .isEqualTo(ErrorCode.INVALID_PARAMS);

        LogView first = start();
        long session = first.session();
        assertThat(first.level()).isEqualTo(LogLevel.INFO);
        assertThat(texts(first)).singleElement().asString().endsWith("[Test] leia started");

        get(app.call(Methods.OPEN_INDEX, new OpenIndexParams("/data")));
        get(app.call(Methods.CLOSE_INDEX, new CloseIndexParams()));
        assertThat(view(session).session()).isEqualTo(session);
        assertThat(changes).noneMatch(SessionChanged::closed);

        // Another screen's method doesn't take it.
        assertThat(failure(app.call(AppMethods.GET_OPEN_WINDOW, new SessionParams(session))))
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
        assertThat(get(app.call(AppMethods.CLOSE_SESSION, new SessionParams(session)))
                        .closed())
                .isTrue();
        assertThat(failure(app.call(AppMethods.GET_LOG_WINDOW, new SessionParams(session))))
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
    }

    @Test
    void aNewRecordIsNotifiedOnTheClientsTimer() throws Exception {
        long session = start().session();

        log(Level.WARNING, "something new");

        SessionChanged change = changes.poll(10, TimeUnit.SECONDS);
        assertThat(change).isNotNull();
        assertThat(change.session()).isEqualTo(session);
        assertThat(change.closed()).isFalse();
        assertThat(texts(view(session))).last().asString().endsWith("[Test] something new");
    }

    @Test
    void theOperationsAnswerTheirViewsAndTheNextWindowStartsWithTheLevelChosen() throws Exception {
        log(Level.FINE, "a call");
        log(Level.INFO, "opened");
        long session = start().session();

        LogView fine = get(app.call(AppMethods.SET_LOG_LEVEL, new LogLevelParams(session, LogLevel.FINE)));
        assertThat(fine.lineCount()).isEqualTo(2);
        LogView scrolled = get(app.call(AppMethods.SCROLL_LOG, new LogScrollParams(session, 0, false)));
        assertThat(scrolled.follow()).isFalse();
        assertThat(scrolled.anchor()).isZero();
        LogView copied = get(app.call(AppMethods.COPY_LOG, new SessionParams(session)));
        assertThat(copied.copy())
                .hasValueSatisfying(copy -> assertThat(copy.records()).isEqualTo(2));
        get(app.call(AppMethods.CLOSE_SESSION, new SessionParams(session)));

        LogView next = start();
        assertThat(next.session()).isNotEqualTo(session);
        assertThat(next.level()).isEqualTo(LogLevel.FINE);
        assertThat(texts(next)).first().asString().endsWith("[Test] a call");
    }

    @Test
    void theLogWindowsCallsArentLoggedSinceTheirViewsWouldFeedTheLog() throws Exception {
        // The buffer the window shows takes the client's records at FINE, as leia's root logger does.
        Logger logger = Logger.getLogger(AppBackend.class.getName());
        Level before = logger.getLevel();
        logger.setLevel(Level.FINE);
        logger.addHandler(buffer);
        try {
            LogView first = get(app.call(AppMethods.START_LOG_WINDOW, new StartLogWindowParams()));
            long session = first.session();
            get(app.call(AppMethods.SET_LOG_LEVEL, new LogLevelParams(session, LogLevel.FINE)));
            for (int i = 0; i < 5; i++) {
                view(session);
                get(app.call(AppMethods.COPY_LOG, new SessionParams(session)));
            }
            get(app.call(AppMethods.SCROLL_LOG, new LogScrollParams(session, 0, false)));
            get(app.call(AppMethods.GET_HISTORY, new GetHistoryParams()));

            List<String> logged =
                    buffer.entries().stream().map(LogBuffer.Entry::message).toList();
            // Every method of the log window, and its view, has "Log" in its name.
            assertThat(logged).noneMatch(message -> message.contains("Log"));
            assertThat(logged).anyMatch(message -> message.startsWith("getHistory"));
            assertThat(view(session).widest()).isLessThan(200);
        } finally {
            logger.removeHandler(buffer);
            logger.setLevel(before);
        }
    }
}
