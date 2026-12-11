package io.github.mfuerstenau.leia.client.commits;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsFetch;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsJump;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsView;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.commits.Commit;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** The {@link CommitsView} of a {@link CommitsModel} (ADR 0145). */
final class CommitsViews {

    /** What the documents jump says without a reader. */
    static final Message NO_READER = Messages.of("client-commits-no-reader");

    private CommitsViews() {}

    /**
     * The view of {@code model} as session {@code session}'s version {@code version}; {@code
     * readerSegments} are the open reader's segments of each index directory, null without a reader.
     */
    static CommitsView of(CommitsModel model, long session, long version, @Nullable List<Set<String>> readerSegments) {
        CommitsModel.@Nullable Fetched<List<Commit>> list = model.list();
        CommitsModel.@Nullable Fetched<GetCommitResult> details = model.selectedDetails();
        return new CommitsView(
                session,
                version,
                model.indexes(),
                model.indexRow(),
                model.readerOpen(),
                model.loading(),
                fetch(list),
                list instanceof CommitsModel.Fetched.Failed<List<Commit>>(Message error)
                        ? Optional.of(error)
                        : Optional.empty(),
                model.commits().orElse(List.of()),
                model.commits().isPresent() ? model.unreadable() : List.of(),
                model.commitRow(),
                fetch(details),
                model.selectedResult(),
                details instanceof CommitsModel.Fetched.Failed<GetCommitResult>(Message error)
                        ? Optional.of(error)
                        : Optional.empty(),
                model.selectedResult().map(MergeHints::ofCommit).orElse(List.of()),
                model.selectedResult()
                        .flatMap(
                                result -> model.selectedSegment().map(segment -> MergeHints.ofSegment(segment, result)))
                        .orElse(List.of()),
                model.selectedResult().map(DiskUsages::ofCommit),
                model.selectedResult()
                        .flatMap(result ->
                                model.selectedSegment().map(segment -> DiskUsages.ofSegment(segment, result))),
                model.segmentRow(),
                model.selectedSegment().map(segment -> documents(model.indexRow(), segment, readerSegments)));
    }

    private static CommitsFetch fetch(CommitsModel.@Nullable Fetched<?> fetched) {
        return switch (fetched) {
            case null -> CommitsFetch.NOT_LOADED;
            case CommitsModel.Fetched.Done<?> _ -> CommitsFetch.LOADED;
            case CommitsModel.Fetched.Failed<?> _ -> CommitsFetch.FAILED;
        };
    }

    /** Where the documents of {@code segment} of index directory {@code index} are, or why they are nowhere. */
    private static CommitsJump documents(int index, Segment segment, @Nullable List<Set<String>> readerSegments) {
        String name = segment.name();
        if (readerSegments == null) {
            return CommitsJump.refused(index, name, NO_READER);
        }
        // A segment of an older commit, merged away since.
        if (index >= readerSegments.size() || !readerSegments.get(index).contains(name)) {
            return CommitsJump.refused(
                    index, name, Messages.of("client-commits-not-in-commit", Arg.text("segment", name)));
        }
        return CommitsJump.to(index, name, Messages.of("client-commits-documents", Arg.text("segment", name)));
    }
}
