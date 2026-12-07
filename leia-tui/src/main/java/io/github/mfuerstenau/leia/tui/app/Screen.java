package io.github.mfuerstenau.leia.tui.app;

import io.github.mfuerstenau.leia.tui.text.Structures;
import io.github.mfuerstenau.leia.tui.text.Words;

/**
 * The screens; {@code 1} to {@code 7} switch between them. All but the analysis screen need an
 * open index. Without a reader, only the commits and check screens show the index (ADR 0021, ADR
 * 0022). Each is named as the GUI names its place, {@code common-place-<name>} (ADR 0155).
 */
enum Screen {
    OVERVIEW,
    DOCUMENTS,
    TERMS,
    COMMITS,
    SEARCH,
    ANALYSIS,
    CHECK;

    /** Its name in the language, such as {@code Overview}. */
    String name(Words words) {
        return words.t("common-place-" + Structures.name(this));
    }

    /** The tab's title: its key and name. */
    // The tab's key is its place in the declaration, 1 to 9
    @SuppressWarnings("EnumOrdinal")
    String title(Words words) {
        return (ordinal() + 1) + " " + name(words);
    }
}
