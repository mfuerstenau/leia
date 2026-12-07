//! The shared fixture of leia-i18n, `i18n-cases.json`, which its Java tests read too (ADR 0155 §3),
//! checked here against this parser and against Fluent's own, `fluent-syntax`; and the bundled files.

use std::collections::BTreeMap;
use std::path::PathBuf;
use std::sync::Arc;

use serde_json::Value;

use super::*;

fn fixture() -> PathBuf {
    PathBuf::from(env!("CARGO_MANIFEST_DIR")).join("../leia-i18n/src/test/resources/i18n")
}

fn read(file: &str) -> String {
    std::fs::read_to_string(fixture().join(file)).unwrap_or_else(|e| panic!("{file}: {e}"))
}

fn cases(section: &str) -> Vec<Value> {
    let cases: Value = serde_json::from_str(&read("i18n-cases.json")).expect("the fixture");
    cases[section].as_array().expect(section).clone()
}

fn file(code: &str, path: &str, text: String) -> LocaleFile {
    LocaleFile {
        code: code.to_owned(),
        origin: Origin::Bundled,
        path: path.to_owned(),
        text,
    }
}

fn lang(code: &str) -> Lang {
    Lang(code.to_owned())
}

fn reason(name: &str) -> Reason {
    match name {
        "SYNTAX" => Reason::Syntax,
        "FUNCTION" => Reason::Function,
        "TERM_ARGUMENTS" => Reason::TermArguments,
        "TERM_ATTRIBUTE" => Reason::TermAttribute,
        "SELECTOR" => Reason::Selector,
        "NO_DEFAULT" => Reason::NoDefault,
        "NUMBER_LITERAL" => Reason::NumberLiteral,
        "DUPLICATE" => Reason::Duplicate,
        "PLURAL_RULE" => Reason::PluralRule,
        other => panic!("no reason {other}"),
    }
}

fn kind(name: &str) -> ArgKind {
    match name {
        "TEXT" => ArgKind::Text,
        "NUMBER" => ArgKind::Number,
        "SIZE" => ArgKind::Size,
        "DATE" => ArgKind::Date,
        "KEY" => ArgKind::Key,
        other => panic!("no kind {other}"),
    }
}

/// The keys of a language's own messages: `id` for a value, `id.attribute` for each attribute.
fn keys(locales: &Locales, code: &str) -> Vec<String> {
    let mut keys = Vec::new();
    if let Some(language) = locales.languages.get(code) {
        for (id, message) in &language.messages {
            if message.value.is_some() {
                keys.push(id.clone());
            }
            keys.extend(message.attributes.iter().map(|(a, _)| format!("{id}.{a}")));
        }
    }
    keys.sort();
    keys
}

/// Whether `fluent-syntax` finds Junk, and the line where the first Junk starts.
fn fluent_junk(source: &str) -> Option<usize> {
    match fluent_syntax::parser::parse(source) {
        Ok(_) => None,
        Err((_, errors)) => {
            let start = errors[0]
                .slice
                .clone()
                .map_or(errors[0].pos.start, |s| s.start);
            Some(source[..start].matches('\n').count() + 1)
        }
    }
}

#[test]
fn the_fixture_parses() {
    let mut failures = Vec::new();
    for case in cases("parse") {
        let name = case["name"].as_str().unwrap();
        let source = match case["file"].as_str() {
            Some(f) => read(f),
            None => case["source"].as_str().unwrap().to_owned(),
        };
        let junk = fluent_junk(&source);
        let expect_junk = case["fluentJunk"].as_bool().unwrap_or(false);
        if junk.is_some() != expect_junk {
            failures.push(format!("{name}: fluent-syntax finds Junk {junk:?}"));
        }
        let locales = Arc::new(Locales::of(vec![file("xx", "case.ftl", source)]));
        if let Some(broken) = case.get("broken") {
            let line = broken["line"].as_u64().unwrap() as usize;
            let expected = BrokenFile {
                path: "case.ftl".to_owned(),
                code: "xx".to_owned(),
                origin: Origin::Bundled,
                line,
                reason: reason(broken["reason"].as_str().unwrap()),
            };
            if locales.broken() != [expected.clone()] {
                failures.push(format!("{name}: {:?}, not {expected:?}", locales.broken()));
            }
            if expect_junk && junk != Some(line) {
                failures.push(format!("{name}: Fluent's Junk starts at {junk:?}"));
            }
            continue;
        }
        if !locales.broken().is_empty() {
            failures.push(format!("{name}: broken {:?}", locales.broken()));
            continue;
        }
        let tr = locales.tr(lang("xx"));
        let actual: BTreeMap<String, String> = keys(&locales, "xx")
            .into_iter()
            .map(|key| {
                let text = tr.render(&key, &[]).unwrap_or_default();
                (key, text)
            })
            .collect();
        let expected: BTreeMap<String, String> = case["messages"]
            .as_object()
            .unwrap()
            .iter()
            .map(|(k, v)| (k.clone(), v.as_str().unwrap().to_owned()))
            .collect();
        if actual != expected {
            failures.push(format!("{name}: {actual:#?}\nnot {expected:#?}"));
        }
    }
    assert!(failures.is_empty(), "{}", failures.join("\n"));
}

#[test]
fn the_fixture_formats() {
    let mut failures = Vec::new();
    for case in cases("format") {
        let name = case["name"].as_str().unwrap();
        let mut files = Vec::new();
        for (code, list) in case["languages"].as_object().unwrap() {
            for f in list.as_array().unwrap() {
                let f = f.as_str().unwrap();
                files.push(file(code, f, read(f)));
            }
        }
        let locales = Arc::new(Locales::of(files));
        assert!(
            locales.broken().is_empty(),
            "{name}: {:?}",
            locales.broken()
        );
        let args: Vec<Arg> = case["args"]
            .as_array()
            .unwrap()
            .iter()
            .map(|a| Arg {
                name: a["name"].as_str().unwrap().to_owned(),
                kind: kind(a["kind"].as_str().unwrap()),
                value: a["value"].as_str().unwrap().to_owned(),
            })
            .collect();
        let tr = locales.tr(lang(case["lang"].as_str().unwrap()));
        let actual = tr.render(case["key"].as_str().unwrap(), &args);
        let expected = case["text"].as_str().map(str::to_owned);
        if actual != expected {
            failures.push(format!("{name}: {actual:?}, not {expected:?}"));
        }
    }
    assert!(failures.is_empty(), "{}", failures.join("\n"));
}

#[test]
fn the_fixture_plural_rules() {
    let mut failures = Vec::new();
    for case in cases("plural") {
        let path = case["file"].as_str().unwrap();
        let locales = Locales::of(vec![file("xx", path, read(path))]);
        assert!(
            locales.broken().is_empty(),
            "{path}: {:?}",
            locales.broken()
        );
        let rules = locales.plural("xx");
        for (category, numbers) in case["categories"].as_object().unwrap() {
            for n in numbers.as_array().unwrap() {
                let n = n.as_i64().unwrap();
                if rules.category(n) != category {
                    failures.push(format!("{path} {n}: {}, not {category}", rules.category(n)));
                }
            }
        }
        for (n, category) in case["large"].as_object().unwrap() {
            let actual = rules.category(n.parse().unwrap());
            if actual != category.as_str().unwrap() {
                failures.push(format!("{path} {n}: {actual}, not {category}"));
            }
        }
    }
    assert!(failures.is_empty(), "{}", failures.join("\n"));
}

#[test]
fn the_fixture_units() {
    let locales = Arc::new(Locales::bundled());
    let mut failures = Vec::new();
    for case in cases("units") {
        let tr = locales.tr(lang(case["lang"].as_str().unwrap()));
        let actual = if let Some(n) = case["count"].as_i64() {
            tr.count(n)
        } else if let Some(n) = case["size"].as_i64() {
            tr.size(n)
        } else if let Some(n) = case["date"].as_i64() {
            tr.date(n)
        } else {
            tr.keys(case["keys"].as_str().unwrap())
        };
        if actual != case["text"].as_str().unwrap() {
            failures.push(format!("{case}: {actual}"));
        }
    }
    assert!(failures.is_empty(), "{}", failures.join("\n"));
}

#[test]
fn every_bundled_file_parses_here_and_in_fluent() {
    assert_eq!(Locales::bundled().broken(), []);
    for (code, area, text) in bundled::BUNDLED {
        assert_eq!(fluent_junk(text), None, "{code}/{area}.ftl");
    }
    assert_eq!(Locales::bundled().languages(), [lang("de"), Lang::en()]);
}

#[test]
fn en_and_de_have_the_same_keys_and_each_file_its_areas() {
    let locales = Locales::bundled();
    assert_eq!(keys(&locales, "de"), keys(&locales, "en"));
    for (code, area, text) in bundled::BUNDLED {
        let one = Locales::of(vec![file("xx", area, (*text).to_owned())]);
        let prefix = if *area == "keys" {
            "key-".to_owned()
        } else {
            format!("{area}-")
        };
        for key in keys(&one, "xx") {
            assert!(key.starts_with(&prefix), "{code}/{area}.ftl: {key}");
        }
    }
}

#[test]
fn the_translator_falls_back_to_english_then_to_the_notices_fallback() {
    let locales = Arc::new(Locales::of(vec![
        file("en", "en.ftl", "a = A\nb = B\n".to_owned()),
        file("de", "de.ftl", "a = De-A\n".to_owned()),
    ]));
    let de = locales.tr(lang("de"));
    assert_eq!(de.t("a"), "De-A");
    assert_eq!(de.t("b"), "B");
    assert!(de.has("b"));
    assert!(!de.has("c"));
    assert_eq!(de.notice("c", &[], "fallback"), "fallback");
    assert_eq!(de.notice("", &[], "fallback"), "fallback");
    assert_eq!(de.notice("a..b", &[], "fallback"), "fallback");
    assert_eq!(de.with_lang(Lang::en()).t("a"), "A");
    assert_eq!(de.lang(), &lang("de"));
}

#[test]
fn the_arguments_factories() {
    let arg = |kind, value: &str| Arg {
        name: "a".to_owned(),
        kind,
        value: value.to_owned(),
    };
    assert_eq!(Arg::text("a", "x"), arg(ArgKind::Text, "x"));
    assert_eq!(Arg::number("a", -3), arg(ArgKind::Number, "-3"));
    assert_eq!(Arg::size("a", 1024), arg(ArgKind::Size, "1024"));
    assert_eq!(Arg::date("a", 0), arg(ArgKind::Date, "0"));
    assert_eq!(Arg::key("a", "b"), arg(ArgKind::Key, "b"));
    let locales = Arc::new(Locales::bundled());
    let de = locales.tr(lang("de"));
    assert_eq!(de.count(1_204_553), "1.204.553");
    assert_eq!(de.size(4_404_019), "4,2 MiB");
    assert_eq!(de.date(0), "01.01.1970 00:00:00");
}

#[test]
#[should_panic(expected = "no text for the key c")]
fn a_key_missing_in_english_fails_a_debug_assertion() {
    let locales = Arc::new(Locales::of(vec![file(
        "en",
        "en.ftl",
        "a = A\n".to_owned(),
    )]));
    locales.tr(Lang::en()).t("c");
}

#[test]
fn the_language_chosen() {
    let locales = Locales::bundled();
    let choose = |f, e, s| LangChoice::resolve(&locales, f, e, s);
    assert_eq!(choose(Some("de"), Some("en"), None).lang, lang("de"));
    assert_eq!(choose(None, Some("de-AT"), None).source, LangSource::Env);
    assert_eq!(
        choose(Some(" "), None, Some("DE")).source,
        LangSource::Saved
    );
    assert_eq!(
        choose(Some("fr"), Some("de"), None),
        LangChoice {
            lang: Lang::en(),
            source: LangSource::Flag,
            unknown: Some("fr".to_owned())
        }
    );
    assert_eq!(choose(None, None, None).source, LangSource::Default);
    assert_eq!(locales.native_name(&lang("de")), "Deutsch");
    assert_eq!(locales.native_name(&lang("xx")), "xx");
    assert_eq!(Lang::primary("pt_BR"), "pt");
}

#[test]
fn the_broken_files_of_an_unknown_code_say_why_it_is_no_language() {
    let user = |code: &str, text: &str| LocaleFile {
        code: code.to_owned(),
        origin: Origin::User,
        path: format!("{code}/common.ftl"),
        text: text.to_owned(),
    };
    let locales = Locales::with_user_files(vec![
        user("fr", "common-ok = { NUMBER($x) }\n"),
        user("it", "common-ok = {\n"),
    ]);
    let choice = LangChoice::resolve(&locales, Some("fr-CA"), None, None);
    assert_eq!(choice.unknown.as_deref(), Some("fr-CA"));
    let broken: Vec<_> = choice
        .broken(&locales)
        .iter()
        .map(|file| (file.code.as_str(), file.reason))
        .collect();
    assert_eq!(broken, [("fr", Reason::Function)]);
    let known = LangChoice::resolve(&locales, Some("de"), None, None);
    assert!(known.broken(&locales).is_empty());
    let unset = LangChoice::resolve(&locales, None, None, None);
    assert!(unset.broken(&locales).is_empty());
}

#[test]
fn a_user_file_overrides_one_message_and_a_broken_one_is_left_out() {
    let user = |path: &str, text: &str| LocaleFile {
        code: "de".to_owned(),
        origin: Origin::User,
        path: path.to_owned(),
        text: text.to_owned(),
    };
    let locales = Arc::new(Locales::with_user_files(vec![
        user("b.ftl", "key-shift = SHIFT\nkey-ctrl = { NUMBER(1) }\n"),
        user("a.ftl", "key-ctrl = STRG\n"),
    ]));
    assert_eq!(locales.tr(lang("de")).keys("Ctrl+Shift"), "STRG+Umschalt");
    assert_eq!(
        locales.broken(),
        [BrokenFile {
            path: "b.ftl".to_owned(),
            code: "de".to_owned(),
            origin: Origin::User,
            line: 2,
            reason: Reason::Function,
        }]
    );
}
