package io.github.mfuerstenau.leia.tui.app;

import io.github.mfuerstenau.leia.i18n.BrokenFile;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LangChoice;
import io.github.mfuerstenau.leia.i18n.Reason;
import io.github.mfuerstenau.leia.tui.text.Structures;
import io.github.mfuerstenau.leia.tui.text.Words;
import java.nio.file.Path;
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
     * A file left out as the start screen names it, short enough for its line: {@code fr/tui.ftl:12},
     * or {@code German/} for a folder that is no language's; the log has the whole path (ADR 0155 §8).
     */
    static String fileName(BrokenFile file) {
        Path path = Path.of(file.path());
        String name =
                path.getFileName() == null ? file.path() : path.getFileName().toString();
        if (file.reason() == Reason.BAD_CODE) {
            return name + "/";
        }
        return file.code() + "/" + name + (file.line() > 0 ? ":" + file.line() : "");
    }

    /** Why a file was left out, in the language of {@code words}. */
    static String problem(Words words, Reason reason) {
        return words.t("common-locale-problem-" + Structures.name(reason));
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
