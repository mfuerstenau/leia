//! The export (features XC-1 to XC-3 of leia's `docs/ui/features.md`): a field's terms or a
//! document to a file, or the document's JSON to the clipboard, in a dialog over the screen it was
//! asked on. All of it is the export window's `ExportView` (leia's ADR 0149); this side keeps the
//! file's line and whether the dialog shows.
//!
//! The session lives until the export ends, not as long as the dialog: Hide (or Esc) leaves a
//! running export to the title bar's jobs indicator (SH-6), which leads back to the dialog, and an
//! export that ended there stays until it is seen or dismissed. One export at a time, as in the
//! TUI: the screens' Export… is disabled while one runs.

use egui::{Key, Modifiers, Ui};

use crate::widgets::browser::Browse;
use crate::{
    i18n::{Arg, Tr},
    icons, keys,
    methods::{CopyExport, SetExportOptions, StartExportWindow, WriteExport},
    protocol::{
        ExportKind, ExportOptionsParams, ExportView, ExportWindowState, ExportWriteParams,
        PathFileKind, SessionChanged, SessionParams, StartExportWindowParams, TermDelimiter,
        TermExportFormat,
    },
    rpc::Call,
    session::Session,
    theme::{self, Variant, c},
    widgets::{
        alert::{Kind, alert, field_error},
        dialog,
        field::select,
        jobs::{Job, job_row},
        path::{PathField, PathLook},
    },
    words,
};

/// The dialog's width, as the frames have it.
const WIDTH: f32 = 560.0;

/// What is exported.
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum Export {
    /// The terms of this field.
    Terms(String),
    /// This document.
    Document(i32),
}

/// The delimiters, each with the key of its name, which the select shows.
const DELIMITERS: [(TermDelimiter, &str); 3] = [
    (TermDelimiter::Tab, "common-export-delimiter-tab.title"),
    (TermDelimiter::Comma, "common-export-delimiter-comma.title"),
    (TermDelimiter::Space, "common-export-delimiter-space.title"),
];

/// The formats, each with the key of its name.
const FORMATS: [(TermExportFormat, &str); 2] = [
    (TermExportFormat::Luke, "common-export-format-luke.title"),
    (TermExportFormat::Full, "common-export-format-full.title"),
];

/// What the dialog asks of the session in a frame.
#[derive(Clone, Debug, PartialEq)]
enum Ask {
    /// The terms' delimiter and format, or the document's indexed terms: each absolute.
    Options {
        delimiter: Option<TermDelimiter>,
        format: Option<TermExportFormat>,
        indexed_terms: Option<bool>,
    },
    Write,
    Copy,
    /// Out of sight, running on.
    Hide,
    /// Closed: a running export is cancelled.
    Close,
}

pub struct ExportWindow {
    session: Session<ExportView>,
    file: PathField,
    /// The session whose `file` the line took: later views leave the line as typed.
    file_of: Option<i64>,
    shown: bool,
    /// The session whose JSON went to the clipboard, once.
    copied: Option<i64>,
    /// The JSON to put on the clipboard in this frame.
    clipboard: Option<String>,
    /// The view whose error about the file gave the line the focus back, once.
    refused: Option<(i64, i64)>,
}

impl Default for ExportWindow {
    fn default() -> Self {
        Self {
            session: Session::default(),
            file: PathField::new("export-file").with_files(PathFileKind::All),
            file_of: None,
            shown: false,
            copied: None,
            clipboard: None,
            refused: None,
        }
    }
}

impl ExportWindow {
    /// Starts an export's session and shows its dialog, in place of an export that ended.
    pub fn start(&mut self, client: &impl Call, export: &Export) {
        let params = match export {
            Export::Terms(field) => StartExportWindowParams {
                field: Some(field.clone()),
                doc_id: None,
            },
            Export::Document(doc_id) => StartExportWindowParams {
                field: None,
                doc_id: Some(*doc_id),
            },
        };
        self.session
            .start(client, client.call::<StartExportWindow>(params));
        self.file_of = None;
        self.file.set("");
        self.shown = true;
    }

    /// Why a new export can't start: one runs. The key of the words, which [`opener`] shows.
    pub fn blocked(&self) -> Option<&'static str> {
        self.running().then_some("gui-export-running")
    }

    /// Whether an export runs, its dialog shown or not.
    fn running(&self) -> bool {
        !self.session.closed()
            && self.session.view().is_some_and(|v| {
                matches!(
                    v.state,
                    ExportWindowState::Starting | ExportWindowState::Running
                )
            })
    }

    /// Whether the dialog waits for leia, for the screenshots.
    pub fn busy(&self) -> bool {
        self.session.busy() || (self.shown && self.running())
    }

    /// Takes the answers and notifications.
    pub fn poll(&mut self, client: &impl Call, changes: &[SessionChanged]) {
        self.session.update(client, changes);
        self.file.poll();
        let Some(view) = self.session.view() else {
            return;
        };
        if self.file_of != Some(view.session) {
            self.file_of = Some(view.session);
            self.file.set(view.file.clone());
            self.file.focus();
        }
        // Refused, or asked whether to overwrite: the line again, for Enter to send it once more.
        let key = (view.session, view.version);
        if view.state == ExportWindowState::Form
            && view.error.is_some()
            && self.refused != Some(key)
        {
            self.refused = Some(key);
            self.file.focus();
        }
        // ADR 0149 §5: the JSON comes in the first view after DONE, and in none after it.
        if view.state == ExportWindowState::Done
            && let Some(copy) = &view.copy
            && self.copied != Some(view.session)
        {
            self.copied = Some(view.session);
            self.clipboard = Some(copy.clone());
        }
    }

    /// The JSON to put on the clipboard, once.
    fn take_clipboard(&mut self) -> Option<String> {
        self.clipboard.take()
    }

    /// The export in the title bar's jobs, while its dialog is hidden: running, or ended and not
    /// seen yet.
    pub fn job(&self, tr: &crate::i18n::Tr) -> Option<Job> {
        if self.shown {
            return None;
        }
        self.session
            .view()
            .map(|view| job(tr, view, self.session.closed()))
    }

    /// The indicator's link: the dialog again.
    pub fn show_dialog(&mut self) {
        if self.session.view().is_some() {
            self.shown = true;
        }
    }

    /// The indicator's ✕: cancels a running export, or dismisses one that ended.
    pub fn dismiss(&mut self, client: &impl Call) {
        self.act(client, &Ask::Close);
    }

    fn act(&mut self, client: &impl Call, ask: &Ask) {
        let live = (!self.session.closed())
            .then(|| self.session.view().map(|v| v.session))
            .flatten();
        match ask {
            Ask::Hide => self.shown = false,
            Ask::Close => {
                self.shown = false;
                self.session.close(client);
                self.file_of = None;
            }
            Ask::Write => {
                if let Some(session) = live {
                    self.session
                        .push(client.call::<WriteExport>(ExportWriteParams {
                            session,
                            file: self.file.text.trim().to_owned(),
                        }));
                    let file = self.file.text.clone();
                    self.file.set(file);
                }
            }
            Ask::Copy => {
                if let Some(session) = live {
                    self.session
                        .push(client.call::<CopyExport>(SessionParams { session }));
                }
            }
            Ask::Options {
                delimiter,
                format,
                indexed_terms,
            } => {
                if let Some(session) = live {
                    self.session
                        .push(client.call::<SetExportOptions>(ExportOptionsParams {
                            session,
                            delimiter: *delimiter,
                            format: *format,
                            indexed_terms: *indexed_terms,
                        }));
                }
            }
        }
    }

    /// Draws the dialog while it shows, and puts the JSON copied on the clipboard.
    pub fn ui(&mut self, ctx: &egui::Context, client: &impl Call) {
        let tr = &crate::words::tr(ctx);
        if let Some(copy) = self.take_clipboard() {
            ctx.copy_text(copy);
        }
        if !self.shown {
            return;
        }
        let view = self.session.view().cloned();
        let closed = self.session.closed();
        let error = self.session.error.as_ref().map(ToString::to_string);
        let (title, body) = view.as_ref().map_or_else(
            || (tr.t("common-export-title"), String::new()),
            |view| heading(tr, view),
        );
        let mut asks = Vec::new();
        let x = dialog::window(ctx, "export", WIDTH, &title, &body, |ui| match &view {
            None => {
                if let Some(error) = &error {
                    alert(ui, Kind::Error, &tr.t("gui-export-not-started"), error, &[]);
                    if footer(ui, &[(&tr.t("gui-action-close"), Variant::Primary)]) == Some(0) {
                        asks.push(Ask::Close);
                    }
                } else {
                    theme::spinner(ui, 16.0);
                }
            }
            Some(view) => self.body(ui, client, view, closed, error.as_deref(), &mut asks),
        });
        if x {
            asks.push(close_or_hide(tr, view.as_ref(), closed));
        }
        if ctx.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Escape)) {
            asks.push(close_or_hide(tr, view.as_ref(), closed));
        }
        for ask in asks {
            self.act(client, &ask);
        }
    }

    fn body(
        &mut self,
        ui: &mut Ui,
        client: &impl Call,
        view: &ExportView,
        closed: bool,
        error: Option<&str>,
        asks: &mut Vec<Ask>,
    ) {
        let tr = &crate::words::tr(ui.ctx());
        match phase(tr, view, closed) {
            Phase::Form => {
                self.form(ui, client, view, asks);
                if let Some(error) = error {
                    field_error(ui, error);
                }
            }
            Phase::Running => {
                job_row(ui, &job(tr, view, closed), &[]);
                theme::paragraph(ui, tr.t("gui-export-running-hint"), 12.0, c().muted_fg);
                let (hide, cancel) = (tr.t("gui-action-hide"), tr.t("gui-action-cancel"));
                match footer(ui, &[(&hide, Variant::Ghost), (&cancel, Variant::Outline)]) {
                    Some(0) => asks.push(Ask::Hide),
                    Some(_) => asks.push(Ask::Close),
                    None => {}
                }
            }
            Phase::Ended { ok, line } => {
                outcome(ui, ok, &line);
                if footer(ui, &[(&tr.t("gui-action-close"), Variant::Primary)]).is_some() {
                    asks.push(Ask::Close);
                }
            }
        }
    }

    fn form(&mut self, ui: &mut Ui, client: &impl Call, view: &ExportView, asks: &mut Vec<Ask>) {
        let tr = &crate::words::tr(ui.ctx());
        let starting = view.state == ExportWindowState::Starting;
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 8.0;
            theme::label(ui, tr.t("common-column-file"), 13.0, c().fg, true);
            let shown_error = line_error(tr, view, &self.file.text);
            let (example, pick_title) = (tr.t("gui-export-file-example"), tr.t("gui-export-pick"));
            let look = PathLook {
                hint: &example,
                lead: Some(icons::FILE_DOWN),
                error: shown_error.as_ref().is_some_and(|(_, question)| !*question),
                arrows: false,
                pick: Some((Browse::Save, &pick_title)),
            };
            let asked = self.file.show(ui, client, look);
            if asked.submitted && !starting && !self.file.text.trim().is_empty() {
                asks.push(Ask::Write);
            }
            self.file.candidate_list(ui);
            match shown_error {
                Some((error, true)) => {
                    alert(
                        ui,
                        Kind::Neutral,
                        &tr.t("gui-export-overwrite-title"),
                        &tr.t_args("gui-export-overwrite-body", &[Arg::text("error", &error)]),
                        &[],
                    );
                }
                Some((error, false)) => field_error(ui, &error),
                None if self.file.candidates().is_empty() => {
                    theme::label(
                        ui,
                        tr.t_args("gui-export-file-hint", &[Arg::key("key", "Tab")]),
                        12.0,
                        c().muted_fg,
                        false,
                    );
                }
                None => {}
            }
        });
        match view.kind {
            ExportKind::Terms => terms_options(ui, tr, view, asks),
            ExportKind::Document => document_options(ui, tr, view, asks),
        }
        let document = view.kind == ExportKind::Document;
        let blank = self.file.text.trim().is_empty();
        let primary = primary_label(tr, view, &self.file.text);
        theme::row(ui, 36.0, |ui| {
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                let go = ui
                    .add_enabled_ui(!starting && !blank, |ui| {
                        theme::small_button(ui, &primary, Variant::Primary)
                    })
                    .inner;
                keys::cap(&go, "⏎");
                if go.clicked() {
                    asks.push(Ask::Write);
                }
                if document {
                    let copy = ui
                        .add_enabled_ui(!starting, |ui| {
                            theme::small_button(ui, &tr.t("gui-export-copy-json"), Variant::Outline)
                        })
                        .inner
                        .on_hover_text(tr.t_args(
                            "gui-export-copy-json-tip",
                            &[Arg::key("key", "Ctrl+Shift+C")],
                        ));
                    keys::cap(&copy, "⇧C");
                    if copy.clicked()
                        || (!starting
                            && ui.input_mut(|i| {
                                i.consume_key(Modifiers::CTRL | Modifiers::SHIFT, Key::C)
                            }))
                    {
                        asks.push(Ask::Copy);
                    }
                }
                if theme::small_button(ui, &tr.t("gui-action-cancel"), Variant::Ghost).clicked() {
                    asks.push(Ask::Close);
                }
                if starting {
                    theme::spinner(ui, 14.0);
                }
            });
        });
    }
}

/// A screen's Export…, Ctrl+Shift+E: disabled with `why_not`, such as another export running.
/// Answers whether it was asked for.
pub fn opener(ui: &mut Ui, label: &str, why_not: Option<&str>) -> bool {
    let tr = &crate::words::tr(ui.ctx());
    // `why_not` is the key of its words, as `ExportWindow::blocked` answers.
    let why_not = why_not.map(|key| tr.t_args(key, &[Arg::key("key", "Ctrl+Shift+J")]));
    let button = ui
        .add_enabled_ui(why_not.is_none(), |ui| {
            theme::small_button(ui, label, Variant::Outline)
        })
        .inner;
    let button = match &why_not {
        Some(why) => button.on_disabled_hover_text(why),
        None => button.on_hover_text(tr.t_args(
            "gui-export-open-tip",
            &[Arg::key("tab", "Tab"), Arg::key("key", "Ctrl+Shift+E")],
        )),
    };
    keys::cap(&button, "⇧E");
    why_not.is_none()
        && (button.clicked()
            || ui.input_mut(|i| i.consume_key(Modifiers::CTRL | Modifiers::SHIFT, Key::E)))
}

/// The dialog's title and what it does.
fn heading(tr: &Tr, view: &ExportView) -> (String, String) {
    match view.kind {
        ExportKind::Terms => (
            tr.t_args(
                "common-export-title-terms",
                &[Arg::text("field", view.field.as_deref().unwrap_or("?"))],
            ),
            tr.t("gui-export-terms-body"),
        ),
        ExportKind::Document => (
            tr.t_args(
                "common-export-title-document",
                &[Arg::text("doc", doc_text(view))],
            ),
            tr.t("gui-export-document-body"),
        ),
    }
}

/// The document's number, or `?` while the view has none: data, not a count.
fn doc_text(view: &ExportView) -> String {
    view.doc_id
        .map_or_else(|| "?".to_owned(), |d| d.to_string())
}

/// Where the dialog is: the form, the export running, or its end.
#[derive(Debug, PartialEq)]
enum Phase {
    Form,
    Running,
    Ended { ok: bool, line: String },
}

fn phase(tr: &crate::i18n::Tr, view: &ExportView, closed: bool) -> Phase {
    match view.state {
        ExportWindowState::Form | ExportWindowState::Starting if !closed => Phase::Form,
        ExportWindowState::Running if !closed => Phase::Running,
        ExportWindowState::Done => Phase::Ended {
            ok: true,
            line: words::opt(tr, &view.done_text).unwrap_or_else(|| tr.t("gui-export-done")),
        },
        ExportWindowState::Failed => Phase::Ended {
            ok: false,
            line: words::opt(tr, &view.error).unwrap_or_else(|| tr.t("gui-export-failed")),
        },
        // leia ended the session for another index, or none.
        _ => Phase::Ended {
            ok: false,
            line: tr.t("gui-export-closed"),
        },
    }
}

/// The view's error about the file, while the line is the file it was about, and whether it asks
/// to overwrite (ADR 0149 §3).
fn line_error(tr: &crate::i18n::Tr, view: &ExportView, line: &str) -> Option<(String, bool)> {
    let error = words::opt(tr, &view.error)?;
    (view.state == ExportWindowState::Form && line.trim() == view.file)
        .then_some((error, view.overwrite_question))
}

/// Export, or Overwrite once leia asked and the line is still the file.
fn primary_label(tr: &Tr, view: &ExportView, line: &str) -> String {
    tr.t(
        if line_error(tr, view, line).is_some_and(|(_, question)| question) {
            "gui-export-overwrite"
        } else {
            "gui-action-export"
        },
    )
}

/// Esc and ✕: a running export runs on out of sight; anything else closes.
fn close_or_hide(tr: &crate::i18n::Tr, view: Option<&ExportView>, closed: bool) -> Ask {
    match view.map(|v| phase(tr, v, closed)) {
        Some(Phase::Running) => Ask::Hide,
        _ => Ask::Close,
    }
}

/// The export as a job: in its dialog, or in the title bar's jobs.
fn job(tr: &crate::i18n::Tr, view: &ExportView, closed: bool) -> Job {
    let label = match view.kind {
        ExportKind::Terms => tr.t_args(
            "gui-export-job-terms",
            &[Arg::text("field", view.field.as_deref().unwrap_or("?"))],
        ),
        ExportKind::Document => tr.t_args(
            "gui-export-job-document",
            &[Arg::text("doc", doc_text(view))],
        ),
    };
    let (detail, failed, done) = match phase(tr, view, closed) {
        Phase::Ended { ok, line } => (line, !ok, ok),
        _ => (
            words::opt(tr, &view.progress_text).unwrap_or_else(|| tr.t("common-starting")),
            false,
            false,
        ),
    };
    Job {
        label,
        fraction: fraction(view),
        detail,
        place: None,
        link: Some(tr.t("gui-export-show")),
        failed,
        done,
    }
}

/// How far a document's rebuild is; a terms export doesn't know its end.
fn fraction(view: &ExportView) -> Option<f32> {
    let total = view.total.filter(|t| *t > 0)?;
    (view.state == ExportWindowState::Running)
        .then(|| (view.scanned as f32 / total as f32).min(1.0))
}

fn terms_options(ui: &mut Ui, tr: &Tr, view: &ExportView, asks: &mut Vec<Ask>) {
    let delimiter = view.delimiter.unwrap_or(TermDelimiter::Tab);
    let format = view.format.unwrap_or(TermExportFormat::Luke);
    let starting = view.state == ExportWindowState::Starting;
    ui.add_enabled_ui(!starting, |ui| {
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 8.0;
            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 10.0;
                theme::label(ui, tr.t("gui-export-delimiter"), 13.0, c().muted_fg, false);
                let names: Vec<String> = DELIMITERS.iter().map(|(_, key)| tr.t(key)).collect();
                let names: Vec<&str> = names.iter().map(String::as_str).collect();
                let current = DELIMITERS
                    .iter()
                    .position(|(d, _)| *d == delimiter)
                    .map_or(names[0], |i| names[i]);
                if let Some(i) = select(ui, "export-delimiter", 120.0, current, &names) {
                    asks.push(terms_ask(DELIMITERS[i].0, format));
                }
                ui.add_space(14.0);
                theme::label(ui, tr.t("gui-export-format"), 13.0, c().muted_fg, false);
                let names: Vec<String> = FORMATS.iter().map(|(_, key)| tr.t(key)).collect();
                let names: Vec<&str> = names.iter().map(String::as_str).collect();
                let current = FORMATS
                    .iter()
                    .position(|(f, _)| *f == format)
                    .map_or(names[0], |i| names[i]);
                if let Some(i) = select(ui, "export-format", 120.0, current, &names) {
                    asks.push(terms_ask(delimiter, FORMATS[i].0));
                }
            });
            theme::paragraph(ui, tr.t("gui-export-format-hint"), 12.0, c().muted_fg);
        });
    });
}

fn terms_ask(delimiter: TermDelimiter, format: TermExportFormat) -> Ask {
    Ask::Options {
        delimiter: Some(delimiter),
        format: Some(format),
        indexed_terms: None,
    }
}

fn document_options(ui: &mut Ui, tr: &Tr, view: &ExportView, asks: &mut Vec<Ask>) {
    let starting = view.state == ExportWindowState::Starting;
    let why = tr.t(if view.rebuilds {
        "gui-export-rebuilds"
    } else {
        "gui-export-no-rebuild"
    });
    ui.add_enabled_ui(view.rebuilds && !starting, |ui| {
        ui.horizontal_top(|ui| {
            ui.spacing_mut().item_spacing.x = 12.0;
            let switch = theme::switch(ui, view.indexed_terms && view.rebuilds);
            let text = ui
                .vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 2.0;
                    theme::label(ui, tr.t("gui-export-indexed"), 13.0, c().fg, false);
                    theme::paragraph(ui, &why, 12.0, c().muted_fg);
                })
                .response;
            if switch.clicked() || text.interact(egui::Sense::CLICK).clicked() {
                asks.push(Ask::Options {
                    delimiter: None,
                    format: None,
                    indexed_terms: Some(!view.indexed_terms),
                });
            }
        });
    });
}

/// How the export ended: a check and the words, or a cross and why.
fn outcome(ui: &mut Ui, ok: bool, line: &str) {
    ui.horizontal_top(|ui| {
        ui.spacing_mut().item_spacing.x = 10.0;
        let (glyph, color) = if ok {
            (icons::CHECK, c().green)
        } else {
            (icons::CIRCLE_X, c().red)
        };
        theme::icon(ui, glyph, 16.0, color);
        theme::paragraph(ui, line, 13.0, if ok { c().fg } else { c().red });
    });
}

/// The actions at the right of a dialog's foot; answers the one clicked.
pub fn footer(ui: &mut Ui, actions: &[(&str, Variant)]) -> Option<usize> {
    let mut clicked = None;
    theme::row(ui, 36.0, |ui| {
        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            for (i, (label, variant)) in actions.iter().enumerate().rev() {
                if theme::small_button(ui, label, *variant).clicked() {
                    clicked = Some(i);
                }
            }
        });
    });
    clicked
}

#[cfg(test)]
mod tests;
