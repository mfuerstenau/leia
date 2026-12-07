package io.github.mfuerstenau.leia.tui.check;

import dev.tamboui.tui.event.KeyEvent;
import io.github.mfuerstenau.leia.client.check.CheckSession;
import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.check.CheckIndexResult;
import io.github.mfuerstenau.leia.protocol.check.GetCheckIndexResult;
import io.github.mfuerstenau.leia.protocol.check.GetCheckTargetsResult;
import io.github.mfuerstenau.leia.protocol.check.StartCheckIndexParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.tui.TestScreens;
import io.github.mfuerstenau.leia.tui.text.Words;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The check screen over a real {@link CheckSession} on the test's thread (ADR 0140, ADR 0146): a key's
 * operation goes to the session as {@code Session} hands it on, and the session's view goes to the
 * screen after every step. The test plays the server: it answers the listing, the check's start and
 * its polls, which the test's clock sends.
 */
final class CheckPlay {

    final ScriptedBackend server = new ScriptedBackend();
    final ManualScheduler scheduler = new ManualScheduler();
    final Check screen;
    private final CheckSession session;

    /** The check screen of {@code /data}, with levels and threads as asked, in a JVM with {@code processors}. */
    CheckPlay(boolean levels, boolean threads, int processors) {
        this(Words.english(), levels, threads, processors);
    }

    /** The screen in the language of {@code words}. */
    CheckPlay(Words words, boolean levels, boolean threads, int processors) {
        screen = new Check(words);
        session = new CheckSession(
                1,
                server,
                Runnable::run,
                scheduler,
                new RecordingSink(),
                "/data",
                levels,
                threads,
                processors,
                Check.WINDOW);
        screen.show(session.start());
    }

    /** Shows the session's view now. */
    private void refresh() {
        screen.show(session.view());
    }

    /** A key: what it asks the app for; an operation goes to the session. */
    Optional<Check.Input> press(KeyEvent key) {
        Optional<Check.Input> input = screen.handleKey(key);
        input.filter(Check.Op.class::isInstance).map(Check.Op.class::cast).ifPresent(this::apply);
        refresh();
        return input;
    }

    /** What {@code Session} does with {@code op}, on the session. */
    void apply(Check.Op op) {
        try {
            screen.show(
                    switch (op) {
                        case Check.Op.Toggle toggle -> session.toggle(toggle.index(), toggle.segment());
                        case Check.Op.ToggleAll _ -> session.toggleAll();
                        case Check.Op.SetLevel level -> session.setLevel(level.level());
                        case Check.Op.SetThreads threads -> session.setThreads(threads.threads());
                        case Check.Op.Run _ -> session.run();
                        case Check.Op.Cancel _ -> session.cancel();
                        case Check.Op.ListAgain _ -> session.listAgain();
                        case Check.Op.ScrollOutput scroll -> session.scroll(scroll.top(), scroll.follow());
                    });
        } catch (RpcException e) {
            throw new AssertionError(e);
        }
    }

    private ScriptedBackend.Call pending(io.github.mfuerstenau.leia.protocol.RpcMethod<?, ?> method) {
        List<ScriptedBackend.Call> calls = server.pending(method);
        if (calls.isEmpty()) {
            throw new AssertionError("No " + method.name() + " under way: " + server.names());
        }
        return calls.getLast();
    }

    /** The indexes and segments are listed. */
    void listed(GetCheckTargetsResult result) {
        pending(Methods.GET_CHECK_TARGETS).complete(result);
        refresh();
    }

    void listFailed(String message) {
        pending(Methods.GET_CHECK_TARGETS).fail(new RpcException(ErrorCode.INDEX_NOT_READABLE, message));
        refresh();
    }

    /** The check asked for starts as job {@code jobId}; returns what it was asked to check. */
    StartCheckIndexParams started(long jobId) {
        ScriptedBackend.Call start = pending(Methods.START_CHECK_INDEX);
        start.complete(new JobStarted(jobId));
        refresh();
        return (StartCheckIndexParams) start.params();
    }

    /** The check asked for doesn't start. */
    void startFailed(String message) {
        pending(Methods.START_CHECK_INDEX).fail(new RpcException(ErrorCode.NO_INDEX_OPEN, message));
        refresh();
    }

    /** The next poll of the running check answers these new lines, and the outcome if not null. */
    void progress(List<String> lines, @Nullable CheckIndexResult result) {
        for (int i = 0; i < 100 && server.pending(Methods.GET_CHECK_INDEX).isEmpty(); i++) {
            scheduler.advance(10);
        }
        pending(Methods.GET_CHECK_INDEX).complete(new GetCheckIndexResult(0, lines, Optional.ofNullable(result)));
        refresh();
    }

    /** The index was reopened, which stopped the check. */
    void reopened() {
        session.reopened(new GetIndexStatsResult("/data", "fs", 0, 0, 0, List.of(), List.of()));
        refresh();
    }

    String render(int width, int height) {
        return TestScreens.render(frame -> screen.render(frame, frame.area()), width, height);
    }
}
