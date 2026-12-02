package io.github.mfuerstenau.leia.client.export;

import io.github.mfuerstenau.leia.client.values.IndexFormat;
import io.github.mfuerstenau.leia.client.values.Units;
import io.github.mfuerstenau.leia.protocol.app.export.ExportKind;
import io.github.mfuerstenau.leia.protocol.app.export.ExportView;
import io.github.mfuerstenau.leia.protocol.app.export.ExportWindowState;
import java.nio.file.Path;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/** Makes the export window's view from its model (ADR 0149), with the words of a running and a done export. */
final class ExportViews {

    private ExportViews() {}

    /**
     * The view of {@code model} as session {@code session}'s version {@code version}; a path in the
     * words is relative to {@code cwd} where it is below it.
     */
    static ExportView of(ExportModel model, long session, long version, @Nullable Path cwd) {
        ExportModel.State state = model.state();
        Long total = model.total();
        String error = model.error();
        return switch (model.kind()) {
            case ExportModel.Kind.Terms terms ->
                new ExportView(
                        session,
                        version,
                        ExportKind.TERMS,
                        Optional.of(terms.field()),
                        OptionalInt.empty(),
                        state(state),
                        model.file(),
                        Optional.of(terms.delimiter()),
                        Optional.of(terms.format()),
                        false,
                        false,
                        Optional.ofNullable(error),
                        model.asksToOverwrite(),
                        model.busy(),
                        model.termsWritten(),
                        Optional.empty(),
                        0,
                        OptionalLong.empty(),
                        state == ExportModel.State.RUNNING
                                ? Optional.of(
                                        "Exporting " + terms.field() + ": " + Units.count(model.termsWritten(), "term"))
                                : Optional.empty(),
                        Optional.ofNullable(model.writtenPath()),
                        state == ExportModel.State.DONE
                                ? Optional.of("Exported " + Units.count(model.termsWritten(), "term") + " to "
                                        + shown(model.writtenPath(), cwd))
                                : Optional.empty(),
                        Optional.empty());
            case ExportModel.Kind.Document document ->
                new ExportView(
                        session,
                        version,
                        ExportKind.DOCUMENT,
                        Optional.empty(),
                        OptionalInt.of(document.docId()),
                        state(state),
                        model.file(),
                        Optional.empty(),
                        Optional.empty(),
                        document.indexedTerms(),
                        document.rebuilds(),
                        Optional.ofNullable(error),
                        model.asksToOverwrite(),
                        model.busy(),
                        0,
                        Optional.ofNullable(model.documentState()),
                        model.scanned(),
                        total != null ? OptionalLong.of(total) : OptionalLong.empty(),
                        state == ExportModel.State.RUNNING
                                ? Optional.ofNullable(documentProgress(model, document.docId()))
                                : Optional.empty(),
                        Optional.ofNullable(model.writtenPath()),
                        state == ExportModel.State.DONE
                                ? Optional.of(documentDone(model, document.docId(), cwd))
                                : Optional.empty(),
                        Optional.ofNullable(model.copy()));
        };
    }

    /** Where a running document export is, in words: the rebuild's progress, or the write. */
    private static @Nullable String documentProgress(ExportModel model, int docId) {
        var at = model.documentState();
        if (at == null) {
            return null;
        }
        Long total = model.total();
        return switch (at) {
            case REBUILDING ->
                "Exporting doc " + docId + ": " + model.scanned() + (total != null ? "/" + total : "")
                        + " terms and points";
            case WRITING -> "Exporting doc " + docId + ": writing…";
            case LOADING, DONE -> null;
        };
    }

    /** What a document export wrote or copied, in words. */
    private static String documentDone(ExportModel model, int docId, @Nullable Path cwd) {
        String written = model.writtenPath();
        return written == null
                ? "Copied document " + docId + " as JSON, " + Units.size(model.copyBytes())
                : "Exported document " + docId + " to " + shown(written, cwd);
    }

    /** {@code path} as it would be typed: below the working directory, relative to it. */
    private static String shown(@Nullable String path, @Nullable Path cwd) {
        if (path == null) {
            return "";
        }
        return cwd == null ? path : IndexFormat.relative(cwd.toString(), path);
    }

    private static ExportWindowState state(ExportModel.State state) {
        return switch (state) {
            case FORM -> ExportWindowState.FORM;
            case STARTING -> ExportWindowState.STARTING;
            case RUNNING -> ExportWindowState.RUNNING;
            case DONE -> ExportWindowState.DONE;
            case FAILED -> ExportWindowState.FAILED;
        };
    }
}
