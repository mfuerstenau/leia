package io.github.mfuerstenau.leia.protocol.app.runtimes;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionView;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeFolder;
import java.util.List;
import java.util.Optional;

/**
 * The runtimes window's view (ADR 0080, ADR 0124, ADR 0133, ADR 0148): its rows whole, what is
 * checked, and the install's progress, question and outcome. The cursor is the frontend's.
 *
 * @param session the session's id
 * @param version goes up exactly when the content changes
 * @param state where the window is
 * @param planError why the runtimes couldn't be planned
 * @param runtimesDir the folder the runtimes are installed into
 * @param source where the jars come from, in words
 * @param mirrors the mirrors, the first of which the downloads begin with
 * @param mirrorProblems the mirrors that were left out, and why
 * @param downloads whether a runtime needs a download, for which a mirror can be chosen
 * @param refreshed the runtimes that need no download, which every install refreshes from {@code
 *     leia.jar}
 * @param rows the offered runtimes, then the present ones, then the unused files
 * @param checked the runtimes checked, their jars and bytes to download
 * @param removal the unused files checked, their files and bytes
 * @param hint what the last operation said, such as that nothing is checked, without the keys that
 *     help on, which a frontend adds; it hides it after the next key
 * @param progress how far the install is, once it started
 * @param retry the failed download that the install waits for an answer to
 * @param outcome what came of the install, once it ended
 * @param loadLines what the backend made of the new runtimes, once it said
 * @param reopen whether a runtime was loaded anew, so that the open index reads with it once opened
 *     again; a frontend says how
 * @param runtimes the runtimes' states: as {@code getRuntimes} had them, then as the load left them
 */
public record RuntimesView(
        long session,
        long version,
        RuntimesWindowState state,
        Optional<Message> planError,
        String runtimesDir,
        Message source,
        List<MirrorInfo> mirrors,
        List<Message> mirrorProblems,
        boolean downloads,
        List<String> refreshed,
        List<RuntimesRow> rows,
        RuntimesTotal checked,
        RuntimesTotal removal,
        Optional<Message> hint,
        Optional<RuntimesProgress> progress,
        Optional<RuntimesRetry> retry,
        Optional<InstallOutcome> outcome,
        List<RuntimesLine> loadLines,
        boolean reopen,
        List<RuntimeFolder> runtimes)
        implements SessionView {}
