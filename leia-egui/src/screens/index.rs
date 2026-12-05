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
    Align, CornerRadius, Frame, Key, Layout, Margin, Modifiers, Popup, PopupCloseBehavior,
    RectAlign, Response, Sense, Stroke, Ui, vec2,
};

use crate::widgets::button::Size;
use crate::{
    format::{num, tilde},
    icons,
    methods::{CloseIndex, ReopenIndex},
    protocol::{
        CloseIndexParams, CloseIndexResult, Feature, OpenIndexResult, OpenMode, ReopenIndexParams,
        ReopenIndexResult,
    },
    rpc::{Call, Pending, RpcError},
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
    pub fn reopen(&mut self, client: &impl Call, opened: &OpenIndexResult) {
        if self.reopen.is_some() || why_not(opened).is_some() {
            return;
        }
        self.reopen = Some(client.call::<ReopenIndex>(ReopenIndexParams {}));
        self.outcome = Some(Outcome {
            text: "Reopening…".to_owned(),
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
            self.reopen(client, opened);
        }
        if ctx.input_mut(|i| i.consume_key(shift, Key::W)) {
            self.close(client);
        }
    }

    /// Takes the answers.
    pub fn poll(&mut self) -> Option<Out> {
        if let Some(answer) = self.reopen.as_ref().and_then(Pending::poll) {
            self.reopen = None;
            self.outcome = Some(outcome(&answer));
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
                        text: format!("Close failed: {e}"),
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
        let (label, tone) = badge(opened);
        let response = badge_button(ui, &label, tone, brief).on_hover_text(format!(
            "{label}: Reopen (Ctrl+Shift+R) and Close (Ctrl+Shift+W)"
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
                        theme::truncated(ui, tilde(&opened.path), 13.0, c().fg, true);
                        theme::paragraph(ui, read_by(opened), 12.0, c().muted_fg);
                    });
                theme::rule(ui);
                ui.add_space(4.0);
                let why = why_not(opened);
                let busy = self.reopen.is_some();
                if menu_item(
                    ui,
                    icons::ROTATE_CW,
                    "Reopen",
                    "Ctrl+Shift+R",
                    why.is_none() && !busy,
                )
                .clicked()
                {
                    chosen = Some(true);
                }
                if menu_item(
                    ui,
                    icons::FOLDER_X,
                    "Close",
                    "Ctrl+Shift+W",
                    self.close.is_none(),
                )
                .clicked()
                {
                    chosen = Some(false);
                }
                if let Some(why) = why {
                    note(ui, None, why, c().muted_fg);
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
            Some(true) => self.reopen(client, opened),
            Some(false) => {
                Popup::close_id(ui.ctx(), id);
                self.close(client);
            }
            None => {}
        }
    }
}

/// The badge's words and tone: the Lucene that reads the index, and whether it has no reader.
pub fn badge(opened: &OpenIndexResult) -> (String, Tone) {
    let lucene = format!("Lucene {}", opened.lucene_runtime);
    if opened.mode == OpenMode::DirectoryOnly {
        (format!("{lucene} · no reader"), Tone::Warning)
    } else {
        (lucene, Tone::Success)
    }
}

/// How the index is read, under its path in the menu.
pub fn read_by(opened: &OpenIndexResult) -> String {
    let by = opened
        .server
        .clone()
        .unwrap_or_else(|| format!("Lucene {}", opened.lucene_runtime));
    match opened.mode {
        OpenMode::Reader => {
            let docs = opened
                .num_docs
                .map(|n| format!(", {} documents", num(n)))
                .unwrap_or_default();
            format!(
                "{by}, with a reader: {}{docs}",
                indexes(opened.indexes.len())
            )
        }
        OpenMode::DirectoryOnly => format!("{by}, without a reader: its commits and the check"),
    }
}

/// Why Reopen can't be used on the open index, if it can't.
pub fn why_not(opened: &OpenIndexResult) -> Option<&'static str> {
    if opened.features.contains(&Feature::Reopen) {
        None
    } else if opened.mode == OpenMode::DirectoryOnly {
        Some("Reopen needs a reader: open the index with one to follow its new commits.")
    } else {
        Some("This index's runtime can't reopen it.")
    }
}

/// How a reopen went, as the menu words it.
pub fn outcome(answer: &Result<ReopenIndexResult, RpcError>) -> Outcome {
    match answer {
        Ok(result) if result.changed => Outcome {
            text: format!("Reopened: {}.", commits(result)),
            tone: Tone::Success,
        },
        Ok(result) => Outcome {
            text: match result.indexes.as_slice() {
                [one] => format!(
                    "Unchanged: {} is still the latest commit.",
                    one.reader
                        .as_ref()
                        .map_or("the commit", |r| r.segments_file.as_str())
                ),
                _ => "Unchanged: no index has a newer commit.".to_owned(),
            },
            tone: Tone::Neutral,
        },
        Err(e) => Outcome {
            text: format!("Reopen failed: {e}"),
            tone: Tone::Error,
        },
    }
}

/// The commits a reopen opened, and the documents they hold.
fn commits(result: &ReopenIndexResult) -> String {
    let docs = result
        .num_docs
        .map(|n| format!(", {} documents", num(n)))
        .unwrap_or_default();
    match result.indexes.as_slice() {
        [one] => format!(
            "{}{docs}",
            one.reader
                .as_ref()
                .map_or("a newer commit", |r| r.segments_file.as_str())
        ),
        many => format!("{}{docs}", indexes(many.len())),
    }
}

/// `1 index`, `3 indexes`.
fn indexes(n: usize) -> String {
    if n == 1 {
        "1 index".to_owned()
    } else {
        format!("{} indexes", num(n))
    }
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
    let font = egui::FontId::new(12.0, theme::semibold());
    let galley = (!brief).then(|| {
        ui.painter()
            .layout_no_wrap(label.to_owned(), font.clone(), c().fg)
    });
    let lead = if brief { 13.0 + 6.0 + 6.0 } else { 6.0 };
    let text_width = galley.as_ref().map_or(0.0, |g| g.size().x);
    let width = 8.0 + lead + if brief { 0.0 } else { 6.0 + text_width } + 6.0 + 12.0 + 6.0;
    let (rect, response) =
        ui.allocate_exact_size(vec2(width, Size::Compact.height()), Sense::click());
    let open = Popup::is_id_open(ui.ctx(), Popup::default_response_id(&response));
    let painter = ui.painter();
    if open || response.hovered() {
        painter.rect_filled(rect, CornerRadius::same(theme::RADIUS), c().muted);
    }
    painter.rect_stroke(
        rect,
        CornerRadius::same(theme::RADIUS),
        Stroke::new(1.0, c().border),
        egui::StrokeKind::Inside,
    );
    let mut x = rect.left() + 8.0;
    let mid = rect.center().y;
    if brief {
        theme::paint_icon(
            painter,
            egui::pos2(x + 6.5, mid),
            icons::DATABASE,
            13.0,
            c().muted_fg,
        );
        x += 13.0 + 6.0;
    }
    painter.circle_filled(egui::pos2(x + 3.0, mid), 3.0, tone.color());
    x += 6.0 + 6.0;
    if let Some(galley) = galley {
        painter.galley(egui::pos2(x, mid - galley.size().y / 2.0), galley, c().fg);
        x += text_width + 6.0;
    }
    theme::paint_icon(
        painter,
        egui::pos2(x + 6.0, mid),
        icons::CHEVRON_DOWN,
        12.0,
        c().muted_fg,
    );
    theme::focus_ring(ui, &response, theme::RADIUS);
    response
}

/// An item of the menu: its icon, its words and its shortcut, the row lit under the pointer.
fn menu_item(ui: &mut Ui, glyph: &str, label: &str, key: &str, enabled: bool) -> Response {
    let (rect, response) = ui.allocate_exact_size(
        vec2(ui.available_width(), 30.0),
        if enabled {
            Sense::click()
        } else {
            Sense::hover()
        },
    );
    let painter = ui.painter();
    if enabled && (response.hovered() || response.has_focus()) {
        painter.rect_filled(rect, CornerRadius::same(theme::RADIUS), c().muted);
    }
    let color = if enabled { c().fg } else { c().faint_fg };
    let mid = rect.center().y;
    theme::paint_icon(
        painter,
        egui::pos2(rect.left() + 15.0, mid),
        glyph,
        14.0,
        color,
    );
    painter.text(
        egui::pos2(rect.left() + 32.0, mid),
        egui::Align2::LEFT_CENTER,
        label,
        egui::FontId::proportional(13.0),
        color,
    );
    painter.text(
        egui::pos2(rect.right() - 8.0, mid),
        egui::Align2::RIGHT_CENTER,
        key,
        egui::FontId::proportional(12.0),
        c().faint_fg,
    );
    theme::focus_ring(ui, &response, theme::RADIUS);
    response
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
        assert_eq!(why_not(&opened("READER", &["REOPEN", "TERMS"])), None);
        assert!(
            why_not(&opened("DIRECTORY_ONLY", &["COMMITS"]))
                .is_some_and(|w| w.starts_with("Reopen needs a reader"))
        );
        assert_eq!(
            why_not(&opened("READER", &["TERMS"])),
            Some("This index's runtime can't reopen it.")
        );
    }

    #[test]
    fn the_badge_says_the_lucene_and_a_missing_reader() {
        assert_eq!(
            badge(&opened("READER", &[])),
            ("Lucene 10.6.0".to_owned(), Tone::Success)
        );
        assert_eq!(
            badge(&opened("DIRECTORY_ONLY", &[])),
            ("Lucene 10.6.0 · no reader".to_owned(), Tone::Warning)
        );
        assert_eq!(
            read_by(&opened("READER", &[])),
            "Lucene 10.6.0, with a reader: 1 index, 487 documents"
        );
    }

    #[test]
    fn a_reopen_that_found_nothing_newer_names_the_commit_still_open() {
        let result = reopened();
        assert!(!result.changed);
        assert_eq!(
            outcome(&Ok(result)).text,
            "Unchanged: segments_4 is still the latest commit."
        );
    }

    #[test]
    fn a_reopen_that_found_a_newer_commit_names_it_and_updates_the_index() {
        let mut result = reopened();
        result.changed = true;
        result.num_docs = Some(512);
        result.indexes[0].reader.as_mut().unwrap().segments_file = "segments_5".to_owned();
        result.features.retain(|f| *f != Feature::Points);
        let said = outcome(&Ok(result.clone()));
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
        let failed = outcome(&Err(RpcError {
            message: "No index is open".to_owned(),
            error: None,
        }));
        assert_eq!(failed.text, "Reopen failed: No index is open");
        assert_eq!(failed.tone, Tone::Error);
    }

    #[test]
    fn the_menu_reopens_and_closes_through_leia() {
        let client = crate::rpc::testing::Recorder::default();
        let mut menu = IndexMenu::default();
        menu.reopen(&client, &opened("DIRECTORY_ONLY", &["COMMITS"]));
        assert!(client.names().is_empty(), "no reader, no reopen");
        let index = opened("READER", &["REOPEN"]);
        menu.reopen(&client, &index);
        menu.reopen(&client, &index);
        assert_eq!(client.names(), ["reopenIndex"], "one at a time");
        client.answer(0, serde_json::to_value(reopened()).unwrap());
        assert!(menu.poll().is_none(), "unchanged changes nothing");
        assert!(
            menu.outcome
                .as_ref()
                .is_some_and(|o| o.text.starts_with("Unchanged"))
        );

        menu.close(&client);
        client.answer(1, json!({ "path": "/data/indexes/demo" }));
        assert!(matches!(menu.poll(), Some(Out::Closed(Some(p))) if p == "/data/indexes/demo"));
    }
}
