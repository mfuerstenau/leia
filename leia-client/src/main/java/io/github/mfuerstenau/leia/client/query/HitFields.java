package io.github.mfuerstenau.leia.client.query;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.values.ControlChars;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The stored fields that the search screen loads per hit (ADR 0010, ADR 0012). The index doesn't
 * record which fields are stored, so every field is offered until a scan of the stored fields has
 * found them (ADR 0113); {@link FieldsForm} chooses them.
 *
 * @param names the fields offered, in field number order
 * @param shown whether each field is shown
 */
public record HitFields(List<String> names, List<Boolean> shown) {

    public HitFields {
        names = List.copyOf(names);
        shown = List.copyOf(shown);
    }

    /** Every field, in field number order. */
    public static HitFields of(List<IndexField> fields) {
        return new HitFields(fields.stream().map(IndexField::name).toList(), Collections.nCopies(fields.size(), true));
    }

    /**
     * Only the fields of {@code stored}, those that documents store values in (ADR 0113), each shown
     * as it was.
     */
    public HitFields storedOnly(Collection<String> stored) {
        Set<String> wanted = Set.copyOf(stored);
        List<String> kept = new ArrayList<>();
        List<Boolean> keptShown = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            if (wanted.contains(names.get(i))) {
                kept.add(names.get(i));
                keptShown.add(shown.get(i));
            }
        }
        return new HitFields(kept, keptShown);
    }

    /**
     * The same fields, of which only {@code fields} are shown (ADR 0143 §3).
     *
     * @throws IllegalArgumentException for a field not among {@link #names}
     */
    public HitFields withShown(Collection<String> fields) {
        for (String field : fields) {
            if (!names.contains(field)) {
                throw new IllegalArgumentException("The hits cannot show " + ControlChars.escape(field));
            }
        }
        return new HitFields(names, names.stream().map(fields::contains).toList());
    }

    /** The fields that are shown, in field number order. */
    public List<String> shownNames() {
        return param().orElse(names);
    }

    /** The fields to load, as {@code startSearch} takes them: empty while every field is shown. */
    public Optional<List<String>> param() {
        if (!shown.contains(false)) {
            return Optional.empty();
        }
        List<String> fields = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            if (shown.get(i).booleanValue()) {
                fields.add(names.get(i));
            }
        }
        return Optional.of(fields);
    }

    /** How many fields the hits show, unless it is all of them, for the details panel. */
    public Optional<Message> text() {
        long count = shown.stream().filter(Boolean::booleanValue).count();
        if (count == names.size()) {
            return Optional.empty();
        }
        if (count == 0) {
            return Optional.of(Messages.of("client-hit-fields-none"));
        }
        if (count <= 3) {
            return Optional.of(Messages.of(
                    "client-hit-fields-names",
                    Arg.text(
                            "names",
                            param().orElse(List.of()).stream()
                                    .map(ControlChars::escape)
                                    .collect(Collectors.joining(" · ")))));
        }
        return Optional.of(
                Messages.of("client-hit-fields-count", Arg.number("shown", count), Arg.number("all", names.size())));
    }
}
