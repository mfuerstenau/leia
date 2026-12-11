package io.github.mfuerstenau.leia.protocol.app.overview;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;
import java.util.Optional;

/**
 * Where the schema differs across the open index's segments (ADR 0160), once checked: each field's
 * findings are its row's {@code schema}.
 *
 * @param fields how many fields differ
 * @param index what differs that isn't one field's: two index sorts, unsorted segments, two
 *     soft-deletes or parent fields
 * @param error why the check failed
 */
public record OverviewSchema(int fields, List<Message> index, Optional<Message> error) {

    public OverviewSchema {
        index = List.copyOf(index);
    }
}
