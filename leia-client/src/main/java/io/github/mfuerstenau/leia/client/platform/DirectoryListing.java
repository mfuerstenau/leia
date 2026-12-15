package io.github.mfuerstenau.leia.client.platform;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.StreamSupport;
import org.jspecify.annotations.Nullable;

/**
 * A folder of the client's machine, as a path browser lists it (ADR 0156): where a typed path leads,
 * and the folders and files in it.
 */
public final class DirectoryListing {

    /**
     * Where a typed path leads.
     *
     * @param dir the folder to list, absolute and normalized
     * @param name the last component typed, when it was no folder: the name a file to write is
     *     proposed under
     */
    public record Resolved(Path dir, @Nullable String name) {}

    /**
     * A typed path that leads nowhere to list: no path at all, such as a UNC host without its share
     * ({@code \\server}), or one whose root isn't there, such as a share that can't be reached or a
     * drive that isn't in.
     *
     * @param path the path as typed, or its root when that isn't there
     * @param invalid why it is no path, as Java says; {@code null} when its root isn't there
     */
    public record Unreachable(String path, @Nullable String invalid) {}

    /**
     * An entry of a folder.
     *
     * @param name its name
     * @param directory whether it is a folder; a link to one is one
     * @param hidden whether it is hidden
     * @param size a file's size in bytes; -1 for a folder
     * @param modified when it was last modified, in milliseconds since the epoch; -1 if unknown
     */
    public record Entry(String name, boolean directory, boolean hidden, long size, long modified) {}

    /**
     * A folder's entries.
     *
     * @param entries the folders, then the files, each by name
     * @param truncated whether there were more than those listed
     */
    public record Listing(List<Entry> entries, boolean truncated) {

        public Listing {
            entries = List.copyOf(entries);
        }
    }

    /** Folders first, then by name whatever the case, then by name. */
    private static final Comparator<Entry> ORDER = Comparator.comparing((Entry e) -> !e.directory())
            .thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(Entry::name);

    private DirectoryListing() {}

    /**
     * Where {@code typed} leads: the folder it names; else the folder it is in, with its last
     * component as the name; else the home, with that name too. A blank path is the home, {@code ~}
     * stands for it, and a relative path starts in the working folder.
     */
    public static Resolved resolve(String typed, @Nullable Path home) {
        Path fallback = (home != null ? home : Path.of("")).toAbsolutePath().normalize();
        String trimmed = typed.strip();
        if (trimmed.isEmpty()) {
            return new Resolved(fallback, null);
        }
        Path path;
        try {
            path = Path.of(PathCompletion.expandHome(trimmed, home))
                    .toAbsolutePath()
                    .normalize();
        } catch (InvalidPathException _) {
            return new Resolved(fallback, null);
        }
        if (Files.isDirectory(path)) {
            return new Resolved(path, null);
        }
        Path fileName = path.getFileName();
        String name = fileName == null ? null : fileName.toString();
        Path parent = path.getParent();
        if (parent != null && Files.isDirectory(parent)) {
            return new Resolved(parent, name);
        }
        return new Resolved(fallback, name);
    }

    /**
     * Why {@code typed} leads nowhere to list, or {@code null} when {@link #resolve} finds a folder for
     * it: a path that isn't one, or one below a root that isn't there. Any other path missing lists
     * the folder above it, or the home, as {@link #resolve} says.
     */
    public static @Nullable Unreachable unreachable(String typed, @Nullable Path home) {
        return unreachable(typed, home, Files::isDirectory);
    }

    static @Nullable Unreachable unreachable(String typed, @Nullable Path home, Predicate<Path> isDirectory) {
        String trimmed = typed.strip();
        if (trimmed.isEmpty()) {
            return null;
        }
        Path path;
        try {
            path = Path.of(PathCompletion.expandHome(trimmed, home)).toAbsolutePath();
        } catch (InvalidPathException e) {
            return new Unreachable(trimmed, e.getMessage());
        }
        Path root = path.getRoot();
        if (root != null && !isDirectory.test(root)) {
            return new Unreachable(root.toString(), null);
        }
        return null;
    }

    /**
     * The folders of {@code dir}, and the files whose name {@code file} accepts, in order; the hidden
     * ones only with {@code hidden}; at most {@code limit}.
     */
    public static Listing list(Path dir, Predicate<String> file, boolean hidden, int limit) throws IOException {
        List<Entry> entries = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path path : stream) {
                Entry entry = entry(path, file);
                if (entry != null && (hidden || !entry.hidden())) {
                    entries.add(entry);
                }
            }
        }
        entries.sort(ORDER);
        boolean truncated = entries.size() > limit;
        return new Listing(truncated ? entries.subList(0, limit) : entries, truncated);
    }

    /** The roots of the file system: {@code /}, or a drive each on Windows. */
    public static List<String> roots() {
        return StreamSupport.stream(
                        FileSystems.getDefault().getRootDirectories().spliterator(), false)
                .map(Path::toString)
                .toList();
    }

    /**
     * The roots of the file system with {@code dir}'s own, where it isn't one of them: a UNC share
     * ({@code \\server\share\}), which Java lists no roots of.
     */
    public static List<String> roots(Path dir) {
        Path root = dir.getRoot();
        return withRoot(roots(), root == null ? null : root.toString());
    }

    static List<String> withRoot(List<String> roots, @Nullable String root) {
        if (root == null || roots.contains(root)) {
            return roots;
        }
        List<String> all = new ArrayList<>(roots);
        all.add(root);
        return List.copyOf(all);
    }

    /** A folder, or a file that {@code file} accepts; links followed, a broken one left out. */
    private static @Nullable Entry entry(Path path, Predicate<String> file) {
        Path fileName = path.getFileName();
        if (fileName == null) {
            return null;
        }
        String name = fileName.toString();
        BasicFileAttributes attributes;
        try {
            attributes = Files.readAttributes(path, BasicFileAttributes.class);
        } catch (IOException _) {
            return null;
        }
        boolean hidden = hidden(path, name);
        long modified = attributes.lastModifiedTime().toMillis();
        if (attributes.isDirectory()) {
            return new Entry(name, true, hidden, -1, modified);
        }
        if (attributes.isRegularFile() && file.test(name)) {
            return new Entry(name, false, hidden, attributes.size(), modified);
        }
        return null;
    }

    /** A name with a leading {@code .}, or what the system hides, such as on Windows. */
    private static boolean hidden(Path path, String name) {
        if (name.startsWith(".")) {
            return true;
        }
        try {
            return Files.isHidden(path);
        } catch (IOException _) {
            return false;
        }
    }
}
