package io.github.mfuerstenau.leia.protocol.app.commits;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;

/**
 * The bytes of a commit or of a segment, grouped by what the files hold (CO-5), from the files'
 * extensions and sizes.
 *
 * @param bytes the size of the files with a size
 * @param files the files with a size
 * @param groups the groups with files, the largest first and {@link DiskGroup#OTHER} last
 * @param notes what the groups can't say: the parts of compound files, files without a size
 */
public record DiskUsage(long bytes, int files, List<DiskShare> groups, List<Message> notes) {}
