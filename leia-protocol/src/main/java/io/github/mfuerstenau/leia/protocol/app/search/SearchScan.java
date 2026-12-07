package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.search.StartStoredScanParams;
import io.github.mfuerstenau.leia.protocol.search.StoredScanHit;
import io.github.mfuerstenau.leia.protocol.search.StoredScanResult;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The regex scan of the stored values (ADR 0027), its hits as a window around the selected one (ADR
 * 0141 §1): they arrive while it runs.
 *
 * @param params what it scans for
 * @param running whether it runs
 * @param scannedDocs how many documents were scanned so far
 * @param matchedValues how many values matched so far, or in all
 * @param result the outcome, once it is done
 * @param error why it could not start or failed, or that it was stopped; the hits in stay
 * @param list the id of the list: new with each scan
 * @param offset the place of the window's first hit among the hits
 * @param size how many hits are in
 * @param selected the selected hit, among all of them; none before the first
 * @param hits the hits of the window
 */
public record SearchScan(
        StartStoredScanParams params,
        boolean running,
        long scannedDocs,
        long matchedValues,
        Optional<StoredScanResult> result,
        Optional<Message> error,
        long list,
        int offset,
        int size,
        OptionalInt selected,
        List<StoredScanHit> hits) {}
