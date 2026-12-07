package io.github.mfuerstenau.leia.tui.text;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LocaleLoader;
import io.github.mfuerstenau.leia.i18n.Tr;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The TUI's words in the language chosen (ADR 0155): its own, from {@code tui.ftl} and {@code
 * common.ftl}, and leia's in a view, each message rendered (§6). One holder per {@code App}, which
 * hands it to each screen, window and form it makes; a switch of the language replaces the translator
 * it holds, and the next frame draws every text anew. Not a global: each App, and each test, has its
 * own.
 */
public final class Words {

    private static final Tr ENGLISH = LocaleLoader.bundled().tr(Lang.EN);

    private volatile Tr tr;

    private Words(Tr tr) {
        this.tr = tr;
    }

    /** A holder of the bundled English, the language of an App until {@code Main} hands it its own. */
    public static Words english() {
        return new Words(ENGLISH);
    }

    /** A holder of {@code tr}. */
    public static Words of(Tr tr) {
        return new Words(tr);
    }

    /** The bundled English translator. */
    public static Tr englishTr() {
        return ENGLISH;
    }

    /** From now on, the words of {@code tr}'s language. */
    public void use(Tr tr) {
        this.tr = tr;
    }

    /** The translator held. */
    public Tr tr() {
        return tr;
    }

    /** The text of a key of the TUI's, {@code tui-…}, {@code common-…} or {@code key-…}. */
    public String t(String key, Arg... args) {
        return tr.t(key, args);
    }

    /** {@code message} as text. */
    public String text(Message message) {
        return Messages.render(tr, message);
    }

    /** {@code message} as text, if there is one. */
    public Optional<String> text(Optional<Message> message) {
        return message.map(this::text);
    }

    /** {@code messages} as text, joined by {@code separator}. */
    public String join(List<Message> messages, String separator) {
        return messages.stream().map(this::text).collect(Collectors.joining(separator));
    }

    /** A count for people, in the language's groups, such as {@code 1,204,553}. */
    public String count(long number) {
        return tr.count(number);
    }

    /**
     * A count with its noun, the text of {@code key} with {@code count} as {@code $count}, such as
     * {@code common-count-docs}: {@code 1 doc}, {@code 1,204 docs}.
     */
    public String counted(String key, long count) {
        return tr.t(key, Arg.number("count", count));
    }

    /** A size in bytes for people, such as {@code 4.2 MiB}. */
    public String size(long bytes) {
        return tr.size(bytes);
    }

    /** A time in milliseconds since the epoch, in UTC by the language's pattern. */
    public String date(long millis) {
        return tr.date(millis);
    }

    /** Keys as the language names them, such as {@code Strg+Eingabe} for {@code Ctrl+Enter}. */
    public String keys(String combination) {
        return tr.keys(combination);
    }
}
