package io.github.mfuerstenau.leia.protocol.app.values;

import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import java.util.Optional;

/**
 * The encoding that the stored values confirm.
 *
 * @param encoding absent if none does: the field stores nothing there, mixes types, or holds other
 *     values; nothing is guessed
 */
public record InferredEncoding(Optional<DocValuesNumber> encoding) {}
