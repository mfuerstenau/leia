package io.github.mfuerstenau.leia.client.jobs;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The state of a frontend's polls (ADR 0136): the rounds of first polls, which start when the jobs
 * change, and the polls in flight, which aren't sent again until they come back.
 */
class JobPollerTest {

    @Test
    void aNewJobStartsARoundOfFirstPolls() {
        JobPoller<String> poller = new JobPoller<>();

        assertThat(poller.watch(List.of("search 1"))).isTrue();

        assertThat(poller.firstPollsLeft()).isTrue();
        for (int i = 0; i < PollCadence.FIRST_POLLS; i++) {
            assertThat(poller.firstPollDue(poller.round())).as("poll %d", i).isTrue();
        }
        assertThat(poller.firstPollsLeft()).isFalse();
        assertThat(poller.firstPollDue(poller.round())).isFalse();
    }

    @Test
    void theSameJobsStartNoNewRound() {
        JobPoller<String> poller = new JobPoller<>();
        poller.watch(List.of("search 1"));
        long round = poller.round();
        poller.firstPollDue(round);

        assertThat(poller.watch(List.of("search 1"))).isFalse();

        assertThat(poller.round()).isEqualTo(round);
    }

    @Test
    void changedJobsStartANewRoundAndEndTheOldOne() {
        JobPoller<String> poller = new JobPoller<>();
        poller.watch(List.of("search 1"));
        long old = poller.round();
        for (int i = 0; i < 5; i++) {
            poller.firstPollDue(old);
        }

        assertThat(poller.watch(List.of("search 1", "scan 2"))).isTrue();

        assertThat(poller.round()).isNotEqualTo(old);
        assertThat(poller.firstPollDue(old)).as("a first poll of the old round").isFalse();
        int due = 0;
        while (poller.firstPollDue(poller.round())) {
            due++;
        }
        assertThat(due).isEqualTo(PollCadence.FIRST_POLLS);
    }

    @Test
    void noJobsLeaveNoFirstPolls() {
        JobPoller<String> poller = new JobPoller<>();
        poller.watch(List.of("search 1"));

        assertThat(poller.watch(List.of())).isTrue();

        assertThat(poller.firstPollsLeft()).isFalse();
        assertThat(poller.firstPollDue(poller.round())).isFalse();
    }

    @Test
    void noJobsAtFirstAreNoChange() {
        assertThat(new JobPoller<String>().watch(List.of())).isFalse();
    }

    @Test
    void aPollInFlightIsNotSentAgainUntilItReturns() {
        JobPoller<String> poller = new JobPoller<>();

        assertThat(poller.send("search 1")).isTrue();
        assertThat(poller.send("search 1")).as("still in flight").isFalse();
        assertThat(poller.send("scan 2")).as("another poll").isTrue();

        poller.returned("search 1");

        assertThat(poller.send("search 1")).isTrue();
    }
}
