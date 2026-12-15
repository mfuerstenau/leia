//! The Converter (feature XC-4 of leia's `docs/ui/features.md`), a place under Tools: a copy of
//! the open index, written by a newer runtime into a new, empty folder, with its plan first. All of
//! it is the convert window's `ConvertView` (leia's ADR 0147, ADR 0134); this side keeps only the
//! folder's line.
//!
//! The session starts as the place is first shown and outlives a visit, so that a copy goes on while
//! other places are shown, the title bar's jobs leading back here; it ends with the index, which
//! stops a running copy, and the copy's job removes what it wrote. Done, Open the copy opens it in
//! place of the index; Write another starts a session anew.

use std::collections::HashMap;

use egui::{Key, Modifiers, Ui};

use crate::widgets::browser::Browse;
use crate::{
    i18n::{Arg, Tr},
    methods::{
        BackConvertWindow, ChooseConvertTarget, SetConvertDocValues, SetConvertOptions,
        StartConvertWindow, StopConvertCopy, WriteConvertCopy,
    },
    protocol::{
        ConvertDerivable, ConvertDocValues, ConvertDocValuesKind, ConvertDocValuesParams,
        ConvertNorms, ConvertOptionsParams, ConvertSegments, ConvertTarget, ConvertTargetParams,
        ConvertTermEncoding, ConvertTermValues, ConvertView, ConvertWindowState,
        ConvertWriteParams, GetConvertResult, SessionChanged, SessionParams,
        StartConvertWindowParams,
    },
    rpc::Call,
    screens::{Nav, export::footer},
    session::Session,
    widgets::{
        jobs::{Job, job_row},
        path::{PathField, PathLook},
    },
    words,
};
use leia_widgets::{
    alert::{Kind, alert, field_error},
    button::Size,
    field::{Select, TextField, select},
    icons, keys,
    theme::{self, Variant, c},
};

/// The choices of the segments, each with the key of its words.
const SEGMENTS: [(ConvertSegments, &str); 2] = [
    (ConvertSegments::Keep, "gui-convert-segments-keep"),
    (ConvertSegments::One, "gui-convert-segments-one"),
];

/// The choices of the norms, each with the key of its words.
const NORMS: [(ConvertNorms, &str); 2] = [
    (ConvertNorms::Copy, "gui-convert-norms-copy"),
    (ConvertNorms::Recompute, "gui-convert-norms-recompute"),
];

/// What the page asks of the others.
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum Out {
    /// Open the copy written there.
    OpenCopy(String),
    /// The runtimes, to install one that writes.
    Runtimes,
}

/// A field's doc values to derive: its kind, and the name to write them under, none for its own.
type Derive = (String, ConvertDocValuesKind, Option<String>);

/// What the page asks of the session in a frame.
#[derive(Clone, Debug, PartialEq, Eq)]
enum Ask {
    /// The target runtime, with the folder's line.
    Choose(String),
    /// The segments and the norms, both absolute.
    Options(ConvertSegments, ConvertNorms),
    /// The doc values to derive from terms, all of them (leia's ADR 0166).
    DocValues(Vec<Derive>),
    Write,
    Stop,
    Back,
    /// A session anew, for another copy, after one ended.
    Again,
}

pub struct Converter {
    session: Session<ConvertView>,
    folder: PathField,
    /// The session whose proposed folder the line took: later views leave the line as typed.
    folder_of: Option<i64>,
    /// The view whose refused folder gave the line the focus back, once.
    refused: Option<(i64, i64)>,
    /// The Write as lines of the doc values to derive, by field, as typed; the session's.
    names: HashMap<String, String>,
    names_of: Option<i64>,
}

impl Default for Converter {
    fn default() -> Self {
        Self {
            session: Session::default(),
            folder: PathField::new("convert-folder"),
            folder_of: None,
            refused: None,
            names: HashMap::new(),
            names_of: None,
        }
    }
}

impl Converter {
    /// Starts the session as the place is shown, unless one lives: again once leia ended it with
    /// its index.
    pub fn ensure_started(&mut self, client: &impl Call) {
        if self.session.needs_start() {
            self.restart(client);
        }
    }

    /// A session anew, closing the one it had, with the folder's line empty until leia proposes one.
    fn restart(&mut self, client: &impl Call) {
        // The old one first, so that its copy ends before the next is planned.
        self.session.close(client);
        self.session.start(
            client,
            client.call::<StartConvertWindow>(StartConvertWindowParams {}),
        );
        self.folder_of = None;
        self.folder.set("");
    }

    /// Another index opened: a start that failed is tried again for it.
    pub fn index_changed(&mut self) {
        if self.session.view().is_none() && self.session.error.is_some() && !self.session.busy() {
            self.session.forget();
        }
    }

    /// Whether the first view is still to come.
    pub fn waiting(&self) -> bool {
        self.session.view().is_none() && self.session.error.is_none()
    }

    /// Whether the page waits for leia, for the screenshots.
    pub fn busy(&self) -> bool {
        self.session.busy() || self.running() || self.session.view().is_some_and(|v| v.busy)
    }

    /// Whether a copy is being written.
    fn running(&self) -> bool {
        !self.session.closed()
            && self.session.view().is_some_and(|v| {
                matches!(
                    v.state,
                    ConvertWindowState::Starting | ConvertWindowState::Running
                )
            })
    }

    /// The copy being written, for the title bar's jobs, whose link leads here.
    pub fn job(&self, tr: &crate::i18n::Tr) -> Option<Job> {
        self.running()
            .then(|| self.session.view().map(|v| job(tr, v)))
            .flatten()
    }

    /// Stops the copy, from the title bar's jobs.
    pub fn stop(&mut self, client: &impl Call) {
        if self.running() {
            self.act(client, &Ask::Stop);
        }
    }

    /// Takes the answers and notifications.
    pub fn poll(&mut self, client: &impl Call, changes: &[SessionChanged]) {
        self.session.update(client, changes);
        if let Some(view) = self.session.view()
            && self.names_of != Some(view.session)
        {
            self.names_of = Some(view.session);
            self.names.clear();
        }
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
        if *ask == Ask::Again {
            self.restart(client);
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
            Ask::DocValues(doc_values) => {
                client.call::<SetConvertDocValues>(ConvertDocValuesParams {
                    session,
                    doc_values: doc_values
                        .iter()
                        .map(|(field, kind, into)| ConvertDocValues {
                            field: field.clone(),
                            kind: *kind,
                            into: into.clone(),
                        })
                        .collect(),
                })
            }
            Ask::Write => {
                self.folder.set(folder.clone());
                client.call::<WriteConvertCopy>(ConvertWriteParams { session, folder })
            }
            Ask::Stop => client.call::<StopConvertCopy>(SessionParams { session }),
            Ask::Back => client.call::<BackConvertWindow>(SessionParams { session }),
            Ask::Again => unreachable!("restarted above"),
        };
        self.session.push(call);
    }

    /// Draws the page; answers what it asks of the others.
    pub fn ui(&mut self, ui: &mut Ui, client: &impl Call) -> Option<Out> {
        let tr = &crate::words::tr(ui.ctx());
        let view = self.session.view().cloned();
        let closed = self.session.closed();
        let error = self.session.error.as_ref().map(|e| e.text(tr));
        let index = view.as_ref().map_or_else(
            || tr.t("gui-convert-index-fallback"),
            |v| crate::shell::file_name(&v.index).to_owned(),
        );
        theme::page_header(
            ui,
            &Nav::Convert.title(tr),
            &tr.t_args("gui-convert-intro", &[Arg::text("index", index)]),
        );
        let mut asks = Vec::new();
        let mut out = None;
        theme::card(ui, |ui| {
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 16.0;
                match &view {
                    None => {
                        if let Some(error) = &error {
                            alert(
                                ui,
                                Kind::Error,
                                &tr.t("gui-convert-not-started"),
                                error,
                                &[],
                            );
                            let again = tr.t("gui-action-try-again");
                            if footer(ui, &[(&again, Variant::Outline)]).is_some() {
                                asks.push(Ask::Again);
                            }
                        } else {
                            loading(ui, tr);
                        }
                    }
                    Some(view) => {
                        out = self.body(ui, client, view, closed, error.as_deref(), &mut asks);
                    }
                }
            });
        });
        if let Some(ask) = escape(view.as_ref(), closed)
            && ui.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Escape))
        {
            asks.push(ask);
        }
        for ask in asks {
            self.act(client, &ask);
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
        let tr = &crate::words::tr(ui.ctx());
        if closed && !matches!(view.state, ConvertWindowState::Done) {
            outcome(ui, icons::INFO, c().muted_fg, &tr.t("gui-convert-closed"));
            if footer(ui, &[(&tr.t("gui-action-start-again"), Variant::Primary)]).is_some() {
                asks.push(Ask::Again);
            }
            return None;
        }
        match view.state {
            ConvertWindowState::Loading => loading(ui, tr),
            ConvertWindowState::Form if view.targets.is_empty() => {
                let message = words::opt(tr, &view.error)
                    .unwrap_or_else(|| tr.t("gui-convert-no-writer-message"));
                let runtimes = Nav::Runtimes.title(tr);
                let clicked = alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-convert-no-writer-title"),
                    &tr.t_args(
                        "gui-convert-no-writer-help",
                        &[Arg::text("message", message)],
                    ),
                    &[(&runtimes, Variant::Outline)],
                );
                if footer(ui, &[(&tr.t("gui-action-start-again"), Variant::Outline)]).is_some() {
                    asks.push(Ask::Again);
                }
                if clicked.is_some() {
                    return Some(Out::Runtimes);
                }
            }
            ConvertWindowState::Form => self.form(ui, client, view, error, asks),
            ConvertWindowState::Starting | ConvertWindowState::Running => {
                summary(ui, view);
                job_row(ui, &job(tr, view), &[]);
                theme::paragraph(
                    ui,
                    tr.t_args("gui-convert-running-hint", &[Arg::key("key", "Esc")]),
                    12.0,
                    c().muted_fg,
                );
                if footer(ui, &[(&tr.t("gui-action-stop"), Variant::Outline)]).is_some() {
                    asks.push(Ask::Stop);
                }
            }
            ConvertWindowState::Done => {
                let line = words::opt(tr, &view.written_text)
                    .unwrap_or_else(|| tr.t("gui-convert-written"));
                outcome(ui, icons::CHECK, c().green, &line);
                for warning in &view.warnings {
                    note(ui, icons::INFO, c().muted_fg, &words::text(tr, warning));
                }
                let path = view.result.as_ref().map(|r| r.path.clone());
                let (another, open) = (
                    tr.t("gui-convert-write-another"),
                    tr.t("gui-convert-open-copy"),
                );
                let actions: &[(&str, Variant)] = if path.is_some() {
                    &[(&another, Variant::Ghost), (&open, Variant::Primary)]
                } else {
                    &[(&another, Variant::Primary)]
                };
                match footer(ui, actions) {
                    Some(1) => return path.map(Out::OpenCopy),
                    Some(_) => asks.push(Ask::Again),
                    None => {}
                }
            }
            ConvertWindowState::Stopped => {
                let line = words::opt(tr, &view.stopped_text)
                    .unwrap_or_else(|| tr.t("gui-convert-stopped"));
                outcome(ui, icons::INFO, c().muted_fg, &line);
                if footer(ui, &[(&tr.t("gui-action-start-again"), Variant::Primary)]).is_some() {
                    asks.push(Ask::Again);
                }
            }
            ConvertWindowState::Failed => {
                let line =
                    words::opt(tr, &view.error).unwrap_or_else(|| tr.t("common-convert-failed"));
                outcome(ui, icons::CIRCLE_X, c().red, &line);
                if footer(ui, &[(&tr.t("gui-action-back"), Variant::Outline)]).is_some() {
                    asks.push(Ask::Back);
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
        let tr = &crate::words::tr(ui.ctx());
        options(ui, tr, view, asks);
        self.doc_values(ui, tr, view, asks);
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 6.0;
            theme::label(ui, tr.t("common-convert-into"), 12.0, c().muted_fg, false);
            let refused = start_error(tr, view, &self.folder.text);
            let (example, pick_title) =
                (tr.t("gui-convert-folder-example"), tr.t("gui-convert-pick"));
            let look = PathLook {
                hint: &example,
                lead: Some(icons::FOLDER_OPEN),
                error: refused.is_some(),
                arrows: false,
                pick: Some((Browse::Folder { create: true }, &pick_title)),
                empty_from: None,
                // Only a local leia converts (leia's ADR 0158).
                machine: None,
                // The converter is blocked in remote mode (leia's ADR 0158): leia is local.
                here: true,
            };
            let asked = self.folder.show(ui, client, look);
            if asked.submitted && can_write(view, &self.folder.text) {
                asks.push(Ask::Write);
            }
            if let Some(refused) = refused {
                field_error(ui, &refused);
            } else {
                theme::label(
                    ui,
                    tr.t("gui-convert-folder-hint"),
                    12.0,
                    c().muted_fg,
                    false,
                );
            }
        });
        plan(ui, tr, view);
        if let Some(error) = error {
            field_error(ui, error);
        }
        let writes = can_write(view, &self.folder.text);
        theme::row(ui, 36.0, |ui| {
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                let go = ui
                    .add_enabled_ui(writes, |ui| {
                        theme::small_button(ui, &tr.t("gui-convert-write"), Variant::Primary)
                    })
                    .inner;
                keys::cap(&go, "⏎");
                if go.clicked() {
                    asks.push(Ask::Write);
                }
                if view.busy {
                    theme::spinner(ui, 14.0);
                }
            });
        });
    }
}

impl Converter {
    /// The fields whose terms doc values can be derived from, each with the kind chosen and the
    /// name to write them under (leia's ADR 0166); nothing before the first plan.
    fn doc_values(&mut self, ui: &mut Ui, tr: &Tr, view: &ConvertView, asks: &mut Vec<Ask>) {
        if view.derivable.is_empty() {
            if view.plan.is_some() {
                theme::label(
                    ui,
                    tr.t("gui-convert-dv-nothing"),
                    12.0,
                    c().muted_fg,
                    false,
                );
            }
            return;
        }
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 6.0;
            theme::label(ui, tr.t("gui-convert-dv"), 12.0, c().muted_fg, false);
            theme::paragraph(ui, tr.t("gui-convert-dv-hint"), 12.0, c().muted_fg);
            let none = tr.t("gui-convert-dv-none");
            ui.add_enabled_ui(!view.busy, |ui| {
                egui::ScrollArea::vertical()
                    .id_salt("convert-dv")
                    .max_height(240.0)
                    .show(ui, |ui| {
                        egui::Grid::new("convert-dv-grid")
                            .num_columns(4)
                            .spacing([16.0, 6.0])
                            .show(ui, |ui| {
                                for key in [
                                    "common-column-field",
                                    "common-column-terms",
                                    "common-column-doc-values",
                                    "gui-convert-dv-write-as",
                                ] {
                                    theme::label(ui, tr.t(key), 12.0, c().muted_fg, false);
                                }
                                ui.end_row();
                                for row in &view.derivable {
                                    self.doc_values_row(ui, tr, view, row, &none, asks);
                                    ui.end_row();
                                }
                            });
                    });
            });
        });
    }

    fn doc_values_row(
        &mut self,
        ui: &mut Ui,
        tr: &Tr,
        view: &ConvertView,
        row: &ConvertDerivable,
        none: &str,
        asks: &mut Vec<Ask>,
    ) {
        let asked = view.doc_values.iter().find(|d| d.field == row.field);
        theme::truncated(ui, &row.field, 13.0, c().fg, false);
        theme::label(ui, terms_text(tr, row), 12.0, c().muted_fg, false);
        let allowed = kinds(row.encoding);
        let names: Vec<String> = std::iter::once(none.to_owned())
            .chain(allowed.iter().map(|k| kind_text(tr, *k)))
            .collect();
        let options: Vec<&str> = names.iter().map(String::as_str).collect();
        let shown = asked.map_or_else(|| none.to_owned(), |d| kind_text(tr, d.kind));
        let into = asked.and_then(|d| d.into.clone());
        if let Some(i) = Select::new(("convert-dv-kind", &row.field), &shown, &options)
            .width(170.0)
            .size(Size::Small)
            .show(ui)
        {
            let kind = i.checked_sub(1).map(|k| allowed[k]);
            if kind != asked.map(|d| d.kind) {
                asks.push(Ask::DocValues(with_choice(
                    &view.doc_values,
                    &row.field,
                    kind,
                    into.clone(),
                )));
            }
        }
        let line = self
            .names
            .entry(row.field.clone())
            .or_insert_with(|| into.clone().unwrap_or_default());
        let typed = ui
            .add_enabled_ui(asked.is_some(), |ui| {
                TextField::new(("convert-dv-into", &row.field), line)
                    .hint(&row.field)
                    .size(Size::Small)
                    .width(200.0)
                    .show(ui)
            })
            .inner;
        if typed.lost_focus()
            && let Some(asked) = asked
        {
            let name = written_as(&row.field, line);
            if name != asked.into {
                asks.push(Ask::DocValues(with_choice(
                    &view.doc_values,
                    &row.field,
                    Some(asked.kind),
                    name,
                )));
            }
        }
    }
}

/// The kinds of doc values that terms of `encoding` can become, the likeliest first.
fn kinds(encoding: ConvertTermEncoding) -> &'static [ConvertDocValuesKind] {
    use ConvertDocValuesKind::{Double, Float, Int, Long, Sorted};
    match encoding {
        ConvertTermEncoding::Text => &[Sorted, Long, Int, Double, Float],
        ConvertTermEncoding::TrieInt => &[Int, Float],
        ConvertTermEncoding::TrieLong => &[Long, Double],
    }
}

/// "SORTED", "NUMERIC, long".
fn kind_text(tr: &Tr, kind: ConvertDocValuesKind) -> String {
    let kind = match kind {
        ConvertDocValuesKind::Sorted => "sorted", // not words: a selector of gui.ftl
        ConvertDocValuesKind::Int => "int",       // not words: a selector of gui.ftl
        ConvertDocValuesKind::Long => "long",     // not words: a selector of gui.ftl
        ConvertDocValuesKind::Float => "float",   // not words: a selector of gui.ftl
        ConvertDocValuesKind::Double => "double", // not words: a selector of gui.ftl
    };
    tr.t_args("gui-convert-dv-kind", &[Arg::text("kind", kind)])
}

/// "text, one per doc", "trie ints".
fn terms_text(tr: &Tr, row: &ConvertDerivable) -> String {
    let encoding = match row.encoding {
        ConvertTermEncoding::Text => "text", // not words: a selector of gui.ftl
        ConvertTermEncoding::TrieInt => "trie_int",
        ConvertTermEncoding::TrieLong => "trie_long",
    };
    let values = match row.values {
        ConvertTermValues::Single => "single", // not words: a selector of gui.ftl
        ConvertTermValues::Several => "several", // not words: a selector of gui.ftl
        ConvertTermValues::Unknown => "unknown", // not words: a selector of gui.ftl
    };
    tr.t_args(
        "gui-convert-dv-terms",
        &[Arg::text("encoding", encoding), Arg::text("values", values)],
    )
}

/// The name a Write as line asks for: none for the field's own, empty or its name.
fn written_as(field: &str, line: &str) -> Option<String> {
    let name = line.trim();
    (!name.is_empty() && name != field).then(|| name.to_owned())
}

/// The doc values asked for with `field`'s now `kind` under `into`, in place, or dropped for none.
fn with_choice(
    asked: &[ConvertDocValues],
    field: &str,
    kind: Option<ConvertDocValuesKind>,
    into: Option<String>,
) -> Vec<Derive> {
    let chosen = kind.map(|kind| (field.to_owned(), kind, into));
    let mut out: Vec<Derive> = Vec::with_capacity(asked.len() + 1);
    let mut placed = false;
    for d in asked {
        if d.field == field {
            if let Some(c) = &chosen
                && !placed
            {
                out.push(c.clone());
            }
            placed = true;
        } else {
            out.push((d.field.clone(), d.kind, d.into.clone()));
        }
    }
    if !placed && let Some(c) = chosen {
        out.push(c);
    }
    out
}

/// "Lucene 10.6.0 (lucene10)".
fn target_label(tr: &Tr, target: &ConvertTarget) -> String {
    tr.t_args(
        "common-convert-target",
        &[
            Arg::text("version", &target.lucene_version),
            Arg::text("runtime", &target.runtime),
        ],
    )
}

/// Write copy: in the form, startable, with a folder typed.
fn can_write(view: &ConvertView, line: &str) -> bool {
    view.state == ConvertWindowState::Form
        && view.startable
        && !view.busy
        && !line.trim().is_empty()
}

/// The start's error about the folder, while the line is the folder it was about (ADR 0147 §4).
fn start_error(tr: &crate::i18n::Tr, view: &ConvertView, line: &str) -> Option<String> {
    words::opt(tr, &view.start_error).filter(|_| line.trim() == view.folder)
}

/// Esc: a copy running or starting stops, a failed one goes back to the form; else Esc is left
/// to the others.
fn escape(view: Option<&ConvertView>, closed: bool) -> Option<Ask> {
    match view.map(|v| v.state) {
        _ if closed => None,
        Some(ConvertWindowState::Starting | ConvertWindowState::Running) => Some(Ask::Stop),
        Some(ConvertWindowState::Failed) => Some(Ask::Back),
        _ => None,
    }
}

/// How far the copy is: by segment, once it is past its start.
fn fraction(progress: &GetConvertResult) -> Option<f32> {
    (progress.segments > 0 && progress.phase.is_some())
        .then(|| (progress.segment as f32 / progress.segments as f32).clamp(0.0, 1.0))
}

fn job(tr: &Tr, view: &ConvertView) -> Job {
    let label = match &view.target {
        Some(t) => tr.t_args(
            "gui-convert-job-with",
            &[Arg::text("version", &t.lucene_version)],
        ),
        None => tr.t("gui-convert-job"),
    };
    Job {
        label,
        fraction: view.progress.as_ref().and_then(fraction),
        detail: words::opt(tr, &view.progress_text)
            .unwrap_or_else(|| tr.t("gui-convert-job-starting")),
        place: Some(Nav::Convert),
        link: None,
        failed: false,
        done: false,
    }
}

fn loading(ui: &mut Ui, tr: &Tr) {
    ui.horizontal(|ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        theme::spinner(ui, 14.0);
        theme::label(
            ui,
            tr.t("common-convert-looking"),
            13.0,
            c().muted_fg,
            false,
        );
    });
}

/// The target, the segments and the norms, each a choice of the view's.
fn options(ui: &mut Ui, tr: &Tr, view: &ConvertView, asks: &mut Vec<Ask>) {
    let compact = theme::compact(ui);
    let target = view
        .target
        .as_ref()
        .map_or_else(|| "–".into(), |t| target_label(tr, t));
    let labels: Vec<String> = view.targets.iter().map(|t| target_label(tr, t)).collect();
    let labels: Vec<&str> = labels.iter().map(String::as_str).collect();
    let segment_names = SEGMENTS.map(|(_, key)| tr.t(key));
    let norm_names = NORMS.map(|(_, key)| tr.t(key));
    let segments = SEGMENTS
        .iter()
        .position(|(s, _)| *s == view.segments)
        .map_or("", |i| segment_names[i].as_str());
    let norms = NORMS
        .iter()
        .position(|(n, _)| *n == view.norms)
        .map_or("", |i| norm_names[i].as_str());
    let mut choose = |ui: &mut Ui, which: usize| {
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 6.0;
            match which {
                0 => {
                    theme::label(ui, tr.t("common-column-lucene"), 12.0, c().muted_fg, false);
                    if let Some(i) = select(ui, "convert-target", 250.0, &target, &labels) {
                        asks.push(Ask::Choose(view.targets[i].runtime.clone()));
                    }
                }
                1 => {
                    theme::label(
                        ui,
                        tr.t("common-column-segments"),
                        12.0,
                        c().muted_fg,
                        false,
                    );
                    let names = segment_names.each_ref().map(String::as_str);
                    if let Some(i) = select(ui, "convert-segments", 200.0, segments, &names) {
                        asks.push(Ask::Options(SEGMENTS[i].0, view.norms));
                    }
                }
                _ => {
                    theme::label(ui, tr.t("common-convert-norms"), 12.0, c().muted_fg, false);
                    ui.add_enabled_ui(view.norms_choosable, |ui| {
                        let names = norm_names.each_ref().map(String::as_str);
                        let chosen = select(ui, "convert-norms", 160.0, norms, &names);
                        if let Some(i) = chosen {
                            asks.push(Ask::Options(view.segments, NORMS[i].0));
                        }
                    })
                    .response
                    .on_disabled_hover_text(tr.t("gui-convert-norms-fixed"));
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
fn plan(ui: &mut Ui, tr: &Tr, view: &ConvertView) {
    egui::Frame::new()
        .fill(c().bg)
        .stroke(egui::Stroke::new(1.0, c().border))
        .corner_radius(8)
        .inner_margin(egui::Margin::symmetric(16, 14))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            ui.spacing_mut().item_spacing.y = 8.0;
            theme::label(ui, tr.t("gui-convert-plan"), 13.0, c().fg, true);
            let Some(_) = &view.plan else {
                if let Some(error) = words::opt(tr, &view.error) {
                    alert(
                        ui,
                        Kind::Error,
                        &tr.t("gui-convert-plan-failed"),
                        &error,
                        &[],
                    );
                } else {
                    ui.horizontal(|ui| {
                        ui.spacing_mut().item_spacing.x = 8.0;
                        theme::spinner(ui, 14.0);
                        theme::label(
                            ui,
                            tr.t("common-convert-planning"),
                            13.0,
                            c().muted_fg,
                            false,
                        );
                    });
                }
                return;
            };
            if let Some(summary) = words::opt(tr, &view.plan_summary) {
                note(ui, icons::FILE_TEXT, c().muted_fg, &summary);
            }
            for change in &view.changes {
                note(
                    ui,
                    icons::ALERT_TRIANGLE,
                    c().amber,
                    &words::text(tr, change),
                );
            }
            for warning in &view.warnings {
                note(ui, icons::INFO, c().muted_fg, &words::text(tr, warning));
            }
            if !view.errors.is_empty() {
                let errors: Vec<String> = view
                    .errors
                    .iter()
                    .map(|error| words::text(tr, error))
                    .collect();
                alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-convert-plan-errors"),
                    &errors.join("\n"),
                    &[],
                );
            }
            if let Some(error) = words::opt(tr, &view.error) {
                alert(ui, Kind::Error, &tr.t("gui-error-didnt-work"), &error, &[]);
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
    let tr = &crate::words::tr(ui.ctx());
    let options = tr.t_args(
        "gui-convert-summary",
        &[
            Arg::text(
                "segments",
                tr.t(match view.segments {
                    ConvertSegments::Keep => "gui-convert-summary-keep",
                    ConvertSegments::One => "gui-convert-summary-one",
                }),
            ),
            Arg::text("norms", words::text(tr, &view.norms_text)),
        ],
    );
    theme::row(ui, 20.0, |ui| {
        ui.spacing_mut().item_spacing.x = 10.0;
        theme::label(ui, tr.t("common-convert-into"), 12.0, c().muted_fg, false);
        theme::truncated(ui, &view.folder, 13.0, c().fg, false);
        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
            theme::label(ui, options, 12.0, c().muted_fg, false);
        });
    });
}

#[cfg(test)]
mod tests;
