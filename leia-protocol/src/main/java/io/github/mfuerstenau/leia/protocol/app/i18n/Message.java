package io.github.mfuerstenau.leia.protocol.app.i18n;

import java.util.List;

/**
 * leia's words in a view, which the frontend renders in its language (ADR 0155 §6): the key of a
 * message in {@code client.ftl}, its arguments, and its text in English, for a frontend that has no
 * such key or renders nothing, such as MCP.
 *
 * @param key the message's key, such as {@code client-convert-progress}
 * @param args its arguments, each once
 * @param fallback the message in English
 */
public record Message(String key, List<MessageArg> args, String fallback) {

    public Message {
        args = List.copyOf(args);
    }
}
