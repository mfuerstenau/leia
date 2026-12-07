package io.github.mfuerstenau.leia.client.i18n;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import org.jspecify.annotations.Nullable;

/**
 * Input that can't be taken, such as a query that doesn't parse, with words that a view shows in the
 * frontend's language; its message is their English, for MCP and the log (ADR 0155 §6).
 */
public final class InvalidInput extends IllegalArgumentException implements Worded {

    private static final long serialVersionUID = 1L;

    @SuppressWarnings("serial") // a record of strings and lists of records, never serialized
    private final Message words;

    public InvalidInput(Message words) {
        this(words, null);
    }

    public InvalidInput(Message words, @Nullable Throwable cause) {
        super(words.fallback(), cause);
        this.words = words;
    }

    @Override
    public Message words() {
        return words;
    }
}
