package io.github.mfuerstenau.leia.tui.app;

import dev.tamboui.text.Line;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.i18n.BrokenFile;
import io.github.mfuerstenau.leia.i18n.LangChoice;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import java.util.List;

/**
 * What the tab line says about the last reopen, or the footer about the last export or theme, until
 * the next key.
 */
sealed interface Notice {

    record Reopening() implements Notice {}

    record Unchanged(String segmentsFile) implements Notice {}

    record Reopened(String text) implements Notice {}

    record Failed(String error) implements Notice {}

    /**
     * A screen or key that the open index lacks (ADR 0044): what it is, and why, such as {@code
     * needs a reader}.
     */
    record NotSupported(String what, String reason) implements Notice {}

    /** The document was written or copied: what, and where. */
    record Exported(String text) implements Notice {}

    record ExportFailed(String error) implements Notice {}

    /** {@code E} while an export runs. */
    record ExportRunning() implements Notice {}

    /** Why a jump goes nowhere, as a screen session's view says, such as a segment the open reader doesn't have (ADR 0051). */
    record Note(String text) implements Notice {}

    /** {@code D} on the start screen, when there is no {@code runtimes/} to download into (ADR 0080). */
    record CannotDownload(String reason) implements Notice {}

    /** {@code T} on the start screen switched to the theme {@code id} (ADR 0096). */
    record ThemeChanged(String id) implements Notice {}

    /** Theme files of the user's that leia refused, such as ones from before a slot was added (ADR 0121). */
    record ThemesLeftOut(List<String> reasons) implements Notice {}

    /**
     * The language that {@code --lang}, {@code LEIA_LANG} or the saved one named is no language's,
     * so English shows (ADR 0155 §9): the code, and what named it.
     */
    record LanguageUnknown(String code, LangChoice.Source source) implements Notice {}

    /** Language files of the user's or the system's that leia left out whole (ADR 0155 §8). */
    record LanguagesLeftOut(List<BrokenFile> files) implements Notice {

        public LanguagesLeftOut {
            files = List.copyOf(files);
        }
    }

    /** {@code N} on the start screen switched to the language of the words now held (ADR 0155 §9). */
    record LanguageChanged() implements Notice {}

    /** {@code U} on the start screen turned the update check at start on or off (ADR 0171). */
    record UpdateCheckChanged(boolean on) implements Notice {}

    /** The scan of the stored fields failed (ADR 0113). */
    record StoredFieldsFailed(String error) implements Notice {}

    /** {@code b} on the overview, on a field the stored fields scan found no value of (ADR 0114). */
    record NotStored(String field) implements Notice {}

    /** The notice in the language of {@code words}. */
    default Line line(Words words) {
        return switch (this) {
            case Reopening _ -> Line.from(words.t("common-reopening"));
            case Unchanged unchanged ->
                Line.from(words.t("tui-notice-unchanged", Arg.text("file", unchanged.segmentsFile())));
            case Reopened reopened -> Line.from(words.t("tui-notice-reopened", Arg.text("text", reopened.text())));
            case Failed failed ->
                Line.styled(
                        words.t("common-reopen-failed", Arg.text("error", failed.error())),
                        Palette.current().error());
            case NotSupported notSupported ->
                Line.styled(
                        words.t(
                                "tui-notice-not-supported",
                                Arg.text("what", notSupported.what()),
                                Arg.text("reason", notSupported.reason())),
                        Palette.current().warning());
            case Exported exported ->
                Line.styled(exported.text(), Palette.current().success());
            case ExportFailed failed ->
                Line.styled(
                        words.t("tui-notice-export-failed", Arg.text("error", failed.error())),
                        Palette.current().error());
            case ExportRunning _ -> Line.from(words.t("tui-notice-export-running", Arg.text("key", words.keys("Esc"))));
            case Note note -> Line.styled(note.text(), Palette.current().warning());
            case CannotDownload cannot ->
                Line.styled(
                        words.t("tui-notice-cannot-download", Arg.text("reason", cannot.reason())),
                        Palette.current().warning());
            case ThemeChanged changed -> Line.from(words.t("tui-notice-theme", Arg.text("theme", changed.id())));
            case ThemesLeftOut left ->
                Line.styled(
                        words.t(
                                "tui-notice-themes-left-out",
                                Arg.text("reason", left.reasons().getFirst()),
                                Arg.number("more", left.reasons().size() - 1L)),
                        Palette.current().warning());
            case LanguageUnknown unknown ->
                Line.styled(
                        words.t(
                                "common-language-unknown",
                                Arg.text("code", unknown.code()),
                                Arg.text("source", Languages.source(words, unknown.source()))),
                        Palette.current().warning());
            case LanguagesLeftOut left -> {
                BrokenFile first = left.files().getFirst();
                yield Line.styled(
                        words.t(
                                "tui-notice-languages-left-out",
                                Arg.text("file", Languages.fileName(first)),
                                Arg.text("problem", Languages.problem(words, first.reason())),
                                Arg.number("more", left.files().size() - 1L)),
                        Palette.current().warning());
            }
            case StoredFieldsFailed failed ->
                Line.styled(
                        words.t("tui-notice-stored-fields-failed", Arg.text("error", failed.error())),
                        Palette.current().error());
            case UpdateCheckChanged changed ->
                Line.from(words.t(changed.on() ? "tui-notice-update-check-on" : "tui-notice-update-check-off"));
            case LanguageChanged _ ->
                Line.from(words.t(
                        "tui-notice-language", Arg.text("language", words.tr().languageName())));
            case NotStored notStored ->
                Line.styled(
                        words.t("tui-notice-not-stored", Arg.text("field", notStored.field())),
                        Palette.current().warning());
        };
    }

    /**
     * Whether the notice takes the footer, which is wider than the tab line: the outcome of an export
     * names its file, and the start screen has no tab line.
     */
    default boolean inFooter() {
        return this instanceof Exported
                || this instanceof ExportFailed
                || this instanceof CannotDownload
                || this instanceof ThemeChanged
                || this instanceof ThemesLeftOut
                || this instanceof LanguageUnknown
                || this instanceof LanguagesLeftOut
                || this instanceof LanguageChanged
                || this instanceof UpdateCheckChanged
                || this instanceof StoredFieldsFailed;
    }
}
