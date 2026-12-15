//! leia's words as the GUI shows them (ADR 0155 §4, §6): the translator of the language chosen,
//! which the app puts into each frame's `egui::Context`, and leia's messages rendered by it.
//!
//! The translator is passed explicitly, never kept in a global: the context belongs to one window,
//! as `keys.rs` keeps its focus state there, and a test makes a context or a `Tr` of its own. A pure
//! function takes a `&Tr`; a widget takes it from its `Ui` with [`tr`].

use std::sync::{Arc, LazyLock};

use egui::{Context, Id};

use leia_widgets::words::Text;

use crate::i18n::{Arg, ArgKind, Lang, Locales, Tr};
use crate::protocol::{Message, MessageArg, MessageArgKind};

/// The bundled languages, parsed once: the files that `build.rs` embeds, not a language chosen.
static BUNDLED: LazyLock<Arc<Locales>> = LazyLock::new(|| Arc::new(Locales::bundled()));

/// Where a context keeps its translator.
const TR: &str = "leia-tr";

/// The bundled languages.
pub fn bundled() -> Arc<Locales> {
    Arc::clone(&BUNDLED)
}

/// The bundled English, for the tests, for what a context holds no translator for, and for the
/// texts that stay English (stderr).
pub fn english() -> Tr {
    BUNDLED.tr(Lang::en())
}

/// Puts the translator into the context, for this frame's widgets.
pub fn install(ctx: &Context, tr: &Tr) {
    ctx.data_mut(|d| d.insert_temp(Id::unique(TR), tr.clone()));
    leia_widgets::words::install(ctx, Arc::new(Widgets(tr.clone())));
}

/// The widgets' texts (leia-widgets' `Text`, ADR 0169) in the language chosen: `gui.ftl`'s.
pub struct Widgets(pub Tr);

impl leia_widgets::words::Words for Widgets {
    fn text(&self, text: Text<'_>) -> String {
        let tr = &self.0;
        let count = |n: usize| i64::try_from(n).unwrap_or(i64::MAX);
        match text {
            Text::Copy => tr.t("gui-action-copy"),
            Text::CopyRow => tr.t("gui-table-copy-row"),
            Text::LoadingMore => tr.t("gui-table-loading-more"),
            Text::Apply => tr.t("gui-action-apply"),
            Text::Cancel => tr.t("gui-action-cancel"),
            Text::Close { key } => tr.t_args("gui-dialog-close", &[Arg::key("key", key)]),
            Text::SplitDrag { keys } => tr.t_args("gui-split-drag", &[Arg::key("keys", keys)]),
            Text::KeysLegend { ctrl } => tr.t_args("gui-keys-legend", &[Arg::text("ctrl", ctrl)]),
            Text::Key(name) => tr.keys(name),
            Text::OutputFollow => tr.t("gui-output-follow"),
            Text::OutputFollowStart => tr.t("gui-output-follow-start"),
            Text::OutputFollowStop => tr.t("gui-output-follow-stop"),
            Text::OutputNothingYet => tr.t("gui-output-nothing-yet"),
            Text::OutputCopyLine => tr.t("gui-output-copy-line"),
            Text::OutputCopyLoaded => tr.t("gui-output-copy-loaded"),
            Text::OutputShownNone => tr.t("gui-output-shown-none"),
            Text::OutputShown {
                first,
                last,
                count: all,
            } => tr.t_args(
                "gui-output-shown",
                &[
                    Arg::number("first", count(first)),
                    Arg::number("last", count(last)),
                    Arg::number("count", count(all)),
                ],
            ),
            Text::SortBy { column } => {
                tr.t_args("gui-table-sort-by", &[Arg::text("column", column)])
            }
            Text::Sorting {
                loaded,
                total: Some(total),
            } => tr.t_args(
                "gui-table-sorting-of",
                &[
                    Arg::number("loaded", i64::try_from(loaded).unwrap_or(i64::MAX)),
                    Arg::number("total", i64::try_from(total).unwrap_or(i64::MAX)),
                ],
            ),
            Text::Sorting {
                loaded,
                total: None,
            } => tr.t_args(
                "gui-table-sorting",
                &[Arg::number(
                    "loaded",
                    i64::try_from(loaded).unwrap_or(i64::MAX),
                )],
            ),
            Text::StopSorting => tr.t("gui-action-stop"),
        }
    }
}

/// The context's translator, English where none was put in.
pub fn tr(ctx: &Context) -> Tr {
    ctx.data(|d| d.get_temp::<Tr>(Id::unique(TR)))
        .unwrap_or_else(english)
}

/// The headline of an expected failure's code, such as `The index is corrupt`: the client's
/// `client-error-*`, which the title of a failure says in the language chosen.
pub fn headline(tr: &Tr, code: &impl serde::Serialize) -> Option<String> {
    let name = serde_json::to_value(code).ok()?;
    let key = format!(
        "client-error-{}", // not words: the client's key family, Errors.headlineKey in Java
        name.as_str()?.to_lowercase().replace('_', "-")
    );
    tr.has(&key).then(|| tr.t(&key))
}

/// `message` as text.
pub fn text(tr: &Tr, message: &Message) -> String {
    let args: Vec<Arg> = message.args.iter().map(arg).collect();
    tr.notice(&message.key, &args, &message.fallback)
}

/// `message` as text, if there is one.
pub fn opt(tr: &Tr, message: &Option<Message>) -> Option<String> {
    message.as_ref().map(|m| text(tr, m))
}

/// `messages` as text, joined by `separator`.
pub fn join(tr: &Tr, messages: &[Message], separator: &str) -> String {
    messages
        .iter()
        .map(|m| text(tr, m))
        .collect::<Vec<_>>()
        .join(separator)
}

/// The value of `message`'s argument `name`, if it has one.
pub fn arg_value<'a>(message: &'a Message, name: &str) -> Option<&'a str> {
    message
        .args
        .iter()
        .find(|arg| arg.name == name)
        .map(|arg| arg.value.as_str())
}

/// The body of a failure under a title of its own: an expected failure's detail, without the code
/// that the title says, or else the whole text.
pub fn failure_body(tr: &Tr, message: &Message) -> String {
    match (message.key.as_str(), arg_value(message, "failure")) {
        ("client-failure", Some("expected")) => arg_value(message, "detail")
            .map(str::to_owned)
            .unwrap_or_else(|| text(tr, message)),
        _ => text(tr, message),
    }
}

/// Text that isn't leia's as a message, as the client sends it: `client-verbatim`, for tests.
#[cfg(test)]
pub fn verbatim(text: &str) -> Message {
    Message {
        key: "client-verbatim".into(),
        args: vec![MessageArg {
            name: "text".into(), // not words: an argument's name
            kind: MessageArgKind::Text,
            value: text.into(),
        }],
        fallback: text.into(),
    }
}

fn arg(arg: &MessageArg) -> Arg {
    let kind = match arg.kind {
        MessageArgKind::Text => ArgKind::Text,
        MessageArgKind::Number => ArgKind::Number,
        MessageArgKind::Size => ArgKind::Size,
        MessageArgKind::Date => ArgKind::Date,
        MessageArgKind::Key => ArgKind::Key,
    };
    Arg {
        name: arg.name.clone(),
        kind,
        value: arg.value.clone(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::Path;

    fn message(key: &str, args: Vec<MessageArg>, fallback: &str) -> Message {
        Message {
            key: key.into(),
            args,
            fallback: fallback.into(),
        }
    }

    #[test]
    fn a_failures_body_is_its_detail_without_the_code() {
        let text = |name: &str, value: &str| MessageArg {
            name: name.into(),
            kind: MessageArgKind::Text,
            value: value.into(),
        };
        let expected = message(
            "client-failure",
            vec![
                text("failure", "expected"),
                text("detail", "no segments* file"),
                text("code", "CORRUPT_INDEX"),
                text("number", "-32003"),
            ],
            "no segments* file (CORRUPT_INDEX -32003)",
        );
        assert_eq!(failure_body(&english(), &expected), "no segments* file");
        assert_eq!(arg_value(&expected, "code"), Some("CORRUPT_INDEX"));
        assert_eq!(failure_body(&english(), &verbatim("broken")), "broken");
    }

    #[test]
    fn a_message_renders_in_english() {
        let failure = message(
            "client-failure",
            vec![
                MessageArg {
                    name: "failure".into(),
                    kind: MessageArgKind::Text,
                    value: "internal".into(),
                },
                MessageArg {
                    name: "cause".into(),
                    kind: MessageArgKind::Text,
                    value: "boom".into(),
                },
            ],
            "Internal error: boom",
        );
        assert_eq!(text(&english(), &failure), "Internal error: boom");
    }

    #[test]
    fn a_key_that_no_language_has_renders_as_its_fallback() {
        let newer = message("client-from-a-newer-leia", vec![], "Something new");
        assert_eq!(text(&english(), &newer), "Something new");
        assert_eq!(opt(&english(), &None), None);
    }

    /// Every message in the screens' fixtures renders as its fallback, so that a fixture edited by
    /// hand stays what leia sends.
    #[test]
    fn every_message_of_the_fixtures_renders_as_its_fallback() {
        let mut found = 0;
        let mut files = Vec::new();
        collect(
            Path::new(concat!(env!("CARGO_MANIFEST_DIR"), "/src/screens")),
            &mut files,
        );
        for file in files {
            let json: serde_json::Value =
                serde_json::from_str(&std::fs::read_to_string(&file).unwrap()).unwrap();
            visit(&json, &mut |value| {
                if let Ok(message) = serde_json::from_value::<Message>(value.clone()) {
                    found += 1;
                    assert_eq!(
                        text(&english(), &message),
                        message.fallback,
                        "in {}",
                        file.display()
                    );
                }
            });
        }
        assert!(found > 0, "no message in the fixtures");
    }

    fn collect(dir: &Path, files: &mut Vec<std::path::PathBuf>) {
        for entry in std::fs::read_dir(dir).unwrap() {
            let path = entry.unwrap().path();
            if path.is_dir() {
                collect(&path, files);
            } else if path.extension().is_some_and(|e| e == "json") {
                files.push(path);
            }
        }
    }

    fn visit(value: &serde_json::Value, found: &mut impl FnMut(&serde_json::Value)) {
        match value {
            serde_json::Value::Object(map) => {
                if map.contains_key("key") && map.contains_key("fallback") {
                    found(value);
                }
                map.values().for_each(|v| visit(v, found));
            }
            serde_json::Value::Array(items) => items.iter().for_each(|v| visit(v, found)),
            _ => {}
        }
    }
}
