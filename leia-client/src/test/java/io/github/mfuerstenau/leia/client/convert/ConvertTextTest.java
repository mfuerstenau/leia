package io.github.mfuerstenau.leia.client.convert;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPhase;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** How a copy is worded, alike on the command line and in a window (ADR 0134, ADR 0136). */
class ConvertTextTest {

    private static ConvertPlan plan(int deleted) {
        return new ConvertPlan(
                new ConvertTarget("lucene10", "10.6.0", 10),
                3,
                487,
                deleted,
                ConvertNorms.COPY,
                List.of(new ConvertChange("body", "norms computed anew")),
                List.of("13 deleted documents are dropped"),
                List.of());
    }

    @Test
    void thePlanInOneLine() {
        assertThat(ConvertText.planSummary(plan(13))).isEqualTo("487 documents in 3 segments; 13 deleted ones dropped");
        assertThat(ConvertText.planSummary(plan(0))).isEqualTo("487 documents in 3 segments");
        assertThat(ConvertText.change(new ConvertChange("body", "norms computed anew")))
                .isEqualTo("body: norms computed anew");
        assertThat(ConvertText.norms(ConvertNorms.COPY)).isEqualTo("copied");
        assertThat(ConvertText.norms(ConvertNorms.RECOMPUTE)).isEqualTo("computed anew");
    }

    @Test
    void whereTheCopyIs() {
        assertThat(ConvertText.progress(new GetConvertResult(0, 3, Optional.empty(), 0, Optional.empty())))
                .isEqualTo("Starting the copy…");
        assertThat(ConvertText.progress(
                        new GetConvertResult(1, 3, Optional.of(ConvertPhase.POSTINGS), 12, Optional.empty())))
                .isEqualTo("Copying segment 2 of 3: terms and postings, 12 items");
        assertThat(ConvertText.segmentPhase(
                        new GetConvertResult(2, 3, Optional.of(ConvertPhase.MERGE), 0, Optional.empty())))
                .hasValue("segment 3 of 3: merging into one segment");
        assertThat(ConvertText.segmentPhase(new GetConvertResult(0, 3, Optional.empty(), 0, Optional.empty())))
                .isEmpty();
    }

    @Test
    void everyPhaseHasAName() {
        for (ConvertPhase phase : ConvertPhase.values()) {
            assertThat(ConvertText.phaseName(phase)).isNotBlank();
        }
        assertThat(ConvertText.phaseName(ConvertPhase.COMMIT)).isEqualTo("committing");
    }

    @Test
    void whatWasWritten() {
        assertThat(ConvertText.written(new ConvertResult("/data/copy", "10.6.0", 1, 487, List.of())))
                .isEqualTo("Wrote 487 documents in 1 segment with Lucene 10.6.0 to /data/copy");
    }
}
