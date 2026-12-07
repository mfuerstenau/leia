package io.github.mfuerstenau.leia.protocol.app.runtimes;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;

/**
 * What the removal of the unused files did (ADR 0133).
 *
 * @param removed the paths removed completely
 * @param files the files removed: those of a folder count one by one
 * @param bytes the bytes removed
 * @param failures a line for each file or folder that couldn't be removed, and why
 */
public record InstallRemoved(List<String> removed, int files, long bytes, List<Message> failures) {}
