package io.github.mfuerstenau.leia.protocol.app.runtimes;

import java.util.List;

/**
 * Params of {@code planRuntimes} (ADR 0080, ADR 0081).
 *
 * @param runtimes the folders of the runtimes to offer, such as the missing and incomplete ones of
 *     {@code getRuntimes}
 * @param present the folders of the runtimes that are there, such as the loaded ones, planned only to
 *     be shown
 */
public record PlanRuntimesParams(List<String> runtimes, List<String> present) {}
