package io.github.mfuerstenau.leia.client.jobs;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/** The cadence at which every frontend polls a job (ADR 0005, ADR 0034 §10). */
class PollCadenceTest {

    @Test
    void pollsTenTimesEveryTenMillisecondsThenEveryHundred() {
        assertThat(PollCadence.FIRST_POLLS).isEqualTo(10);
        assertThat(PollCadence.FIRST_INTERVAL).isEqualTo(Duration.ofMillis(10));
        assertThat(PollCadence.INTERVAL).isEqualTo(Duration.ofMillis(100));
    }

    @Test
    void waitsTheFirstIntervalAfterEachOfTheFirstPolls() {
        assertThat(PollCadence.after(0)).isEqualTo(PollCadence.FIRST_INTERVAL);
        assertThat(PollCadence.after(9)).isEqualTo(PollCadence.FIRST_INTERVAL);
        assertThat(PollCadence.after(10)).isEqualTo(PollCadence.INTERVAL);
        assertThat(PollCadence.after(1000)).isEqualTo(PollCadence.INTERVAL);
    }
}
