package io.github.mfuerstenau.leia.client.documents;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.values.PositionedTokens;
import io.github.mfuerstenau.leia.client.values.PositionedTokens.Token;
import io.github.mfuerstenau.leia.client.values.Texts;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.document.ReconstructSource;
import io.github.mfuerstenau.leia.protocol.document.ReconstructedField;
import io.github.mfuerstenau.leia.protocol.document.TermVectorTerm;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * Rebuilding what a field of the shown document was indexed with (ADR 0029, ADR 0041): the state
 * of the rebuild on the documents screen, and the field's tokens put back in position order.
 */
public sealed interface Reconstruction {

    /** Asked for; the backend hasn't started the job yet. */
    record Starting() implements Reconstruction {}

    /** @param total the terms and points the job goes through, if the backend knows */
    record Running(long jobId, long scanned, @Nullable Long total) implements Reconstruction {}

    record Done(ReconstructedField field) implements Reconstruction {}

    /** @param error a {@code client-failure}, {@code client-rebuild-nothing} or {@code client-verbatim} */
    record Failed(Message error) implements Reconstruction {}

    /** Whether the rebuild is asked for or running. */
    default boolean active() {
        return this instanceof Starting || this instanceof Running;
    }

    /** The job, while it runs. */
    default OptionalLong job() {
        return this instanceof Running running ? OptionalLong.of(running.jobId()) : OptionalLong.empty();
    }

    /**
     * One line on where the rebuild stands, or what it found, for a field with postings ({@code
     * terms}), points, or both; without the key that stops a running rebuild, which a frontend adds.
     */
    default Message summary(boolean hasTerms, boolean points) {
        boolean terms = hasTerms || !points;
        String what = points ? (terms ? "both" : "points") : "terms";
        Arg unit = Arg.text("unit", what);
        return switch (this) {
            case Starting _ -> Messages.of("client-rebuild-starting");
            case Running running
            when running.total() != null ->
                Messages.of(
                        "client-rebuild-running-of",
                        Arg.number("scanned", running.scanned()),
                        Arg.number("total", running.total()),
                        unit);
            case Running running ->
                Messages.of("client-rebuild-running", Arg.number("scanned", running.scanned()), unit);
            case Done done ->
                Messages.of(
                        "client-rebuild-done",
                        Arg.text("what", what),
                        Arg.number("terms", done.field().terms().size()),
                        Arg.text(
                                "source",
                                done.field().source() == ReconstructSource.TERM_VECTOR ? "term-vector" : "postings"),
                        Arg.number("points", done.field().points().size()));
            case Failed failed ->
                Messages.embedding(
                        "client-rebuild-failed",
                        failed.error(),
                        Arg.text(
                                "reason",
                                switch (failed.error().key()) {
                                    case "client-failure" -> "failure";
                                    case "client-rebuild-nothing" -> "nothing";
                                    default -> "text";
                                }));
        };
    }

    /**
     * Whether the freqs of a rebuilt field count occurrences: postings without freqs give 1 for every
     * term, and custom freqs are something else, such as scores.
     */
    static boolean hasFreqs(ReconstructedField field) {
        return field.source() == ReconstructSource.TERM_VECTOR
                || switch (field.indexOptions()) {
                    case DOCS_AND_FREQS, DOCS_AND_FREQS_AND_POSITIONS, DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS -> true;
                    default -> false;
                };
    }

    /**
     * The field's tokens in position order, as the analyzer left them: tokens at the same position,
     * such as synonyms, joined by {@code |} in the order of their offsets, and {@code ·} where
     * positions were skipped, such as for a removed stop word. Empty if the terms have no positions.
     */
    static Optional<String> tokenLine(List<TermVectorTerm> terms) {
        List<Token> tokens = new ArrayList<>(PositionedTokens.of(terms));
        if (tokens.isEmpty()) {
            return Optional.empty();
        }
        Function<Token, String> text = token -> Texts.bytesText(token.term(), token.binary());
        tokens.sort(Comparator.comparingInt(Token::position)
                .thenComparingInt(token -> Objects.requireNonNullElse(token.startOffset(), 0))
                .thenComparing(text));
        return Optional.of(PositionedTokens.line(tokens, text, "·", true, Integer.MAX_VALUE));
    }
}
