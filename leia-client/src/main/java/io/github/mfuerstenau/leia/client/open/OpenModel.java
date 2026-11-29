package io.github.mfuerstenau.leia.client.open;

import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The model of the open prompt (ADR 0020, ADR 0021, ADR 0136): the path to open, the recently
 * opened paths, which {@link #browse} steps through like a shell's history, the {@code Directory} to
 * open with, whether a reader is opened, and why the last open failed. A frontend edits the path,
 * completes it and draws the prompt.
 *
 * <p>Not thread-safe: a frontend keeps it on its UI thread.
 */
public final class OpenModel {

    /**
     * While {@link #browse} steps through the recent paths: the path before the first step, and the
     * position among the recent paths other than that one.
     */
    private record Browsing(String typed, int position) {}

    private String path;
    private List<String> recent = List.of();
    private @Nullable Browsing browsing;
    private DirectoryImpl directory = DirectoryImpl.FS;
    private OpenMode mode = OpenMode.READER;
    private @Nullable String error;
    private boolean busy;

    public OpenModel(String path) {
        this.path = path;
    }

    /** The recently opened paths, newest first (ADR 0020). */
    public OpenModel withRecent(List<String> recent) {
        this.recent = List.copyOf(recent);
        return this;
    }

    public OpenModel withDirectory(DirectoryImpl directory) {
        this.directory = directory;
        return this;
    }

    public OpenModel withMode(OpenMode mode) {
        this.mode = mode;
        return this;
    }

    public String path() {
        return path;
    }

    /** The path as edited: another than before clears the error, and the history starts anew. */
    public void setPath(String path) {
        if (!path.equals(this.path)) {
            error = null;
            browsing = null;
        }
        this.path = path;
    }

    /** The path as completed: the history starts anew, and the error goes if it changed. */
    public void completed(String path) {
        browsing = null;
        if (!path.equals(this.path)) {
            error = null;
        }
        this.path = path;
    }

    public DirectoryImpl directory() {
        return directory;
    }

    public OpenMode mode() {
        return mode;
    }

    public @Nullable String error() {
        return error;
    }

    public boolean busy() {
        return busy;
    }

    /** The path is being opened. */
    public void setBusy() {
        busy = true;
        error = null;
    }

    /** Why the open failed; the path can be edited again. */
    public void setError(String error) {
        busy = false;
        this.error = error;
    }

    /**
     * Shows {@code error}, and that opening without a reader may still show the commits (ADR 0021),
     * unless this open was without one.
     */
    public void setErrorOfferingNoReader(String error) {
        setError(mode == OpenMode.READER ? error + "\n^N and Enter open it without a reader." : error);
    }

    /** The path to open, exactly as typed; empty for a blank one. */
    public Optional<String> submit() {
        return path.isBlank() ? Optional.empty() : Optional.of(path);
    }

    /** With a reader, or without one (ADR 0021). */
    public void toggleMode() {
        mode = mode == OpenMode.READER ? OpenMode.DIRECTORY_ONLY : OpenMode.READER;
    }

    /** The next {@code Directory}: fs, mmap, nio. */
    public void nextDirectory() {
        directory = switch (directory) {
            case FS -> DirectoryImpl.MMAP;
            case MMAP -> DirectoryImpl.NIO;
            case NIO -> DirectoryImpl.FS;
        };
    }

    /**
     * Steps to an older ({@code older}) or newer recent path, like a shell's history. The path that
     * was there before the first step is skipped, and a step past the newest brings it back. Returns
     * whether the path changed.
     */
    public boolean browse(boolean older) {
        String typed = browsing == null ? path : browsing.typed();
        Integer position = browsing == null ? null : browsing.position();
        List<String> entries =
                recent.stream().filter(each -> !each.equals(typed)).toList();
        Integer next = next(older, position, entries.size());
        boolean changed = false;
        if (position != null || next != null) {
            String text = next == null ? typed : entries.get(next);
            if (!text.equals(path)) {
                error = null;
                changed = true;
            }
            path = text;
        }
        browsing = next == null ? null : new Browsing(typed, next);
        return changed;
    }

    /** Whether there is a recent path to step to: one other than the path, or a step already taken. */
    public boolean canBrowse() {
        return browsing != null || recent.stream().anyMatch(each -> !each.equals(path));
    }

    /** The position after {@code position} in {@code size} entries, or before it; null for the typed path. */
    private static @Nullable Integer next(boolean older, @Nullable Integer position, int size) {
        if (!older) {
            return position == null || position == 0 ? null : position - 1;
        }
        if (position != null) {
            return Math.min(position + 1, size - 1);
        }
        return size == 0 ? null : 0;
    }
}
