package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsFetch;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsJump;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsRowParams;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsView;
import io.github.mfuerstenau.leia.protocol.app.commits.StartCommitsParams;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.session.SessionParams;
import io.github.mfuerstenau.leia.protocol.commits.Commit;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.server.LeiaBackend;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * The commits screen's session over the real backend (ADR 0140, ADR 0145), as a frontend drives it:
 * the demo index's commits with a reader, where a segment's documents are, and the same commits
 * without a reader; and the merge hints of an index written to have every one (CO-4).
 */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class CommitsSessionDemoIndexTest {

    private static LeiaBackend server;
    private static String demo;
    private static String mergeHints;

    private final BlockingQueue<SessionChanged> changes = new LinkedBlockingQueue<>();
    private AppBackend app;

    @BeforeAll
    static void start() throws RpcException {
        server = LeiaBackend.start(null, List.of());
        demo = Path.of(System.getProperty("leia.test.index.demo"))
                .toAbsolutePath()
                .normalize()
                .toString();
        mergeHints = Path.of(System.getProperty("leia.test.index.merge-hints"))
                .toAbsolutePath()
                .normalize()
                .toString();
    }

    @AfterAll
    static void stop() {
        server.close();
    }

    @BeforeEach
    void listen() {
        app = AppBackend.start(server, new AppBackend.Services(History.inMemory()));
        app.listen(new NotificationSink() {
            @Override
            public <P> void notify(RpcNotification<P> notification, P params) {
                changes.add((SessionChanged) params);
            }
        });
    }

    @AfterEach
    void close() throws Exception {
        get(app.call(Methods.CLOSE_INDEX, new CloseIndexParams()));
        app.close();
    }

    private static <R> R get(CompletableFuture<R> future) throws Exception {
        return future.get(30, TimeUnit.SECONDS);
    }

    /** Fetches the view on each notification of its session, as a frontend does, until it is as {@code wanted}. */
    private CommitsView awaitView(CommitsView from, Predicate<CommitsView> wanted) throws Exception {
        CommitsView view = from;
        while (!wanted.test(view)) {
            SessionChanged change = changes.poll(30, TimeUnit.SECONDS);
            assertThat(change).as("a notification").isNotNull();
            if (change.session() == view.session() && change.version() > view.version()) {
                assertThat(change.closed()).isFalse();
                view = get(app.call(AppMethods.GET_COMMITS_SCREEN, new SessionParams(view.session())));
            }
        }
        return view;
    }

    private static boolean loaded(CommitsView view) {
        return !view.loading() && view.details() == CommitsFetch.LOADED;
    }

    @Test
    void showsTheOpenedCommitWholeAndWhereItsSegmentsDocumentsAre() throws Exception {
        get(app.call(Methods.OPEN_INDEX, new OpenIndexParams(demo)));

        CommitsView view = awaitView(
                get(app.call(AppMethods.START_COMMITS_SCREEN, new StartCommitsParams())),
                CommitsSessionDemoIndexTest::loaded);

        assertThat(view.readerOpen()).isTrue();
        assertThat(view.indexes()).containsExactly(".");
        Commit opened = view.commits().get(view.commitRow());
        assertThat(opened.current()).isTrue();
        assertThat(view.commit().orElseThrow().segments()).hasSize(opened.segmentCount());
        String first = view.commit().orElseThrow().segments().getFirst().name();
        assertThat(view.documents())
                .hasValue(
                        CommitsJump.to(0, first, Messages.of("client-commits-documents", Arg.text("segment", first))));

        CommitsView last = get(
                app.call(AppMethods.SELECT_COMMIT_SEGMENT, new CommitsRowParams(view.session(), Integer.MAX_VALUE)));
        assertThat(last.segmentRow()).isEqualTo(opened.segmentCount() - 1);
        // 3 small segments, 13 of 500 deleted: nothing to suggest.
        assertThat(view.mergeHints()).isEmpty();
        assertThat(last.segmentMergeHints()).isEmpty();
    }

    @Test
    void showsEveryMergeHintOfTheIndexWrittenForThem() throws Exception {
        get(app.call(Methods.OPEN_INDEX, new OpenIndexParams(mergeHints)));

        CommitsView view = awaitView(
                get(app.call(AppMethods.START_COMMITS_SCREEN, new StartCommitsParams())),
                CommitsSessionDemoIndexTest::loaded);

        // 12 segments of 50, 45 of _1 and 8 of each other one deleted: 133 of 600.
        assertThat(view.mergeHints())
                .extracting(Message::key)
                .containsExactly(
                        "client-commits-merge-deletes-reclaim",
                        "client-commits-merge-segments-deletes",
                        "client-commits-merge-too-many");
        assertThat(view.mergeHints().getFirst().fallback())
                .startsWith("133 of 600 documents deleted (23%), more than the 20% TieredMergePolicy allows");
        assertThat(view.mergeHints().get(1).fallback()).startsWith("1 segment more than 20% deleted");
        assertThat(view.mergeHints().get(2).fallback())
                .contains("12 segments for ")
                .contains("keeps at most 8 by default; 12 below its floor of 16.0 MiB");
        assertThat(view.segmentMergeHints()).isEmpty();

        CommitsView second = get(app.call(AppMethods.SELECT_COMMIT_SEGMENT, new CommitsRowParams(view.session(), 1)));
        assertThat(second.commit().orElseThrow().segments().get(1).name()).isEqualTo("_1");
        assertThat(second.segmentMergeHints())
                .extracting(Message::fallback)
                .containsExactly(
                        "45 of 50 documents deleted (90%), more than 20%: TieredMergePolicy favours it for merging");
    }

    @Test
    void showsTheCommitsWithoutAReader() throws Exception {
        get(app.call(
                Methods.OPEN_INDEX, new OpenIndexParams(demo, Optional.empty(), Optional.of(OpenMode.DIRECTORY_ONLY))));

        CommitsView view = awaitView(
                get(app.call(AppMethods.START_COMMITS_SCREEN, new StartCommitsParams())),
                CommitsSessionDemoIndexTest::loaded);

        assertThat(view.readerOpen()).isFalse();
        assertThat(view.commits()).isNotEmpty();
        assertThat(view.documents())
                .hasValueSatisfying(jump -> assertThat(jump.does()).isEmpty());
    }
}
