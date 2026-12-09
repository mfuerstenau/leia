//! The log (feature SH-5 of leia's `docs/ui/features.md`): leia's log records from a level on,
//! followed as they come, selected and copied as text, and copied whole. All of it is the log window's session, `LogView`
//! (leia's ADR 0151): the records' lines as a window around an anchor, which the output pane moves
//! (`widgets::output`, as the check's report), the level shown, which is also the level leia logs
//! at, and the copy, once, in the view that `copyLog` answers.
//!
//! The session needs no index and outlives each; it starts when the place is shown and closes when
//! another is, so that no record is looked for while nobody reads them. The level chosen is leia's,
//! which the next session starts with.
//!
//! Its Connection source is the GUI's own log of the leia it talks to (ADR 0157): the ssh command
//! line, the connections made and ended, what ssh asked, and the script's or ssh's stderr. It is
//! the GUI's, kept in its memory, and outlives each leia.

use egui::{Key, Modifiers, Ui};

use crate::{
    i18n::Arg,
    keys,
    methods::{CopyLog, ScrollLog, SetLogLevel, StartLogWindow},
    protocol::{
        LogLevel, LogLevelParams, LogScrollParams, LogView, SessionChanged, SessionParams,
        StartLogWindowParams,
    },
    remote::log::ConnectionLog,
    rpc::{Call, Client},
    screens::Nav,
    session::Session,
    theme::{self, Variant, c},
    widgets::{
        alert::{Kind, alert},
        button::Size,
        field::Select,
        output::{Lines, Output, Tone},
    },
};

/// How many lines the view carries on either side of its anchor: more than a pane shows.
const WINDOW: i32 = 200;
/// The pane's least height.
const MIN_PANE: f32 = 200.0;

/// The levels, least verbose first, each with the key of its name, which the select shows.
pub const LEVELS: [(LogLevel, &str); 7] = [
    (LogLevel::Severe, "common-log-level-severe"),
    (LogLevel::Warning, "common-log-level-warning"),
    (LogLevel::Info, "common-log-level-info"),
    (LogLevel::Config, "common-log-level-config"),
    (LogLevel::Fine, "common-log-level-fine"),
    (LogLevel::Finer, "common-log-level-finer"),
    (LogLevel::Finest, "common-log-level-finest"),
];

/// Whose records the place shows.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub enum Source {
    /// leia's own, through its session.
    #[default]
    Leia,
    /// The GUI's log of the connection.
    Connection,
}

pub struct LogScreen {
    source: Source,
    /// The level the Connection source shows from.
    connection_level: LogLevel,
    /// Whether the Connection source follows its end.
    connection_follow: bool,
    session: Session<LogView>,
    /// The view whose copy went onto the clipboard, by session and version: a copy is taken once.
    copied: Option<(i64, i64)>,
    /// What the last copy put on the clipboard, until the next is asked for.
    message: Option<String>,
}

impl Default for LogScreen {
    fn default() -> Self {
        Self {
            source: Source::Leia,
            connection_level: LogLevel::Fine,
            connection_follow: true,
            session: Session::default(),
            copied: None,
            message: None,
        }
    }
}

/// What the screen's parts ask of the session.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Ask {
    Level(LogLevel),
    Copy,
    Scroll(usize, bool),
}

impl LogScreen {
    /// Starts the session as the place is shown, unless it runs.
    pub fn ensure_started(&mut self, client: &impl Call) {
        self.session.ensure_started(client, |c| {
            c.call::<StartLogWindow>(StartLogWindowParams {
                window: Some(WINDOW),
            })
        });
    }

    /// Closes the session as another place is shown.
    pub fn close(&mut self, client: &impl Call) {
        self.session.close(client);
        self.message = None;
    }

    /// Whether the first view is still to come.
    pub fn waiting(&self) -> bool {
        self.session.view().is_none() && self.session.error.is_none()
    }

    pub fn busy(&self) -> bool {
        self.session.busy()
    }

    /// Takes the answers and this frame's notifications.
    pub fn poll(&mut self, client: &impl Call, changes: &[SessionChanged]) {
        self.session.update(client, changes);
    }

    /// The text of a copy not taken yet, with the message it leaves.
    fn take_copy(&mut self, tr: &crate::i18n::Tr) -> Option<String> {
        let view = self.session.view()?;
        let copy = view.copy.as_ref()?;
        let key = (view.session, view.version);
        if self.copied == Some(key) {
            return None;
        }
        self.copied = Some(key);
        self.message = Some(copied(tr, copy.records, copy.text.len()));
        Some(copy.text.clone())
    }

    fn act(&mut self, client: &impl Call, ask: Ask) {
        let Some(view) = self.session.view().filter(|_| !self.session.closed()) else {
            return;
        };
        let session = view.session;
        let call = match ask {
            Ask::Level(level) => client.call::<SetLogLevel>(LogLevelParams { session, level }),
            Ask::Copy => {
                self.message = None;
                client.call::<CopyLog>(SessionParams { session })
            }
            Ask::Scroll(top, follow) => client.call::<ScrollLog>(LogScrollParams {
                session,
                top: i32::try_from(top).unwrap_or(i32::MAX),
                follow,
            }),
        };
        self.session.push(call);
    }

    /// Shows the Connection source, as the Remote place's link asks.
    pub fn show_connection(&mut self) {
        self.source = Source::Connection;
        self.message = None;
    }

    /// Draws the log; a view with a copy puts it on the clipboard, once.
    pub fn ui(&mut self, ui: &mut Ui, client: &Client, connection: &ConnectionLog) {
        let tr = &crate::words::tr(ui.ctx());
        if let Some(text) = self.take_copy(tr) {
            ui.ctx().copy_text(text);
        }
        let description = match self.source {
            Source::Leia => tr.t("gui-log-description"),
            Source::Connection => tr.t("gui-log-connection-description"),
        };
        theme::page_header(ui, &Nav::Log.title(tr), &description);
        let sources = [
            tr.t("gui-log-source-leia"),
            tr.t("gui-log-source-connection"),
        ];
        let active = usize::from(self.source == Source::Connection);
        if let Some(i) = theme::segmented(ui, &[&sources[0], &sources[1]], active)
            && i != active
        {
            self.source = if i == 0 {
                Source::Leia
            } else {
                Source::Connection
            };
            self.message = None;
        }
        if self.source == Source::Connection {
            self.connection_ui(ui, connection);
            return;
        }
        let Some(view) = self.session.view().cloned() else {
            if let Some(error) = &self.session.error {
                alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-log-not-started"),
                    &error.message,
                    &[],
                );
            } else {
                theme::spinner(ui, 16.0);
            }
            return;
        };
        let mut asks = Vec::new();
        toolbar(ui, &view, self.message.as_deref(), &mut asks);
        if let Some(error) = &self.session.error {
            alert(
                ui,
                Kind::Error,
                &tr.t("gui-error-didnt-work"),
                &error.to_string(),
                &[],
            );
        }
        let lines: Vec<(&str, Tone)> = view
            .lines
            .iter()
            .map(|l| (l.text.as_str(), tone(l.level)))
            .collect();
        let records = Lines {
            list: view.session,
            count: usize::try_from(view.line_count).unwrap_or(0),
            widest: usize::try_from(view.widest).unwrap_or(0),
            follow: view.follow,
            offset: usize::try_from(view.offset).unwrap_or(0),
            lines: &lines,
        };
        let height = theme::room_below(ui, MIN_PANE + 28.0) - 28.0;
        let (records_title, empty_title, empty_body) = (
            tr.t("gui-log-records"),
            tr.t("gui-log-empty-title"),
            tr.t("gui-log-empty-body"),
        );
        let pane = Output::new("log-records", &records_title)
            .height(height)
            .empty(&empty_title, &empty_body);
        if ui.memory(|m| m.focused()).is_none() {
            ui.memory_mut(|m| m.request_focus(pane.id()));
        }
        let shown = pane.show(ui, &records);
        if let Some((top, follow)) = shown.scroll {
            asks.push(Ask::Scroll(top, follow));
        }
        if let Some((lines, selected)) = shown.copied {
            self.message = Some(selection_copied(tr, lines, selected));
        }
        for ask in asks {
            self.act(client, ask);
        }
    }
}

impl LogScreen {
    /// The Connection source: the GUI's log, all of it in the pane, which follows its end.
    fn connection_ui(&mut self, ui: &mut Ui, log: &ConnectionLog) {
        let tr = &crate::words::tr(ui.ctx());
        let records = log.records(self.connection_level);
        let texts: Vec<String> = records
            .iter()
            .map(crate::remote::log::Record::line)
            .collect();
        let lines: Vec<(&str, Tone)> = texts
            .iter()
            .zip(&records)
            .map(|(text, r)| (text.as_str(), tone(r.level)))
            .collect();
        let mut asks = Vec::new();
        let dropped = log.dropped();
        theme::row(ui, 36.0, |ui| {
            ui.spacing_mut().item_spacing.x = 16.0;
            ui.horizontal_centered(|ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                theme::label(ui, tr.t("common-check-level"), 12.0, c().muted_fg, false);
                let names: Vec<String> = LEVELS.iter().map(|(_, key)| tr.t(key)).collect();
                let names: Vec<&str> = names.iter().map(String::as_str).collect();
                if let Some(i) = Select::new(
                    "connection-level",
                    &level_name(tr, self.connection_level),
                    &names,
                )
                .width(130.0)
                .size(Size::Small)
                .show(ui)
                {
                    asks.push(Ask::Level(LEVELS[i].0));
                }
            });
            if dropped > 0 {
                theme::label(
                    ui,
                    tr.t_args(
                        "gui-log-dropped",
                        &[Arg::number(
                            "count",
                            i64::try_from(dropped).unwrap_or(i64::MAX),
                        )],
                    ),
                    12.0,
                    c().muted_fg,
                    false,
                );
            }
            if let Some(message) = &self.message {
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 6.0;
                    theme::icon(ui, crate::icons::CHECK, 14.0, c().green);
                    theme::label(ui, message, 12.0, c().green, true);
                });
            }
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                let any = !lines.is_empty();
                let copy = ui
                    .add_enabled_ui(any, |ui| {
                        theme::small_button(ui, &tr.t("gui-log-copy-all"), Variant::Outline)
                    })
                    .inner
                    .on_hover_text(tr.t("gui-log-connection-copy-tip"));
                keys::cap(&copy, "⇧C");
                if any
                    && (copy.clicked()
                        || ui.input_mut(|i| {
                            i.consume_key(Modifiers::CTRL | Modifiers::SHIFT, Key::C)
                        }))
                {
                    asks.push(Ask::Copy);
                }
            });
        });
        for ask in asks {
            match ask {
                Ask::Level(level) => self.connection_level = level,
                Ask::Copy => {
                    let mut text = texts.join("\n");
                    text.push('\n');
                    self.message = Some(copied(
                        tr,
                        i32::try_from(texts.len()).unwrap_or(i32::MAX),
                        text.len(),
                    ));
                    ui.ctx().copy_text(text);
                }
                Ask::Scroll(..) => {}
            }
        }
        let widest = texts.iter().map(|t| t.chars().count()).max().unwrap_or(0);
        let report = Lines {
            // Its own scroll, apart from leia's records'.
            list: -1,
            count: lines.len(),
            widest,
            follow: self.connection_follow,
            offset: 0,
            lines: &lines,
        };
        let height = theme::room_below(ui, MIN_PANE + 28.0) - 28.0;
        let (records_title, empty_title, empty_body) = (
            tr.t("gui-log-records"),
            tr.t("gui-log-connection-empty-title"),
            tr.t("gui-log-connection-empty-body"),
        );
        let pane = Output::new("connection-records", &records_title)
            .height(height)
            .empty(&empty_title, &empty_body);
        if ui.memory(|m| m.focused()).is_none() {
            ui.memory_mut(|m| m.request_focus(pane.id()));
        }
        let shown = pane.show(ui, &report);
        if let Some((_, follow)) = shown.scroll {
            self.connection_follow = follow;
        }
        if let Some((lines, selected)) = shown.copied {
            self.message = Some(selection_copied(tr, lines, selected));
        }
    }
}

/// The level shown, how many records it shows, what the last copy did, and Copy all
/// (Ctrl+Shift+C).
fn toolbar(ui: &mut Ui, view: &LogView, message: Option<&str>, asks: &mut Vec<Ask>) {
    let tr = &crate::words::tr(ui.ctx());
    theme::row(ui, 36.0, |ui| {
        ui.spacing_mut().item_spacing.x = 16.0;
        // Centred in the row's height, the label on the select's middle.
        ui.horizontal_centered(|ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            theme::label(ui, tr.t("common-check-level"), 12.0, c().muted_fg, false);
            let names: Vec<String> = LEVELS.iter().map(|(_, key)| tr.t(key)).collect();
            let names: Vec<&str> = names.iter().map(String::as_str).collect();
            if let Some(i) = Select::new("log-level", &level_name(tr, view.level), &names)
                .width(130.0)
                .size(Size::Small)
                .show(ui)
                && LEVELS[i].0 != view.level
            {
                asks.push(Ask::Level(LEVELS[i].0));
            }
        });
        if let Some(dropped) = dropped_line(tr, view) {
            theme::label(ui, dropped, 12.0, c().muted_fg, false);
        }
        if view.logged != view.level {
            theme::label(
                ui,
                tr.t_args(
                    "gui-log-logs-at",
                    &[Arg::text("level", level_name(tr, view.logged))],
                ),
                12.0,
                c().muted_fg,
                false,
            );
        }
        if let Some(message) = message {
            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 6.0;
                theme::icon(ui, crate::icons::CHECK, 14.0, c().green);
                theme::label(ui, message, 12.0, c().green, true);
            });
        }
        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
            let any = view.line_count > 0;
            let copy = ui
                .add_enabled_ui(any, |ui| {
                    theme::small_button(ui, &tr.t("gui-log-copy-all"), Variant::Outline)
                })
                .inner
                .on_hover_text(tr.t("gui-log-copy-tip"));
            keys::cap(&copy, "⇧C");
            if any
                && (copy.clicked()
                    || ui.input_mut(|i| i.consume_key(Modifiers::CTRL | Modifiers::SHIFT, Key::C)))
            {
                asks.push(Ask::Copy);
            }
        });
    });
}

/// The oldest records the buffer let go of, if it did; the pane's header counts the lines.
pub fn dropped_line(tr: &crate::i18n::Tr, view: &LogView) -> Option<String> {
    (view.dropped > 0).then(|| tr.t_args("gui-log-dropped", &[Arg::number("count", view.dropped)]))
}

/// What a copy of the selection put on the clipboard: the lines the view carries, which are fewer
/// than those selected where the selection reaches past them.
pub fn selection_copied(tr: &crate::i18n::Tr, lines: usize, selected: usize) -> String {
    let n = |n: usize| i64::try_from(n).unwrap_or(i64::MAX);
    if lines < selected {
        tr.t_args(
            "gui-log-copied-of",
            &[
                Arg::number("lines", n(lines)),
                Arg::number("selected", n(selected)),
            ],
        )
    } else {
        tr.t_args("gui-log-copied-lines", &[Arg::number("count", n(lines))])
    }
}

/// What a copy put on the clipboard.
pub fn copied(tr: &crate::i18n::Tr, records: i32, bytes: usize) -> String {
    tr.t_args(
        "gui-log-copied-records",
        &[
            Arg::number("records", i64::from(records)),
            Arg::size("size", i64::try_from(bytes).unwrap_or(i64::MAX)),
        ],
    )
}

/// A level's name, as `common.ftl` has it: `INFO`.
pub fn level_name(tr: &crate::i18n::Tr, level: LogLevel) -> String {
    LEVELS
        .iter()
        .find(|(l, _)| *l == level)
        .map_or_else(String::new, |(_, key)| tr.t(key))
}

/// How a record's line reads: SEVERE red, WARNING amber.
pub fn tone(level: LogLevel) -> Tone {
    match level {
        LogLevel::Severe => Tone::Error,
        LogLevel::Warning => Tone::Warning,
        _ => Tone::Plain,
    }
}

#[cfg(test)]
mod tests;
