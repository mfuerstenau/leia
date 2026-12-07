package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphNode;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphSegment;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * A visible row of the HNSW graphs (ADR 0085).
 *
 * @param kind what the row is
 * @param segment the segment the row belongs to
 * @param info the segment, for a {@code SEGMENT} row
 * @param expanded whether a {@code SEGMENT} or {@code LEVEL} row is expanded
 * @param level the level, for a {@code LEVEL}, {@code NODE} or {@code MORE} row
 * @param total the nodes of the level, for a {@code LEVEL} or {@code MORE} row
 * @param fetched the nodes of the level fetched, for a {@code LEVEL} or {@code MORE} row
 * @param node the node, for an {@code ENTRY} or {@code NODE} row
 * @param loading whether a page of a {@code LEVEL}'s nodes is being fetched
 * @param error why a page of a {@code LEVEL}'s nodes could not be fetched
 */
public record KnnGraphRow(
        KnnGraphRowKind kind,
        int segment,
        Optional<KnnGraphSegment> info,
        boolean expanded,
        OptionalInt level,
        int total,
        int fetched,
        Optional<KnnGraphNode> node,
        boolean loading,
        Optional<Message> error) {}
