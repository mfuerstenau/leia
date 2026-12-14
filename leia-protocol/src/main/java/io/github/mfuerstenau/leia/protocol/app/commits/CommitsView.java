package io.github.mfuerstenau.leia.protocol.app.commits;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionView;
import io.github.mfuerstenau.leia.protocol.commits.Commit;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.UnreadableCommit;
import java.util.List;
import java.util.Optional;

/**
 * What the commits screen shows (ADR 0009, ADR 0021, ADR 0140, ADR 0145): the result of {@code
 * startCommitsScreen}, {@code getCommitsScreen} and each of the commits screen's operations. Its
 * lists are whole: a directory keeps few commits, and a commit comes whole (ADR 0141 §3).
 *
 * @param session the commits screen's session
 * @param version the version of this view, which goes up exactly when what it shows changes
 * @param indexes the index directories of the open path, as shown: below the opened path
 * @param indexRow the index directory whose commits are shown
 * @param readerOpen whether a reader is open on one of the commits; not after opening without one
 *     (ADR 0021)
 * @param loading whether a fetch is under way
 * @param list where the fetch of the shown directory's commits is
 * @param listError why they could not be listed
 * @param commits the shown directory's commits, as {@code getCommits} lists them
 * @param unreadable the {@code segments_N} files of the shown directory that could not be read, as
 *     rows after the commits
 * @param commitRow the selected row: a commit, or after them an unreadable one; 0 without rows
 * @param details where the fetch of the selected commit is; {@code NOT_LOADED} also without one
 * @param commit the selected commit whole, with its segments and files
 * @param commitError why the selected commit could not be read
 * @param mergeHints what the selected commit's segments suggest, measured against the defaults of
 *     Lucene's {@code TieredMergePolicy} (CO-4): a deleted share above what it allows, and more
 *     segments than it keeps for their sizes; empty without a commit, and for one of one segment
 * @param segmentMergeHints what the selected segment suggests, such as a deleted share above what
 *     {@code TieredMergePolicy} allows; empty without a segment
 * @param diskUsage the selected commit's bytes by what its files hold (CO-5); empty without a commit
 * @param segmentDiskUsage the selected segment's bytes by what its files hold; empty without a segment
 * @param segmentRow the selected segment of the selected commit; 0 without segments
 * @param documents where the selected segment's documents are, or why they are nowhere; empty
 *     without a selected segment
 */
public record CommitsView(
        long session,
        long version,
        List<String> indexes,
        int indexRow,
        boolean readerOpen,
        boolean loading,
        CommitsFetch list,
        Optional<Message> listError,
        List<Commit> commits,
        List<UnreadableCommit> unreadable,
        int commitRow,
        CommitsFetch details,
        Optional<GetCommitResult> commit,
        Optional<Message> commitError,
        List<Message> mergeHints,
        List<Message> segmentMergeHints,
        Optional<DiskUsage> diskUsage,
        Optional<DiskUsage> segmentDiskUsage,
        int segmentRow,
        Optional<CommitsJump> documents)
        implements SessionView {}
