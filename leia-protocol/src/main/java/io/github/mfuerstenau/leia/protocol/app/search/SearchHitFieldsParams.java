package io.github.mfuerstenau.leia.protocol.app.search;

import java.util.List;

/**
 * Params of {@code setSearchHitFields}.
 *
 * @param session the search screen's session
 * @param shown the stored fields the hits show, among the view's {@code hitFields}
 */
public record SearchHitFieldsParams(long session, List<String> shown) {}
