//! The open index's menu (features OP-4 and OP-5 of leia's `docs/ui/features.md`): the title bar's
//! badge while an index is open, a menu with the index's path and how it is read, Reopen and Close.
//!
//! Reopen (Ctrl+Shift+R) opens the latest commit if it changed (`reopenIndex`): the sessions follow
//! it by themselves (leia's ADR 0140), the open index's features with them, and the marks for Back
//! go. It needs a reader (the flag `REOPEN`); without one the item says why (SH-2). The menu keeps
//! how the last reopen went, and a shortcut opens it to show that.
//!
//! Close (Ctrl+Shift+W) closes the index and stops its jobs (`closeIndex`); the sessions that need
//! it end, and the app goes back to the open window with the path.

use egui::{
    Align, Frame, Key, Layout, Margin, Modifiers, Popup, PopupCloseBehavior, RectAlign, Response,
    Stroke, Ui,
};

use crate::i18n::{Arg, Tr};
use crate::{
    format::{self, tilde},
    methods::{CloseIndex, ReopenIndex},
    protocol::{
        CloseIndexParams, CloseIndexResult, Feature, OpenIndexResult, OpenMode, ReopenIndexParams,
        ReopenIndexResult,
    },
    rpc::{Call, Pending, RpcError},
};
use leia_widgets::button::{Button, MenuItem, Side, Size};
use leia_widgets::theme::Role;
use leia_widgets::{
    icons,
    theme::{self, Tone, c},
};

const MENU: f32 = 296.0;

#[derive(Default)]
pub struct IndexMenu {
    reopen: Option<Pending<ReopenIndexResult>>,
    close: Option<Pending<CloseIndexResult>>,
    /// How the last reopen went, until the next or another index.
    outcome: Option<Outcome>,
    /// The menu opens when it is next drawn: a shortcut asked for it.
    show: bool,
}

/// What a reopen did, as the menu words it.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Outcome {
    pub text: String,
    pub tone: Tone,
}

/// What the app does after the menu's calls.
#[derive(Clone, Debug)]
pub enum Out {
    /// A newer commit is open now.
    Reopened(ReopenIndexResult),
    /// The index is closed; its path, to open it again.
    Closed(Option<String>),
}

impl IndexMenu {
    pub fn busy(&self) -> bool {
        self.reopen.is_some() || self.close.is_some()
    }

    /// Another index opened: the last reopen was of the one before.
    pub fn index_changed(&mut self) {
        self.outcome = None;
    }

    /// Reopens the index, if it can be and no reopen runs.
    pub fn reopen(&mut self, tr: &Tr, client: &impl Call, opened: &OpenIndexResult) {
        if self.reopen.is_some() || why_not_key(opened).is_some() {
            return;
        }
        self.reopen = Some(client.call::<ReopenIndex>(ReopenIndexParams {}));
        self.outcome = Some(Outcome {
            text: tr.t("common-reopening"),
            tone: Tone::Neutral,
        });
    }

    pub fn close(&mut self, client: &impl Call) {
        if self.close.is_none() {
            self.close = Some(client.call::<CloseIndex>(CloseIndexParams {}));
        }
    }

    /// The shortcuts, from anywhere while an index is open: Ctrl+Shift+R and Ctrl+Shift+W. They
    /// come before the screens', whose Ctrl+R and Ctrl+W would take them too.
    pub fn keys(&mut self, ctx: &egui::Context, client: &impl Call, opened: &OpenIndexResult) {
        let shift = Modifiers::CTRL | Modifiers::SHIFT;
        if ctx.input_mut(|i| i.consume_key(shift, Key::R)) {
            // The menu shows how the reopen went, or why it can't be.
            self.show = true;
            self.reopen(&crate::words::tr(ctx), client, opened);
        }
        if ctx.input_mut(|i| i.consume_key(shift, Key::W)) {
            self.close(client);
        }
    }

    /// Takes the answers.
    pub fn poll(&mut self, tr: &Tr) -> Option<Out> {
        if let Some(answer) = self.reopen.as_ref().and_then(Pending::poll) {
            self.reopen = None;
            self.outcome = Some(outcome(tr, &answer));
            if let Ok(result) = answer
                && result.changed
            {
                return Some(Out::Reopened(result));
            }
        }
        if let Some(answer) = self.close.as_ref().and_then(Pending::poll) {
            self.close = None;
            self.outcome = None;
            return match answer {
                Ok(result) => Some(Out::Closed(result.path)),
                Err(e) => {
                    self.outcome = Some(Outcome {
                        text: tr.t_args(
                            "gui-index-close-failed",
                            &[Arg::text("error", e.to_string())],
                        ),
                        tone: Tone::Error,
                    });
                    self.show = true;
                    None
                }
            };
        }
        None
    }

    /// The badge and, while open, its menu. Brief beside a place's own actions: the dot alone.
    pub fn button(
        &mut self,
        ui: &mut Ui,
        client: &impl Call,
        opened: &OpenIndexResult,
        brief: bool,
    ) {
        let tr = &crate::words::tr(ui.ctx());
        let (label, tone) = badge(tr, opened);
        let response = badge_button(ui, &label, tone, brief).on_hover_text(tr.t_args(
            "gui-index-tip",
            &[
                Arg::text("label", &label),
                Arg::key("reopen", "Ctrl+Shift+R"),
                Arg::key("close", "Ctrl+Shift+W"),
            ],
        ));
        let id = Popup::default_response_id(&response);
        if std::mem::take(&mut self.show) {
            Popup::open_id(ui.ctx(), id);
        }
        let frame = Frame::new()
            .fill(c().card)
            .stroke(Stroke::new(1.0, c().border))
            .corner_radius(8)
            .inner_margin(Margin::same(6))
            .shadow(ui.visuals().popup_shadow);
        let mut chosen = None;
        Popup::from_toggle_button_response(&response)
            .close_behavior(PopupCloseBehavior::CloseOnClickOutside)
            .align(RectAlign::BOTTOM_END)
            .gap(6.0)
            .frame(frame)
            .width(MENU)
            .show(|ui| {
                ui.set_width(MENU - 12.0);
                ui.spacing_mut().item_spacing.y = 2.0;
                Frame::new()
                    .inner_margin(Margin {
                        left: 8,
                        right: 8,
                        top: 4,
                        bottom: 6,
                    })
                    .show(ui, |ui| {
                        ui.spacing_mut().item_spacing.y = 2.0;
                        theme::role_cut(ui, Role::Strong, tilde(&opened.path));
                        theme::paragraph(ui, read_by(tr, opened), 12.0, c().muted_fg);
                    });
                theme::rule(ui);
                ui.add_space(4.0);
                let why = why_not(tr, opened);
                let busy = self.reopen.is_some();
                if menu_item(
                    ui,
                    icons::ROTATE_CW,
                    &tr.t("common-feature-reopen"),
                    &tr.keys("Ctrl+Shift+R"),
                    why.is_none() && !busy,
                )
                .clicked()
                {
                    chosen = Some(true);
                }
                if menu_item(
                    ui,
                    icons::FOLDER_X,
                    &tr.t("gui-action-close"),
                    &tr.keys("Ctrl+Shift+W"),
                    self.close.is_none(),
                )
                .clicked()
                {
                    chosen = Some(false);
                }
                if let Some(why) = why {
                    note(ui, None, &why, c().muted_fg);
                }
                if let Some(outcome) = &self.outcome {
                    ui.add_space(4.0);
                    theme::rule(ui);
                    let (glyph, color) = match outcome.tone {
                        Tone::Success => (icons::ROTATE_CW, c().green),
                        Tone::Error => (icons::CIRCLE_X, c().red),
                        _ => (icons::CHECK, c().muted_fg),
                    };
                    note(ui, Some(glyph), &outcome.text, color);
                }
            });
        match chosen {
            Some(true) => self.reopen(tr, client, opened),
            Some(false) => {
                Popup::close_id(ui.ctx(), id);
                self.close(client);
            }
            None => {}
        }
    }
}

/// The badge's words and tone: the Lucene that reads the index, and whether it has no reader.
pub fn badge(tr: &Tr, opened: &OpenIndexResult) -> (String, Tone) {
    let version = [Arg::text("version", &opened.lucene_runtime)];
    if opened.mode == OpenMode::DirectoryOnly {
        (
            tr.t_args("gui-index-badge-no-reader", &version),
            Tone::Warning,
        )
    } else {
        (tr.t_args("gui-index-badge", &version), Tone::Success)
    }
}

/// How the index is read, under its path in the menu.
pub fn read_by(tr: &Tr, opened: &OpenIndexResult) -> String {
    let by = Arg::text(
        "by",
        opened.server.clone().unwrap_or_else(|| {
            tr.t_args(
                "gui-lucene",
                &[Arg::text("version", &opened.lucene_runtime)],
            )
        }),
    );
    match opened.mode {
        OpenMode::Reader => {
            let indexes = Arg::text("indexes", indexes(tr, opened.indexes.len()));
            match opened.num_docs {
                Some(n) => tr.t_args(
                    "gui-index-read-with-reader-docs",
                    &[
                        by,
                        indexes,
                        Arg::text("docs", format::counted(tr, "gui-count-documents", n)),
                    ],
                ),
                None => tr.t_args("gui-index-read-with-reader", &[by, indexes]),
            }
        }
        OpenMode::DirectoryOnly => tr.t_args("gui-index-read-without-reader", &[by]),
    }
}

/// Why Reopen can't be used on the open index, if it can't.
pub fn why_not(tr: &Tr, opened: &OpenIndexResult) -> Option<String> {
    why_not_key(opened).map(|key| tr.t(key))
}

/// The key of the text that says why Reopen can't be used.
fn why_not_key(opened: &OpenIndexResult) -> Option<&'static str> {
    if opened.features.contains(&Feature::Reopen) {
        None
    } else if opened.mode == OpenMode::DirectoryOnly {
        Some("gui-index-why-no-reader")
    } else {
        Some("gui-index-why-no-feature")
    }
}

/// How a reopen went, as the menu words it.
pub fn outcome(tr: &Tr, answer: &Result<ReopenIndexResult, RpcError>) -> Outcome {
    match answer {
        Ok(result) if result.changed => Outcome {
            text: commits(tr, result),
            tone: Tone::Success,
        },
        Ok(result) => Outcome {
            text: match result.indexes.as_slice() {
                [one] => tr.t_args(
                    "gui-index-unchanged-commit",
                    &[Arg::text(
                        "commit",
                        one.reader.as_ref().map_or_else(
                            || tr.t("gui-index-the-commit"),
                            |r| r.segments_file.clone(),
                        ),
                    )],
                ),
                _ => tr.t("gui-index-unchanged"),
            },
            tone: Tone::Neutral,
        },
        Err(e) => Outcome {
            text: tr.t_args("common-reopen-failed", &[Arg::text("error", e.to_string())]),
            tone: Tone::Error,
        },
    }
}

/// How a reopen went: the commits it opened, and the documents they hold.
fn commits(tr: &Tr, result: &ReopenIndexResult) -> String {
    let what = Arg::text(
        "what",
        match result.indexes.as_slice() {
            [one] => one.reader.as_ref().map_or_else(
                || tr.t("gui-index-newer-commit"),
                |r| r.segments_file.clone(),
            ),
            many => indexes(tr, many.len()),
        },
    );
    match result.num_docs {
        Some(n) => tr.t_args(
            "gui-index-reopened-docs",
            &[
                what,
                Arg::text("docs", format::counted(tr, "gui-count-documents", n)),
            ],
        ),
        None => tr.t_args("gui-index-reopened", &[what]),
    }
}

/// `1 index`, `3 indexes`.
fn indexes(tr: &Tr, n: usize) -> String {
    format::counted(tr, "common-count-indexes", n)
}

/// Applies a reopen to the open index: what is open and what can be read from it now.
pub fn apply(opened: &mut OpenIndexResult, result: ReopenIndexResult) {
    opened.indexes = result.indexes;
    opened.skipped = result.skipped;
    opened.features = result.features;
    opened.num_docs = result.num_docs;
    opened.max_doc = result.max_doc;
}

/// The badge as a button: its dot and words, or a database and the dot when brief, and a chevron.
fn badge_button(ui: &mut Ui, label: &str, tone: Tone, brief: bool) -> Response {
    let button = Button::new(if brief { "" } else { label })
        .size(Size::Compact)
        .dot(tone.color())
        .chevron(Side::Trail);
    if brief {
        button.lead(icons::DATABASE).show(ui)
    } else {
        button.show(ui)
    }
}

/// An item of the menu: its icon, its words and its shortcut.
fn menu_item(ui: &mut Ui, glyph: &str, label: &str, key: &str, enabled: bool) -> Response {
    ui.add_enabled_ui(enabled, |ui| {
        MenuItem::new(label).icon(glyph).key(key).show(ui)
    })
    .inner
}

/// A line under the items: why Reopen can't be used, or how the last reopen went.
fn note(ui: &mut Ui, glyph: Option<&str>, text: &str, color: egui::Color32) {
    Frame::new()
        .inner_margin(Margin {
            left: 8,
            right: 8,
            top: 4,
            bottom: 2,
        })
        .show(ui, |ui| {
            ui.with_layout(Layout::left_to_right(Align::Min), |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                if let Some(glyph) = glyph {
                    theme::icon(ui, glyph, 14.0, color);
                }
                theme::paragraph(ui, text, 12.0, color);
            });
        });
}

#[cfg(test)]
mod tests {
    use serde_json::json;

    use super::*;

    fn opened(mode: &str, features: &[&str]) -> OpenIndexResult {
        serde_json::from_value(json!({
            "path": "/data/indexes/demo", "mode": mode, "numDocs": 487, "maxDoc": 500,
            "indexes": [{ "path": "/data/indexes/demo", "reader": {
                "docBase": 0, "segmentsFile": "segments_4", "numDocs": 487, "maxDoc": 500,
                "createdVersionMajor": 10, "minSegmentLuceneVersion": "10.6.0" } }],
            "skipped": [], "features": features, "luceneRuntime": "10.6.0"
        }))
        .unwrap()
    }

    fn reopened() -> ReopenIndexResult {
        serde_json::from_str(include_str!("about/reopen.json")).unwrap()
    }

    #[test]
    fn reopen_needs_the_flag_and_says_why_without_it() {
        let tr = &crate::words::english();
        assert_eq!(why_not(tr, &opened("READER", &["REOPEN", "TERMS"])), None);
        assert!(
            why_not(tr, &opened("DIRECTORY_ONLY", &["COMMITS"]))
                .is_some_and(|w| w.starts_with("Reopen needs a reader"))
        );
        assert_eq!(
            why_not(tr, &opened("READER", &["TERMS"])).as_deref(),
            Some("This index's runtime can't reopen it.")
        );
    }

    #[test]
    fn the_badge_says_the_lucene_and_a_missing_reader() {
        let tr = &crate::words::english();
        assert_eq!(
            badge(tr, &opened("READER", &[])),
            ("Lucene 10.6.0".to_owned(), Tone::Success)
        );
        assert_eq!(
            badge(tr, &opened("DIRECTORY_ONLY", &[])),
            ("Lucene 10.6.0 · no reader".to_owned(), Tone::Warning)
        );
        assert_eq!(
            read_by(tr, &opened("READER", &[])),
            "Lucene 10.6.0, with a reader: 1 index, 487 documents"
        );
    }

    #[test]
    fn a_reopen_that_found_nothing_newer_names_the_commit_still_open() {
        let tr = &crate::words::english();
        let result = reopened();
        assert!(!result.changed);
        assert_eq!(
            outcome(tr, &Ok(result)).text,
            "Unchanged: segments_4 is still the latest commit."
        );
    }

    #[test]
    fn a_reopen_that_found_a_newer_commit_names_it_and_updates_the_index() {
        let tr = &crate::words::english();
        let mut result = reopened();
        result.changed = true;
        result.num_docs = Some(512);
        result.indexes[0].reader.as_mut().unwrap().segments_file = "segments_5".to_owned();
        result.features.retain(|f| *f != Feature::Points);
        let said = outcome(tr, &Ok(result.clone()));
        assert_eq!(said.text, "Reopened: segments_5, 512 documents.");
        assert_eq!(said.tone, Tone::Success);

        let mut index = opened("READER", &["REOPEN", "POINTS"]);
        apply(&mut index, result);
        assert_eq!(index.num_docs, Some(512));
        assert!(!index.features.contains(&Feature::Points));
        assert_eq!(index.lucene_runtime, "10.6.0", "kept");
    }

    #[test]
    fn a_failed_reopen_says_why() {
        let tr = &crate::words::english();
        let failed = outcome(
            tr,
            &Err(RpcError {
                message: "No index is open".to_owned(),
                error: None,
                missing_method: None,
            }),
        );
        assert_eq!(failed.text, "Reopen failed: No index is open");
        assert_eq!(failed.tone, Tone::Error);
    }

    #[test]
    fn the_menu_reopens_and_closes_through_leia() {
        let tr = &crate::words::english();
        let client = crate::rpc::testing::Recorder::default();
        let mut menu = IndexMenu::default();
        menu.reopen(tr, &client, &opened("DIRECTORY_ONLY", &["COMMITS"]));
        assert!(client.names().is_empty(), "no reader, no reopen");
        let index = opened("READER", &["REOPEN"]);
        menu.reopen(tr, &client, &index);
        menu.reopen(tr, &client, &index);
        assert_eq!(client.names(), ["reopenIndex"], "one at a time");
        client.answer(0, serde_json::to_value(reopened()).unwrap());
        assert!(menu.poll(tr).is_none(), "unchanged changes nothing");
        assert!(
            menu.outcome
                .as_ref()
                .is_some_and(|o| o.text.starts_with("Unchanged"))
        );

        menu.close(&client);
        client.answer(1, json!({ "path": "/data/indexes/demo" }));
        assert!(matches!(menu.poll(tr), Some(Out::Closed(Some(p))) if p == "/data/indexes/demo"));
    }
}
