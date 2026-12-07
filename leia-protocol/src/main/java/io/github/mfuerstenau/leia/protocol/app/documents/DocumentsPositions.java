package io.github.mfuerstenau.leia.protocol.app.documents;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.document.TermPosition;
import java.util.List;
import java.util.Optional;

/**
 * Where the term hit's term occurs in the document shown, once fetched.
 *
 * @param positions where it occurs; empty without positions indexed, or if they could not be read
 * @param error why they could not be read
 */
public record DocumentsPositions(List<TermPosition> positions, Optional<Message> error) {}
