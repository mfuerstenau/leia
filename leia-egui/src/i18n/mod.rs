//! The texts of the GUI (ADR 0155): leia's subset of Fluent, parsed here as leia-i18n parses it in
//! Java, over the same `.ftl` files, which `build.rs` embeds; the shared fixture `i18n-cases.json`
//! keeps the two alike. The user's own files come from leia through `getLanguages`, so the search
//! paths of ADR 0122 are written once, and the bundled ones are here even when leia can't start.

mod format;
mod parse;
mod plural;
mod render;
#[cfg(test)]
mod tests;

use std::collections::{BTreeMap, HashMap};
use std::sync::Arc;

use format::Format;
use parse::{Message, Term};
use plural::PluralRules;
use render::Renderer;

mod bundled {
    include!(concat!(env!("OUT_DIR"), "/locales.rs"));
}

/// How an argument of a message is shown, and how a select picks a variant by it.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum ArgKind {
    /// Shown verbatim; selects by the key equal to it.
    Text,
    /// An integer, with the language's group separator; selects by its value, then its category.
    Number,
    /// A size in bytes, in B, KiB, MiB or GiB; selects as a number does.
    Size,
    /// Milliseconds since the epoch, in UTC by the language's date pattern; selects as text.
    Date,
    /// Another message's key, shown as that message without arguments; selects as text.
    Key,
}

/// An argument of a message: `{ $name }` in its text, its value as a string.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Arg {
    pub name: String,
    pub kind: ArgKind,
    pub value: String,
}

impl Arg {
    pub fn text(name: &str, value: impl Into<String>) -> Arg {
        Arg::new(name, ArgKind::Text, value.into())
    }

    pub fn number(name: &str, value: i64) -> Arg {
        Arg::new(name, ArgKind::Number, value.to_string())
    }

    pub fn size(name: &str, bytes: i64) -> Arg {
        Arg::new(name, ArgKind::Size, bytes.to_string())
    }

    pub fn date(name: &str, millis: i64) -> Arg {
        Arg::new(name, ArgKind::Date, millis.to_string())
    }

    pub fn key(name: &str, key: &str) -> Arg {
        Arg::new(name, ArgKind::Key, key.to_owned())
    }

    fn new(name: &str, kind: ArgKind, value: String) -> Arg {
        Arg {
            name: name.to_owned(),
            kind,
            value,
        }
    }
}

/// A language, by its code: the primary subtag of a language tag, such as `de`.
#[derive(Clone, Debug, PartialEq, Eq, Hash, PartialOrd, Ord)]
pub struct Lang(pub String);

impl Lang {
    /// English, the source language, which every other falls back to.
    pub fn en() -> Lang {
        Lang("en".to_owned())
    }

    /// The primary subtag of a tag, in ASCII lower case: `de` of `de-AT`, `de_AT` or `DE`.
    pub fn primary(tag: &str) -> String {
        tag.trim()
            .split(['-', '_'])
            .next()
            .unwrap_or_default()
            .to_ascii_lowercase()
    }
}

/// Where a language's file comes from; the user's before the system's, both before leia's.
#[derive(Clone, Copy, Debug, PartialEq, Eq, PartialOrd, Ord)]
pub enum Origin {
    User,
    System,
    Bundled,
}

/// Why a language's file is left out whole (ADR 0155 §3, §8), as leia-i18n's `Reason`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Reason {
    Syntax,
    Function,
    TermArguments,
    TermAttribute,
    Selector,
    NoDefault,
    NumberLiteral,
    Duplicate,
    PluralRule,
    #[allow(
        dead_code,
        reason = "leia-i18n's loader reads the folders; the GUI gets their files"
    )]
    Unreadable,
    #[allow(
        dead_code,
        reason = "leia-i18n's loader reads the folders; the GUI gets their files"
    )]
    BadCode,
}

/// A language's file, as read.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct LocaleFile {
    pub code: String,
    pub origin: Origin,
    pub path: String,
    pub text: String,
}

/// A language's file left out whole, with the line, from 1, where the entry starts in which the
/// problem is.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct BrokenFile {
    pub path: String,
    pub code: String,
    pub origin: Origin,
    pub line: usize,
    pub reason: Reason,
}

/// A language's messages and terms, the first definition of each id winning, and its plural rule.
#[derive(Default)]
struct Language {
    messages: HashMap<String, Message>,
    terms: HashMap<String, Term>,
    plural: PluralRules,
}

/// The languages loaded, each its files merged message by message, and the files left out.
pub struct Locales {
    languages: BTreeMap<String, Language>,
    broken: Vec<BrokenFile>,
}

impl Locales {
    /// The bundled languages alone.
    pub fn bundled() -> Locales {
        Locales::with_user_files(Vec::new())
    }

    /// The user's and the system's files, as leia read them, before the bundled ones.
    pub fn with_user_files(mut files: Vec<LocaleFile>) -> Locales {
        files.extend(
            bundled::BUNDLED
                .iter()
                .map(|(code, area, text)| LocaleFile {
                    code: (*code).to_owned(),
                    origin: Origin::Bundled,
                    path: format!("leia/locales/{code}/{area}.ftl"),
                    text: (*text).to_owned(),
                }),
        );
        Locales::of(files)
    }

    /// The languages of the files, each file parsed and merged into its language in the order
    /// given: a message, or a term, of an earlier file wins. A broken file is left out whole; a
    /// language of broken files alone isn't one.
    pub fn of(files: Vec<LocaleFile>) -> Locales {
        let mut languages: BTreeMap<String, Language> = BTreeMap::new();
        let mut broken = Vec::new();
        for file in files {
            match parse::parse(&file.text) {
                Ok(resource) => {
                    let language = languages.entry(file.code).or_default();
                    for message in resource.messages {
                        language
                            .messages
                            .entry(message.id.clone())
                            .or_insert(message);
                    }
                    for term in resource.terms {
                        language.terms.entry(term.id.clone()).or_insert(term);
                    }
                }
                Err((line, reason)) => broken.push(BrokenFile {
                    path: file.path,
                    code: file.code,
                    origin: file.origin,
                    line,
                    reason,
                }),
            }
        }
        for language in languages.values_mut() {
            let rules: Vec<(&str, String)> = plural::CATEGORIES
                .iter()
                .filter_map(|&category| {
                    let message = language
                        .messages
                        .get(&format!("{}{category}", parse::PLURAL_PREFIX))?;
                    Some((category, parse::text(message.value.as_ref()?)?))
                })
                .collect();
            language.plural = PluralRules::of(&rules);
        }
        broken.sort_by(|a, b| (a.origin, &a.path).cmp(&(b.origin, &b.path)));
        Locales { languages, broken }
    }

    /// The languages, by their codes.
    pub fn languages(&self) -> Vec<Lang> {
        self.languages.keys().cloned().map(Lang).collect()
    }

    /// The language of a tag, by its primary subtag, if there is one.
    pub fn parse(&self, tag: &str) -> Option<Lang> {
        let code = Lang::primary(tag);
        self.languages.contains_key(&code).then_some(Lang(code))
    }

    /// The language's name in itself, `language-name` of its own files, else its code.
    pub fn native_name(&self, lang: &Lang) -> String {
        self.setting(&lang.0, "language-name")
            .unwrap_or_else(|| lang.0.clone())
    }

    #[cfg(test)]
    /// The keys of a language's own files: `id` for a message's value, `id.attribute` for each of
    /// its attributes, without English's.
    pub fn keys(&self, lang: &Lang) -> std::collections::BTreeSet<String> {
        let Some(language) = self.languages.get(&lang.0) else {
            return std::collections::BTreeSet::new();
        };
        let mut keys = std::collections::BTreeSet::new();
        for message in language.messages.values() {
            if message.value.is_some() {
                keys.insert(message.id.clone());
            }
            for (name, _) in &message.attributes {
                keys.insert(format!("{}.{name}", message.id));
            }
        }
        keys
    }

    /// The files left out, the user's first, then the system's, then the bundled ones, by path.
    pub fn broken(&self) -> &[BrokenFile] {
        &self.broken
    }

    /// The translator into a language; one that isn't loaded falls back to English throughout.
    pub fn tr(self: &Arc<Self>, lang: Lang) -> Tr {
        let format = Arc::new(self.format(&lang));
        Tr {
            locales: Arc::clone(self),
            lang,
            format,
        }
    }

    /// How the language writes numbers and dates: its own setting, else English's, else built in.
    fn format(&self, lang: &Lang) -> Format {
        let built_in = Format::built_in();
        let setting = |id: &str, default: String| {
            self.setting(&lang.0, id)
                .or_else(|| self.setting("en", id))
                .unwrap_or(default)
        };
        Format {
            group: setting("language-group-separator", built_in.group),
            decimal: setting("language-decimal-separator", built_in.decimal),
            date_pattern: setting("language-date-pattern", built_in.date_pattern),
        }
    }

    fn setting(&self, code: &str, id: &str) -> Option<String> {
        self.message(code, id)?.value.as_ref()?;
        Renderer::new(self, code, &Format::built_in()).render(id, &[])
    }

    fn message(&self, code: &str, id: &str) -> Option<&Message> {
        self.languages.get(code)?.messages.get(id)
    }

    fn term(&self, code: &str, id: &str) -> Option<&Term> {
        self.languages.get(code)?.terms.get(id)
    }

    fn plural(&self, code: &str) -> &PluralRules {
        static NONE: PluralRules = PluralRules::none();
        self.languages.get(code).map_or(&NONE, |l| &l.plural)
    }
}

/// The translator into one language (ADR 0155 §4): cheap to clone, and passed explicitly, never
/// kept in a global. A key is looked up in the language, then in English.
#[derive(Clone)]
pub struct Tr {
    locales: Arc<Locales>,
    lang: Lang,
    format: Arc<Format>,
}

impl Tr {
    #[allow(
        dead_code,
        reason = "the API of leia's ADR 0155 §4, as Java's Tr has it"
    )]
    pub fn lang(&self) -> &Lang {
        &self.lang
    }

    /// The translator into another language, over the same languages loaded.
    #[allow(
        dead_code,
        reason = "the API of leia's ADR 0155 §4, as Java's Tr has it"
    )]
    pub fn with_lang(&self, lang: Lang) -> Tr {
        self.locales.tr(lang)
    }

    /// The key's text, `id` or `id.attribute`. A key that English lacks too fails a debug assertion
    /// and gives the key itself.
    pub fn t(&self, key: &str) -> String {
        self.t_args(key, &[])
    }

    /// The key's text with its arguments.
    pub fn t_args(&self, key: &str, args: &[Arg]) -> String {
        let text = self.render(key, args);
        debug_assert!(text.is_some(), "no text for the key {key}");
        text.unwrap_or_else(|| key.to_owned())
    }

    /// Whether the language or English has the key.
    #[allow(
        dead_code,
        reason = "the API of leia's ADR 0155 §4, as Java's Tr has it"
    )]
    pub fn has(&self, key: &str) -> bool {
        self.render(key, &[]).is_some()
    }

    /// A message that leia put into a view (ADR 0155 §6): the key's text in the language, else in
    /// English, else the fallback. Never panics.
    pub fn notice(&self, key: &str, args: &[Arg], fallback: &str) -> String {
        self.render(key, args)
            .unwrap_or_else(|| fallback.to_owned())
    }

    /// An integer, in the language's groups of 3 digits, such as `1,204,553`.
    pub fn count(&self, number: i64) -> String {
        self.format.count(number)
    }

    /// A size in bytes, such as `4.2 MiB`.
    pub fn size(&self, bytes: i64) -> String {
        self.format.size(bytes)
    }

    /// A time, in milliseconds since the epoch, in UTC by the language's date pattern.
    #[allow(
        dead_code,
        reason = "the API of leia's ADR 0155 §4, as Java's Tr has it"
    )]
    pub fn date(&self, millis: i64) -> String {
        self.format.date(millis)
    }

    /// A key combination with the language's names of the keys, such as `Strg+Umschalt+A` for
    /// `Ctrl+Shift+A`, or `Bild↑/Bild↓ Pos1` for `PgUp/PgDn Home`: split at `+`, `/` and spaces,
    /// which stay, each name looked up as `key-<name in lower case>`, else kept. A `+` or `/` that
    /// starts a name is the name.
    pub fn keys(&self, combination: &str) -> String {
        let mut text = String::new();
        let mut name = String::new();
        for c in combination.chars() {
            if matches!(c, '+' | '/' | ' ') && !name.is_empty() {
                text.push_str(&self.key_name(&std::mem::take(&mut name)));
                text.push(c);
            } else if c == ' ' {
                text.push(c);
            } else {
                name.push(c);
            }
        }
        if !name.is_empty() {
            text.push_str(&self.key_name(&name));
        }
        text
    }

    fn key_name(&self, name: &str) -> String {
        self.render(&format!("key-{}", name.to_ascii_lowercase()), &[])
            .unwrap_or_else(|| name.to_string())
    }

    /// The key's text, or `None` if neither the language nor English has it.
    pub(crate) fn render(&self, key: &str, args: &[Arg]) -> Option<String> {
        Renderer::new(&self.locales, &self.lang.0, &self.format).render(key, args)
    }
}

/// What chose the language (ADR 0155 §9).
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum LangSource {
    Flag,
    Env,
    Saved,
    Default,
}

/// The language chosen, by what, and the code that named no language, so that the GUI warns once.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct LangChoice {
    pub lang: Lang,
    pub source: LangSource,
    pub unknown: Option<String>,
}

impl LangChoice {
    /// `--lang`, then `LEIA_LANG`, then the saved one, then English: the first set and not blank
    /// chooses, and a code no language has gives English rather than the next. The OS locale is
    /// never read.
    pub fn resolve(
        locales: &Locales,
        flag: Option<&str>,
        env: Option<&str>,
        saved: Option<&str>,
    ) -> LangChoice {
        let sources = [
            (LangSource::Flag, flag),
            (LangSource::Env, env),
            (LangSource::Saved, saved),
        ];
        for (source, value) in sources {
            if let Some(value) = value.filter(|v| !v.trim().is_empty()) {
                return match locales.parse(value) {
                    Some(lang) => LangChoice {
                        lang,
                        source,
                        unknown: None,
                    },
                    None => LangChoice {
                        lang: Lang::en(),
                        source,
                        unknown: Some(value.trim().to_owned()),
                    },
                };
            }
        }
        LangChoice {
            lang: Lang::en(),
            source: LangSource::Default,
            unknown: None,
        }
    }

    /// The files of the unknown code's language that were left out, which say why it is no
    /// language (ADR 0155 §8); none for a known or an unset code, or one without files.
    pub fn broken<'a>(&self, locales: &'a Locales) -> Vec<&'a BrokenFile> {
        let Some(unknown) = &self.unknown else {
            return Vec::new();
        };
        let code = Lang::primary(unknown);
        locales
            .broken()
            .iter()
            .filter(|file| file.code == code)
            .collect()
    }
}
