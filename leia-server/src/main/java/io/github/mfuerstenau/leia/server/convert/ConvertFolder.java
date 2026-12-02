package io.github.mfuerstenau.leia.server.convert;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * The folder a copy is written to (ADR 0134), checked before the job starts, and emptied again if
 * the job fails or is cancelled. It is the one place leia writes an index (AGENTS.md, hard rule 1),
 * so it must be new or empty, lie outside every index folder of the open path, and hold none; real
 * paths are compared, so a link into an index folder is caught.
 *
 * @param path the folder, absolute and normalized
 * @param existed whether it existed, empty, before the job; else the job made it
 */
record ConvertFolder(Path path, boolean existed) {

    private static final Logger LOG = Logger.getLogger(ConvertFolder.class.getName());

    /**
     * Checks {@code path} against {@code indexDirectories}, the opened and the skipped ones.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a path that isn't absolute, {@code
     *     OUTPUT_NOT_WRITABLE} for one the copy can't or mustn't go to
     */
    static ConvertFolder check(List<Path> indexDirectories, String path) throws RpcException {
        Path folder;
        try {
            folder = Path.of(path);
        } catch (InvalidPathException e) {
            throw new RpcException(ErrorCode.INVALID_PARAMS, "Invalid params: not a path: " + path, e);
        }
        if (!folder.isAbsolute()) {
            throw new RpcException(ErrorCode.INVALID_PARAMS, "Invalid params: the path must be absolute: " + path);
        }
        folder = folder.normalize();
        Path parent = folder.getParent();
        if (parent == null || !Files.isDirectory(parent)) {
            throw refused("No such folder: " + parent);
        }
        if (Files.isSymbolicLink(folder)) {
            throw refused("Not writing through a symbolic link: " + folder);
        }
        boolean existed = Files.exists(folder, LinkOption.NOFOLLOW_LINKS);
        if (existed && !Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) {
            throw refused("Not a folder: " + folder);
        }
        if (existed && !isEmpty(folder)) {
            throw refused("The folder isn't empty: " + folder);
        }
        Path real;
        try {
            real = existed ? folder.toRealPath() : parent.toRealPath().resolve(folder.getFileName());
        } catch (IOException e) {
            throw refused("Cannot resolve " + folder + ": " + e.getMessage());
        }
        for (Path dir : indexDirectories) {
            Path index = realPath(dir);
            if (real.startsWith(index)) {
                throw refused("Not writing into the index folder " + dir + ": leia never changes an index");
            }
            if (index.startsWith(real)) {
                throw refused("The folder holds the index folder " + dir + ": the copy needs a folder of its own");
            }
        }
        return new ConvertFolder(folder, existed);
    }

    private static boolean isEmpty(Path folder) throws RpcException {
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder)) {
            return !files.iterator().hasNext();
        } catch (IOException e) {
            throw refused("Cannot read the folder " + folder + ": " + e.getMessage());
        }
    }

    private static Path realPath(Path dir) {
        try {
            return dir.toRealPath();
        } catch (IOException _) {
            return dir.toAbsolutePath().normalize();
        }
    }

    private static RpcException refused(String message) {
        return new RpcException(ErrorCode.OUTPUT_NOT_WRITABLE, message);
    }

    /**
     * Removes what the job wrote: everything in the folder, which was empty before, and the folder
     * itself if the job made it. Links are removed, never followed. A failure is logged.
     */
    void clean() {
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (Stream<Path> files = Files.walk(path)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                if (!file.equals(path) || !existed) {
                    Files.deleteIfExists(file);
                }
            }
        } catch (IOException e) {
            LOG.log(Level.WARNING, e, () -> "Cannot remove the unfinished copy in " + path);
        }
    }
}
