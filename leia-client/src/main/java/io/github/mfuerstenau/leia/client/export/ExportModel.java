package io.github.mfuerstenau.leia.client.export;

import io.github.mfuerstenau.leia.client.platform.PathCompletion;
import io.github.mfuerstenau.leia.protocol.terms.StartExportTermsParams;
import io.github.mfuerstenau.leia.protocol.terms.TermDelimiter;
import io.github.mfuerstenau.leia.protocol.terms.TermExportFormat;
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
 * The model of the export prompts (ADR 0022, ADR 0030, ADR 0136): of the terms of a field, which
 * the backend writes to a file with a delimiter and a format, and of a document as JSON, which the
 * frontend writes, with its indexed terms and points rebuilt or not. It resolves the typed path,
 * asks before overwriting a file that exists, and never lets a document be written into an index
 * (hard rule 1). A frontend edits the file and draws the prompt.
 *
 * <p>Not thread-safe: a frontend keeps it on its UI thread.
 */
public final class ExportModel {

    private static final DateTimeFormatter FILE_TIME =
            DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC);

    /** The export a prompt asks for. */
    public sealed interface Request {

        /** The terms of a field, written by the backend (ADR 0022). */
        record Terms(StartExportTermsParams params) implements Request {}

        /** A document as JSON, written by the frontend (ADR 0030), with its indexed terms rebuilt if {@code indexedTerms}. */
        record Document(int docId, boolean indexedTerms, Target target) implements Request {}
    }

    /** Where a document export goes. */
    public sealed interface Target {

        /** This absolute file, which exists if {@code overwrite}. */
        record File(String path, boolean overwrite) implements Target {}

        /** The clipboard. */
        record Clipboard() implements Target {}
    }

    /** What is exported, and the prompt's choices for it. */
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

    /** Why the last export couldn't start, or that the file exists; or null. */
    private @Nullable String error;

    /** The file that the prompt said exists: a submit of it again overwrites it. Or null. */
    private @Nullable String overwrite;

    private boolean busy;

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

    /** The file as typed. */
    public String file() {
        return file;
    }

    /** The file as typed now; another than before clears the error and the question. */
    public void setFile(String file) {
        if (!file.equals(this.file)) {
            error = null;
            overwrite = null;
        }
        this.file = file;
    }

    public @Nullable String error() {
        return error;
    }

    /** Whether the error is the question whether to overwrite the file. */
    public boolean asksToOverwrite() {
        return overwrite != null;
    }

    public boolean busy() {
        return busy;
    }

    /** The export is being started. */
    public void setBusy() {
        busy = true;
    }

    /** Why the export couldn't start; the prompt can be edited again. */
    public void setError(String error) {
        busy = false;
        overwrite = null;
        this.error = error;
    }

    /** The next delimiter of the terms, or the indexed terms on or off where the index rebuilds them. */
    public void nextOption() {
        kind = switch (kind) {
            case Kind.Terms terms ->
                new Kind.Terms(
                        terms.field(),
                        switch (terms.delimiter()) {
                            case TAB -> TermDelimiter.COMMA;
                            case COMMA -> TermDelimiter.SPACE;
                            case SPACE -> TermDelimiter.TAB;
                        },
                        terms.format());
            case Kind.Document document ->
                new Kind.Document(
                        document.docId(),
                        document.rebuilds() && !document.indexedTerms(),
                        document.indexDirs(),
                        document.rebuilds());
        };
    }

    /** The other format of the terms: Luke's, or full; nothing for a document. */
    public void toggleFormat() {
        if (kind instanceof Kind.Terms terms) {
            kind = new Kind.Terms(
                    terms.field(),
                    terms.delimiter(),
                    terms.format() == TermExportFormat.LUKE ? TermExportFormat.FULL : TermExportFormat.LUKE);
        }
    }

    /** The document to the clipboard; empty for the terms, which only go to a file. */
    public Optional<Request> toClipboard() {
        return kind instanceof Kind.Document document
                ? Optional.of(new Request.Document(document.docId(), document.indexedTerms(), new Target.Clipboard()))
                : Optional.empty();
    }

    /**
     * The export to the typed file, or first the question whether to overwrite it; empty, with the
     * {@link #error}, if it can't go there. A document isn't written where it mustn't be.
     */
    public Optional<Request> submit() {
        if (file.isBlank()) {
            return Optional.empty();
        }
        Path path;
        try {
            Path typed = Path.of(PathCompletion.expandHome(file.strip(), home));
            path = cwd != null && !typed.isAbsolute() ? cwd.resolve(typed) : typed;
        } catch (InvalidPathException e) {
            overwrite = null;
            error = "Not a path: " + e.getMessage();
            return Optional.empty();
        }
        String shown = path.toString();
        if (kind instanceof Kind.Document document) {
            Optional<String> refused = DocumentExport.checkTarget(path, true, document.indexDirs());
            if (refused.isPresent()) {
                overwrite = null;
                error = refused.get();
                return Optional.empty();
            }
        }
        boolean exists = Files.exists(path, LinkOption.NOFOLLOW_LINKS);
        if (exists && !shown.equals(overwrite)) {
            error = "File exists: " + shown + ". ⏎ again overwrites it.";
            overwrite = shown;
            return Optional.empty();
        }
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

    /** A delimiter of the terms in words. */
    public static String delimiterName(TermDelimiter delimiter) {
        return switch (delimiter) {
            case TAB -> "tab";
            case COMMA -> "comma";
            case SPACE -> "space";
        };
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
