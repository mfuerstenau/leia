package io.github.mfuerstenau.leia.protocol.app.runtimes;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;

/**
 * The question after a jar's download failed (ADR 0124): which mirror to retry it from, or to skip
 * its runtime or stop the install. {@code answerInstall} answers it.
 *
 * @param folder the runtime's folder
 * @param jar the jar's name
 * @param mirror the mirror it failed from
 * @param reason why it failed, short, such as {@code HTTP 404}
 * @param message why it failed, as a sentence that names the jar and its URL
 * @param mirrors the install's mirrors, in order
 * @param tried the URIs of the mirrors the jar failed from, the one of {@code mirror} included
 */
public record InstallQuestion(
        String folder,
        String jar,
        MirrorInfo mirror,
        Message reason,
        Message message,
        List<MirrorInfo> mirrors,
        List<String> tried) {}
