package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.Optional;

/**
 * A likely cause of a document not matching (ADR 0162).
 *
 * @param kind what it says
 * @param message what it says, in leia's words
 * @param field the field it is about; absent for a hint about the whole query
 * @param term the term it is about, as text; absent for a hint about a field
 * @param jump where it leads
 */
public record SearchHint(
        SearchHintKind kind, Message message, Optional<String> field, Optional<String> term, SearchHintJump jump) {}
