package io.github.mfuerstenau.leia.client.export;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.values.IndexFormat;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.export.ExportKind;
import io.github.mfuerstenau.leia.protocol.app.export.ExportView;
import io.github.mfuerstenau.leia.protocol.app.export.ExportWindowState;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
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
        Message error = model.error();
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
                                ? Optional.of(Messages.of(
                                        "client-export-terms-running",
                                        Arg.text("field", terms.field()),
                                        Arg.number("terms", model.termsWritten())))
                                : Optional.empty(),
                        written(model),
                        state == ExportModel.State.DONE && !model.streamed()
                                ? Optional.of(Messages.of(
                                        "client-export-terms-done",
                                        Arg.number("terms", model.termsWritten()),
                                        Arg.text("path", shown(model.writtenPath(), cwd))))
                                : Optional.empty(),
                        Optional.empty(),
                        streamedSize(model));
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
                        written(model),
                        state == ExportModel.State.DONE && !model.streamed()
                                ? Optional.of(documentDone(model, document.docId(), cwd))
                                : Optional.empty(),
                        Optional.ofNullable(model.copy()),
                        streamedSize(model));
        };
    }

    /** The file written, which a streamed export's isn't: that is the client's own (ADR 0158). */
    private static Optional<String> written(ExportModel model) {
        return model.streamed() ? Optional.empty() : Optional.ofNullable(model.writtenPath());
    }

    /** The bytes to read of a streamed export that is done. */
    private static OptionalLong streamedSize(ExportModel model) {
        Long size = model.streamedSize();
        return model.state() == ExportModel.State.DONE && size != null ? OptionalLong.of(size) : OptionalLong.empty();
    }

    /** Where a running document export is, in words: the rebuild's progress, or the write. */
    private static @Nullable Message documentProgress(ExportModel model, int docId) {
        var at = model.documentState();
        if (at == null) {
            return null;
        }
        Long total = model.total();
        return switch (at) {
            case REBUILDING ->
                total != null
                        ? Messages.of(
                                "client-export-document-rebuilding-of",
                                doc(docId),
                                Arg.number("scanned", model.scanned()),
                                Arg.number("total", total))
                        : Messages.of(
                                "client-export-document-rebuilding",
                                doc(docId),
                                Arg.number("scanned", model.scanned()));
            case WRITING -> Messages.of("client-export-document-writing", doc(docId));
            case LOADING, DONE -> null;
        };
    }

    /** What a document export wrote or copied, in words. */
    private static Message documentDone(ExportModel model, int docId, @Nullable Path cwd) {
        String written = model.writtenPath();
        return written == null
                ? Messages.of("client-export-document-copied", doc(docId), Arg.size("size", model.copyBytes()))
                : Messages.of("client-export-document-exported", doc(docId), Arg.text("path", shown(written, cwd)));
    }

    /** A document's number, which is data, shown as it is. */
    private static Arg doc(int docId) {
        return Arg.text("doc", Integer.toString(docId));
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
