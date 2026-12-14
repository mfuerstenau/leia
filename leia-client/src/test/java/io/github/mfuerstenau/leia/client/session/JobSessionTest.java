package io.github.mfuerstenau.leia.client.session;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.jobs.PollCadence;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.job.CancelJobResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** A screen session that polls its jobs (ADR 0140): first polls, then ticks, none in flight twice, none after close. */
class JobSessionTest {

    private final ScriptedBackend server = new ScriptedBackend();
    private final RecordingSink sink = new RecordingSink();
    private final ManualScheduler scheduler = new ManualScheduler();

    /** A session that polls each job of {@link #jobs} with {@code getConvert}, and counts the replies. */
    private static final class Polling extends JobSession<String, Long> {

        final List<Long> jobs = new ArrayList<>();
        int replies;

        Polling(ScriptedBackend server, ManualScheduler scheduler, RecordingSink sink) {
            super(4, server, Runnable::run, scheduler, sink);
        }

        @Override
        protected String view(long version) {
            return jobs + "/" + replies + "@" + version;
        }

        @Override
        protected List<Long> polls() {
            return List.copyOf(jobs);
        }

        @Override
        protected void poll(Long job) {
            polled(job, server.call(Methods.GET_CONVERT, new JobParams(job)), (result, error) -> replies++);
        }

        String start(long job) {
            jobs.add(job);
            return answer();
        }

        @Override
        public void reopened(GetIndexStatsResult stats) {}

        @Override
        public void close() {
            markClosed();
        }
    }

    private final Polling session = new Polling(server, scheduler, sink);

    private int polls() {
        return server.calls(Methods.GET_CONVERT).size();
    }

    @Test
    void aNewJobIsPolledFirstQuicklyThenAtTheInterval() {
        server.answer(Methods.GET_CONVERT, _ -> null);
        session.start(9);

        scheduler.advance(PollCadence.FIRST_INTERVAL.toMillis() * PollCadence.FIRST_POLLS);
        assertThat(polls()).isEqualTo(PollCadence.FIRST_POLLS);

        scheduler.advance(PollCadence.INTERVAL.toMillis());
        assertThat(polls()).isEqualTo(PollCadence.FIRST_POLLS + 1);
        assertThat(session.replies).isEqualTo(PollCadence.FIRST_POLLS + 1);
        assertThat(sink.changes()).containsExactly(new SessionChanged(4, 2, false));
    }

    @Test
    void aPollInFlightIsntSentAgain() {
        session.start(9);

        scheduler.advance(PollCadence.FIRST_INTERVAL.toMillis() * 3);

        assertThat(polls()).isEqualTo(1);
        server.last(Methods.GET_CONVERT).complete(new GetConvertResult(0, 1, Optional.empty(), 0, Optional.empty()));
        scheduler.advance(PollCadence.FIRST_INTERVAL.toMillis());
        assertThat(polls()).isEqualTo(2);
    }

    @Test
    void aReplyAfterTheCloseChangesNothing() {
        session.start(9);
        scheduler.advance(PollCadence.FIRST_INTERVAL.toMillis());

        session.close();
        server.last(Methods.GET_CONVERT).complete(new GetConvertResult(0, 1, Optional.empty(), 0, Optional.empty()));
        scheduler.advance(PollCadence.INTERVAL.toMillis() * 5);

        assertThat(session.replies).isZero();
        assertThat(polls()).isEqualTo(1);
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void withoutJobsNothingIsScheduled() {
        session.start(9);
        session.jobs.clear();
        session.answer();

        scheduler.advance(PollCadence.INTERVAL.toMillis() * 5);

        assertThat(polls()).isZero();
        assertThat(scheduler.waiting()).isZero();
    }

    @Test
    void aJobIsCancelledOnTheServer() {
        server.answer(Methods.CANCEL_JOB, _ -> new CancelJobResult(true));

        session.cancelJob(9);

        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(9));
    }
}
