package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.client.platform.DefaultJars;
import io.github.mfuerstenau.leia.client.platform.PathCompletion;
import io.github.mfuerstenau.leia.protocol.app.paths.CompletePathParams;
import io.github.mfuerstenau.leia.protocol.app.paths.CompletePathResult;
import io.github.mfuerstenau.leia.protocol.app.paths.PathCandidate;
import java.nio.file.Path;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * The method {@code completePath} (ADR 0147): a typed path completed on the client's machine, as the
 * TUI completes it with {@link PathCompletion}, for a frontend in another process.
 */
final class PathsHandler {

    private PathsHandler() {}

    /** {@code params}' path completed, {@code ~} standing for {@code home}. */
    static CompletePathResult complete(CompletePathParams params, @Nullable Path home) {
        Predicate<String> files = params.files()
                .<Predicate<String>>map(kind -> switch (kind) {
                    case JAR -> DefaultJars::isJarName;
                })
                .orElse(name -> false);
        PathCompletion.Completion completion = PathCompletion.completeWithFiles(params.input(), home, files);
        return new CompletePathResult(
                completion.input(),
                completion.base(),
                completion.candidates().stream()
                        .map(candidate -> new PathCandidate(candidate.name(), candidate.directory(), candidate.text()))
                        .toList());
    }
}
