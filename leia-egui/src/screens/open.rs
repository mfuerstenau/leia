//! The open window (features OP-1 to OP-3): a path with its completion and the recent paths, the
//! `Directory` and whether to open a reader, and the open with its failure. All of it is the
//! session's `OpenView` (leia's ADR 0150); this side keeps only the line being typed.

use egui::{Align, Frame, Id, Key, Layout, Margin, Modifiers, Stroke, TextEdit, Ui};

use crate::{
    methods::{BrowseOpenHistory, CompletePath, OpenIndexPath, SetOpenOptions, StartOpenWindow},
    protocol::{
        CompletePathParams, CompletePathResult, DirectoryImpl, ErrorCode, OpenBrowseParams,
        OpenIndexResult, OpenMode, OpenOptionsParams, OpenPathParams, OpenView, OpenWindowState,
        PathCandidate, SessionChanged, StartOpenWindowParams,
    },
    rpc::{Call, Client, Pending},
    screens::Nav,
    session::Session,
    theme::{self, Tone, Variant},
    widgets::{
        alert::{Kind, alert},
        states::Action,
    },
};

/// How many recent paths the form shows; the arrows step through all of them.
const RECENT: usize = 5;

const DIRECTORIES: [DirectoryImpl; 3] =
    [DirectoryImpl::Fs, DirectoryImpl::Mmap, DirectoryImpl::Nio];

#[derive(Default)]
pub struct OpenScreen {
    session: Session<OpenView>,
    /// The line, which the view's `path` replaces whenever that changes (a step through the history).
    typed: String,
    view_path: Option<String>,
    completion: Option<Pending<CompletePathResult>>,
    candidates: Vec<PathCandidate>,
    candidates_base: String,
    /// The line as the last completion left it: Tab completes only a line that changed since, and
    /// otherwise moves the focus on, so that the line is no trap.
    completed: Option<String>,
    reported: Option<(i64, i64)>,
    /// The last open that failed for want of a runtime: its path and leia's message.
    missing_runtime: Option<(String, String)>,
}

impl OpenScreen {
    /// Starts the window's session, closing the one it had.
    pub fn start(&mut self, client: &Client, path: Option<String>) {
        self.view_path = None;
        self.candidates.clear();
        let start = client.call::<StartOpenWindow>(StartOpenWindowParams { mode: None, path });
        self.session.start(client, start);
    }

    /// leia's message for the last open of `path` that failed for want of a runtime.
    pub fn missing_runtime(&self, path: &str) -> Option<&str> {
        self.missing_runtime
            .as_ref()
            .filter(|(failed, _)| failed == path)
            .map(|(_, message)| message.as_str())
    }

    /// Starts a new window with `path` and a reader chosen, for the user to open it again.
    pub fn with_reader(&mut self, client: &Client, path: &str) {
        self.view_path = None;
        self.candidates.clear();
        let start = client.call::<StartOpenWindow>(StartOpenWindowParams {
            mode: Some(OpenMode::Reader),
            path: Some(path.to_owned()),
        });
        self.session.start(client, start);
    }

    pub fn session(&self) -> Option<i64> {
        self.session.id()
    }

    pub fn busy(&self) -> bool {
        self.session.busy()
            || self
                .view()
                .is_some_and(|v| v.state == OpenWindowState::Opening)
    }

    fn view(&self) -> Option<&OpenView> {
        self.session.view()
    }

    /// Takes the answers and notifications; answers what an open opened, once.
    pub fn poll(&mut self, client: &Client, changes: &[SessionChanged]) -> Option<OpenIndexResult> {
        self.session.update(client, changes);
        if let Some(completion) = &self.completion
            && let Some(answer) = completion.poll()
        {
            self.completion = None;
            if let Ok(result) = answer {
                self.completed = Some(result.input.clone());
                self.typed = result.input;
                self.candidates_base = result.base;
                self.candidates = result.candidates;
            }
        }
        let view = self.session.view()?;
        if view.error_code == Some(ErrorCode::MissingRuntime)
            && let Some(error) = &view.error
        {
            self.missing_runtime = Some((view.path.clone(), error.clone()));
        }
        if self.view_path.as_deref() != Some(view.path.as_str()) {
            self.view_path = Some(view.path.clone());
            self.typed = view.path.clone();
        }
        let key = (view.session, view.version);
        if view.state == OpenWindowState::Opened && self.reported != Some(key) {
            self.reported = Some(key);
            return view.opened.clone();
        }
        None
    }

    fn call_options(
        &mut self,
        client: &Client,
        directory: Option<DirectoryImpl>,
        mode: Option<OpenMode>,
    ) {
        if let Some(session) = self.session.id() {
            self.session
                .push(client.call::<SetOpenOptions>(OpenOptionsParams {
                    session,
                    directory,
                    mode,
                }));
        }
    }

    /// Opens the path the line holds, as Open does.
    pub fn open_typed(&mut self, client: &Client) {
        self.open(client);
    }

    fn open(&mut self, client: &Client) {
        if let Some(session) = self.session.id() {
            self.candidates.clear();
            self.session
                .push(client.call::<OpenIndexPath>(OpenPathParams {
                    session,
                    path: self.typed.clone(),
                }));
        }
    }

    pub fn ui(&mut self, ui: &mut Ui, client: &Client) -> Option<Nav> {
        let mut nav = None;
        theme::page_header(
            ui,
            "Open an index",
            "Read-only: leia never writes to an index.",
        );
        theme::gap(ui, 8.0);
        let Some(view) = self.session.view().cloned() else {
            if let Some(error) = &self.session.error {
                alert(
                    ui,
                    Kind::Error,
                    "The open window didn't start",
                    &error.message,
                    &[],
                );
            } else {
                theme::spinner(ui, 16.0);
            }
            return None;
        };
        if view.state == OpenWindowState::Opened {
            self.opened(ui, client, &view);
            return None;
        }
        // Ctrl+Enter opens, Ctrl+N switches the reader, as the TUI's open prompt does.
        let (open_key, reader_key) = ui.input_mut(|i| {
            (
                i.consume_key(Modifiers::CTRL, Key::Enter),
                i.consume_key(Modifiers::CTRL, Key::N),
            )
        });
        if open_key && view.state != OpenWindowState::Opening {
            self.open(client);
        }
        if reader_key {
            self.call_options(client, None, Some(flip(view.mode)));
        }
        theme::card(ui, |ui| {
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 8.0;
                theme::label(ui, "Path", 13.0, theme::c().fg, true);
                self.path_line(ui, client, &view);
                if !self.candidates.is_empty() {
                    self.candidate_list(ui);
                }
                if let Some(error) = &view.error {
                    nav = self.error(ui, client, &view, error);
                }
                if !view.recent.is_empty() {
                    self.recent(ui, client, &view);
                }
            });
            theme::rule(ui);
            let mut options = |ui: &mut Ui, column: usize| {
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 8.0;
                    if column == 0 {
                        self.directory_option(ui, client, &view);
                    } else {
                        self.reader_option(ui, client, &view);
                    }
                });
            };
            if theme::compact(ui) {
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 20.0;
                    options(ui, 0);
                    options(ui, 1);
                });
            } else {
                ui.columns(2, |columns| {
                    options(&mut columns[0], 0);
                    options(&mut columns[1], 1);
                });
            }
            theme::rule(ui);
            const HINT: &str = "A folder with an index, or with indexes below it.";
            let compact = theme::compact(ui);
            if compact {
                theme::paragraph(ui, HINT, 12.0, theme::c().faint_fg);
            }
            theme::row(ui, 36.0, |ui| {
                if !compact {
                    theme::label(ui, HINT, 12.0, theme::c().faint_fg, false);
                }
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    let opening = view.state == OpenWindowState::Opening;
                    if opening {
                        ui.add_enabled_ui(false, |ui| {
                            theme::button(ui, "Opening…", Variant::Primary)
                        });
                        theme::spinner(ui, 14.0);
                    } else {
                        let open = theme::button(ui, "Open index", Variant::Primary);
                        crate::keys::cap(&open, "↵");
                        if open.clicked() {
                            self.open(client);
                        }
                    }
                });
            });
        });
        nav
    }

    fn directory_option(&mut self, ui: &mut Ui, client: &Client, view: &OpenView) {
        theme::label(ui, "Directory", 13.0, theme::c().fg, true);
        let active = DIRECTORIES
            .iter()
            .position(|d| *d == view.directory)
            .unwrap_or(0);
        if let Some(i) = theme::segmented(ui, &["FS", "MMAP", "NIO"], active) {
            self.call_options(client, Some(DIRECTORIES[i]), None);
        }
        theme::label(
            ui,
            "How Lucene reads the files.",
            12.0,
            theme::c().muted_fg,
            false,
        );
    }

    fn reader_option(&mut self, ui: &mut Ui, client: &Client, view: &OpenView) {
        theme::label(ui, "Read documents", 13.0, theme::c().fg, true);
        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 10.0;
            let switch = theme::switch(ui, view.mode == OpenMode::Reader);
            crate::keys::cap(&switch, "N");
            let caption = theme::label(ui, "Open a reader", 13.0, theme::c().muted_fg, false);
            // The caption clicks too, but isn't a focus stop of its own.
            if switch.clicked() || caption.interact(egui::Sense::CLICK).clicked() {
                self.call_options(client, None, Some(flip(view.mode)));
            }
        });
        theme::paragraph(
            ui,
            "Without one, only the commits and the check work.",
            12.0,
            theme::c().muted_fg,
        );
    }

    fn path_line(&mut self, ui: &mut Ui, client: &Client, view: &OpenView) {
        let id = Id::unique("open-path");
        let focused = ui.memory(|m| m.has_focus(id));
        let completes = !self.typed.trim().is_empty()
            && self.completed.as_deref() != Some(self.typed.as_str())
            && self.completion.is_none();
        if focused {
            let (tab, up, down) = ui.input_mut(|i| {
                (
                    completes && i.consume_key(Modifiers::NONE, Key::Tab),
                    i.consume_key(Modifiers::NONE, Key::ArrowUp),
                    i.consume_key(Modifiers::NONE, Key::ArrowDown),
                )
            });
            if tab && self.completion.is_none() {
                self.completion = Some(client.call::<CompletePath>(CompletePathParams {
                    files: None,
                    input: self.typed.clone(),
                }));
            }
            if (up || down) && view.can_browse {
                self.session
                    .push(client.call::<BrowseOpenHistory>(OpenBrowseParams {
                        session: view.session,
                        older: up,
                        typed: self.typed.clone(),
                    }));
            }
        }
        let stroke = if focused {
            theme::c().muted_fg
        } else {
            theme::c().input
        };
        let shown = Frame::new()
            .stroke(Stroke::new(1.0, stroke))
            .corner_radius(theme::RADIUS)
            .inner_margin(Margin::symmetric(12, 8))
            .show(ui, |ui| {
                ui.horizontal(|ui| {
                    let cap = focused && completes;
                    let width = ui.available_width() - if cap { 44.0 } else { 0.0 };
                    // Holding the focus on Tab, for the next frame, only while Tab completes.
                    let edit = TextEdit::singleline(&mut self.typed)
                        .id(id)
                        .lock_focus(completes)
                        .frame(egui::Frame::NONE)
                        .font(egui::FontId::proportional(13.0))
                        .hint_text(theme::text("~/indexes/…", 13.0, theme::c().faint_fg, false))
                        .desired_width(width);
                    let response = ui.add(edit);
                    if response.changed() {
                        self.candidates.clear();
                    }
                    if response.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter)) {
                        self.open(client);
                    }
                    if cap {
                        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                            theme::kbd(ui, "Tab")
                        });
                    }
                    response
                })
                .inner
            });
        theme::focus_ring_at(ui, &shown.inner, shown.response.rect, theme::RADIUS);
    }

    fn candidate_list(&mut self, ui: &mut Ui) {
        let mut chosen = None;
        ui.horizontal_wrapped(|ui| {
            ui.spacing_mut().item_spacing = egui::vec2(6.0, 6.0);
            for candidate in self.candidates.iter().take(24) {
                if theme::small_button(ui, &candidate.text, Variant::Outline)
                    .on_hover_text(if candidate.directory {
                        "A folder"
                    } else {
                        "A file"
                    })
                    .clicked()
                {
                    chosen = Some(format!("{}{}", self.candidates_base, candidate.text));
                }
            }
        });
        if let Some(path) = chosen {
            self.typed = path;
            self.candidates.clear();
            ui.memory_mut(|m| m.request_focus(Id::unique("open-path")));
        }
    }

    fn recent(&mut self, ui: &mut Ui, client: &Client, view: &OpenView) {
        theme::label(ui, "Recent", 12.0, theme::c().faint_fg, true);
        ui.spacing_mut().item_spacing.y = 2.0;
        for path in view.recent.iter().take(RECENT) {
            let selected = *path == self.typed;
            let response = Frame::new()
                .fill(if selected {
                    theme::c().muted
                } else {
                    egui::Color32::TRANSPARENT
                })
                .corner_radius(theme::RADIUS)
                .inner_margin(Margin::symmetric(10, 6))
                .show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    let color = if selected {
                        theme::c().fg
                    } else {
                        theme::c().muted_fg
                    };
                    ui.add(
                        egui::Label::new(theme::text(home(path), 13.0, color, false)).truncate(),
                    );
                })
                .response;
            // An id of its own, not the frame's, which would take the focus away again.
            let response = ui
                .interact(
                    response.rect,
                    Id::unique(("recent", path)),
                    egui::Sense::click(),
                )
                .on_hover_cursor(egui::CursorIcon::PointingHand)
                .on_hover_text("Click to choose, double-click to open");
            theme::focus_ring(ui, &response, theme::RADIUS);
            if response.clicked() {
                self.typed = path.clone();
                self.candidates.clear();
            }
            if response.double_clicked() {
                self.typed = path.clone();
                self.open(client);
            }
        }
    }

    fn error(&mut self, ui: &mut Ui, client: &Client, view: &OpenView, error: &str) -> Option<Nav> {
        let mut nav = None;
        let title = match view.error_code {
            Some(ErrorCode::MissingRuntime) => "No runtime reads this index",
            Some(ErrorCode::IndexNotFound) => "There is nothing at this path",
            Some(ErrorCode::NotAnIndex) => "This is not an index",
            Some(ErrorCode::UnsupportedIndexFormat) => "leia can't read this index's format",
            Some(ErrorCode::CorruptIndex) => "The index is corrupt",
            Some(ErrorCode::MissingCodec) => "A codec of this index isn't loaded",
            Some(ErrorCode::IndexNotReadable) => "The index can't be read",
            _ => "The index didn't open",
        };
        // leia ends its message with the error code in brackets, which the title already says.
        let error = match (view.error_code, error.rfind(" (")) {
            (Some(_), Some(at)) if error.ends_with(')') => &error[..at],
            _ => error,
        };
        let missing = view.error_code == Some(ErrorCode::MissingRuntime);
        const NO_READER: Action<'static> = ("Open without a reader", Variant::Outline);
        const INSTALL: Action<'static> = ("Install runtimes", Variant::Ghost);
        let actions: Vec<Action<'_>> = [(view.offer_no_reader, NO_READER), (missing, INSTALL)]
            .into_iter()
            .filter_map(|(offered, action)| offered.then_some(action))
            .collect();
        match alert(ui, Kind::Error, title, error, &actions).map(|i| actions[i].0) {
            Some(label) if label == NO_READER.0 => {
                self.call_options(client, None, Some(OpenMode::DirectoryOnly));
                self.open(client);
            }
            Some(_) => nav = Some(Nav::Runtimes),
            None => {}
        }
        nav
    }

    fn opened(&mut self, ui: &mut Ui, client: &Client, view: &OpenView) {
        let Some(opened) = &view.opened else { return };
        theme::card(ui, |ui| {
            ui.horizontal(|ui| {
                theme::badge(ui, "Opened", Tone::Success);
                ui.add(
                    egui::Label::new(theme::text(home(&opened.path), 13.0, theme::c().fg, true))
                        .truncate(),
                );
            });
            let mode = match opened.mode {
                OpenMode::Reader => "with a reader",
                OpenMode::DirectoryOnly => "without a reader: only its commits and the check",
            };
            let runtime = opened
                .server
                .clone()
                .unwrap_or_else(|| format!("Lucene {}", opened.lucene_runtime));
            let docs = opened
                .num_docs
                .map(|n| format!(" · {n} documents"))
                .unwrap_or_default();
            let indexes = opened.indexes.len();
            theme::paragraph(
                ui,
                format!(
                    "Read by {runtime}, {mode}. {indexes} index{}{docs}.",
                    if indexes == 1 { "" } else { "es" }
                ),
                13.0,
                theme::c().muted_fg,
            );
            for skipped in &opened.skipped {
                theme::paragraph(
                    ui,
                    format!("Skipped {}: {}", skipped.path, skipped.message),
                    12.0,
                    theme::c().amber,
                );
            }
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 8.0;
                theme::label(ui, "What works on it", 12.0, theme::c().faint_fg, true);
                ui.horizontal_wrapped(|ui| {
                    ui.spacing_mut().item_spacing = egui::vec2(6.0, 6.0);
                    let mut features: Vec<String> = opened
                        .features
                        .iter()
                        .map(|f| crate::screens::feature_name(*f))
                        .collect();
                    features.sort();
                    for feature in features {
                        theme::badge(ui, &feature, Tone::Neutral);
                    }
                });
            });
            theme::rule(ui);
            theme::row(ui, 36.0, |ui| {
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    if theme::button(ui, "Open another index", Variant::Outline).clicked() {
                        self.start(client, None);
                    }
                });
            });
        });
    }
}

/// A path with the home folder as `~`, for showing.
fn home(path: &str) -> String {
    match std::env::var("HOME") {
        Ok(home) if !home.is_empty() && path.starts_with(&home) => {
            format!("~{}", &path[home.len()..])
        }
        _ => path.to_owned(),
    }
}

/// The other mode: with a reader or without.
fn flip(mode: OpenMode) -> OpenMode {
    match mode {
        OpenMode::Reader => OpenMode::DirectoryOnly,
        OpenMode::DirectoryOnly => OpenMode::Reader,
    }
}
