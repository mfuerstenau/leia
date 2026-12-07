package io.github.mfuerstenau.leia.client.i18n;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;

/** An exception whose words a view shows as a message (ADR 0155 §6); its own message is their English. */
public interface Worded {

    /** What went wrong, as a message. */
    Message words();
}
