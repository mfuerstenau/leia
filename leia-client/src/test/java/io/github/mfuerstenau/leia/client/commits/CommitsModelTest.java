package io.github.mfuerstenau.leia.client.commits;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.commits.CommitsModel.Fetched;
import io.github.mfuerstenau.leia.client.commits.CommitsModel.Request;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.protocol.commits.Commit;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsResult;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import io.github.mfuerstenau.leia.protocol.commits.UnreadableCommit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

/**
 * The commits screen's model (ADR 0009, ADR 0021, ADR 0052, ADR 0136): the commits of each index
 * directory, each commit whole once selected, the selection and the segment the documents screen
 * asked for; the panels, their focus and scroll and the drawing are the frontend's.
 */
class CommitsModelTest {

    static Commit commit(long generation, boolean current) {
        return new Commit(generation, "segments_" + generation, current, generation * 3, 2, 500, 0, "10.5.2", Map.of());
    }

    static Segment segment(String name, int docBase, int maxDoc) {
        return new Segment(
                name,
                Optional.empty(),
                maxDoc,
                docBase,
                0,
                0,
                OptionalLong.empty(),
                OptionalLong.empty(),
                OptionalLong.empty(),
                0,
                0,
                "10.5.2",
                Optional.empty(),
                Optional.of("Lucene104"),
                Optional.empty(),
                List.of(),
                Optional.empty(),
                false,
                false,
                Optional.empty(),
                OptionalLong.of(2048),
                Map.of(),
                Map.of());
    }

    private static GetCommitResult details(long generation, boolean current) {
        return new GetCommitResult(
                commit(generation, current), List.of(segment("_0", 0, 400), segment("_1", 400, 100)), List.of());
    }

    private static GetCommitsResult list(Commit... commits) {
        return new GetCommitsResult(List.of(commits), List.of());
    }

    /** The commits 4 (opened) and 3 of one index directory, the opened one fetched whole. */
    private static CommitsModel loaded() {
        CommitsModel model = new CommitsModel(List.of("index"), true);
        assertThat(model.initialRequest()).hasValue(new Request.LoadList(0));
        assertThat(model.commitsLoaded(0, list(commit(4, true), commit(3, false))))
                .hasValue(new Request.LoadCommit(0, 4));
        model.commitLoaded(0, 4, details(4, true));
        return model;
    }

    @Test
    void fetchesTheListThenTheSelectedCommitAndNothingTwice() {
        CommitsModel model = new CommitsModel(List.of("index"), true);

        assertThat(model.initialRequest()).hasValue(new Request.LoadList(0));
        assertThat(model.initialRequest()).isEmpty();
        assertThat(model.loading()).isTrue();
        assertThat(model.list()).isNull();
        assertThat(model.commitsLoaded(0, list(commit(4, true), commit(3, false))))
                .hasValue(new Request.LoadCommit(0, 4));
        assertThat(model.initialRequest()).isEmpty();
        model.commitLoaded(0, 4, details(4, true));

        assertThat(model.loading()).isFalse();
        assertThat(model.initialRequest()).isEmpty();
        assertThat(model.selectedResult()).hasValue(details(4, true));
    }

    @Test
    void selectsTheOpenedCommitAndFetchesAnotherOnceSelected() {
        CommitsModel model = loaded();
        assertThat(model.commitRow()).isZero();

        assertThat(model.selectCommit(1)).hasValue(new Request.LoadCommit(0, 3));
        assertThat(model.selectedDetails()).isNull();
        model.commitFailed(0, 3, Messages.verbatim("boom"));
        assertThat(model.selectedDetails()).isEqualTo(new Fetched.Failed<GetCommitResult>(Messages.verbatim("boom")));
        // A failed fetch isn't repeated by itself.
        assertThat(model.selectCommit(0)).isEmpty();
        assertThat(model.selectCommit(1)).isEmpty();
    }

    @Test
    void theUnreadableCommitsComeAfterTheCommits() {
        CommitsModel model = new CommitsModel(List.of("index"), true);
        model.initialRequest();
        UnreadableCommit broken = new UnreadableCommit("segments_9", "bad checksum");
        model.commitsLoaded(0, new GetCommitsResult(List.of(commit(4, true)), List.of(broken)));

        assertThat(model.commitRows()).isEqualTo(2);
        assertThat(model.selectCommit(1)).isEmpty();
        assertThat(model.selectedUnreadable()).hasValue(broken);
        assertThat(model.selectedCommit()).isEmpty();
        // Read again, the selection stays on it.
        assertThat(model.readAgain()).isEqualTo(new Request.LoadList(0));
        model.commitsLoaded(0, new GetCommitsResult(List.of(commit(5, false), commit(4, true)), List.of(broken)));
        assertThat(model.selectedUnreadable()).hasValue(broken);
    }

    @Test
    void readingAgainKeepsTheSelectedCommitAndFetchesItAnew() {
        CommitsModel model = loaded();
        model.selectCommit(1);
        model.commitLoaded(0, 3, details(3, false));

        assertThat(model.readAgain()).isEqualTo(new Request.LoadList(0));
        assertThat(model.selectedDetails()).isNull();
        assertThat(model.commitsLoaded(0, list(commit(5, false), commit(4, true), commit(3, false))))
                .hasValue(new Request.LoadCommit(0, 3));
        assertThat(model.commitRow()).isEqualTo(2);
    }

    @Test
    void theDocumentsOfTheSelectedSegmentWithAReader() {
        CommitsModel model = loaded();
        model.selectSegment(1);
        assertThat(model.selectedSegment())
                .hasValueSatisfying(s -> assertThat(s.name()).isEqualTo("_1"));
        assertThat(model.showDocuments()).hasValue(new Request.ShowDocuments(0, "_1"));

        CommitsModel noReader = new CommitsModel(List.of("index"), false);
        noReader.initialRequest();
        noReader.commitsLoaded(0, list(commit(4, true)));
        noReader.commitLoaded(0, 4, details(4, true));
        assertThat(noReader.showDocuments()).isEmpty();
    }

    @Test
    void showsTheSegmentTheDocumentsAskedForOnceItsCommitIsIn() {
        CommitsModel model = new CommitsModel(List.of("a", "b"), true);

        assertThat(model.showSegment(1, "_1")).hasValue(new Request.LoadList(1));
        assertThat(model.indexRow()).isEqualTo(1);
        assertThat(model.commitsLoaded(1, list(commit(3, false), commit(4, true))))
                .hasValue(new Request.LoadCommit(1, 4));
        assertThat(model.commitRow()).isEqualTo(1);
        model.commitLoaded(1, 4, details(4, true));

        assertThat(model.segmentRow()).isEqualTo(1);
    }

    @Test
    void aKeyForgetsTheSegmentThatWasAskedFor() {
        CommitsModel model = new CommitsModel(List.of("index"), true);
        model.showSegment(0, "_1");
        model.commitsLoaded(0, list(commit(4, true)));

        model.movedOn();
        model.commitLoaded(0, 4, details(4, true));

        assertThat(model.segmentRow()).isZero();
    }

    @Test
    void anotherIndexDirectoryShowsItsOpenedCommit() {
        CommitsModel model = new CommitsModel(List.of("a", "b"), true);
        model.initialRequest();
        model.commitsLoaded(0, list(commit(4, true)));
        model.commitLoaded(0, 4, details(4, true));
        model.selectSegment(1);

        assertThat(model.selectIndex(1)).hasValue(new Request.LoadList(1));
        assertThat(model.segmentRow()).isZero();
        assertThat(model.commitsLoaded(1, list(commit(7, false), commit(8, true))))
                .hasValue(new Request.LoadCommit(1, 8));
        assertThat(model.commitRow()).isEqualTo(1);
        assertThat(model.selectIndex(0)).isEmpty();
        assertThat(model.commitRow()).isZero();
    }

    @Test
    void aMarkRestoresTheSelection() {
        CommitsModel model = loaded();
        model.selectSegment(1);
        CommitsModel.Mark mark = model.mark();

        model.selectCommit(1);
        model.restore(mark);

        assertThat(model.commitRow()).isZero();
        assertThat(model.segmentRow()).isEqualTo(1);
        assertThat(model.selection()).isEqualTo(new CommitsModel.Selection(0, 0, 1));
    }
}
