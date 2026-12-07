package io.github.mfuerstenau.leia.client.convert;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPart;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPhase;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarning;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * How a copy of an index is worded (ADR 0134, ADR 0136), as messages (ADR 0155 §6): alike by {@code
 * --convert} on the command line, in English, and in a frontend's window.
 */
public final class ConvertText {

    /** Where a copy is before its first segment. */
    public static final Message STARTING = Messages.of("client-convert-starting");

    private ConvertText() {}

    /** The documents and segments a copy writes, and the deleted documents it drops. */
    public static Message planSummary(ConvertPlan plan) {
        return Messages.of(
                "client-convert-plan-summary",
                Arg.number("documents", plan.documents()),
                Arg.number("segments", plan.segments()),
                Arg.number("deleted", plan.deletedDocuments()));
    }

    /** What the copy changes of a field. */
    public static Message change(ConvertChange change) {
        return switch (change.kind()) {
            case POSTINGS ->
                Messages.of(
                        "client-convert-change-postings",
                        Arg.text("field", change.field()),
                        Arg.text("dropped", dropped(change)),
                        Arg.text("segment", change.segment()),
                        Arg.text("kept", kept(change.kept())),
                        Arg.text("other", change.other()));
            case NORMS ->
                Messages.of(
                        "client-convert-change-norms",
                        Arg.text("field", change.field()),
                        Arg.text("segment", change.segment()),
                        Arg.text("other", change.other()));
        };
    }

    /** The parts dropped as the code that {@code client-convert-dropped} selects by, such as {@code freqs-positions}. */
    private static String dropped(ConvertChange change) {
        return change.dropped().stream()
                .map(ConvertPart::name)
                .map(name -> name.toLowerCase(Locale.ROOT))
                .collect(Collectors.joining("-"));
    }

    /** The postings kept as the code that {@code client-convert-kept} selects by. */
    private static String kept(IndexOptions kept) {
        return switch (kept) {
            case DOCS -> "docs";
            case DOCS_AND_FREQS -> "freqs";
            case DOCS_AND_FREQS_AND_POSITIONS -> "positions";
            case NONE, DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS, DOCS_AND_CUSTOM_FREQS -> kept.name();
        };
    }

    /** What a copy with the Lucene {@code luceneVersion} doesn't carry over. */
    public static Message warning(ConvertWarning warning, String luceneVersion) {
        String subject = warning.subject().orElse("");
        return switch (warning.kind()) {
            case DELETED_DROPPED ->
                Messages.of(
                        "client-convert-warning-deleted-dropped",
                        Arg.number("count", warning.count().orElse(0)));
            case NORMS_RECOMPUTED ->
                Messages.of("client-convert-warning-norms-recomputed", Arg.text("lucene", luceneVersion));
            case TRIE_NUMERICS -> Messages.of("client-convert-warning-trie-numerics");
            case PER_FIELD_FORMATS ->
                Messages.of("client-convert-warning-per-field-formats", Arg.text("lucene", luceneVersion));
            case UNSORTED_SEGMENT ->
                Messages.of("client-convert-warning-unsorted-segment", Arg.text("segment", subject));
            case HNSW_REBUILT ->
                Messages.of(
                        "client-convert-warning-hnsw-rebuilt",
                        Arg.text("field", subject),
                        Arg.text("lucene", luceneVersion));
        };
    }

    /** What happens to the norms: {@code copied} or {@code computed anew}. */
    public static Message norms(ConvertNorms norms) {
        return norms == ConvertNorms.COPY
                ? Messages.of("client-convert-norms-copy")
                : Messages.of("client-convert-norms-recompute");
    }

    /** The key of a phase of the copy of a segment, a message without arguments. */
    private static String phaseKey(ConvertPhase phase) {
        return switch (phase) {
            case NORMS -> "client-convert-phase-norms";
            case POSTINGS -> "client-convert-phase-postings";
            case DOC_VALUES -> "client-convert-phase-doc-values";
            case POINTS -> "client-convert-phase-points";
            case VECTORS -> "client-convert-phase-vectors";
            case STORED_FIELDS -> "client-convert-phase-stored-fields";
            case TERM_VECTORS -> "client-convert-phase-term-vectors";
            case MERGE -> "client-convert-phase-merge";
            case COMMIT -> "client-convert-phase-commit";
        };
    }

    /** The segment and phase the copy is in, such as {@code segment 2 of 3: doc values}; empty before the first. */
    public static Optional<Message> segmentPhase(GetConvertResult at) {
        return at.phase().map(phase -> Messages.of("client-convert-segment-phase", where(at, phase)));
    }

    /** Where the copy is, with the items of the phase done so far. */
    public static Message progress(GetConvertResult at) {
        return at.phase()
                .map(phase -> {
                    Arg[] where = where(at, phase);
                    Arg[] args = Arrays.copyOf(where, where.length + 1);
                    args[where.length] = Arg.number("done", at.done());
                    return Messages.of("client-convert-progress", args);
                })
                .orElse(STARTING);
    }

    private static Arg[] where(GetConvertResult at, ConvertPhase phase) {
        return new Arg[] {
            Arg.number("segment", at.segment() + 1L),
            Arg.number("segments", at.segments()),
            Arg.key("phase", phaseKey(phase))
        };
    }

    /** What a copy wrote, and where. */
    public static Message written(ConvertResult result) {
        return Messages.of(
                "client-convert-written",
                Arg.number("documents", result.documents()),
                Arg.number("segments", result.segments()),
                Arg.text("lucene", result.luceneVersion()),
                Arg.text("path", result.path()));
    }
}
