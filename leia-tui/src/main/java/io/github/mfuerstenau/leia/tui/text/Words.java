package io.github.mfuerstenau.leia.tui.text;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LocaleLoader;
import io.github.mfuerstenau.leia.i18n.Tr;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * leia's words in a view, as the TUI shows them (ADR 0155 §6): each message rendered by a
 * translator. For now that is the bundled English; the language chosen comes with the TUI's
 * translation, from {@code Tui.run}.
 */
public final class Words {

    private static final Tr ENGLISH = LocaleLoader.bundled().tr(Lang.EN);

    private Words() {}

    /** The bundled English, the TUI's language until {@code Tui.run} hands it the one chosen. */
    public static Tr english() {
        return ENGLISH;
    }

    /** {@code message} as text. */
    public static String text(Message message) {
        return Messages.render(ENGLISH, message);
    }

    /** {@code message} as text, if there is one. */
    public static Optional<String> text(Optional<Message> message) {
        return message.map(Words::text);
    }

    /** {@code messages} as text, joined by {@code separator}. */
    public static String join(List<Message> messages, String separator) {
        return messages.stream().map(Words::text).collect(Collectors.joining(separator));
    }
}
