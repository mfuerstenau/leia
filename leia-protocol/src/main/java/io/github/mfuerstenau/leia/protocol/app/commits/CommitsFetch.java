package io.github.mfuerstenau.leia.protocol.app.commits;

/** Where a fetch of the commits screen is (ADR 0145). */
public enum CommitsFetch {
    /** Not fetched yet, or being fetched; for a commit's details, also when no commit is selected. */
    NOT_LOADED,
    LOADED,
    /** It failed; the view says why. */
    FAILED
}
