//! The GUI's language (leia's ADR 0155 §9): `--lang`, then `LEIA_LANG`, then the language saved,
//! which `getLanguages` reports with the user's files, then English. The GUI doesn't read the
//! config folders: leia does, and hands it the files that parsed and names the ones left out (§8).

use std::sync::Arc;

use crate::i18n::{Lang, LangChoice, LangSource, LocaleFile, Locales, Origin};
use crate::protocol::{GetLanguagesResult, LocaleOrigin, UserLocaleFile};

/// The languages loaded and the one chosen, with what chose it.
pub struct Language {
    pub locales: Arc<Locales>,
    pub choice: LangChoice,
    /// Why the code that named no language is none: the files of it that were left out, as
    /// `path:line: PROBLEM`, leia's first, then those this parser refused.
    pub left_out: Vec<String>,
}

impl Language {
    /// English, chosen by nothing, until `getLanguages` answers.
    pub fn english() -> Language {
        Language {
            locales: Arc::new(Locales::bundled()),
            choice: LangChoice::resolve(&Locales::bundled(), None, None, None),
            left_out: Vec::new(),
        }
    }

    /// The language that `flag` (`--lang`), `env` (`LEIA_LANG`) or the language saved names,
    /// over the bundled languages and the user's files of `getLanguages`' answer.
    pub fn resolve(result: GetLanguagesResult, flag: Option<&str>, env: Option<&str>) -> Language {
        let locales = Arc::new(Locales::with_user_files(locale_files(result.user_files)));
        let choice = LangChoice::resolve(&locales, flag, env, result.saved.as_deref());
        let mut left_out = Vec::new();
        if let Some(unknown) = &choice.unknown {
            let code = Lang::primary(unknown);
            left_out.extend(
                result
                    .broken
                    .iter()
                    .filter(|file| file.code == code)
                    .map(|file| {
                        format!(
                            "{}:{}: {}",
                            file.path,
                            file.line.unwrap_or_default(),
                            file.problem
                        )
                    }),
            );
            left_out.extend(
                choice
                    .broken(&locales)
                    .iter()
                    .map(|file| format!("{}:{}: {:?}", file.path, file.line, file.reason)),
            );
        }
        Language {
            locales,
            choice,
            left_out,
        }
    }

    /// The language's name in itself and its code, with what chose it: `Deutsch (de, --lang)`.
    pub fn text(&self) -> String {
        let lang = &self.choice.lang;
        let named = format!("{} ({}", self.locales.native_name(lang), lang.0);
        match source_name(self.choice.source) {
            Some(source) if self.choice.unknown.is_none() => format!("{named}, {source})"),
            _ => format!("{named})"),
        }
    }

    /// The warning about a code that named no language, with why, if the files say.
    pub fn warning(&self) -> Option<String> {
        let unknown = self.choice.unknown.as_ref()?;
        let source = source_name(self.choice.source).unwrap_or("the default");
        let mut text = format!("Language {unknown} of {source} unknown: English instead");
        if let Some(first) = self.left_out.first() {
            text.push_str(&format!("; left out: {first}"));
        }
        Some(text)
    }
}

/// What chose the language, as the GUI names it; nothing for the default.
fn source_name(source: LangSource) -> Option<&'static str> {
    match source {
        LangSource::Flag => Some("--lang"),
        LangSource::Env => Some("LEIA_LANG"),
        LangSource::Saved => Some("the language saved"),
        LangSource::Default => None,
    }
}

/// The user's and the system's files of `getLanguages`, for this parser.
pub fn locale_files(files: Vec<UserLocaleFile>) -> Vec<LocaleFile> {
    files
        .into_iter()
        .map(|f| LocaleFile {
            code: f.code,
            origin: match f.origin {
                LocaleOrigin::User => Origin::User,
                LocaleOrigin::System => Origin::System,
                LocaleOrigin::Bundled => Origin::Bundled,
            },
            path: f.path,
            text: f.text,
        })
        .collect()
}

#[cfg(test)]
mod tests {
    use serde_json::json;

    use super::*;

    fn answer(value: serde_json::Value) -> GetLanguagesResult {
        serde_json::from_value(value).unwrap()
    }

    fn languages(saved: Option<&str>) -> GetLanguagesResult {
        answer(json!({
            "languages": [], "userFiles": [{
                "code": "fr", "origin": "USER", "path": "/u/locales/fr/language.ftl",
                "text": "language-name = Français\n"
            }],
            "broken": [{
                "path": "/u/locales/it/common.ftl", "code": "it", "origin": "USER", "line": 3,
                "problem": "FUNCTION"
            }],
            "saved": saved, "canSave": true
        }))
    }

    #[test]
    fn the_flag_then_the_environment_then_the_language_saved() {
        let flag = Language::resolve(languages(Some("de")), Some("fr-CA"), Some("de"));
        assert_eq!(flag.text(), "Français (fr, --lang)");
        let env = Language::resolve(languages(Some("fr")), None, Some("de-AT"));
        assert_eq!(env.text(), "Deutsch (de, LEIA_LANG)");
        let saved = Language::resolve(languages(Some("de")), None, None);
        assert_eq!(saved.text(), "Deutsch (de, the language saved)");
        let none = Language::resolve(languages(None), None, None);
        assert_eq!(none.text(), "English (en)");
        assert_eq!(none.warning(), None);
        assert_eq!(Language::english().text(), "English (en)");
    }

    #[test]
    fn an_unknown_code_gives_english_and_says_why_its_files_were_left_out() {
        let unknown = Language::resolve(languages(None), Some("it"), None);
        assert_eq!(unknown.choice.lang, Lang::en());
        assert_eq!(unknown.text(), "English (en)");
        assert_eq!(
            unknown.warning().as_deref(),
            Some(
                "Language it of --lang unknown: English instead; \
                 left out: /u/locales/it/common.ftl:3: FUNCTION"
            )
        );
        let saved = Language::resolve(languages(Some("xx")), None, None);
        assert_eq!(
            saved.warning().as_deref(),
            Some("Language xx of the language saved unknown: English instead")
        );
    }
}
