package io.github.mfuerstenau.leia.i18n;

import java.io.Serial;

/** A file of leia's Fluent subset that is broken whole, with the line its entry starts on. */
final class FtlException extends Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    private final int line;
    private final Reason reason;

    FtlException(int line, Reason reason) {
        super(reason + " at line " + line);
        this.line = line;
        this.reason = reason;
    }

    int line() {
        return line;
    }

    Reason reason() {
        return reason;
    }
}
