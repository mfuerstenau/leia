package io.github.mfuerstenau.leia.tui.convert;

import dev.tamboui.tui.event.KeyEvent;
import io.github.mfuerstenau.leia.client.convert.ConvertSession;
import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.StartConvertParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.tui.TestScreens;
import io.github.mfuerstenau.leia.tui.text.Words;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The window of {@code W} over a real {@link ConvertSession} on the test's thread (ADR 0140, ADR
 * 0147): a key's operation goes to the session as {@code Session} hands it on, and the session's view
 * goes to the window after every step. The test plays the server: it answers the targets, the plans,
 * the copy's start and its polls, which the test's clock sends.
 */
final class ConvertPlay {

    final ScriptedBackend server = new ScriptedBackend();
    final ManualScheduler scheduler = new ManualScheduler();
    final ConvertWindow window;
    private final ConvertSession session;
    private List<ConvertTarget> targets = List.of();

    /** The window of a copy of {@code /data/index}, {@code ~} standing for {@code home}, relative paths below {@code cwd}. */
    ConvertPlay(@Nullable Path home, @Nullable Path cwd) {
        this(Words.english(), home, cwd);
    }

    /** The window in the language of {@code words}. */
    ConvertPlay(Words words, @Nullable Path home, @Nullable Path cwd) {
        session =
                new ConvertSession(1, server, Runnable::run, scheduler, new RecordingSink(), "/data/index", home, cwd);
        window = new ConvertWindow(words, home);
        window.show(session.start());
    }

    /** Shows the session's view now. */
    void refresh() {
        window.show(session.view());
    }

    /** A key: what it asks the app for; an operation goes to the session. */
    ConvertWindow.Input press(KeyEvent key) {
        ConvertWindow.Input input = window.handleKey(key);
        if (input instanceof ConvertWindow.Op op) {
            apply(op);
        }
        refresh();
        return input;
    }

    /** What {@code Session} does with {@code op}, on the session. */
    void apply(ConvertWindow.Op op) {
        try {
            window.show(
                    switch (op) {
                        case ConvertWindow.Op.Choose choose -> session.chooseTarget(choose.runtime(), choose.folder());
                        case ConvertWindow.Op.Options options ->
                            session.setOptions(options.segments(), options.norms());
                        case ConvertWindow.Op.DocValues docValues -> session.setDocValues(docValues.docValues());
                        case ConvertWindow.Op.Write write -> session.write(write.folder());
                        case ConvertWindow.Op.Stop _ -> session.stop();
                        case ConvertWindow.Op.Back _ -> session.back();
                    });
        } catch (RpcException e) {
            throw new AssertionError(e);
        }
    }

    private ScriptedBackend.Call pending(RpcMethod<?, ?> method) {
        List<ScriptedBackend.Call> calls = server.pending(method);
        if (calls.isEmpty()) {
            throw new AssertionError("No " + method.name() + " under way: " + server.names());
        }
        return calls.getLast();
    }

    /** The runtimes that can write a copy are {@code targets}. */
    void targets(List<ConvertTarget> targets) {
        this.targets = List.copyOf(targets);
        pending(Methods.PLAN_CONVERT).complete(new PlanConvertResult(targets, Optional.empty()));
        refresh();
    }

    /** The plan asked for is {@code plan}. */
    void planned(ConvertPlan plan) {
        pending(Methods.PLAN_CONVERT).complete(new PlanConvertResult(targets, Optional.of(plan)));
        refresh();
    }

    /** The copy asked for starts as job {@code jobId}; returns what it was asked to write. */
    StartConvertParams started(long jobId) {
        ScriptedBackend.Call start = pending(Methods.START_CONVERT);
        start.complete(new JobStarted(jobId));
        refresh();
        return (StartConvertParams) start.params();
    }

    /** What the copy was asked to write, still waiting for its start. */
    StartConvertParams starting() {
        return (StartConvertParams) pending(Methods.START_CONVERT).params();
    }

    /** The copy asked for doesn't start. */
    void startFailed(String message) {
        pending(Methods.START_CONVERT).fail(new RpcException(ErrorCode.INVALID_PARAMS, message));
        refresh();
    }

    /** The next poll of the running copy answers {@code result}. */
    void progress(GetConvertResult result) {
        for (int i = 0; i < 100 && server.pending(Methods.GET_CONVERT).isEmpty(); i++) {
            scheduler.advance(10);
        }
        pending(Methods.GET_CONVERT).complete(result);
        refresh();
    }

    String render() {
        return render(100, 30);
    }

    String render(int width, int height) {
        return TestScreens.render(frame -> window.render(frame, frame.area()), width, height);
    }
}
