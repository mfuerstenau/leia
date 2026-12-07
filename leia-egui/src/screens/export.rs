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

use crate::widgets::picker::Pick;
use crate::{
    icons, keys,
    methods::{CopyExport, SetExportOptions, StartExportWindow, WriteExport},
    protocol::{
        ExportKind, ExportOptionsParams, ExportView, ExportWindowState, ExportWriteParams,
        SessionChanged, SessionParams, StartExportWindowParams, TermDelimiter, TermExportFormat,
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

const DELIMITERS: [(TermDelimiter, &str); 3] = [
    (TermDelimiter::Tab, "Tab"),
    (TermDelimiter::Comma, "Comma"),
    (TermDelimiter::Space, "Space"),
];

const FORMATS: [(TermExportFormat, &str); 2] = [
    (TermExportFormat::Luke, "Luke"),
    (TermExportFormat::Full, "Full"),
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
            file: PathField::new("export-file"),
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

    /// Why a new export can't start: one runs.
    pub fn blocked(&self) -> Option<&'static str> {
        self.running().then_some(
            "An export is running: its dialog is in the title bar's jobs (Ctrl+Shift+J).",
        )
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
        let (title, body) = view
            .as_ref()
            .map_or_else(|| ("Export".to_owned(), String::new()), heading);
        let mut asks = Vec::new();
        let x = dialog::window(ctx, "export", WIDTH, &title, &body, |ui| match &view {
            None => {
                if let Some(error) = &error {
                    alert(ui, Kind::Error, "The export didn't start", error, &[]);
                    if footer(ui, &[("Close", Variant::Primary)]) == Some(0) {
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
                theme::paragraph(
                    ui,
                    "Hide leaves it running in the title bar's jobs; Cancel stops it.",
                    12.0,
                    c().muted_fg,
                );
                match footer(
                    ui,
                    &[("Hide", Variant::Ghost), ("Cancel", Variant::Outline)],
                ) {
                    Some(0) => asks.push(Ask::Hide),
                    Some(_) => asks.push(Ask::Close),
                    None => {}
                }
            }
            Phase::Ended { ok, line } => {
                outcome(ui, ok, &line);
                if footer(ui, &[("Close", Variant::Primary)]).is_some() {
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
            theme::label(ui, "File", 13.0, c().fg, true);
            let shown_error = line_error(tr, view, &self.file.text);
            let look = PathLook {
                hint: "A file on this machine",
                lead: Some(icons::FILE_DOWN),
                error: shown_error.as_ref().is_some_and(|(_, question)| !*question),
                arrows: false,
                pick: Some((Pick::Save, "Export to")),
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
                        "Overwrite it?",
                        &format!("{error}. Overwrite replaces it."),
                        &[],
                    );
                }
                Some((error, false)) => field_error(ui, &error),
                None if self.file.candidates().is_empty() => {
                    theme::label(
                        ui,
                        "A path on this machine; Tab completes it. Never in an index's folder.",
                        12.0,
                        c().muted_fg,
                        false,
                    );
                }
                None => {}
            }
        });
        match view.kind {
            ExportKind::Terms => terms_options(ui, view, asks),
            ExportKind::Document => document_options(ui, view, asks),
        }
        let document = view.kind == ExportKind::Document;
        let blank = self.file.text.trim().is_empty();
        let primary = primary_label(tr, view, &self.file.text);
        theme::row(ui, 36.0, |ui| {
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                let go = ui
                    .add_enabled_ui(!starting && !blank, |ui| {
                        theme::small_button(ui, primary, Variant::Primary)
                    })
                    .inner;
                keys::cap(&go, "⏎");
                if go.clicked() {
                    asks.push(Ask::Write);
                }
                if document {
                    let copy = ui
                        .add_enabled_ui(!starting, |ui| {
                            theme::small_button(ui, "Copy JSON", Variant::Outline)
                        })
                        .inner
                        .on_hover_text("The same JSON, to the clipboard (Ctrl+Shift+C)");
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
                if theme::small_button(ui, "Cancel", Variant::Ghost).clicked() {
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
    let button = ui
        .add_enabled_ui(why_not.is_none(), |ui| {
            theme::small_button(ui, label, Variant::Outline)
        })
        .inner;
    let button = match why_not {
        Some(why) => button.on_disabled_hover_text(why),
        None => button.on_hover_text("To a file, with Tab completing its path (Ctrl+Shift+E)"),
    };
    keys::cap(&button, "⇧E");
    why_not.is_none()
        && (button.clicked()
            || ui.input_mut(|i| i.consume_key(Modifiers::CTRL | Modifiers::SHIFT, Key::E)))
}

/// The dialog's title and what it does.
fn heading(view: &ExportView) -> (String, String) {
    match view.kind {
        ExportKind::Terms => (
            format!(
                "Export the terms of {}",
                view.field.as_deref().unwrap_or("?")
            ),
            "Each term of the field on a line of its own, from the first on.".to_owned(),
        ),
        ExportKind::Document => (
            format!(
                "Export document {} as JSON",
                view.doc_id
                    .map_or_else(|| "?".to_owned(), |d| d.to_string())
            ),
            "Every stored value whole and its term vectors, with the field's structure.".to_owned(),
        ),
    }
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
            line: words::opt(tr, &view.done_text).unwrap_or_else(|| "Exported.".into()),
        },
        ExportWindowState::Failed => Phase::Ended {
            ok: false,
            line: words::opt(tr, &view.error).unwrap_or_else(|| "The export failed.".into()),
        },
        // leia ended the session for another index, or none.
        _ => Phase::Ended {
            ok: false,
            line: "The index was closed, which ended the export.".into(),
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
fn primary_label(tr: &crate::i18n::Tr, view: &ExportView, line: &str) -> &'static str {
    if line_error(tr, view, line).is_some_and(|(_, question)| question) {
        "Overwrite"
    } else {
        "Export"
    }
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
        ExportKind::Terms => format!(
            "Exporting the terms of {}",
            view.field.as_deref().unwrap_or("?")
        ),
        ExportKind::Document => format!(
            "Exporting document {}",
            view.doc_id
                .map_or_else(|| "?".to_owned(), |d| d.to_string())
        ),
    };
    let (detail, failed, done) = match phase(tr, view, closed) {
        Phase::Ended { ok, line } => (line, !ok, ok),
        _ => (
            words::opt(tr, &view.progress_text).unwrap_or_else(|| "Starting…".into()),
            false,
            false,
        ),
    };
    Job {
        label,
        fraction: fraction(view),
        detail,
        place: None,
        link: Some("Show the export".into()),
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

fn terms_options(ui: &mut Ui, view: &ExportView, asks: &mut Vec<Ask>) {
    let delimiter = view.delimiter.unwrap_or(TermDelimiter::Tab);
    let format = view.format.unwrap_or(TermExportFormat::Luke);
    let starting = view.state == ExportWindowState::Starting;
    ui.add_enabled_ui(!starting, |ui| {
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 8.0;
            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 10.0;
                theme::label(ui, "Delimiter", 13.0, c().muted_fg, false);
                let names: Vec<&str> = DELIMITERS.iter().map(|(_, n)| *n).collect();
                let current = DELIMITERS
                    .iter()
                    .find(|(d, _)| *d == delimiter)
                    .map_or("Tab", |(_, n)| n);
                if let Some(i) = select(ui, "export-delimiter", 120.0, current, &names) {
                    asks.push(terms_ask(DELIMITERS[i].0, format));
                }
                ui.add_space(14.0);
                theme::label(ui, "Format", 13.0, c().muted_fg, false);
                let names: Vec<&str> = FORMATS.iter().map(|(_, n)| *n).collect();
                let current = FORMATS
                    .iter()
                    .find(|(f, _)| *f == format)
                    .map_or("Luke", |(_, n)| n);
                if let Some(i) = select(ui, "export-format", 120.0, current, &names) {
                    asks.push(terms_ask(delimiter, FORMATS[i].0));
                }
            });
            theme::paragraph(
                ui,
                "Luke: the term and its document frequency. Full: the total term frequency too, and \
                 whether the term is text or hex.",
                12.0,
                c().muted_fg,
            );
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

fn document_options(ui: &mut Ui, view: &ExportView, asks: &mut Vec<Ask>) {
    let starting = view.state == ExportWindowState::Starting;
    let why = if view.rebuilds {
        "Rebuilt from the postings and the points, which takes longer on a large index."
    } else {
        "The runtime of this index can't rebuild them."
    };
    ui.add_enabled_ui(view.rebuilds && !starting, |ui| {
        ui.horizontal_top(|ui| {
            ui.spacing_mut().item_spacing.x = 12.0;
            let switch = theme::switch(ui, view.indexed_terms && view.rebuilds);
            let text = ui
                .vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 2.0;
                    theme::label(ui, "Indexed terms and points", 13.0, c().fg, false);
                    theme::paragraph(ui, why, 12.0, c().muted_fg);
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
