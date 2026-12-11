package io.github.mfuerstenau.leia.protocol.app.commits;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;

/**
 * A group of a commit's or a segment's files (CO-5).
 *
 * @param group what the files hold
 * @param name the group's name
 * @param bytes the files' size
 * @param files how many files the group has, those without a size not counted
 * @param share the group's share of the bytes, such as {@code 42%}, or {@code <1%}
 */
public record DiskShare(DiskGroup group, Message name, long bytes, int files, Message share) {}
