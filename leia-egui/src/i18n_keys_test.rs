//! The GUI's words come from the `.ftl` files (leia's ADR 0155), as leia-client's `ClientKeysTest`
//! and leia-tui's `ScreensOnlyTest` hold them for the Java side:
//!
//! - every key that `src/` names, `gui-…`, `common-…`, `client-…` or `key-…`, is in English and
//!   in German, and every `gui-…` key of English is used;
//! - no literal of `src/` spells words of the GUI's own, but for the files still `PENDING` and a
//!   line marked `// not words`, with its reason.

use std::collections::BTreeSet;
use std::path::{Path, PathBuf};

use crate::i18n::Lang;

/// The files whose words still wait for `gui.ftl` (the GUI item of the i18n lane), until it is
/// gone.
const PENDING: &[&str] = &[
    "failure.rs",
    "rpc.rs",
    "screens/about.rs",
    "screens/analysis.rs",
    "screens/analysis/form.rs",
    "screens/analysis/stop_words.rs",
    "screens/check.rs",
    "screens/commits.rs",
    "screens/convert.rs",
    "screens/documents.rs",
    "screens/documents/viewer.rs",
    "screens/export.rs",
    "screens/index.rs",
    "screens/jars.rs",
    "screens/log.rs",
    "screens/mod.rs",
    "screens/open.rs",
    "screens/overview.rs",
    "screens/runtimes.rs",
    "screens/search.rs",
    "screens/search/forms.rs",
    "screens/terms.rs",
    "shell.rs",
    "widgets/dialog.rs",
    "widgets/jobs.rs",
    "widgets/output.rs",
    "widgets/path.rs",
    "widgets/picker.rs",
    "widgets/popover.rs",
    "widgets/split.rs",
    "widgets/table.rs",
    "window.rs",
];

/// Files that spell no words for people: the parser, the tests, the widgets' test screen of
/// made-up data, which stays English (its header says so).
fn exempt(path: &str) -> bool {
    path.starts_with("i18n/")
        || path.ends_with("tests.rs")
        || path.ends_with("_test.rs")
        || path == "screens/patterns.rs"
}

/// The key families of `src/`: a key is a literal such as `"gui-appearance-zoom"`.
const FAMILIES: [&str; 4] = ["gui-", "common-", "client-", "key-"];

/// Names of keys in a key combination, as `Tr::keys` names them.
const KEY_NAMES: [&str; 13] = [
    "Ctrl",
    "Shift",
    "Alt",
    "Enter",
    "Esc",
    "Tab",
    "Space",
    "Del",
    "Home",
    "End",
    "PgUp",
    "PgDn",
    "Backspace",
];

/// Calls whose texts aren't the GUI's words for people: the command line's errors, stderr, the
/// tests' and the programmer's.
const NOT_FOR_PEOPLE: [&str; 12] = [
    "eprintln!",
    "println!",
    "bail!",
    "anyhow!",
    ".context(",
    "with_context(",
    ".expect(",
    "panic!",
    "unreachable!",
    "assert",
    "#[",
    "request_discard(",
];

#[test]
fn every_key_of_the_gui_is_in_english_and_german() {
    let locales = crate::words::bundled();
    let en = locales.keys(&Lang::en());
    let de = locales.keys(&Lang("de".into()));
    let mut missing = Vec::new();
    for (file, line, key) in keys_used() {
        for (lang, keys) in [("en", &en), ("de", &de)] {
            if !keys.contains(&key) {
                missing.push(format!("{file}:{line}: {key} not in {lang}"));
            }
        }
    }
    assert!(
        missing.is_empty(),
        "keys without a text:\n{}",
        missing.join("\n")
    );
}

#[test]
fn every_gui_key_of_english_is_used() {
    let locales = crate::words::bundled();
    let used: BTreeSet<String> = keys_used().into_iter().map(|(_, _, key)| key).collect();
    let referenced = referenced_in_files();
    let dead: Vec<String> = locales
        .keys(&Lang::en())
        .into_iter()
        .filter(|key| key.starts_with("gui-"))
        .filter(|key| {
            let id = key.split('.').next().unwrap_or(key);
            !used.contains(key) && !used.contains(id) && !referenced.contains(id)
        })
        .collect();
    assert!(dead.is_empty(), "keys nothing uses: {dead:?}");
}

#[test]
fn the_gui_spells_no_words_of_its_own() {
    let mut found = Vec::new();
    for (file, text) in sources() {
        if exempt(&file) || PENDING.contains(&file.as_str()) {
            continue;
        }
        let lines = code_lines(&text);
        for (i, (number, line)) in lines.iter().enumerate() {
            // A call's opening, such as `Arg::text(` or `eprintln!(`, may end the line before.
            let previous = i.checked_sub(1).map_or("", |p| lines[p].1.trim());
            if skipped(line) || (previous.ends_with('(') && skipped(previous)) {
                continue;
            }
            for (start, literal) in literals(line) {
                let before = format!("{previous}{}", &line[..start]);
                if words(literal) && !allowed(literal, &before, &line[start..]) {
                    found.push(format!("{file}:{number}: \"{literal}\""));
                }
            }
        }
    }
    assert!(
        found.is_empty(),
        "words of the GUI's own outside gui.ftl (leia's ADR 0155); a text that isn't one ends its \
         line with // not words, and why:\n{}",
        found.join("\n")
    );
}

#[test]
fn the_rule_tells_words_from_keys_ids_and_data() {
    let words_in = |line: &str| -> Vec<String> {
        literals(line)
            .into_iter()
            .filter(|(start, literal)| {
                words(literal) && !allowed(literal, &line[..*start], &line[*start..])
            })
            .map(|(_, literal)| literal.to_owned())
            .collect()
    };
    assert_eq!(words_in(r#"ui.label("No index open");"#), ["No index open"]);
    assert_eq!(
        words_in(r#"theme::badge(ui, "deleted", Tone::Warning);"#),
        ["deleted"]
    );
    assert!(words_in(r#"tr.t("gui-appearance-zoom.title")"#).is_empty());
    assert!(words_in(r#"Arg::text("name", value)"#).is_empty());
    assert!(words_in(r#"ui.interact(r, self.id.with(("row", i)), s)"#).is_empty());
    assert!(words_in(r#"value["data"]["error"]; json!({"jsonrpc": "2.0"})"#).is_empty());
    assert!(words_in(r#""theme" => settings.theme = value,"#).is_empty());
    assert!(words_in(r#"("client-failure", Some("expected")) => {"#).is_empty());
    assert_eq!(words_in(r#"Theme::Nord => "nord","#), ["nord"]);
    assert!(words_in(r#"Id::unique("leia-page-bottom")"#).is_empty());
    assert!(words_in(r#"keys::cap(&r, "Ctrl+Shift+E");"#).is_empty());
    assert!(words_in(r#"args(["--rpc"]); "https://repo1.maven.org/""#).is_empty());
    assert!(words_in(r#"var("LEIA_LANG")"#).is_empty());
    assert!(words_in(r#"let q = '"'; ui.label("Field")"#) == ["Field"]);
    assert!(words_in(r#"format!("{n} × {m}")"#).is_empty());
    assert!(skipped(r#"    eprintln!("leia-gui: no languages");"#));
    assert!(skipped(
        r#"    ui.label("Lucene"); // not words: Lucene's name"#
    ));
    assert_eq!(code_lines("a\n#[cfg(test)]\nmod tests {}\n").len(), 1);
    assert_eq!(code_lines("#[cfg(test)]\nfn english() {}\n").len(), 2);
}

/// Every key literal of `src/` outside the tests, with its file and line.
fn keys_used() -> Vec<(String, usize, String)> {
    let mut keys = Vec::new();
    for (file, text) in sources() {
        if file.starts_with("i18n/") || file.ends_with("tests.rs") || file.ends_with("_test.rs") {
            continue;
        }
        for (number, line) in code_lines(&text) {
            for (_, literal) in literals(line) {
                if key(literal) && !literal.ends_with('-') {
                    keys.push((file.clone(), number, literal.to_owned()));
                }
            }
        }
    }
    keys
}

/// The messages that a bundled file references, `{ gui-other }`.
fn referenced_in_files() -> BTreeSet<String> {
    let dir = Path::new(concat!(
        env!("CARGO_MANIFEST_DIR"),
        "/../leia-i18n/src/main/resources/leia/locales/en"
    ));
    let mut ids = BTreeSet::new();
    for entry in std::fs::read_dir(dir).unwrap() {
        let text = std::fs::read_to_string(entry.unwrap().path()).unwrap();
        for part in text.split('{').skip(1) {
            let id: String = part
                .trim_start()
                .chars()
                .take_while(|c| c.is_ascii_alphanumeric() || *c == '-')
                .collect();
            if id.starts_with("gui-") {
                ids.insert(id);
            }
        }
    }
    ids
}

/// The `.rs` files of `src/`, by their path below it, with their text.
fn sources() -> Vec<(String, String)> {
    let root = PathBuf::from(concat!(env!("CARGO_MANIFEST_DIR"), "/src"));
    let mut files = Vec::new();
    collect(&root, &mut files);
    files.sort();
    files
        .into_iter()
        .map(|path| {
            let text = std::fs::read_to_string(&path).unwrap();
            let name = path
                .strip_prefix(&root)
                .unwrap()
                .to_string_lossy()
                .replace('\\', "/");
            (name, text)
        })
        .collect()
}

fn collect(dir: &Path, files: &mut Vec<PathBuf>) {
    for entry in std::fs::read_dir(dir).unwrap() {
        let path = entry.unwrap().path();
        if path.is_dir() {
            collect(&path, files);
        } else if path.extension().is_some_and(|e| e == "rs") {
            files.push(path);
        }
    }
}

/// The lines before a file's module of tests, numbered from 1.
fn code_lines(text: &str) -> Vec<(usize, &str)> {
    let lines: Vec<&str> = text.lines().collect();
    let tests = lines.windows(2).position(|pair| {
        pair[0].trim() == "#[cfg(test)]" && pair[1].trim_start().starts_with("mod ")
    });
    lines
        .into_iter()
        .take(tests.unwrap_or(usize::MAX))
        .enumerate()
        .map(|(i, line)| (i + 1, line))
        .collect()
}

/// A comment, a line marked `// not words`, or a text that isn't for people.
fn skipped(line: &str) -> bool {
    let trimmed = line.trim_start();
    trimmed.starts_with("//")
        || line.contains("// not words")
        || NOT_FOR_PEOPLE.iter().any(|call| line.contains(call))
}

/// The string literals of a line, each with where its opening quote is; a char literal `'"'` and a
/// raw string are no string literal.
fn literals(line: &str) -> Vec<(usize, &str)> {
    let bytes = line.as_bytes();
    let mut found = Vec::new();
    let mut i = 0;
    while i < bytes.len() {
        match bytes[i] {
            b'\'' if bytes.get(i + 2) == Some(&b'\'') => i += 3,
            b'\'' if bytes.get(i + 1) == Some(&b'\\') && bytes.get(i + 3) == Some(&b'\'') => i += 4,
            b'/' if bytes.get(i + 1) == Some(&b'/') => break,
            b'"' if i > 0 && (bytes[i - 1] == b'r' || bytes[i - 1] == b'#') => {
                // A raw string: to its end.
                i = line[i + 1..]
                    .find('"')
                    .map_or(bytes.len(), |end| i + end + 2);
            }
            b'"' => {
                let start = i;
                i += 1;
                while i < bytes.len() && bytes[i] != b'"' {
                    i += if bytes[i] == b'\\' { 2 } else { 1 };
                }
                found.push((start, &line[start + 1..i.min(bytes.len())]));
                i += 1;
            }
            _ => i += 1,
        }
    }
    found
}

/// Whether a literal has words: two letters in a row.
fn words(literal: &str) -> bool {
    let mut run = 0;
    for c in literal.chars() {
        run = if c.is_alphabetic() { run + 1 } else { 0 };
        if run >= 2 {
            return true;
        }
    }
    false
}

/// Calls whose first argument names something rather than says it: an argument, an id, a field of
/// JSON.
const NAMING: [&str; 13] = [
    "Arg::text(",
    "Arg::number(",
    "Arg::size(",
    "Arg::date(",
    "Arg::key(",
    "arg_value(message,",
    ".with(",
    ".with((",
    "Id::unique(",
    "Id::unique((",
    "id_salt(",
    "id_salt((",
    "push_id(",
];

/// A key, an id, data or a key combination, or an argument's or a field's name or a match's
/// pattern.
fn allowed(literal: &str, before: &str, after: &str) -> bool {
    let after = after.get(literal.len() + 2..).unwrap_or("").trim_start();
    let before = before.trim_end();
    key(literal)
        || id(literal)
        || data(literal)
        || combination(literal)
        || after.trim_start_matches([')', ',', ' ']).starts_with("=>")
        || after.starts_with('|')
        // JSON: an index `value["data"]`, or a key `{"id": …}`.
        || (before.ends_with('[') && after.starts_with(']'))
        || before.ends_with(".get(")
        || before.ends_with("==")
        || after.starts_with(':') && !after.starts_with("::")
        || NAMING.iter().any(|call| before.ends_with(call))
}

/// A key of a `.ftl` file: `gui-appearance-zoom`, `common-number-long.title`.
fn key(literal: &str) -> bool {
    FAMILIES.iter().any(|f| literal.starts_with(f))
        && literal
            .chars()
            .all(|c| c.is_ascii_lowercase() || c.is_ascii_digit() || matches!(c, '-' | '.'))
}

/// An id, a file name or a path: lower case without spaces, with a dash, a dot, a slash or an
/// underscore, such as `leia-page-bottom` or `.config`.
fn id(literal: &str) -> bool {
    literal.contains(['-', '_', '.', '/', ':'])
        && literal.chars().all(|c| {
            c.is_ascii_lowercase() || c.is_ascii_digit() || matches!(c, '-' | '_' | '.' | '/' | ':')
        })
}

/// An option, a URL, an environment variable or a format with nothing but its arguments.
fn data(literal: &str) -> bool {
    literal.starts_with("--")
        || literal.contains("://")
        || (literal.len() > 1
            && literal.starts_with(|c: char| c.is_ascii_uppercase())
            && literal
                .chars()
                .all(|c| c.is_ascii_uppercase() || c.is_ascii_digit() || c == '_'))
        || !words(&without_arguments(literal))
}

/// A format string without its `{…}` arguments.
fn without_arguments(literal: &str) -> String {
    let mut out = String::new();
    let mut depth = 0;
    for c in literal.chars() {
        match c {
            '{' => depth += 1,
            '}' if depth > 0 => depth -= 1,
            _ if depth == 0 => out.push(c),
            _ => {}
        }
    }
    out
}

/// A key combination: `Ctrl+Shift+E`, `PgUp/PgDn`, `F6`.
fn combination(literal: &str) -> bool {
    let tokens: Vec<&str> = literal
        .split(['+', '/', ' '])
        .filter(|t| !t.is_empty())
        .collect();
    !tokens.is_empty()
        && tokens.iter().all(|t| {
            t.chars().count() == 1
                || KEY_NAMES.contains(t)
                || (t.len() <= 3
                    && t.starts_with('F')
                    && t[1..].chars().all(|c| c.is_ascii_digit()))
        })
}
