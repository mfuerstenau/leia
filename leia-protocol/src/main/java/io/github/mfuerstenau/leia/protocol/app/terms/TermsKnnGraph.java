package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphNodeResult;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphResult;
import java.util.List;
import java.util.Optional;

/**
 * The HNSW graphs of the selected vector field (ADR 0085): its visible rows as a window around the
 * selection (ADR 0141), and the neighbours of the node shown, whole, since a graph's M bounds them.
 *
 * @param field the vector field
 * @param graph the graphs as the server sent them; empty if they could not be read
 * @param error why they could not be read
 * @param list the list's id, which changes when the graphs are fetched again
 * @param offset the place of {@code rows}' first among the visible rows
 * @param size how many rows are visible: the segments, each followed by what of it is expanded
 * @param rows the visible rows from {@code offset} on
 * @param selected the selected row, among the visible ones
 * @param shown the node whose neighbours are shown, the last of the walk
 * @param shownList the id of the node shown, which changes with each step of the walk; 0 without one
 * @param neighbour the selected neighbour of the node shown, in the order of its levels
 * @param walk the ordinals of the nodes the walk went through, the node shown last
 * @param nodeError why the node asked for last could not be fetched
 */
public record TermsKnnGraph(
        String field,
        Optional<GetKnnGraphResult> graph,
        Optional<Message> error,
        long list,
        int offset,
        int size,
        List<KnnGraphRow> rows,
        int selected,
        Optional<GetKnnGraphNodeResult> shown,
        long shownList,
        int neighbour,
        List<Integer> walk,
        Optional<Message> nodeError) {}
