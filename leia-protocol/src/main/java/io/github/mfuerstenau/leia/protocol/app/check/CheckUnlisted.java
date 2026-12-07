package io.github.mfuerstenau.leia.protocol.app.check;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.check.IndexCheck;
import java.util.List;

/**
 * What the last check found of an index that isn't listed, such as one that came after the listing
 * (ADR 0146): each of several indexes checked, or a single one that isn't clean.
 *
 * @param name the index directory, as shown: below the opened path
 * @param named whether several indexes were checked, so that its lines name it
 * @param check what the check found
 * @param summary what its summary line says, such as {@code segments_3, 2 segments, no problems}
 * @param problems what is wrong with it besides its broken segments, worded
 */
public record CheckUnlisted(String name, boolean named, IndexCheck check, Message summary, List<Message> problems) {}
