package io.github.mfuerstenau.leia.tui.prompt;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import org.jspecify.annotations.Nullable;

/**
 * What the user can do about an index that can't be read, worded with the TUI's keys (ADR 0150): a
 * codec or format that isn't loaded can come from a jar that X adds or leia is started with (ADR
 * 0018, ADR 0024), or from the Elasticsearch or OpenSearch installation of {@code --server} (ADR
 * 0090); a runtime, which the message names, comes from its folder in {@code runtimes/}, which D
 * on the start screen installs (ADR 0073, ADR 0080).
 */
public final class ErrorHints {

    private ErrorHints() {}

    /** The hint for a failure with {@code code}, lower-case and without a full stop; null if there is none. */
    public static @Nullable String of(ErrorCode code) {
        return switch (code) {
            case MISSING_CODEC ->
                "add a jar that has it with X, or start leia with --jar; for an Elasticsearch or OpenSearch"
                        + " index, start leia with --server and its installation";
            case MISSING_RUNTIME -> "close the index (c) and press D on the start screen to download it";
            default -> null;
        };
    }

    /** The hint for a failure with {@code code} as a sentence of its own; null if there is none. */
    public static @Nullable String sentence(ErrorCode code) {
        String hint = of(code);
        return hint == null ? null : Character.toUpperCase(hint.charAt(0)) + hint.substring(1) + ".";
    }
}
