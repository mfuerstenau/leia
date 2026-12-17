package io.github.mfuerstenau.leia.protocol.app.update;

/** Whether leia looks for a newer release at start (ADR 0171). */
public enum UpdateCheckChoice {
    /** Not chosen yet: a frontend asks once. */
    UNSET,
    /** Looks at each start. */
    ON,
    /** Never looks. */
    OFF
}
