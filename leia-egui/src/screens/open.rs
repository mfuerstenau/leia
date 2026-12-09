//! The open window (features OP-1 to OP-3): a path with its completion and the recent paths, the
//! `Directory` and whether to open a reader, and the open with its failure. All of it is the
//! session's `OpenView` (leia's ADR 0150); this side keeps only the line being typed.

use egui::{Align, Frame, Id, Key, Layout, Margin, Modifiers, Ui};

use crate::i18n::Arg;
use crate::widgets::browser::Browse;
use crate::{
    methods::{
        BrowseOpenHistory, ClearOpenHistory, OpenIndexPath, SetOpenOptions, StartOpenWindow,
    },
    protocol::{
        DirectoryImpl, ErrorCode, Message, OpenBrowseParams, OpenIndexResult, OpenMode,
        OpenOptionsParams, OpenPathParams, OpenView, OpenWindowState, SessionChanged,
        SessionParams, StartOpenWindowParams,
    },
    rpc::{Call, Client},
    screens::Nav,
    session::Session,
    theme::{self, Tone, Variant},
    widgets::{
        alert::{Kind, alert},
        button::{Button, Size},
        path::{PathField, PathLook},
        states::Action,
    },
    words,
};

/// How many recent paths the form shows; the arrows step through all of them.
const RECENT: usize = 5;

const DIRECTORIES: [DirectoryImpl; 3] =
    [DirectoryImpl::Fs, DirectoryImpl::Mmap, DirectoryImpl::Nio];

pub struct OpenScreen {
    session: Session<OpenView>,
    /// The line, which the view's `path` replaces whenever that changes (a step through the history).
    path: PathField,
    view_path: Option<String>,
    reported: Option<(i64, i64)>,
    /// The last open that failed for want of a runtime: its path and leia's message.
    missing_runtime: Option<(String, String)>,
    /// The index closed last, until another opens (OP-5): its path, empty if it had none.
    closed: Option<String>,
    /// Reopen (true) or Close (false), asked on the Opened card, for the app's index menu.
    index_ask: Option<bool>,
}

impl Default for OpenScreen {
    fn default() -> Self {
        Self {
            session: Session::default(),
            path: PathField::new("open-path"),
            view_path: None,
            reported: None,
            missing_runtime: None,
            closed: None,
            index_ask: None,
        }
    }
}

impl OpenScreen {
    /// Starts the window's session, closing the one it had.
    pub fn start(&mut self, client: &Client, path: Option<String>, mode: Option<OpenMode>) {
        self.view_path = None;
        self.path.set("");
        let start = client.call::<StartOpenWindow>(StartOpenWindowParams { mode, path });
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
        self.path.set("");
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
    pub fn poll(
        &mut self,
        tr: &crate::i18n::Tr,
        client: &Client,
        changes: &[SessionChanged],
    ) -> Option<OpenIndexResult> {
        self.session.update(client, changes);
        self.path.poll();
        let view = self.session.view()?;
        if view.error_code == Some(ErrorCode::MissingRuntime)
            && let Some(error) = &view.error
        {
            self.missing_runtime = Some((view.path.clone(), words::text(tr, error)));
        }
        if self.view_path.as_deref() != Some(view.path.as_str()) {
            self.view_path = Some(view.path.clone());
            self.path.set(view.path.clone());
        }
        let key = (view.session, view.version);
        if view.state == OpenWindowState::Opened && self.reported != Some(key) {
            self.reported = Some(key);
            self.closed = None;
            return view.opened.clone();
        }
        None
    }

    /// The index was closed: a new window with its path, to open it again, saying it closed.
    pub fn closed(&mut self, client: &Client, path: Option<String>) {
        self.closed = Some(path.clone().unwrap_or_default());
        self.start(client, path, None);
    }

    /// Reopen (true) or Close (false), if the Opened card asked for it.
    pub fn take_index_ask(&mut self) -> Option<bool> {
        self.index_ask.take()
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
            let path = self.path.text.clone();
            self.path.set(path.clone());
            self.session
                .push(client.call::<OpenIndexPath>(OpenPathParams { session, path }));
        }
    }

    pub fn ui(
        &mut self,
        ui: &mut Ui,
        client: &Client,
        current: Option<&OpenIndexResult>,
    ) -> Option<Nav> {
        let mut nav = None;
        let tr = &crate::words::tr(ui.ctx());
        theme::page_header(ui, &tr.t("gui-open-title"), &tr.t("gui-open-subtitle"));
        theme::gap(ui, 8.0);
        if let Some(closed) = &self.closed {
            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 10.0;
                theme::badge(ui, &tr.t("gui-open-closed-badge"), Tone::Neutral);
                let path = if closed.is_empty() {
                    tr.t("gui-open-the-index")
                } else {
                    crate::format::tilde(closed)
                };
                theme::label(
                    ui,
                    tr.t_args("gui-open-closed", &[Arg::text("path", path)]),
                    13.0,
                    theme::c().muted_fg,
                    false,
                );
            });
        }
        let Some(view) = self.session.view().cloned() else {
            if let Some(error) = &self.session.error {
                alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-open-not-started"),
                    &error.message,
                    &[],
                );
            } else {
                theme::spinner(ui, 16.0);
            }
            return None;
        };
        if view.state == OpenWindowState::Opened {
            self.opened(ui, client, &view, current);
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
                theme::label(ui, tr.t("common-path"), 13.0, theme::c().fg, true);
                self.path_line(ui, client, &view);
                self.path.candidate_list(ui);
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
            let hint = tr.t("gui-open-hint");
            let compact = theme::compact(ui);
            if compact {
                theme::paragraph(ui, &hint, 12.0, theme::c().faint_fg);
            }
            theme::row(ui, 36.0, |ui| {
                if !compact {
                    theme::label(ui, &hint, 12.0, theme::c().faint_fg, false);
                }
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    let opening = view.state == OpenWindowState::Opening;
                    if opening {
                        ui.add_enabled_ui(false, |ui| {
                            theme::button(ui, &tr.t("common-opening"), Variant::Primary)
                        });
                        theme::spinner(ui, 14.0);
                    } else {
                        let open = theme::button(ui, &tr.t("common-open-title"), Variant::Primary);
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
        let tr = &crate::words::tr(ui.ctx());
        theme::label(ui, tr.t("common-directory"), 13.0, theme::c().fg, true);
        let active = DIRECTORIES
            .iter()
            .position(|d| *d == view.directory)
            .unwrap_or(0);
        if let Some(i) = theme::segmented(ui, &["FS", "MMAP", "NIO"], active) {
            self.call_options(client, Some(DIRECTORIES[i]), None);
        }
        theme::label(
            ui,
            tr.t("gui-open-directory-hint"),
            12.0,
            theme::c().muted_fg,
            false,
        );
    }

    fn reader_option(&mut self, ui: &mut Ui, client: &Client, view: &OpenView) {
        let tr = &crate::words::tr(ui.ctx());
        theme::label(ui, tr.t("gui-open-reader"), 13.0, theme::c().fg, true);
        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 10.0;
            let switch = theme::switch(ui, view.mode == OpenMode::Reader);
            crate::keys::cap(&switch, "N");
            let caption = theme::label(
                ui,
                tr.t("gui-open-reader-switch"),
                13.0,
                theme::c().muted_fg,
                false,
            );
            // The caption clicks too, but isn't a focus stop of its own.
            if switch.clicked() || caption.interact(egui::Sense::CLICK).clicked() {
                self.call_options(client, None, Some(flip(view.mode)));
            }
        });
        theme::paragraph(ui, tr.t("gui-open-reader-hint"), 12.0, theme::c().muted_fg);
    }

    fn path_line(&mut self, ui: &mut Ui, client: &Client, view: &OpenView) {
        let tr = &crate::words::tr(ui.ctx());
        let (example, picker) = (tr.t("gui-open-path-example"), tr.t("gui-open-title"));
        let look = PathLook {
            hint: &example,
            arrows: true,
            pick: Some((Browse::Folder { create: false }, &picker)),
            ..PathLook::default()
        };
        let asked = self.path.show(ui, client, look);
        if (asked.up || asked.down) && view.can_browse {
            self.session
                .push(client.call::<BrowseOpenHistory>(OpenBrowseParams {
                    session: view.session,
                    older: asked.up,
                    typed: self.path.text.clone(),
                }));
        }
        if asked.submitted {
            self.open(client);
        }
    }

    fn recent(&mut self, ui: &mut Ui, client: &Client, view: &OpenView) {
        let tr = &crate::words::tr(ui.ctx());
        // The label with Clear at its right, which forgets them here and between starts (OP-1).
        let clear = theme::row(ui, Size::Compact.height(), |ui| {
            theme::label(ui, tr.t("gui-open-recent"), 12.0, theme::c().faint_fg, true);
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                Button::new(&tr.t("gui-action-clear"))
                    .variant(Variant::Ghost)
                    .size(Size::Compact)
                    .show(ui)
                    .on_hover_text(tr.t("gui-open-recent-clear-tip"))
                    .clicked()
            })
            .inner
        });
        if clear {
            self.session
                .push(client.call::<ClearOpenHistory>(SessionParams {
                    session: view.session,
                }));
            return;
        }
        ui.spacing_mut().item_spacing.y = 2.0;
        for path in view.recent.iter().take(RECENT) {
            let selected = *path == self.path.text;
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
                    theme::truncated(ui, crate::format::tilde(path), 13.0, color, false);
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
                .on_hover_text(tr.t("gui-open-recent-tip"));
            theme::focus_ring(ui, &response, theme::RADIUS);
            if response.clicked() {
                self.path.set(path.clone());
            }
            if response.double_clicked() {
                self.path.set(path.clone());
                self.open(client);
            }
        }
    }

    fn error(
        &mut self,
        ui: &mut Ui,
        client: &Client,
        view: &OpenView,
        error: &Message,
    ) -> Option<Nav> {
        let tr = &crate::words::tr(ui.ctx());
        let mut nav = None;
        let title = match view.error_code {
            Some(
                code @ (ErrorCode::MissingRuntime
                | ErrorCode::IndexNotFound
                | ErrorCode::NotAnIndex
                | ErrorCode::UnsupportedIndexFormat
                | ErrorCode::CorruptIndex
                | ErrorCode::MissingCodec
                | ErrorCode::IndexNotReadable),
            ) => words::headline(tr, &code),
            _ => None,
        }
        .unwrap_or_else(|| tr.t("gui-open-failed-title"));
        // The title says the error code, which the failure's words end with in brackets.
        let error = if view.error_code.is_some() {
            words::failure_body(tr, error)
        } else {
            words::text(tr, error)
        };
        let missing = view.error_code == Some(ErrorCode::MissingRuntime);
        // What helps, with its label: opening without a reader, or installing the runtime.
        let offered = [
            (
                view.offer_no_reader,
                true,
                tr.t("gui-open-without-reader"),
                Variant::Outline,
            ),
            (
                missing,
                false,
                tr.t("gui-action-install-runtimes"),
                Variant::Ghost,
            ),
        ];
        let helps: Vec<(bool, &str, Variant)> = offered
            .iter()
            .filter(|(offered, ..)| *offered)
            .map(|(_, no_reader, label, variant)| (*no_reader, label.as_str(), *variant))
            .collect();
        let actions: Vec<Action<'_>> = helps.iter().map(|(_, l, v)| (*l, *v)).collect();
        match alert(ui, Kind::Error, &title, &error, &actions).map(|i| helps[i].0) {
            Some(true) => {
                self.call_options(client, None, Some(OpenMode::DirectoryOnly));
                self.open(client);
            }
            Some(false) => nav = Some(Nav::Runtimes),
            None => {}
        }
        nav
    }

    fn opened(
        &mut self,
        ui: &mut Ui,
        client: &Client,
        view: &OpenView,
        current: Option<&OpenIndexResult>,
    ) {
        let Some(opened) = &view.opened else { return };
        let tr = &crate::words::tr(ui.ctx());
        // After a reopen, the index as it is now.
        let opened = current.filter(|c| c.path == opened.path).unwrap_or(opened);
        theme::card(ui, |ui| {
            ui.horizontal(|ui| {
                theme::badge(ui, &tr.t("gui-open-opened-badge"), Tone::Success);
                theme::truncated(
                    ui,
                    crate::format::tilde(&opened.path),
                    13.0,
                    theme::c().fg,
                    true,
                );
            });
            let mode = tr.t(match opened.mode {
                OpenMode::Reader => "gui-open-mode-reader",
                OpenMode::DirectoryOnly => "gui-open-mode-no-reader",
            });
            let runtime = opened.server.clone().unwrap_or_else(|| {
                tr.t_args(
                    "gui-lucene",
                    &[Arg::text("version", &opened.lucene_runtime)],
                )
            });
            let indexes = crate::format::counted(tr, "common-count-indexes", opened.indexes.len());
            let counts = match opened.num_docs {
                Some(n) => tr.t_args(
                    "gui-open-counts-docs",
                    &[
                        Arg::text("indexes", indexes),
                        Arg::text("docs", crate::format::counted(tr, "gui-count-documents", n)),
                    ],
                ),
                None => indexes,
            };
            theme::paragraph(
                ui,
                tr.t_args(
                    "gui-open-read-by",
                    &[
                        Arg::text("by", runtime),
                        Arg::text("mode", mode),
                        Arg::text("counts", counts),
                    ],
                ),
                13.0,
                theme::c().muted_fg,
            );
            for skipped in &opened.skipped {
                theme::paragraph(
                    ui,
                    tr.t_args(
                        "gui-open-skipped",
                        &[
                            Arg::text("path", &skipped.path),
                            Arg::text("message", &skipped.message),
                        ],
                    ),
                    12.0,
                    theme::c().amber,
                );
            }
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 8.0;
                theme::label(
                    ui,
                    tr.t("gui-open-works-on-it"),
                    12.0,
                    theme::c().faint_fg,
                    true,
                );
                ui.horizontal_wrapped(|ui| {
                    ui.spacing_mut().item_spacing = egui::vec2(6.0, 6.0);
                    let mut features: Vec<String> = opened
                        .features
                        .iter()
                        .map(|f| crate::screens::feature_name(tr, *f))
                        .collect();
                    features.sort();
                    for feature in features {
                        theme::badge(ui, &feature, Tone::Neutral);
                    }
                });
            });
            theme::rule(ui);
            theme::row(ui, 36.0, |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                let why = crate::screens::index::why_not(tr, opened);
                let reopen = ui
                    .add_enabled_ui(why.is_none(), |ui| {
                        theme::small_button(ui, &tr.t("common-feature-reopen"), Variant::Outline)
                    })
                    .inner;
                let reopen = match why {
                    Some(why) => reopen.on_disabled_hover_text(why),
                    None => reopen.on_hover_text(tr.t("gui-open-reopen-tip")),
                };
                crate::keys::cap(&reopen, "⇧R");
                if reopen.clicked() {
                    self.index_ask = Some(true);
                }
                let close = theme::small_button(ui, &tr.t("gui-action-close"), Variant::Outline)
                    .on_hover_text(tr.t("gui-open-close-tip"));
                crate::keys::cap(&close, "⇧W");
                if close.clicked() {
                    self.index_ask = Some(false);
                }
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    if theme::button(ui, &tr.t("gui-open-another"), Variant::Outline).clicked() {
                        self.start(client, None, None);
                    }
                });
            });
        });
    }
}

/// The other mode: with a reader or without.
fn flip(mode: OpenMode) -> OpenMode {
    match mode {
        OpenMode::Reader => OpenMode::DirectoryOnly,
        OpenMode::DirectoryOnly => OpenMode::Reader,
    }
}
