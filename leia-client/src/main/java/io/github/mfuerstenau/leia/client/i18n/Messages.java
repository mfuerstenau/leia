package io.github.mfuerstenau.leia.client.i18n;

import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.i18n.ArgKind;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LocaleLoader;
import io.github.mfuerstenau.leia.i18n.Tr;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.i18n.MessageArg;
import io.github.mfuerstenau.leia.protocol.app.i18n.MessageArgKind;
import java.util.ArrayList;
import java.util.List;

/**
 * leia's words as messages, which a view carries and a frontend renders in its language (ADR 0155
 * §6). A message's fallback is its text in the bundled English, which MCP, the console and the log
 * read: a constant, never the language a frontend shows, so that no translator is kept in a global.
 */
public final class Messages {

    /** The bundled English, which words every fallback. */
    private static final Tr ENGLISH = LocaleLoader.bundled().tr(Lang.EN);

    private Messages() {}

    /** The message of {@code key} with {@code args}, a key of {@code client.ftl}. */
    public static Message of(String key, Arg... args) {
        return of(key, List.of(args));
    }

    /** The message of {@code key} with {@code args}, a key of {@code client.ftl}. */
    public static Message of(String key, List<Arg> args) {
        String fallback = ENGLISH.t(key, args.toArray(Arg[]::new));
        assert !fallback.contains("{$") || args.stream().anyMatch(a -> a.value().contains("{$"))
                : "an argument of " + key + " is missing: " + fallback;
        return new Message(key, args.stream().map(Messages::arg).toList(), fallback);
    }

    /**
     * The message of {@code key}, which references {@code inner}'s family (such as {@code {
     * client-failure }}), with {@code inner}'s arguments and then {@code args}.
     */
    public static Message embedding(String key, Message inner, Arg... args) {
        List<Arg> all = new ArrayList<>(args(inner));
        all.addAll(List.of(args));
        return of(key, all);
    }

    /** Text that isn't leia's, such as the server's, Lucene's or the OS's, shown as it is. */
    public static Message verbatim(String text) {
        return of("client-verbatim", Arg.text("text", text));
    }

    /** The words of {@code error}: a {@link Worded} one's own, else its message verbatim. */
    public static Message of(Throwable error) {
        return error instanceof Worded worded ? worded.words() : verbatim(String.valueOf(error.getMessage()));
    }

    /** {@code message} in the language of {@code tr}, else English, else its fallback; never throws. */
    public static String render(Tr tr, Message message) {
        return tr.notice(message.key(), args(message), message.fallback());
    }

    /** {@code message} in English, for the console, the log and an exception's message. */
    public static String english(Message message) {
        return message.fallback();
    }

    /** The arguments of {@code message}, as {@code leia-i18n} takes them. */
    public static List<Arg> args(Message message) {
        return message.args().stream().map(Messages::arg).toList();
    }

    /** An argument on the wire. */
    public static MessageArg arg(Arg arg) {
        return new MessageArg(arg.name(), MessageArgKind.valueOf(arg.kind().name()), arg.value());
    }

    /** An argument as {@code leia-i18n} takes it. */
    public static Arg arg(MessageArg arg) {
        return new Arg(arg.name(), ArgKind.valueOf(arg.kind().name()), arg.value());
    }
}
