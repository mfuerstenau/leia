package io.github.mfuerstenau.leia.protocol.app.runtimes;

import java.util.List;

/**
 * Params of {@code startInstall}: it plans {@code runtimes} again, downloads {@code chosen} of them,
 * refreshes leia's own jars of the others that need no download, and then removes {@code remove}
 * (ADR 0080, ADR 0133). Nothing else is removed.
 *
 * @param runtimes the folders of the runtimes offered, as {@code planRuntimes} took them
 * @param chosen the folders of those to download; may be empty
 * @param remove the paths of {@code planRuntimes}'s unused files to remove; one that isn't unused
 *     any more is left alone
 */
public record StartInstallParams(List<String> runtimes, List<String> chosen, List<String> remove) {}
