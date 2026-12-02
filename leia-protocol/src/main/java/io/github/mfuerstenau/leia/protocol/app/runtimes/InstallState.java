package io.github.mfuerstenau.leia.protocol.app.runtimes;

/** Where an install is. */
public enum InstallState {
    RUNNING,
    /** A jar's download failed, and the install waits for {@code answerInstall}. */
    WAITING_FOR_MIRROR,
    /** Ended: the outcome says how. */
    DONE
}
