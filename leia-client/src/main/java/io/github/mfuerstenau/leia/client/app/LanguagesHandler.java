package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.client.i18n.LanguageStore;
import io.github.mfuerstenau.leia.i18n.BrokenFile;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LocaleFile;
import io.github.mfuerstenau.leia.i18n.Locales;
import io.github.mfuerstenau.leia.i18n.Origin;
import io.github.mfuerstenau.leia.i18n.Reason;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.i18n.BrokenLocaleFile;
import io.github.mfuerstenau.leia.protocol.app.i18n.GetLanguagesResult;
import io.github.mfuerstenau.leia.protocol.app.i18n.LanguageInfo;
import io.github.mfuerstenau.leia.protocol.app.i18n.LocaleOrigin;
import io.github.mfuerstenau.leia.protocol.app.i18n.LocaleProblem;
import io.github.mfuerstenau.leia.protocol.app.i18n.SetLanguageParams;
import io.github.mfuerstenau.leia.protocol.app.i18n.UserLocaleFile;
import java.util.OptionalInt;
import java.util.stream.Collectors;

/**
 * The methods {@code getLanguages} and {@code setLanguage} (ADR 0155 §8, §9): the languages of
 * {@link LanguageStore}, for a frontend that doesn't read the config folders, and the language saved.
 */
final class LanguagesHandler {

    private final LanguageStore store;

    LanguagesHandler(LanguageStore store) {
        this.store = store;
    }

    /** The languages as the folders have them now. */
    GetLanguagesResult get() {
        return result(store.locales());
    }

    /**
     * Saves the language of {@code params}, or clears the saved one.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a code that is no language's
     */
    GetLanguagesResult set(SetLanguageParams params) throws RpcException {
        Locales locales = store.locales();
        if (params.code().isPresent()) {
            String code = params.code().get();
            Lang lang = locales.parse(code)
                    .orElseThrow(() -> new RpcException(
                            ErrorCode.INVALID_PARAMS,
                            "No language \"" + code + "\"; there are "
                                    + locales.languages().stream()
                                            .map(Lang::code)
                                            .collect(Collectors.joining(", "))));
            store.save(lang);
        } else {
            store.clear();
        }
        return result(locales);
    }

    private GetLanguagesResult result(Locales locales) {
        return new GetLanguagesResult(
                locales.languages().stream()
                        .map(lang -> new LanguageInfo(
                                lang.code(),
                                locales.nativeName(lang),
                                locales.origins(lang).stream()
                                        .map(LanguagesHandler::origin)
                                        .toList()))
                        .toList(),
                locales.userFiles().stream().map(LanguagesHandler::file).toList(),
                locales.broken().stream().map(LanguagesHandler::broken).toList(),
                store.saved(),
                store.canSave());
    }

    private static UserLocaleFile file(LocaleFile file) {
        return new UserLocaleFile(file.code(), origin(file.origin()), file.path(), file.text());
    }

    private static BrokenLocaleFile broken(BrokenFile file) {
        return new BrokenLocaleFile(
                file.path(),
                file.code(),
                origin(file.origin()),
                file.line() > 0 ? OptionalInt.of(file.line()) : OptionalInt.empty(),
                problem(file.reason()));
    }

    private static LocaleProblem problem(Reason reason) {
        return switch (reason) {
            case SYNTAX -> LocaleProblem.SYNTAX;
            case FUNCTION -> LocaleProblem.FUNCTION;
            case TERM_ARGUMENTS -> LocaleProblem.TERM_ARGUMENTS;
            case TERM_ATTRIBUTE -> LocaleProblem.TERM_ATTRIBUTE;
            case SELECTOR -> LocaleProblem.SELECTOR;
            case NO_DEFAULT -> LocaleProblem.NO_DEFAULT;
            case NUMBER_LITERAL -> LocaleProblem.NUMBER_LITERAL;
            case DUPLICATE -> LocaleProblem.DUPLICATE;
            case PLURAL_RULE -> LocaleProblem.PLURAL_RULE;
            case UNREADABLE -> LocaleProblem.UNREADABLE;
            case BAD_CODE -> LocaleProblem.BAD_CODE;
        };
    }

    private static LocaleOrigin origin(Origin origin) {
        return switch (origin) {
            case USER -> LocaleOrigin.USER;
            case SYSTEM -> LocaleOrigin.SYSTEM;
            case BUNDLED -> LocaleOrigin.BUNDLED;
        };
    }
}
