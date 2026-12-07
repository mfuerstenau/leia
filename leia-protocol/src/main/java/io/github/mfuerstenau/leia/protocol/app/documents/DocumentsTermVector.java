package io.github.mfuerstenau.leia.protocol.app.documents;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.document.TermVectorTerm;
import java.util.List;
import java.util.Optional;

/**
 * The term vector of the selected field of the document shown, once fetched.
 *
 * @param field the field
 * @param terms its terms; empty if it could not be read
 * @param error why it could not be read
 */
public record DocumentsTermVector(String field, List<TermVectorTerm> terms, Optional<Message> error) {}
