package io.github.mfuerstenau.leia.mcp.tools;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.search.Bm25Similarity;
import io.github.mfuerstenau.leia.protocol.search.ParserOptions;
import io.github.mfuerstenau.leia.protocol.search.Similarity;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The defaults of search and explain, which leia-client's settings hold for every frontend (ADR 0136). */
class QueriesTest {

    @Test
    void parsesWithLucenesDefaults() {
        assertThat(Queries.PARSER_DEFAULTS)
                .isEqualTo(new ParserOptions(
                        false, 0, 0, true, Optional.empty(), List.of(), Optional.empty(), Optional.empty()));
        assertThat(Queries.FUZZY_MAX_EDITS).isEqualTo(2);
    }

    @Test
    void scoresWithBm25AndLucenesDefaults() {
        assertThat(Queries.BM25)
                .isEqualTo(new Similarity(
                        Optional.of(new Bm25Similarity(1.2f, 0.75f)), Optional.empty(), Optional.empty()));
    }
}
