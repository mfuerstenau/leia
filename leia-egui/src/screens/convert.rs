//! The convert window (feature XC-4 of leia's `docs/ui/features.md`): a copy of the open index,
//! written by a newer runtime into a new, empty folder, with its plan first. A dialog over the
//! overview; all of it is the convert window's `ConvertView` (leia's ADR 0147, ADR 0134); this side
//! keeps only the folder's line.
//!
//! The session starts with the dialog and ends with it: closing it stops a running copy, and the
//! copy's job removes what it wrote. Done, Open the copy opens it in place of the index.

use egui::{Key, Modifiers, Ui};

use crate::widgets::picker::Pick;
use crate::{
    icons, keys,
    methods::{
        BackConvertWindow, ChooseConvertTarget, SetConvertOptions, StartConvertWindow,
        StopConvertCopy, WriteConvertCopy,
    },
    protocol::{
        ConvertNorms, ConvertOptionsParams, ConvertSegments, ConvertTarget, ConvertTargetParams,
        ConvertView, ConvertWindowState, ConvertWriteParams, GetConvertResult, SessionChanged,
        SessionParams, StartConvertWindowParams,
    },
    rpc::Call,
    screens::export::footer,
    session::Session,
    theme::{self, Variant, c},
    widgets::{
        alert::{Kind, alert, field_error},
        dialog,
        field::select,
        jobs::{Job, job_row},
        path::{PathField, PathLook},
    },
};

/// The dialog's width, as the frames have it.
const WIDTH: f32 = 720.0;

const SEGMENTS: [(ConvertSegments, &str); 2] = [
    (ConvertSegments::Keep, "One for each, in order"),
    (ConvertSegments::One, "Merged into one"),
];

const NORMS: [(ConvertNorms, &str); 2] = [
    (ConvertNorms::Copy, "Copied"),
    (ConvertNorms::Recompute, "Computed anew"),
];

/// What the dialog asks of the others.
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum Out {
    /// Open the copy written there.
    OpenCopy(String),
    /// The runtimes, to install one that writes.
    Runtimes,
}

/// What the dialog asks of the session in a frame.
#[derive(Clone, Debug, PartialEq, Eq)]
enum Ask {
    /// The target runtime, with the folder's line.
    Choose(String),
    /// The segments and the norms, both absolute.
    Options(ConvertSegments, ConvertNorms),
    Write,
    Stop,
    Back,
    Close,
}

pub struct ConvertWindow {
    session: Session<ConvertView>,
    folder: PathField,
    /// The session whose proposed folder the line took: later views leave the line as typed.
    folder_of: Option<i64>,
    open: bool,
    /// The view whose refused folder gave the line the focus back, once.
    refused: Option<(i64, i64)>,
}

impl Default for ConvertWindow {
    fn default() -> Self {
        Self {
            session: Session::default(),
            folder: PathField::new("convert-folder"),
            folder_of: None,
            open: false,
            refused: None,
        }
    }
}

impl ConvertWindow {
    /// Opens the dialog with a session of its own.
    pub fn start(&mut self, client: &impl Call) {
        self.session.start(
            client,
            client.call::<StartConvertWindow>(StartConvertWindowParams {}),
        );
        self.folder_of = None;
        self.folder.set("");
        self.open = true;
    }

    /// Whether the dialog waits for leia, for the screenshots.
    pub fn busy(&self) -> bool {
        self.open
            && (self.session.busy()
                || self.session.view().is_some_and(|v| {
                    v.busy
                        || matches!(
                            v.state,
                            ConvertWindowState::Starting | ConvertWindowState::Running
                        )
                }))
    }

    /// Takes the answers and notifications.
    pub fn poll(&mut self, client: &impl Call, changes: &[SessionChanged]) {
        self.session.update(client, changes);
        self.folder.poll();
        if let Some(view) = self.session.view()
            && self.folder_of != Some(view.session)
            && !view.folder.is_empty()
        {
            self.folder_of = Some(view.session);
            self.folder.set(view.folder.clone());
            self.folder.focus();
        }
        if let Some(view) = self.session.view()
            && view.start_error.is_some()
            && self.refused != Some((view.session, view.version))
        {
            self.refused = Some((view.session, view.version));
            self.folder.focus();
        }
    }

    fn act(&mut self, client: &impl Call, ask: &Ask) {
        if *ask == Ask::Close {
            self.open = false;
            self.session.close(client);
            self.folder_of = None;
            return;
        }
        let Some(session) = (!self.session.closed())
            .then(|| self.session.view().map(|v| v.session))
            .flatten()
        else {
            return;
        };
        let folder = self.folder.text.trim().to_owned();
        let call = match ask {
            Ask::Choose(runtime) => client.call::<ChooseConvertTarget>(ConvertTargetParams {
                session,
                runtime: runtime.clone(),
                folder,
            }),
            Ask::Options(segments, norms) => {
                let choosable = self.session.view().is_some_and(|v| v.norms_choosable);
                client.call::<SetConvertOptions>(ConvertOptionsParams {
                    session,
                    segments: *segments,
                    norms: choosable.then_some(*norms),
                })
            }
            Ask::Write => {
                self.folder.set(folder.clone());
                client.call::<WriteConvertCopy>(ConvertWriteParams { session, folder })
            }
            Ask::Stop => client.call::<StopConvertCopy>(SessionParams { session }),
            Ask::Back => client.call::<BackConvertWindow>(SessionParams { session }),
            Ask::Close => unreachable!("closed above"),
        };
        self.session.push(call);
    }

    /// Draws the dialog while it is open; answers what it asks of the others.
    pub fn ui(&mut self, ctx: &egui::Context, client: &impl Call) -> Option<Out> {
        if !self.open {
            return None;
        }
        let view = self.session.view().cloned();
        let closed = self.session.closed();
        let error = self.session.error.as_ref().map(ToString::to_string);
        let index = view
            .as_ref()
            .map_or("the index", |v| crate::shell::file_name(&v.index));
        let body = format!(
            "A copy of {index} into a new, empty folder, written by the runtime chosen. The index \
             itself is only read."
        );
        let mut asks = Vec::new();
        let mut out = None;
        let x = dialog::window(
            ctx,
            "convert",
            WIDTH,
            "Write a copy in a newer Lucene",
            &body,
            |ui| match &view {
                None => {
                    if let Some(error) = &error {
                        alert(ui, Kind::Error, "The window didn't start", error, &[]);
                    } else {
                        loading(ui);
                    }
                    if footer(ui, &[("Cancel", Variant::Ghost)]).is_some() {
                        asks.push(Ask::Close);
                    }
                }
                Some(view) => {
                    out = self.body(ui, client, view, closed, error.as_deref(), &mut asks);
                }
            },
        );
        if x {
            asks.push(Ask::Close);
        }
        if ctx.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Escape)) {
            asks.push(escape(view.as_ref(), closed));
        }
        for ask in asks {
            self.act(client, &ask);
        }
        if let Some(Out::OpenCopy(_)) = &out {
            self.act(client, &Ask::Close);
        }
        out
    }

    fn body(
        &mut self,
        ui: &mut Ui,
        client: &impl Call,
        view: &ConvertView,
        closed: bool,
        error: Option<&str>,
        asks: &mut Vec<Ask>,
    ) -> Option<Out> {
        if closed && !matches!(view.state, ConvertWindowState::Done) {
            outcome(
                ui,
                icons::INFO,
                c().muted_fg,
                "The index was closed, which ended this window.",
            );
            if footer(ui, &[("Close", Variant::Primary)]).is_some() {
                asks.push(Ask::Close);
            }
            return None;
        }
        match view.state {
            ConvertWindowState::Loading => {
                loading(ui);
                if footer(ui, &[("Cancel", Variant::Ghost)]).is_some() {
                    asks.push(Ask::Close);
                }
            }
            ConvertWindowState::Form if view.targets.is_empty() => {
                let message = view
                    .error
                    .clone()
                    .unwrap_or_else(|| "No runtime can write a copy of this index".into());
                let clicked = alert(
                    ui,
                    Kind::Error,
                    "No runtime can write a copy",
                    &format!(
                        "{message}. Install the runtimes you need, then open this window again."
                    ),
                    &[("Runtimes", Variant::Outline)],
                );
                if footer(ui, &[("Close", Variant::Primary)]).is_some() {
                    asks.push(Ask::Close);
                }
                if clicked.is_some() {
                    asks.push(Ask::Close);
                    return Some(Out::Runtimes);
                }
            }
            ConvertWindowState::Form => self.form(ui, client, view, error, asks),
            ConvertWindowState::Starting | ConvertWindowState::Running => {
                summary(ui, view);
                job_row(ui, &job(view), &[]);
                theme::paragraph(
                    ui,
                    "Stop (Esc) or closing this stops the copy, and nothing of it is left.",
                    12.0,
                    c().muted_fg,
                );
                if footer(ui, &[("Stop", Variant::Outline)]).is_some() {
                    asks.push(Ask::Stop);
                }
            }
            ConvertWindowState::Done => {
                let line = view
                    .written_text
                    .as_deref()
                    .unwrap_or("The copy is written.");
                outcome(ui, icons::CHECK, c().green, line);
                if let Some(result) = &view.result {
                    for warning in &result.warnings {
                        note(ui, icons::INFO, c().muted_fg, warning);
                    }
                }
                let path = view.result.as_ref().map(|r| r.path.clone());
                let actions: &[(&str, Variant)] = if path.is_some() {
                    &[
                        ("Close", Variant::Ghost),
                        ("Open the copy", Variant::Primary),
                    ]
                } else {
                    &[("Close", Variant::Primary)]
                };
                match footer(ui, actions) {
                    Some(1) => return path.map(Out::OpenCopy),
                    Some(_) => asks.push(Ask::Close),
                    None => {}
                }
            }
            ConvertWindowState::Stopped => {
                let line = view
                    .stopped_text
                    .as_deref()
                    .unwrap_or("Stopped: nothing of the copy is left.");
                outcome(ui, icons::INFO, c().muted_fg, line);
                if footer(ui, &[("Close", Variant::Primary)]).is_some() {
                    asks.push(Ask::Close);
                }
            }
            ConvertWindowState::Failed => {
                let line = view.error.as_deref().unwrap_or("The copy failed.");
                outcome(ui, icons::CIRCLE_X, c().red, line);
                match footer(ui, &[("Close", Variant::Ghost), ("Back", Variant::Outline)]) {
                    Some(0) => asks.push(Ask::Close),
                    Some(_) => asks.push(Ask::Back),
                    None => {}
                }
            }
        }
        None
    }

    fn form(
        &mut self,
        ui: &mut Ui,
        client: &impl Call,
        view: &ConvertView,
        error: Option<&str>,
        asks: &mut Vec<Ask>,
    ) {
        options(ui, view, asks);
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 6.0;
            theme::label(ui, "Into", 12.0, c().muted_fg, false);
            let refused = start_error(view, &self.folder.text);
            let look = PathLook {
                hint: "A new or empty folder",
                lead: Some(icons::FOLDER_OPEN),
                error: refused.is_some(),
                arrows: false,
                pick: Some((Pick::Folder, "The copy's folder")),
            };
            let asked = self.folder.show(ui, client, look);
            if asked.submitted && can_write(view, &self.folder.text) {
                asks.push(Ask::Write);
            }
            self.folder.candidate_list(ui);
            if let Some(refused) = refused {
                field_error(ui, refused);
            } else if self.folder.candidates().is_empty() {
                theme::label(
                    ui,
                    "A new or empty folder, outside every index folder; Tab completes it.",
                    12.0,
                    c().muted_fg,
                    false,
                );
            }
        });
        plan(ui, view);
        if let Some(error) = error {
            field_error(ui, error);
        }
        let writes = can_write(view, &self.folder.text);
        theme::row(ui, 36.0, |ui| {
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                let go = ui
                    .add_enabled_ui(writes, |ui| {
                        theme::small_button(ui, "Write copy", Variant::Primary)
                    })
                    .inner;
                keys::cap(&go, "⏎");
                if go.clicked() {
                    asks.push(Ask::Write);
                }
                if theme::small_button(ui, "Cancel", Variant::Ghost).clicked() {
                    asks.push(Ask::Close);
                }
                if view.busy {
                    theme::spinner(ui, 14.0);
                }
            });
        });
    }
}

/// "Lucene 10.6.0 (lucene10)".
fn target_label(target: &ConvertTarget) -> String {
    format!("Lucene {} ({})", target.lucene_version, target.runtime)
}

/// Write copy: in the form, startable, with a folder typed.
fn can_write(view: &ConvertView, line: &str) -> bool {
    view.state == ConvertWindowState::Form
        && view.startable
        && !view.busy
        && !line.trim().is_empty()
}

/// The start's error about the folder, while the line is the folder it was about (ADR 0147 §4).
fn start_error<'a>(view: &'a ConvertView, line: &str) -> Option<&'a str> {
    view.start_error
        .as_deref()
        .filter(|_| line.trim() == view.folder)
}

/// Esc: a copy running or starting stops; anything else closes.
fn escape(view: Option<&ConvertView>, closed: bool) -> Ask {
    match view.map(|v| v.state) {
        Some(ConvertWindowState::Starting | ConvertWindowState::Running) if !closed => Ask::Stop,
        _ => Ask::Close,
    }
}

/// How far the copy is: by segment, once it is past its start.
fn fraction(progress: &GetConvertResult) -> Option<f32> {
    (progress.segments > 0 && progress.phase.is_some())
        .then(|| (progress.segment as f32 / progress.segments as f32).clamp(0.0, 1.0))
}

fn job(view: &ConvertView) -> Job {
    let target = view.target.as_ref().map_or_else(String::new, |t| {
        format!(" with Lucene {}", t.lucene_version)
    });
    Job {
        label: format!("Writing the copy{target}"),
        fraction: view.progress.as_ref().and_then(fraction),
        detail: view
            .progress_text
            .clone()
            .unwrap_or_else(|| "Starting the copy…".into()),
        place: None,
        link: None,
        failed: false,
        done: false,
    }
}

fn loading(ui: &mut Ui) {
    ui.horizontal(|ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        theme::spinner(ui, 14.0);
        theme::label(
            ui,
            "Looking for the runtimes that can write a copy…",
            13.0,
            c().muted_fg,
            false,
        );
    });
}

/// The target, the segments and the norms, each a choice of the view's.
fn options(ui: &mut Ui, view: &ConvertView, asks: &mut Vec<Ask>) {
    let compact = theme::compact(ui);
    let target = view
        .target
        .as_ref()
        .map_or_else(|| "–".into(), target_label);
    let labels: Vec<String> = view.targets.iter().map(target_label).collect();
    let labels: Vec<&str> = labels.iter().map(String::as_str).collect();
    let segments = SEGMENTS
        .iter()
        .find(|(s, _)| *s == view.segments)
        .map_or("", |(_, n)| n);
    let norms = NORMS
        .iter()
        .find(|(n, _)| *n == view.norms)
        .map_or("", |(_, n)| n);
    let mut choose = |ui: &mut Ui, which: usize| {
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 6.0;
            match which {
                0 => {
                    theme::label(ui, "Lucene", 12.0, c().muted_fg, false);
                    if let Some(i) = select(ui, "convert-target", 250.0, &target, &labels) {
                        asks.push(Ask::Choose(view.targets[i].runtime.clone()));
                    }
                }
                1 => {
                    theme::label(ui, "Segments", 12.0, c().muted_fg, false);
                    let names = SEGMENTS.map(|(_, n)| n);
                    if let Some(i) = select(ui, "convert-segments", 200.0, segments, &names) {
                        asks.push(Ask::Options(SEGMENTS[i].0, view.norms));
                    }
                }
                _ => {
                    theme::label(ui, "Norms", 12.0, c().muted_fg, false);
                    ui.add_enabled_ui(view.norms_choosable, |ui| {
                        let names = NORMS.map(|(_, n)| n);
                        let chosen = select(ui, "convert-norms", 160.0, norms, &names);
                        if let Some(i) = chosen {
                            asks.push(Ask::Options(view.segments, NORMS[i].0));
                        }
                    })
                    .response
                    .on_disabled_hover_text("The target leaves no choice: they are copied.");
                }
            }
        });
    };
    let busy = view.busy;
    ui.add_enabled_ui(!busy, |ui| {
        if compact {
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 12.0;
                choose(ui, 0);
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 12.0;
                    choose(ui, 1);
                    choose(ui, 2);
                });
            });
        } else {
            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 12.0;
                choose(ui, 0);
                choose(ui, 1);
                choose(ui, 2);
            });
        }
    });
}

/// The plan: what is written, the schema's changes, what isn't carried over, and what stops it.
fn plan(ui: &mut Ui, view: &ConvertView) {
    egui::Frame::new()
        .fill(c().bg)
        .stroke(egui::Stroke::new(1.0, c().border))
        .corner_radius(8)
        .inner_margin(egui::Margin::symmetric(16, 14))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            ui.spacing_mut().item_spacing.y = 8.0;
            theme::label(ui, "Plan", 13.0, c().fg, true);
            let Some(plan) = &view.plan else {
                if let Some(error) = &view.error {
                    alert(ui, Kind::Error, "The plan failed", error, &[]);
                } else {
                    ui.horizontal(|ui| {
                        ui.spacing_mut().item_spacing.x = 8.0;
                        theme::spinner(ui, 14.0);
                        theme::label(ui, "Planning the copy…", 13.0, c().muted_fg, false);
                    });
                }
                return;
            };
            if let Some(summary) = &view.plan_summary {
                note(ui, icons::FILE_TEXT, c().muted_fg, summary);
            }
            for change in &view.changes {
                note(ui, icons::ALERT_TRIANGLE, c().amber, change);
            }
            for warning in &plan.warnings {
                note(ui, icons::INFO, c().muted_fg, warning);
            }
            if !plan.errors.is_empty() {
                alert(
                    ui,
                    Kind::Error,
                    "The copy can't be written",
                    &plan.errors.join("; "),
                    &[],
                );
            }
            if let Some(error) = &view.error {
                alert(ui, Kind::Error, "That didn't work", error, &[]);
            }
        });
}

/// A line of the plan or the outcome: its icon and its words.
fn note(ui: &mut Ui, glyph: &str, color: egui::Color32, line: &str) {
    ui.horizontal_top(|ui| {
        ui.spacing_mut().item_spacing.x = 10.0;
        theme::icon(ui, glyph, 14.0, color);
        theme::paragraph(ui, line, 13.0, c().fg);
    });
}

fn outcome(ui: &mut Ui, glyph: &str, color: egui::Color32, line: &str) {
    ui.horizontal_top(|ui| {
        ui.spacing_mut().item_spacing.x = 10.0;
        theme::icon(ui, glyph, 16.0, color);
        let text = if color == c().red { c().red } else { c().fg };
        theme::paragraph(ui, line, 13.0, text);
    });
}

/// Where the copy goes, and with what, while it is written.
fn summary(ui: &mut Ui, view: &ConvertView) {
    let options = format!(
        "{} · norms {}",
        match view.segments {
            ConvertSegments::Keep => "segments kept",
            ConvertSegments::One => "one segment",
        },
        view.norms_text
    );
    theme::row(ui, 20.0, |ui| {
        ui.spacing_mut().item_spacing.x = 10.0;
        theme::label(ui, "Into", 12.0, c().muted_fg, false);
        theme::truncated(ui, &view.folder, 13.0, c().fg, false);
        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
            theme::label(ui, options, 12.0, c().muted_fg, false);
        });
    });
}

#[cfg(test)]
mod tests;
