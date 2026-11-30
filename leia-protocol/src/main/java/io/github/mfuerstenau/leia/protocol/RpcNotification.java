package io.github.mfuerstenau.leia.protocol;

/**
 * Describes one notification that leia sends a frontend (ADR 0140): its name and the record of its
 * params. Unlike a method's call, it has no answer. All notifications are listed in {@code
 * AppNotifications}.
 */
public record RpcNotification<P>(String name, Class<P> paramsType) {}
