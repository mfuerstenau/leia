package io.github.mfuerstenau.leia.tui.runtimes;

import dev.tamboui.tui.event.KeyEvent;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.runtimes.MirrorSettings;
import io.github.mfuerstenau.leia.client.runtimes.RunningInstall;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeInstall;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeService;
import io.github.mfuerstenau.leia.client.runtimes.RuntimesSession;
import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesView;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesWindowState;
import io.github.mfuerstenau.leia.protocol.jars.GetRuntimesResult;
import io.github.mfuerstenau.leia.protocol.jars.LoadRuntimesResult;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeFolder;
import io.github.mfuerstenau.leia.tui.TestScreens;
import io.github.mfuerstenau.leia.tui.text.Words;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/**
 * The window of {@code D} over a real session (ADR 0148), as the app plays it: the session reads the
 * states from a scripted server, plans and installs with {@code install}, and runs its replies and
 * polls on the test's thread, which {@link #until} drives.
 */
final class RuntimesPlay implements AutoCloseable {

    final ScriptedBackend server = new ScriptedBackend();
    final ManualScheduler scheduler = new ManualScheduler();
    final RuntimeWindow window;
    private final LinkedBlockingQueue<Runnable> clientThread = new LinkedBlockingQueue<>();
    private final RunningInstall running = new RunningInstall();
    private final RuntimesSession session;

    /** The window of a session that installs with {@code install}, the mirrors of {@code problems} left out. */
    RuntimesPlay(RuntimeInstall install, List<String> problems) {
        this(Words.english(), install, problems);
    }

    /** The window in the language of {@code words}. */
    RuntimesPlay(Words words, RuntimeInstall install, List<String> problems) {
        window = new RuntimeWindow(words);
        RuntimeService service = new RuntimeService(
                install,
                new MirrorSettings(problems.stream().map(Messages::verbatim).toList(), null));
        session = new RuntimesSession(
                1, server, service, clientThread::add, scheduler, new RecordingSink(), running, () -> {});
        window.show(session.start());
    }

    /** The server's runtimes are {@code states}: the session plans them, and the window shows the plan. */
    void states(List<RuntimeFolder> states) {
        server.last(Methods.GET_RUNTIMES).complete(new GetRuntimesResult(states, List.of()));
        until(view -> view.state() != RuntimesWindowState.PLANNING);
    }

    /** Runs the session's replies and polls, showing its views, until {@code done} holds of the view. */
    RuntimesView until(Predicate<RuntimesView> done) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            try {
                Runnable next = clientThread.poll(5, TimeUnit.MILLISECONDS);
                if (next != null) {
                    next.run();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
            scheduler.advance(100);
            window.show(session.view());
            window.tick();
            RuntimesView shown = Objects.requireNonNull(window.view());
            if (done.test(shown)) {
                return shown;
            }
        }
        throw new AssertionError("The view never came: " + window.view());
    }

    /** Until the view is in {@code state}. */
    RuntimesView until(RuntimesWindowState state) {
        return until(view -> view.state() == state);
    }

    /** The server loaded the new runtimes as {@code result} says. */
    RuntimesView loaded(LoadRuntimesResult result) {
        until(RuntimesWindowState.LOADING);
        server.last(Methods.LOAD_RUNTIMES).complete(result);
        return until(RuntimesWindowState.DONE);
    }

    /** A key: what it asks the app for; an operation goes to the session, whose answer the window shows. */
    RuntimeWindow.Input press(KeyEvent key) {
        RuntimeWindow.Input input = window.handleKey(key);
        if (input instanceof RuntimeWindow.Op op) {
            window.show(apply(op));
        }
        return input;
    }

    /** What {@code Session} does with {@code op}, on the session. */
    private RuntimesView apply(RuntimeWindow.Op op) {
        try {
            return switch (op) {
                case RuntimeWindow.Op.Toggle toggle -> session.toggle(toggle.row());
                case RuntimeWindow.Op.Section section -> session.checkSection(section.row(), section.checked());
                case RuntimeWindow.Op.UseMirror use -> session.useMirror(use.uri());
                case RuntimeWindow.Op.Install _ -> session.install();
                case RuntimeWindow.Op.Answer answer -> session.answerRetry(answer.answer(), answer.mirror());
                case RuntimeWindow.Op.Cancel _ -> session.cancel();
            };
        } catch (RpcException e) {
            throw new AssertionError(e);
        }
    }

    String render(int width, int height) {
        return TestScreens.render(frame -> window.render(frame, frame.area()), width, height);
    }

    /** Cancels an install that still runs, and waits for it. */
    @Override
    public void close() {
        running.cancelAndAwait();
    }
}
