package io.github.mfuerstenau.leia.tui.prompt;

import dev.tamboui.tui.event.KeyEvent;
import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.open.OpenModel;
import io.github.mfuerstenau.leia.client.open.OpenSession;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.tui.text.Words;
import java.nio.file.Path;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The open prompt over a real {@link OpenSession} on the test's thread (ADR 0140, ADR 0150): a key's
 * operation goes to the session as {@code Session} hands it on, and the session's view goes to the
 * prompt after every step. The test plays the server, whose calls the session makes.
 */
final class OpenPlay {

    final ScriptedBackend server = new ScriptedBackend();
    final PathPrompt prompt;
    private final OpenSession session;

    private OpenPlay(Words words, OpenModel model, @Nullable Path home) {
        prompt = new PathPrompt(words, home);
        session = new OpenSession(
                1, server, Runnable::run, new RecordingSink(), model, History.inMemory(), home, _ -> {});
        prompt.show(session.start());
    }

    /** The prompt on {@code path}, with {@code recent} to step through, {@code directory} and {@code mode}. */
    static OpenPlay of(String path, List<String> recent, DirectoryImpl directory, OpenMode mode) {
        return of(Words.english(), path, recent, directory, mode);
    }

    /** The prompt in the language of {@code words}. */
    static OpenPlay of(Words words, String path, List<String> recent, DirectoryImpl directory, OpenMode mode) {
        return new OpenPlay(
                words,
                new OpenModel(path).withRecent(recent).withDirectory(directory).withMode(mode),
                null);
    }

    /** The prompt on {@code path}, with {@code recent} to step through. */
    static OpenPlay of(String path, List<String> recent) {
        return of(path, recent, DirectoryImpl.FS, OpenMode.READER);
    }

    /** The prompt on {@code path}. */
    static OpenPlay of(String path) {
        return of(path, List.of());
    }

    /** Shows the session's view now. */
    void refresh() {
        prompt.show(session.view());
    }

    /** A key: what it asks the app for; an operation goes to the session. */
    PathPrompt.Input press(KeyEvent key) {
        PathPrompt.Input input = prompt.handleKey(key);
        if (input instanceof PathPrompt.Op op) {
            apply(op);
        }
        refresh();
        return input;
    }

    /** Types {@code text} into the line. */
    void type(String text) {
        text.codePoints().forEach(c -> press(KeyEvent.ofChar(c)));
    }

    /** What {@code Session} does with {@code op}, on the session. */
    void apply(PathPrompt.Op op) {
        try {
            prompt.show(
                    switch (op) {
                        case PathPrompt.Op.Browse browse -> session.browse(browse.older(), browse.typed());
                        case PathPrompt.Op.Options options -> session.setOptions(options.directory(), options.mode());
                        case PathPrompt.Op.Open open -> session.open(open.path());
                    });
        } catch (RpcException e) {
            throw new AssertionError(e);
        }
    }

    /** The open of the line asked for: the server fails it with {@code code} and {@code message}. */
    void failOpen(ErrorCode code, String message) {
        server.last(Methods.OPEN_INDEX).fail(new RpcException(code, message));
        refresh();
    }
}
