package io.github.mfuerstenau.leia.client.open;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.open.OpenWindowState;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The model of the open window (ADR 0020, ADR 0021, ADR 0136, ADR 0150): the path to open, the
 * recently opened paths, which {@link #browse} steps through like a shell's history, the {@code
 * Directory} to open with, whether a reader is opened, where the open is, and why the last one
 * failed. A frontend edits the path, completes it and draws the window.
 *
 * <p>Not thread-safe: its session keeps it on the client's thread.
 */
public final class OpenModel {

    /** The failures of an open with a reader after which one without may still show the commits (ADR 0021, ADR 0044). */
    private static final Set<ErrorCode> NO_READER_HELPS =
            Set.of(ErrorCode.CORRUPT_INDEX, ErrorCode.MISSING_CODEC, ErrorCode.MISSING_RUNTIME);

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
    private OpenWindowState state = OpenWindowState.FORM;
    private @Nullable Message error;
    private @Nullable ErrorCode errorCode;
    private boolean offerNoReader;
    private boolean indexClosed;
    private @Nullable OpenIndexResult opened;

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

    public List<String> recent() {
        return recent;
    }

    public DirectoryImpl directory() {
        return directory;
    }

    public OpenMode mode() {
        return mode;
    }

    public OpenWindowState state() {
        return state;
    }

    /** Why the last open of {@link #path} failed; null if it didn't, or the path changed since. */
    public @Nullable Message error() {
        return error;
    }

    public @Nullable ErrorCode errorCode() {
        return errorCode;
    }

    /** Whether opening {@link #path} without a reader may still show its commits (ADR 0021). */
    public boolean offerNoReader() {
        return offerNoReader;
    }

    /** Whether the last open closed the index again, whose statistics couldn't be read: none is open. */
    public boolean indexClosed() {
        return indexClosed;
    }

    /** What was opened; null before. */
    public @Nullable OpenIndexResult opened() {
        return opened;
    }

    /** The path as the frontend has it: another than before clears the error, and the history starts anew. */
    private void setPath(String path) {
        if (!path.equals(this.path)) {
            clearError();
            browsing = null;
        }
        this.path = path;
    }

    private void clearError() {
        error = null;
        errorCode = null;
        offerNoReader = false;
    }

    /** The {@code Directory} and whether a reader is opened, each absolute, null unchanged; only in the form. */
    public void setOptions(@Nullable DirectoryImpl directory, @Nullable OpenMode mode) {
        if (state != OpenWindowState.FORM) {
            return;
        }
        if (directory != null) {
            this.directory = directory;
        }
        if (mode != null) {
            this.mode = mode;
        }
    }

    /**
     * Opens {@code path}, exactly as typed; only in the form, and not for a blank path. Returns the
     * path to open, or empty if nothing opens.
     */
    public Optional<String> open(String path) {
        if (state != OpenWindowState.FORM || path.isBlank()) {
            return Optional.empty();
        }
        setPath(path);
        clearError();
        indexClosed = false;
        state = OpenWindowState.OPENING;
        return Optional.of(path);
    }

    /**
     * The open failed as {@code error}, with {@code code}; back to the form, where the path can be
     * edited again. If {@code indexClosed}, it opened, but its statistics couldn't be read, so that it
     * was closed again: then a reader wasn't the problem.
     */
    public void failed(Message error, ErrorCode code, boolean indexClosed) {
        state = OpenWindowState.FORM;
        this.error = error;
        this.errorCode = code;
        this.indexClosed = indexClosed;
        this.offerNoReader = !indexClosed && mode == OpenMode.READER && NO_READER_HELPS.contains(code);
    }

    /** The path is open, as {@code result} says. */
    public void opened(OpenIndexResult result) {
        state = OpenWindowState.OPENED;
        opened = result;
    }

    /**
     * Steps to an older ({@code older}) or newer recent path, like a shell's history; only in the
     * form. {@code typed} is the frontend's path: if it isn't {@link #path}, the history starts anew
     * from it. The path that was there before the first step is skipped, and a step past the newest
     * brings it back.
     */
    public void browse(boolean older, String typed) {
        if (state != OpenWindowState.FORM) {
            return;
        }
        setPath(typed);
        String before = browsing == null ? path : browsing.typed();
        Integer position = browsing == null ? null : browsing.position();
        List<String> entries =
                recent.stream().filter(each -> !each.equals(before)).toList();
        Integer next = next(older, position, entries.size());
        if (position != null || next != null) {
            String text = next == null ? before : entries.get(next);
            if (!text.equals(path)) {
                clearError();
            }
            path = text;
        }
        browsing = next == null ? null : new Browsing(before, next);
    }

    /** Forgets the recent paths, in any state: the path stays as it is, and the steps through them end. */
    public void clearRecent() {
        recent = List.of();
        browsing = null;
    }

    /** Forgets one recent path, in any state: the path stays as it is, and the steps start anew from it. */
    public void forgetRecent(String forgotten) {
        recent = recent.stream().filter(each -> !each.equals(forgotten)).toList();
        browsing = null;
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
