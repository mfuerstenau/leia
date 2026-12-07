package io.github.mfuerstenau.leia.protocol.app.commits;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Where the documents of the selected segment are, on the documents screen (ADR 0051, ADR 0141 §5,
 * ADR 0145), or why they are nowhere. A frontend makes the jump itself, with {@code
 * showDocumentsSegment}: a jump with {@code does} goes there, one with {@code note} says that.
 *
 * @param index the position of the segment's index directory among those opened
 * @param segment the segment's name
 * @param does what the jump does, as the {@code g} menu lists it, if it goes somewhere
 * @param note why it goes nowhere, such as that the index was opened without a reader
 */
public record CommitsJump(int index, String segment, Optional<Message> does, Optional<Message> note) {

    /** A jump that shows the segment's documents. */
    public static CommitsJump to(int index, String segment, Message does) {
        return new CommitsJump(index, segment, Optional.of(does), Optional.empty());
    }

    /** A jump that goes nowhere, and {@code note} says why. */
    public static CommitsJump refused(int index, String segment, @Nullable Message note) {
        return new CommitsJump(index, segment, Optional.empty(), Optional.ofNullable(note));
    }
}
