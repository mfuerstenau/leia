package io.github.mfuerstenau.leia.client.export;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.platform.PathCompletion;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.export.DocumentExportState;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.terms.ExportTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetExportTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.StartExportTermsParams;
import io.github.mfuerstenau.leia.protocol.terms.TermDelimiter;
import io.github.mfuerstenau.leia.protocol.terms.TermExportFormat;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The model of the export window (ADR 0022, ADR 0030, ADR 0136, ADR 0149): of the terms of a field,
 * which the server writes to a file with a delimiter and a format, and of a document as JSON, which
 * the client writes or hands out for the clipboard, with its indexed terms and points rebuilt or not.
 * It resolves the typed file, asks before overwriting one that exists, never lets a document be
 * written into an index (hard rule 1), and follows the export as it runs. Its session performs the
 * requests; a frontend edits the file and draws the window.
 *
 * <p>Not thread-safe: its session keeps it on the client's thread.
 */
public final class ExportModel {

    /** Why a running export stopped when the index was reopened. */
    public static final Message REOPENED = Messages.of("client-export-reopened");

    private static final DateTimeFormatter FILE_TIME =
            DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC);

    /** Where the window is. */
    public enum State {
        /** The file and the options. */
        FORM,
        /** Asked to start, not far enough to leave the prompt: a failure goes back to the form. */
        STARTING,
        /** The terms job runs, or the document's rebuild has begun. */
        RUNNING,
        /** Written or copied. */
        DONE,
        /** The running export failed or was stopped by a reopen. */
        FAILED
    }

    /** What the session is to do. */
    public sealed interface Request {

        /** Start the terms export, a job of the server (ADR 0022). */
        record Terms(StartExportTermsParams params) implements Request {}

        /** Start the export of a document (ADR 0030), with its indexed terms rebuilt if {@code indexedTerms}. */
        record Document(int docId, boolean indexedTerms, Target target) implements Request {}

        /** Cancel the server's terms job {@code jobId}. */
        record CancelTerms(long jobId) implements Request {}

        /** Cancel the document's export. */
        record CancelDocument() implements Request {}
    }

    /** Where a document export goes. */
    public sealed interface Target {

        /** This absolute file, which exists if {@code overwrite}. */
        record File(String path, boolean overwrite) implements Target {}

        /** The clipboard. */
        record Clipboard() implements Target {}
    }

    /** What is exported, and the choices for it. */
    public sealed interface Kind {

        /** The terms of a field. */
        record Terms(String field, TermDelimiter delimiter, TermExportFormat format) implements Kind {}

        /**
         * A document.
         *
         * @param indexDirs the index directories of the open path, opened or skipped, which it never writes to
         * @param rebuilds whether the index can rebuild the indexed terms, so that they can be switched
         */
        record Document(int docId, boolean indexedTerms, List<String> indexDirs, boolean rebuilds) implements Kind {}
    }

    private Kind kind;
    private String file;
    private final @Nullable Path home;
    private final @Nullable Path cwd;
    private State state = State.FORM;

    /** In the form, why the last export couldn't start, or that the file exists; once failed, why. Or null. */
    private @Nullable Message error;

    /** The file that the form said exists: a submit of it again overwrites it. Or null. */
    private @Nullable String overwrite;

    /** The server's terms job, while it runs; or null. */
    private @Nullable Long termsJob;

    private long termsWritten;
    private @Nullable DocumentExportState documentState;
    private long scanned;
    private @Nullable Long total;
    private @Nullable String writtenPath;

    /** Whether the export goes to a file of the client's own, for the frontend to read (ADR 0158). */
    private boolean streamed;

    /** The bytes of the streamed export, once done; or null. */
    private @Nullable Long streamedSize;

    /** The JSON of a document for the clipboard, until it was handed out; or null. */
    private @Nullable String copy;

    private long copyBytes;

    private ExportModel(Kind kind, String file, @Nullable Path home, @Nullable Path cwd) {
        this.kind = kind;
        this.file = file;
        this.home = home;
        this.cwd = cwd;
    }

    /**
     * The export of the terms of {@code field}, to {@code terms_<field>_<UTC time>.out} at first; a
     * path is resolved with {@code ~} as {@code home} and against {@code cwd}.
     */
    public static ExportModel terms(String field, @Nullable Path home, @Nullable Path cwd) {
        return new ExportModel(
                new Kind.Terms(field, TermDelimiter.TAB, TermExportFormat.LUKE),
                defaultFile(field, System.currentTimeMillis()),
                home,
                cwd);
    }

    /**
     * The export of document {@code docId}, to {@code doc-<id>.json} at first, with its indexed terms
     * rebuilt if the index {@code rebuilds} them; otherwise they stay off (ADR 0044). It never writes
     * into {@code indexDirs}.
     */
    public static ExportModel document(
            int docId, List<String> indexDirs, boolean rebuilds, @Nullable Path home, @Nullable Path cwd) {
        return new ExportModel(
                new Kind.Document(docId, rebuilds, List.copyOf(indexDirs), rebuilds),
                DocumentExport.defaultFile(docId),
                home,
                cwd);
    }

    public Kind kind() {
        return kind;
    }

    /** The file: the default, or as the frontend sent it last. */
    public String file() {
        return file;
    }

    public State state() {
        return state;
    }

    public @Nullable Message error() {
        return error;
    }

    /** Whether the error is the question whether to overwrite the file. */
    public boolean asksToOverwrite() {
        return overwrite != null;
    }

    /** Whether the export is being started. */
    public boolean busy() {
        return state == State.STARTING;
    }

    /** The server's terms job while it runs; else null. */
    public @Nullable Long termsJob() {
        return termsJob;
    }

    /** Whether a document export is to be followed: it was started, and hasn't ended. */
    public boolean documentRunning() {
        return kind instanceof Kind.Document && (state == State.STARTING || state == State.RUNNING);
    }

    public long termsWritten() {
        return termsWritten;
    }

    public @Nullable DocumentExportState documentState() {
        return documentState;
    }

    public long scanned() {
        return scanned;
    }

    public @Nullable Long total() {
        return total;
    }

    /** The file written, once done; null for a copy. */
    public @Nullable String writtenPath() {
        return writtenPath;
    }

    /** Whether the export that starts, runs or was done last goes to a file of the client's own (ADR 0158). */
    public boolean streamed() {
        return streamed;
    }

    /** The bytes of the streamed export, once it is done and its size known; else null. */
    public @Nullable Long streamedSize() {
        return streamedSize;
    }

    /** The streamed export that is done has {@code size} bytes to read. */
    public void streamedDone(long size) {
        if (state == State.DONE && streamed) {
            streamedSize = size;
        }
    }

    /** The streamed export that is done can't be read, as {@code why} says: it failed after all. */
    public void streamLost(Message why) {
        if (state == State.DONE && streamed) {
            state = State.FAILED;
            error = why;
            streamed = false;
            streamedSize = null;
        }
    }

    /** The JSON for the clipboard, once copied and until {@link #copyTaken}; else null. */
    public @Nullable String copy() {
        return copy;
    }

    /** The size of the JSON copied, in UTF-8. */
    public long copyBytes() {
        return copyBytes;
    }

    /** The JSON for the clipboard was handed out: no view carries it again. */
    public void copyTaken() {
        copy = null;
    }

    /**
     * The options, each absolute, a null one unchanged; only in the form. The indexed terms stay off
     * where the index can't rebuild them.
     */
    public void setOptions(
            @Nullable TermDelimiter delimiter, @Nullable TermExportFormat format, @Nullable Boolean indexedTerms) {
        if (state != State.FORM) {
            return;
        }
        kind = switch (kind) {
            case Kind.Terms terms ->
                new Kind.Terms(
                        terms.field(),
                        delimiter != null ? delimiter : terms.delimiter(),
                        format != null ? format : terms.format());
            case Kind.Document document ->
                new Kind.Document(
                        document.docId(),
                        document.rebuilds() && (indexedTerms != null ? indexedTerms : document.indexedTerms()),
                        document.indexDirs(),
                        document.rebuilds());
        };
    }

    /** The document to the clipboard; only in the form, and empty for the terms, which only go to a file. */
    public Optional<Request> toClipboard() {
        if (state != State.FORM || !(kind instanceof Kind.Document document)) {
            return Optional.empty();
        }
        starting();
        return Optional.of(new Request.Document(document.docId(), document.indexedTerms(), new Target.Clipboard()));
    }

    /**
     * The export into {@code file}, a file of the client's own that a frontend on another machine
     * reads (ADR 0158), which it overwrites; only in the form.
     */
    public Optional<Request> stream(String file) {
        if (state != State.FORM) {
            return Optional.empty();
        }
        starting();
        streamed = true;
        return Optional.of(
                switch (kind) {
                    case Kind.Terms terms ->
                        new Request.Terms(new StartExportTermsParams(
                                terms.field(),
                                file,
                                Optional.of(terms.delimiter()),
                                Optional.of(true),
                                Optional.of(terms.format())));
                    case Kind.Document document ->
                        new Request.Document(document.docId(), document.indexedTerms(), new Target.File(file, true));
                });
    }

    /** In the form, the export can't start, as {@code why} says. */
    public void refuse(Message why) {
        if (state == State.FORM) {
            error = why;
            overwrite = null;
        }
    }

    /**
     * The export to {@code typed}, or first the question whether to overwrite it; empty, with the
     * {@link #error}, if it can't go there; only in the form. Another file than before drops the
     * error and the question. A document isn't written where it mustn't be.
     */
    public Optional<Request> submit(String typed) {
        if (state != State.FORM) {
            return Optional.empty();
        }
        if (!typed.equals(file)) {
            error = null;
            overwrite = null;
        }
        file = typed;
        if (typed.isBlank()) {
            return Optional.empty();
        }
        Path path;
        try {
            Path given = Path.of(PathCompletion.expandHome(typed.strip(), home));
            path = cwd != null && !given.isAbsolute() ? cwd.resolve(given) : given;
        } catch (InvalidPathException e) {
            overwrite = null;
            error = Messages.of("client-path-invalid", Arg.text("reason", String.valueOf(e.getMessage())));
            return Optional.empty();
        }
        String shown = path.toString();
        if (kind instanceof Kind.Document document) {
            Optional<Message> refused = DocumentExport.checkTarget(path, true, document.indexDirs());
            if (refused.isPresent()) {
                overwrite = null;
                error = refused.get();
                return Optional.empty();
            }
        }
        boolean exists = Files.exists(path, LinkOption.NOFOLLOW_LINKS);
        if (exists && !shown.equals(overwrite)) {
            error = DocumentExport.fileExists(shown);
            overwrite = shown;
            return Optional.empty();
        }
        starting();
        return Optional.of(
                switch (kind) {
                    case Kind.Terms terms ->
                        new Request.Terms(new StartExportTermsParams(
                                terms.field(),
                                shown,
                                Optional.of(terms.delimiter()),
                                Optional.of(exists),
                                Optional.of(terms.format())));
                    case Kind.Document document ->
                        new Request.Document(document.docId(), document.indexedTerms(), new Target.File(shown, exists));
                });
    }

    private void starting() {
        state = State.STARTING;
        error = null;
        overwrite = null;
        termsWritten = 0;
        writtenPath = null;
        streamed = false;
        streamedSize = null;
        documentState = null;
        scanned = 0;
        total = null;
    }

    /** The server's terms job runs; one that started for an export no longer starting is to be cancelled. */
    public Optional<Request> termsStarted(long jobId) {
        if (state != State.STARTING || !(kind instanceof Kind.Terms)) {
            return Optional.of(new Request.CancelTerms(jobId));
        }
        state = State.RUNNING;
        termsJob = jobId;
        return Optional.empty();
    }

    /** How far terms job {@code jobId} is, or what it wrote. */
    public void termsProgress(long jobId, GetExportTermsResult result) {
        if (state != State.RUNNING || termsJob == null || termsJob != jobId) {
            return;
        }
        termsWritten = result.termsWritten();
        Optional<ExportTermsResult> written = result.result();
        if (written.isPresent()) {
            termsWritten = written.get().terms();
            writtenPath = written.get().path();
            termsJob = null;
            state = State.DONE;
        }
    }

    /** How far the document export is: it runs once its rebuild has begun. Its failure is {@link #failed}. */
    public void documentProgress(ExportJob.Snapshot now) {
        if (!documentRunning()) {
            return;
        }
        scanned = now.scanned();
        total = now.total();
        switch (now.state()) {
            case LOADING -> documentState = DocumentExportState.LOADING;
            case REBUILDING -> {
                documentState = DocumentExportState.REBUILDING;
                state = State.RUNNING;
            }
            case WRITING -> documentState = DocumentExportState.WRITING;
            case DONE -> {
                documentState = DocumentExportState.DONE;
                state = State.DONE;
                Path path = now.path();
                writtenPath = path != null ? path.toString() : null;
                String text = now.text();
                copy = text;
                copyBytes = text != null ? text.getBytes(StandardCharsets.UTF_8).length : 0;
            }
            case FAILED, CANCELLED -> {
                // A failure comes through failed(), with its cause described; a cancel ended the export.
            }
        }
    }

    /**
     * The export failed: before it ran, the form shows why, and can start again; once it ran, it
     * ended.
     */
    public void failed(Message why) {
        switch (state) {
            case STARTING -> state = State.FORM;
            case RUNNING -> state = State.FAILED;
            case FORM, DONE, FAILED -> {
                return;
            }
        }
        termsJob = null;
        overwrite = null;
        error = why;
    }

    /**
     * Stops the export that starts or runs, which goes back to the form; returns what stops it, if
     * anything: a terms job that starts later is cancelled then.
     */
    public Optional<Request> cancel() {
        if (state != State.STARTING && state != State.RUNNING) {
            return Optional.empty();
        }
        Long job = termsJob;
        state = State.FORM;
        termsJob = null;
        if (kind instanceof Kind.Document) {
            return Optional.of(new Request.CancelDocument());
        }
        return job != null ? Optional.of(new Request.CancelTerms(job)) : Optional.empty();
    }

    /**
     * The index was reopened: an export that starts or runs stops, as {@link #REOPENED} says, and
     * what stops it is returned; the form takes whether the index {@code rebuilds} a document's
     * indexed terms now.
     */
    public Optional<Request> reopened(boolean rebuilds) {
        if (state == State.STARTING || state == State.RUNNING) {
            Optional<Request> cancel = cancel();
            state = State.FAILED;
            error = REOPENED;
            return cancel;
        }
        if (kind instanceof Kind.Document document) {
            kind = new Kind.Document(
                    document.docId(), rebuilds && document.indexedTerms(), document.indexDirs(), rebuilds);
        }
        return Optional.empty();
    }

    /**
     * {@code terms_<field>_<UTC time>.out}, as Luke names it, with every character of the field that
     * doesn't belong in a file name as {@code _}.
     */
    public static String defaultFile(String field, long millis) {
        StringBuilder name = new StringBuilder();
        field.codePoints()
                .forEach(c -> name.appendCodePoint(Character.isLetterOrDigit(c) || c == '-' || c == '.' ? c : '_'));
        return "terms_" + name + "_" + FILE_TIME.format(Instant.ofEpochMilli(millis)) + ".out";
    }
}
