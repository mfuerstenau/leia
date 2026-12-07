package io.github.mfuerstenau.leia.tui.app;

import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LangChoice;
import io.github.mfuerstenau.leia.tui.text.Words;
import java.util.List;

/** The languages as the TUI shows and cycles them (ADR 0155 §9). */
final class Languages {

    private Languages() {}

    /** What chose the language, in the language of {@code words}. */
    static String source(Words words, LangChoice.Source source) {
        return switch (source) {
            case FLAG -> "--lang";
            case ENV -> "LEIA_LANG";
            case SAVED -> words.t("tui-language-source-saved");
            case DEFAULT -> words.t("tui-language-source-default");
        };
    }

    /**
     * The language after {@code current} among {@code languages}, in their order, and after the last
     * the first; the first if {@code current} is none of them.
     */
    static Lang next(List<Lang> languages, Lang current) {
        if (languages.isEmpty()) {
            return current;
        }
        int at = languages.indexOf(current);
        return languages.get((at + 1) % languages.size());
    }
}
