package io.github.mfuerstenau.leia.protocol.app.open;

/**
 * Params of {@code browseOpenHistory} (ADR 0150): a step through the recent paths, like a shell's
 * history.
 *
 * @param session the open window's session
 * @param older to an older path, else to a newer one; a step past the newest brings back the path
 *     typed before the first step
 * @param typed the frontend's path now: if it isn't the view's, browsing starts anew from it
 */
public record OpenBrowseParams(long session, boolean older, String typed) {}
