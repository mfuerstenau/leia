//! The GUI's language (leia's ADR 0155 §9): `--lang`, then `LEIA_LANG`, then the language saved,
//! which `getLanguages` reports with the user's files, then English. The GUI doesn't read the
//! config folders: leia does, and hands it the files that parsed and names the ones left out (§8).

use std::sync::Arc;

use crate::i18n::{Arg, Lang, LangChoice, LangSource, LocaleFile, Locales, Origin, Reason, Tr};
use crate::protocol::{GetLanguagesResult, LocaleOrigin, LocaleProblem, UserLocaleFile};

/// A file of a language, or a folder of `locales/`, that was left out whole (ADR 0155 §8).
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct LeftOut {
    pub path: String,
    /// The line where the entry starts in which the problem is; none for a file that can't be
    /// read and a folder that is no language's.
    pub line: Option<usize>,
    pub reason: Reason,
}

/// The languages loaded and the one chosen, with what chose it, and its translator.
pub struct Language {
    pub locales: Arc<Locales>,
    pub choice: LangChoice,
    /// The translator into the language chosen, which the app puts into each frame's context.
    pub tr: Tr,
    /// Why the code that named no language is none: the files of it that were left out, as
    /// `path:line: PROBLEM`, leia's first, then those this parser refused.
    pub left_out: Vec<String>,
    /// Every file left out, of any language: leia's, then those this parser refused, which About
    /// names whatever language is chosen.
    pub files_left_out: Vec<LeftOut>,
    /// Whether leia can save a language chosen; not before `getLanguages` answers.
    pub can_save: bool,
    /// Chosen in the GUI for this run, without being saved.
    pub this_run: bool,
}

impl Language {
    /// The language that `flag` (`--lang`) or `env` (`LEIA_LANG`) names among the bundled ones,
    /// until `getLanguages` answers, so that the first frames and the window of a leia that can't
    /// start are in it too (ADR 0155 §8); a user's language is English until then.
    pub fn early(flag: Option<&str>, env: Option<&str>) -> Language {
        let locales = crate::words::bundled();
        let mut choice = LangChoice::resolve(&locales, flag, env, None);
        // A user's language isn't known yet: no warning until leia says it is none.
        choice.unknown = None;
        Language::of(locales, choice, Vec::new(), false)
    }

    /// English, chosen by nothing.
    #[cfg(test)]
    pub fn english() -> Language {
        Language::early(None, None)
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
        let mut files_left_out: Vec<LeftOut> = result
            .broken
            .iter()
            .map(|file| LeftOut {
                path: file.path.clone(),
                line: file.line.and_then(|line| usize::try_from(line).ok()),
                reason: reason(&file.problem),
            })
            .collect();
        for file in locales.broken() {
            if !files_left_out.iter().any(|left| left.path == file.path) {
                files_left_out.push(LeftOut {
                    path: file.path.clone(),
                    line: (file.line > 0).then_some(file.line),
                    reason: file.reason,
                });
            }
        }
        let mut language = Language::of(locales, choice, left_out, result.can_save);
        language.files_left_out = files_left_out;
        language
    }

    /// Each file left out, as About names it: `Left out: /u/locales/fr/tui.ftl:12, a function call`.
    pub fn left_out_lines(&self, tr: &Tr) -> Vec<String> {
        self.files_left_out
            .iter()
            .map(|file| {
                let place = match file.line {
                    Some(line) => format!("{}:{line}", file.path), // not words
                    None => file.path.clone(),
                };
                tr.t_args(
                    "gui-about-language-left-out",
                    &[
                        Arg::text("file", place),
                        Arg::text("problem", tr.t(reason_key(file.reason))),
                    ],
                )
            })
            .collect()
    }

    fn of(
        locales: Arc<Locales>,
        choice: LangChoice,
        left_out: Vec<String>,
        can_save: bool,
    ) -> Language {
        let tr = locales.tr(choice.lang.clone());
        Language {
            locales,
            choice,
            tr,
            left_out,
            files_left_out: Vec::new(),
            can_save,
            this_run: false,
        }
    }

    /// The languages to choose from, each with its name in itself, by code.
    pub fn languages(&self) -> Vec<(Lang, String)> {
        self.locales
            .languages()
            .into_iter()
            .map(|lang| {
                let name = self.locales.native_name(&lang);
                (lang, name)
            })
            .collect()
    }

    /// The language chosen in the GUI: saved, if leia saved it, else for this run.
    pub fn choose(&mut self, lang: Lang, saved: bool) {
        self.tr = self.locales.tr(lang.clone());
        self.choice = LangChoice {
            lang,
            source: LangSource::Saved,
            unknown: None,
        };
        self.left_out.clear();
        self.this_run = !saved;
    }

    /// The language's name in itself and its code, with what chose it: `Deutsch (de, --lang)`.
    pub fn text(&self, tr: &Tr) -> String {
        let lang = &self.choice.lang;
        let name = Arg::text("name", self.locales.native_name(lang));
        let code = Arg::text("code", &lang.0);
        match self.source(tr) {
            Some(source) if self.choice.unknown.is_none() => tr.t_args(
                "common-language-chosen-by",
                &[name, code, Arg::text("source", source)],
            ),
            _ => tr.t_args("common-language-chosen", &[name, code]),
        }
    }

    /// The warning about a code that named no language, with why, if the files say.
    pub fn warning(&self, tr: &Tr) -> Option<String> {
        let unknown = self.choice.unknown.as_ref()?;
        let source = self
            .source(tr)
            .unwrap_or_else(|| tr.t("gui-language-source-default"));
        let args = [Arg::text("code", unknown), Arg::text("source", source)];
        Some(match self.left_out.first() {
            Some(first) => tr.t_args(
                "gui-language-unknown-left-out",
                &[args[0].clone(), args[1].clone(), Arg::text("file", first)],
            ),
            None => tr.t_args("common-language-unknown", &args),
        })
    }

    /// What chose the language, as the GUI names it; nothing for the default.
    fn source(&self, tr: &Tr) -> Option<String> {
        if self.this_run {
            return Some(tr.t("gui-language-source-this-run"));
        }
        match self.choice.source {
            LangSource::Flag => Some("--lang".into()),
            LangSource::Env => Some("LEIA_LANG".into()),
            LangSource::Saved => Some(tr.t("gui-language-source-saved")),
            LangSource::Default => None,
        }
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

/// leia's problem as this parser's reason, which it is one to one.
fn reason(problem: &LocaleProblem) -> Reason {
    match problem {
        LocaleProblem::Syntax => Reason::Syntax,
        LocaleProblem::Function => Reason::Function,
        LocaleProblem::TermArguments => Reason::TermArguments,
        LocaleProblem::TermAttribute => Reason::TermAttribute,
        LocaleProblem::Selector => Reason::Selector,
        LocaleProblem::NoDefault => Reason::NoDefault,
        LocaleProblem::NumberLiteral => Reason::NumberLiteral,
        LocaleProblem::Duplicate => Reason::Duplicate,
        LocaleProblem::PluralRule => Reason::PluralRule,
        LocaleProblem::Unreadable => Reason::Unreadable,
        LocaleProblem::BadCode => Reason::BadCode,
    }
}

/// Why a file was left out, the key of its words in `common.ftl`, which the TUI shows too.
fn reason_key(reason: Reason) -> &'static str {
    match reason {
        Reason::Syntax => "common-locale-problem-syntax",
        Reason::Function => "common-locale-problem-function",
        Reason::TermArguments => "common-locale-problem-term-arguments",
        Reason::TermAttribute => "common-locale-problem-term-attribute",
        Reason::Selector => "common-locale-problem-selector",
        Reason::NoDefault => "common-locale-problem-no-default",
        Reason::NumberLiteral => "common-locale-problem-number-literal",
        Reason::Duplicate => "common-locale-problem-duplicate",
        Reason::PluralRule => "common-locale-problem-plural-rule",
        Reason::Unreadable => "common-locale-problem-unreadable",
        Reason::BadCode => "common-locale-problem-bad-code",
    }
}

#[cfg(test)]
mod tests {
    use serde_json::json;

    use super::*;
    use crate::words::english;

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
        assert_eq!(flag.text(&english()), "Français (fr, --lang)");
        let env = Language::resolve(languages(Some("fr")), None, Some("de-AT"));
        assert_eq!(env.text(&english()), "Deutsch (de, LEIA_LANG)");
        let saved = Language::resolve(languages(Some("de")), None, None);
        assert_eq!(saved.text(&english()), "Deutsch (de, the language saved)");
        let none = Language::resolve(languages(None), None, None);
        assert_eq!(none.text(&english()), "English (en)");
        assert_eq!(none.warning(&english()), None);
        assert_eq!(Language::english().text(&english()), "English (en)");
    }

    #[test]
    fn an_unknown_code_gives_english_and_says_why_its_files_were_left_out() {
        let unknown = Language::resolve(languages(None), Some("it"), None);
        assert_eq!(unknown.choice.lang, Lang::en());
        assert_eq!(unknown.text(&english()), "English (en)");
        assert_eq!(
            unknown.warning(&english()).as_deref(),
            Some(
                "Language it of --lang unknown: English instead; \
                 left out: /u/locales/it/common.ftl:3: FUNCTION"
            )
        );
        let saved = Language::resolve(languages(Some("xx")), None, None);
        assert_eq!(
            saved.warning(&english()).as_deref(),
            Some("Language xx of the language saved unknown: English instead")
        );
    }

    #[test]
    fn every_file_left_out_is_named_whatever_language_is_chosen() {
        let mut answer = languages(None);
        answer.broken.push(
            serde_json::from_value(json!({
                "path": "/u/locales/German", "code": "German", "origin": "SYSTEM",
                "problem": "BAD_CODE"
            }))
            .unwrap(),
        );
        let mut language = Language::resolve(answer, Some("fr"), None);
        assert_eq!(language.warning(&english()), None);
        let lines = [
            "Left out: /u/locales/it/common.ftl:3, a function call",
            "Left out: /u/locales/German, no language code",
        ];
        assert_eq!(language.left_out_lines(&english()), lines);
        language.choose(Lang("de".into()), true);
        assert_eq!(
            language.left_out_lines(&language.tr),
            [
                "Ausgelassen: /u/locales/it/common.ftl:3, Funktionsaufruf",
                "Ausgelassen: /u/locales/German, kein Sprachcode",
            ]
        );
        assert!(Language::english().left_out_lines(&english()).is_empty());
    }

    #[test]
    fn the_flag_or_the_environment_chooses_a_bundled_language_before_leia_answers() {
        let flag = Language::early(Some("de-AT"), Some("en"));
        assert_eq!(flag.choice.lang, Lang("de".into()));
        assert_eq!(flag.tr.t("common-language"), "Sprache");
        assert!(!flag.can_save, "nothing is saved before leia answers");
        // A user's language isn't known until leia hands its files over: English, no warning.
        let user = Language::early(None, Some("fr"));
        assert_eq!(user.choice.lang, Lang::en());
        assert_eq!(user.warning(&english()), None);
    }

    #[test]
    fn a_language_chosen_translates_at_once_and_says_whether_it_was_saved() {
        let mut language = Language::resolve(languages(None), None, None);
        let names: Vec<String> = language.languages().into_iter().map(|(_, n)| n).collect();
        assert_eq!(names, ["Deutsch", "English", "Français"]);
        language.choose(Lang("de".into()), true);
        assert_eq!(language.tr.t("gui-appearance-theme"), "Farbschema");
        assert_eq!(
            language.text(&language.tr),
            "Deutsch (de, gespeicherte Sprache)"
        );
        language.choose(Lang("fr".into()), false);
        assert!(language.this_run);
        assert_eq!(
            language.text(&english()),
            "Français (fr, chosen for this run)"
        );
        // A key that French lacks is English's.
        assert_eq!(language.tr.t("gui-appearance-theme"), "Theme");
    }
}
