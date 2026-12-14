package io.github.mfuerstenau.leia.protocol.app.overview;

import io.github.mfuerstenau.leia.protocol.app.session.SessionView;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.SkippedIndex;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * What the overview shows (ADR 0019, ADR 0113, ADR 0140): the result of {@code startOverview},
 * {@code getOverview} and each of the overview's operations.
 *
 * @param session the overview's screen session
 * @param version the version of this view, which goes up exactly when what it shows changes
 * @param stats the statistics of the open index
 * @param skipped the index directories found below the opened path but left out (ADR 0021)
 * @param topN how many top terms are shown, and scanned for
 * @param sort what the table of fields is sorted by
 * @param descending whether it is sorted the other way
 * @param rows the fields in table order
 * @param selectedRow the selected row of {@code rows}; empty without fields
 * @param totalTerms the terms of all fields, once every field with postings is counted
 * @param topTerms the selected field's top terms, once its scan is done
 * @param storedFields the scan of the stored fields, once one was started
 * @param scanning whether a term scan runs
 * @param busy whether a scan runs, of terms or of the stored fields: {@code cancelOverview} stops it
 * @param schema where the schema differs across the segments (ADR 0160), once checked; absent
 *     before, and for a runtime without {@code SCHEMA_DIFFERENCES}
 */
public record OverviewView(
        long session,
        long version,
        GetIndexStatsResult stats,
        List<SkippedIndex> skipped,
        int topN,
        OverviewSort sort,
        boolean descending,
        List<OverviewRow> rows,
        OptionalInt selectedRow,
        OptionalLong totalTerms,
        Optional<OverviewTopTerms> topTerms,
        Optional<OverviewStoredFields> storedFields,
        boolean scanning,
        boolean busy,
        Optional<OverviewSchema> schema)
        implements SessionView {}
