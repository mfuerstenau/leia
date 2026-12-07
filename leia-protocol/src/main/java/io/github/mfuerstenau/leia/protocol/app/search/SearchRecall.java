package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.knn.KnnRecallResult;
import io.github.mfuerstenau.leia.protocol.knn.StartKnnRecallParams;
import java.util.Optional;

/**
 * The recall check of the KNN mode (ADR 0086), whole: its rows are the result's worst targets for a
 * sample, or the documents its one target missed (ADR 0143 §2).
 *
 * @param params what it checks
 * @param running whether it runs
 * @param checked how many targets were checked so far
 * @param result the outcome, once it is done
 * @param error why it could not start or failed, or that it was stopped
 * @param rows how many rows it has
 * @param selected the selected row
 */
public record SearchRecall(
        StartKnnRecallParams params,
        boolean running,
        long checked,
        Optional<KnnRecallResult> result,
        Optional<Message> error,
        int rows,
        int selected) {}
