package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.client.export.DocumentExport;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.platform.DefaultJars;
import io.github.mfuerstenau.leia.client.platform.DirectoryListing;
import io.github.mfuerstenau.leia.client.platform.IndexFolders;
import io.github.mfuerstenau.leia.client.platform.PathCompletion;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.paths.CompletePathParams;
import io.github.mfuerstenau.leia.protocol.app.paths.CompletePathResult;
import io.github.mfuerstenau.leia.protocol.app.paths.CreateDirectoryParams;
import io.github.mfuerstenau.leia.protocol.app.paths.CreateDirectoryResult;
import io.github.mfuerstenau.leia.protocol.app.paths.DirectoryEntry;
import io.github.mfuerstenau.leia.protocol.app.paths.ListDirectoryParams;
import io.github.mfuerstenau.leia.protocol.app.paths.ListDirectoryResult;
import io.github.mfuerstenau.leia.protocol.app.paths.PathCandidate;
import io.github.mfuerstenau.leia.protocol.app.paths.PathFileKind;
import java.io.File;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * The methods {@code completePath} (ADR 0147), {@code listDirectory} and {@code createDirectory}
 * (ADR 0156): paths on the client's machine, completed as the TUI completes them with {@link
 * PathCompletion}, listed and made for a frontend's own path browser.
 */
final class PathsHandler {

    /** The most entries a listing holds: a folder of more is cut, and says so. */
    static final int LIMIT = 5_000;

    private PathsHandler() {}

    /** {@code params}' path completed, {@code ~} standing for {@code home}. */
    static CompletePathResult complete(CompletePathParams params, @Nullable Path home) {
        PathCompletion.Completion completion =
                PathCompletion.completeWithFiles(params.input(), home, files(params.files()));
        return new CompletePathResult(
                completion.input(),
                completion.base(),
                completion.candidates().stream()
                        .map(candidate -> new PathCandidate(candidate.name(), candidate.directory(), candidate.text()))
                        .toList());
    }

    /** The folder that {@code params}' path leads to, listed; {@code ~} standing for {@code home}. */
    static ListDirectoryResult list(ListDirectoryParams params, @Nullable Path home) {
        DirectoryListing.Unreachable unreachable = DirectoryListing.unreachable(params.path(), home);
        if (unreachable != null) {
            Message error = unreachable.invalid() == null
                    ? Messages.of("client-paths-no-folder", Arg.text("path", unreachable.path()))
                    : Messages.of("client-path-invalid", Arg.text("reason", unreachable.invalid()));
            return new ListDirectoryResult(
                    unreachable.path(),
                    Optional.empty(),
                    Optional.empty(),
                    List.of(),
                    false,
                    DirectoryListing.roots(),
                    Optional.ofNullable(home).map(Path::toString),
                    Optional.of(error));
        }
        DirectoryListing.Resolved resolved = DirectoryListing.resolve(params.path(), home);
        Path dir = resolved.dir();
        List<DirectoryEntry> entries = List.of();
        boolean truncated = false;
        Optional<Message> error = Optional.empty();
        try {
            DirectoryListing.Listing listing =
                    DirectoryListing.list(dir, files(params.files()), params.hidden(), LIMIT);
            entries = listing.entries().stream().map(PathsHandler::entry).toList();
            truncated = listing.truncated();
        } catch (IOException e) {
            error = Optional.of(Messages.of(
                    "client-paths-cannot-list", Arg.text("path", dir.toString()), DocumentExport.reason(e)));
        }
        return new ListDirectoryResult(
                dir.toString(),
                Optional.ofNullable(resolved.name()),
                Optional.ofNullable(dir.getParent()).map(Path::toString),
                entries,
                truncated,
                DirectoryListing.roots(dir),
                Optional.ofNullable(home).map(Path::toString),
                error);
    }

    /**
     * The folder {@code params} names, created; {@code ~} standing for {@code home}. Refused in or
     * below a folder of {@code indexDirs}, the open index's, which leia never changes.
     */
    static CreateDirectoryResult createDirectory(
            CreateDirectoryParams params, @Nullable Path home, List<String> indexDirs) {
        String name = params.name();
        if (name.isBlank()
                || name.equals(".")
                || name.equals("..")
                || name.indexOf('/') >= 0
                || name.indexOf(File.separatorChar) >= 0) {
            return CreateDirectoryResult.refused(Messages.of("client-paths-bad-name", Arg.text("name", name)));
        }
        Path parent;
        Path target;
        try {
            parent = Path.of(PathCompletion.expandHome(params.parent(), home));
            target = parent.resolve(name).normalize();
        } catch (InvalidPathException _) {
            return CreateDirectoryResult.refused(Messages.of("client-paths-bad-name", Arg.text("name", name)));
        }
        if (!parent.isAbsolute() || !Files.isDirectory(parent)) {
            return CreateDirectoryResult.refused(
                    Messages.of("client-paths-no-folder", Arg.text("path", params.parent())));
        }
        try {
            Optional<String> indexDir = IndexFolders.containing(parent.toRealPath(), indexDirs);
            if (indexDir.isPresent()) {
                return CreateDirectoryResult.refused(
                        Messages.of("client-paths-index-folder", Arg.text("path", indexDir.get())));
            }
            if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                return exists(target);
            }
            Files.createDirectory(target);
        } catch (FileAlreadyExistsException _) {
            return exists(target);
        } catch (IOException e) {
            return CreateDirectoryResult.refused(Messages.of(
                    "client-paths-cannot-create", Arg.text("path", target.toString()), DocumentExport.reason(e)));
        }
        return CreateDirectoryResult.created(target.toString());
    }

    private static CreateDirectoryResult exists(Path target) {
        return CreateDirectoryResult.refused(Messages.of("client-paths-exists", Arg.text("path", target.toString())));
    }

    /** The files a kind accepts besides the folders; none without one. */
    private static Predicate<String> files(Optional<PathFileKind> kind) {
        return kind.<Predicate<String>>map(k -> switch (k) {
                    case JAR -> DefaultJars::isJarName;
                    case ALL -> name -> true;
                })
                .orElse(name -> false);
    }

    private static DirectoryEntry entry(DirectoryListing.Entry entry) {
        return new DirectoryEntry(
                entry.name(),
                entry.directory(),
                entry.hidden(),
                entry.size() < 0 ? OptionalLong.empty() : OptionalLong.of(entry.size()),
                entry.modified() < 0 ? OptionalLong.empty() : OptionalLong.of(entry.modified()));
    }
}
