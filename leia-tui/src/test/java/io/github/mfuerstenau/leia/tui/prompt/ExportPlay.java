package io.github.mfuerstenau.leia.tui.prompt;

import dev.tamboui.tui.event.KeyEvent;
import io.github.mfuerstenau.leia.client.export.DocumentExporter;
import io.github.mfuerstenau.leia.client.export.ExportModel;
import io.github.mfuerstenau.leia.client.export.ExportSession;
import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.tui.text.Words;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The export prompt over a real {@link ExportSession} on the test's thread (ADR 0140, ADR 0149): a
 * key's operation goes to the session as {@code Session} hands it on, and the session's view goes to
 * the prompt after every step. The test plays the server, whose calls the session makes.
 */
final class ExportPlay {

    private static final GetIndexStatsResult STATS =
            new GetIndexStatsResult("/data/index", "fs", 10, 10, 0, List.of(), List.of());

    final ScriptedBackend server = new ScriptedBackend();
    final ManualScheduler scheduler = new ManualScheduler();
    final ExportPrompt prompt;
    private final ExportSession session;

    private ExportPlay(Words words, ExportModel model, Set<Feature> features, @Nullable Path cwd) {
        prompt = new ExportPrompt(words);
        session = new ExportSession(
                1,
                server,
                new DocumentExporter(DocumentExporter.Calls.of(server), Duration.ofDays(1)),
                Runnable::run,
                scheduler,
                new RecordingSink(),
                model,
                new ExportSession.Index("/data/index", STATS, features),
                cwd);
        prompt.show(session.start());
    }

    /** The prompt of the terms of {@code field}. */
    static ExportPlay terms(String field, @Nullable Path home, @Nullable Path cwd) {
        return terms(Words.english(), field, home, cwd);
    }

    /** The prompt of the terms of {@code field}, in the language of {@code words}. */
    static ExportPlay terms(Words words, String field, @Nullable Path home, @Nullable Path cwd) {
        return new ExportPlay(words, ExportModel.terms(field, home, cwd), Set.of(Feature.values()), cwd);
    }

    /** The prompt of document {@code docId}, of an index that {@code rebuilds} its indexed terms or not. */
    static ExportPlay document(
            int docId, List<String> indexDirs, boolean rebuilds, @Nullable Path home, @Nullable Path cwd) {
        return document(Words.english(), docId, indexDirs, rebuilds, home, cwd);
    }

    /** The prompt of document {@code docId}, in the language of {@code words}. */
    static ExportPlay document(
            Words words, int docId, List<String> indexDirs, boolean rebuilds, @Nullable Path home, @Nullable Path cwd) {
        return new ExportPlay(
                words,
                ExportModel.document(docId, indexDirs, rebuilds, home, cwd),
                rebuilds ? Set.of(Feature.values()) : Set.of(),
                cwd);
    }

    /** Shows the session's view now. */
    void refresh() {
        prompt.show(session.view());
    }

    /** A key: what it asks the app for; an operation goes to the session. */
    ExportPrompt.Input press(KeyEvent key) {
        ExportPrompt.Input input = prompt.handleKey(key);
        if (input instanceof ExportPrompt.Op op) {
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
    void apply(ExportPrompt.Op op) {
        try {
            prompt.show(
                    switch (op) {
                        case ExportPrompt.Op.Options options ->
                            session.setOptions(options.delimiter(), options.format(), options.indexedTerms());
                        case ExportPrompt.Op.Write write -> session.write(write.file());
                        case ExportPrompt.Op.Copy _ -> session.copy();
                    });
        } catch (RpcException e) {
            throw new AssertionError(e);
        }
    }
}
