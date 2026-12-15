//! Remote mode (feature SH-11 of leia's `docs/ui/features.md`, ADR 0157): leia on another machine,
//! over the system's ssh. The Remote place under Tools connects to a host, shows the connection
//! while the GUI talks to one, and leaves it again; the title bar's badge says the host and has
//! Disconnect. What ssh asks, the host's key to trust or a password, comes as dialogs
//! ([`prompts`]), and what ssh says goes to the Log's Connection source.
//!
//! The form is shared with the window shown when leia can't start or the connection ended
//! (`failure`), which needs no leia: it connects before the GUI switches, and a failed attempt
//! leaves the GUI where it was.

use std::time::UNIX_EPOCH;

use egui::{Frame, Key, Margin, Modifiers, Popup, PopupCloseBehavior, RectAlign, Stroke, Ui};

use crate::{
    i18n::{Arg, Tr},
    icons, keys,
    protocol::{LogLevel, PathFileKind},
    remote::{
        Ask, Remote,
        askpass::{self, Kind, Prompt},
        connector::{Failed, Form, Reason, version_warning},
        endpoint::{Problem, RemoteTarget},
        local_files::LocalFiles,
    },
    screens::Nav,
    settings::RecentRemote,
    theme::{self, Tone, Variant, c},
    widgets::{
        alert::{self, alert},
        browser::Browse,
        button::{Button, MenuItem, Side, Size},
        dialog::Dialog,
        field::TextField,
        path::PathLook,
        recent::{self, Picked},
    },
};

/// How many of ssh's last lines the form shows while it connects.
const SSH_LINES: usize = 6;
const MENU: f32 = 296.0;
/// What the key's browser picks: a file, any.
const KEY_FILE: Browse = Browse::Open {
    files: PathFileKind::All,
    folders: false,
    filter: "gui-remote-key-filter",
};
/// Where the key's browser starts while the field is empty: ssh's own folder.
const KEYS_FOLDER: &str = "~/.ssh/"; // not words: a path
/// The id of ssh's questions' dialogs, with the question's.
const ASKPASS_ID: &str = "askpass"; // not words: an id

/// Where the attempt is, as the form shows it.
#[derive(Clone, Copy, Debug)]
pub enum Status<'a> {
    Idle,
    Connecting {
        target: &'a RemoteTarget,
        seconds: u64,
        /// ssh asks a question, whose dialog Esc is for.
        asking: bool,
    },
    Failed(&'a Failed),
}

/// What the form asks for.
#[derive(Debug, Default, PartialEq, Eq)]
pub struct FormOut {
    pub connect: Option<RemoteTarget>,
    pub cancel: bool,
    /// Go to the log.
    pub log: bool,
    /// Forget one recent host or all of them.
    pub recents: Option<crate::remote::Ask>,
}

/// The attempt's status, from the connector.
pub fn status(remote: &Remote) -> Status<'_> {
    let connector = &remote.connector;
    match (connector.connecting(), &connector.failed) {
        (Some(target), _) => Status::Connecting {
            target,
            seconds: connector.elapsed().map_or(0, |e| e.as_secs()),
            asking: !connector.prompts.is_empty(),
        },
        (None, Some(failed)) => Status::Failed(failed),
        (None, None) => Status::Idle,
    }
}

/// ssh's last lines, at INFO and above, for the form while it connects.
fn ssh_lines(remote: &Remote) -> Vec<String> {
    let records = remote.log.records(LogLevel::Info);
    let skip = records.len().saturating_sub(SSH_LINES);
    records.into_iter().skip(skip).map(|r| r.text).collect()
}

/// The form, over the app's [`Remote`]: connects, cancels; answers the log, to go to.
pub fn form(ui: &mut Ui, remote: &mut Remote, recents: &[RecentRemote], log_link: bool) -> bool {
    let lines = ssh_lines(remote);
    let mut form = std::mem::take(&mut remote.connector.form);
    let out = form_view(ui, &mut form, recents, status(remote), &lines, log_link);
    remote.connector.form = form;
    if let Some(target) = out.connect {
        remote.connect(ui.ctx(), target);
    }
    if out.cancel {
        remote.connector.cancel();
    }
    if let Some(ask) = out.recents {
        remote.ask(ask);
    }
    out.log
}

/// The form: the destination with the recent ones, the command on the host, verbose ssh and
/// Connect; while it connects, how long, the last of ssh's lines and Cancel; after a failure, why
/// and what helps.
pub fn form_view(
    ui: &mut Ui,
    form: &mut Form,
    recents: &[RecentRemote],
    status: Status<'_>,
    lines: &[String],
    log_link: bool,
) -> FormOut {
    let tr = &crate::words::tr(ui.ctx());
    let mut out = FormOut::default();
    let connecting = matches!(status, Status::Connecting { .. });
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 16.0;
        ui.add_enabled_ui(!connecting, |ui| {
            ui.spacing_mut().item_spacing.y = 16.0;
            let (submitted, asked) = fields(ui, tr, form, recents);
            out.recents = asked;
            let toggled = ui
                .horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    let clicked = theme::checkbox(ui, form.verbose).clicked();
                    let label = theme::label(ui, tr.t("gui-remote-verbose"), 13.0, c().fg, false);
                    clicked || label.clicked()
                })
                .inner;
            if toggled {
                form.verbose = !form.verbose;
            }
            theme::row(ui, 36.0, |ui| {
                let connect = theme::button(ui, &tr.t("gui-remote-connect"), Variant::Primary);
                keys::cap(&connect, "⏎");
                let keyed =
                    !connecting && keys::consume_exact(ui.ctx(), Modifiers::CTRL, Key::Enter);
                if connect.clicked() || submitted || keyed {
                    let target = form.target();
                    form.problem = target.problem();
                    if form.problem.is_none() {
                        out.connect = Some(target);
                    }
                }
            });
        });
        match status {
            Status::Idle => {}
            Status::Connecting {
                target,
                seconds,
                asking,
            } => {
                let log = &mut out.log;
                if connecting_view(ui, tr, target, (seconds, asking), lines, log_link, log) {
                    out.cancel = true;
                }
            }
            Status::Failed(failed) if failed.reason == Reason::Cancelled => {
                theme::paragraph(
                    ui,
                    tr.t_args(
                        "gui-remote-cancelled",
                        &[Arg::text("host", &failed.target.destination)],
                    ),
                    12.0,
                    c().muted_fg,
                );
            }
            Status::Failed(failed) => {
                let (title, body) = failure_words(tr, failed);
                let log_label = tr.t("gui-remote-open-log");
                let actions: Vec<(&str, Variant)> = if log_link {
                    vec![(&log_label, Variant::Outline)]
                } else {
                    Vec::new()
                };
                if alert(ui, alert::Kind::Error, &title, &body, &actions).is_some() {
                    out.log = true;
                }
                if !failed.lines.is_empty() {
                    lines_box(ui, &failed.lines, ssh_status(tr, failed.status.as_deref()));
                }
            }
        }
    });
    out
}

/// The destination with the recent ones and what it may be, the key file and the command; answers
/// Enter in any, and a recent host forgotten or all of them.
fn fields(
    ui: &mut Ui,
    tr: &Tr,
    form: &mut Form,
    recents: &[RecentRemote],
) -> (bool, Option<crate::remote::Ask>) {
    let mut submitted = false;
    let mut asked = None;
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 8.0;
        theme::label(ui, tr.t("gui-remote-destination"), 13.0, c().fg, true);
        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            let recent_width = if recents.is_empty() {
                0.0
            } else {
                recent::width(ui, RECENT)
            };
            let hint = tr.t("gui-remote-destination-hint");
            let field = TextField::new("remote-destination", &mut form.destination)
                .hint(&hint)
                .lead(icons::SERVER)
                .error(form.problem.is_some_and(|p| !p.is_key()))
                .width(ui.available_width() - recent_width);
            let id = field.id();
            let response = field.show(ui);
            if ui.memory(|m| m.focused()).is_none() && form.destination.is_empty() {
                ui.memory_mut(|m| m.request_focus(id));
            }
            if response.changed() {
                form.problem = None;
            }
            submitted |= response.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter));
            if !recents.is_empty() {
                let entries: Vec<String> = recents.iter().map(recent_label).collect();
                let words = recent::Words {
                    label: &tr.t("gui-remote-recent"),
                    clear: &tr.t("gui-action-clear-all"),
                    clear_tip: &tr.t("gui-remote-recent-clear-tip"),
                    forget_tip: &tr.t("gui-remote-recent-forget-tip"),
                };
                match recent::recent(ui, RECENT, &entries, words) {
                    Some(Picked::Entry(i)) => pick_recent(form, &recents[i]),
                    Some(Picked::Forget(i)) => {
                        let destination = recents[i].destination.clone();
                        asked = Some(crate::remote::Ask::ForgetRecent(destination));
                    }
                    Some(Picked::Clear) => asked = Some(crate::remote::Ask::ClearRecents),
                    None => {}
                }
            }
        });
        match form.problem {
            Some(problem) if !problem.is_key() => {
                alert::field_error(ui, &problem_words(tr, problem));
            }
            _ => theme::paragraph(ui, tr.t("gui-remote-destination-help"), 12.0, c().muted_fg),
        }
    });
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 8.0;
        theme::label(ui, tr.t("gui-remote-key"), 13.0, c().fg, true);
        let hint = tr.t("gui-remote-key-hint");
        let title = tr.t("gui-remote-key-browse");
        let here = tr.t("gui-browser-on-this-computer");
        let look = PathLook {
            hint: &hint,
            lead: Some(icons::KEY_ROUND),
            error: form.problem.is_some_and(Problem::is_key),
            pick: Some((KEY_FILE, &title)),
            empty_from: Some(KEYS_FOLDER),
            machine: Some(&here),
            here: true,
            ..PathLook::default()
        };
        // The key is on this machine, whichever leia runs: its browser lists this one.
        let asked = form.key.show(ui, &LocalFiles::new(ui.ctx()), look);
        if asked.changed && form.problem.is_some_and(Problem::is_key) {
            form.problem = None;
        }
        submitted |= asked.submitted;
        match form.problem {
            Some(problem) if problem.is_key() => {
                alert::field_error(ui, &problem_words(tr, problem));
            }
            _ => theme::paragraph(ui, tr.t("gui-remote-key-help"), 12.0, c().muted_fg),
        }
    });
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 8.0;
        theme::label(ui, tr.t("gui-remote-command"), 13.0, c().fg, true);
        let hint = tr.t("gui-remote-command-hint");
        let response = TextField::new("remote-command", &mut form.command)
            .hint(&hint)
            .show(ui);
        submitted |= response.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter));
        theme::paragraph(ui, tr.t("gui-remote-command-help"), 12.0, c().muted_fg);
    });
    (submitted, asked)
}

/// The recent hosts' id.
const RECENT: &str = "remote-recent"; // not words: an id

/// A recent host chosen: its destination, command and key file in the form.
fn pick_recent(form: &mut Form, recent: &RecentRemote) {
    form.destination.clone_from(&recent.destination);
    form.command.clone_from(&recent.command);
    form.key.set(recent.key.clone());
    form.problem = None;
}

/// A recent host as the select lists it: the destination, and the command if not leia.
fn recent_label(recent: &RecentRemote) -> String {
    if recent.command.is_empty() || recent.command == crate::remote::endpoint::DEFAULT_COMMAND {
        recent.destination.clone()
    } else {
        format!("{} · {}", recent.destination, recent.command)
    }
}

/// While it connects: to where and how long, ssh's last lines, Cancel, which Esc is too unless
/// ssh asks; answers Cancel.
fn connecting_view(
    ui: &mut Ui,
    tr: &Tr,
    target: &RemoteTarget,
    (seconds, asking): (u64, bool),
    lines: &[String],
    log_link: bool,
    log: &mut bool,
) -> bool {
    let mut cancel = false;
    ui.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 10.0;
        theme::row(ui, 32.0, |ui| {
            ui.spacing_mut().item_spacing.x = 10.0;
            theme::spinner(ui, 14.0);
            theme::label(
                ui,
                tr.t_args(
                    "gui-remote-connecting",
                    &[
                        Arg::text("host", &target.destination),
                        Arg::number("seconds", i64::try_from(seconds).unwrap_or(i64::MAX)),
                    ],
                ),
                13.0,
                c().fg,
                true,
            );
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                let cancel_button =
                    theme::small_button(ui, &tr.t("gui-action-cancel"), Variant::Outline);
                keys::cap(&cancel_button, "Esc");
                cancel = cancel_button.clicked()
                    || (!asking && ui.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Escape)));
                if log_link
                    && theme::small_button(ui, &tr.t("gui-remote-open-log"), Variant::Ghost)
                        .clicked()
                {
                    *log = true;
                }
            });
        });
        if !lines.is_empty() {
            lines_box(ui, lines, None);
        }
    });
    cancel
}

/// ssh's exit status, after its lines.
pub fn ssh_status(tr: &Tr, status: Option<&str>) -> Option<String> {
    status.map(|status| tr.t_args("gui-remote-ssh-status", &[Arg::text("status", status)]))
}

/// Lines of ssh's or leia's, monospace, as they are, and `status` after them: how it ended.
pub fn lines_box(ui: &mut Ui, lines: &[String], status: Option<String>) {
    Frame::new()
        .fill(c().muted)
        .corner_radius(theme::RADIUS)
        .inner_margin(Margin::same(12))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            ui.spacing_mut().item_spacing.y = 2.0;
            for line in lines.iter().chain(&status) {
                ui.add(
                    egui::Label::new(egui::RichText::new(line).monospace().color(c().fg)).wrap(),
                );
            }
        });
}

/// Why a destination can't be one, in words.
pub fn problem_words(tr: &Tr, problem: Problem) -> String {
    tr.t(match problem {
        Problem::Empty => "gui-remote-problem-empty",
        Problem::Space => "gui-remote-problem-space",
        Problem::Dash => "gui-remote-problem-dash",
        Problem::NoKey => "gui-remote-problem-no-key",
    })
}

/// A failed attempt's title, and the hint that helps.
pub fn failure_words(tr: &Tr, failed: &Failed) -> (String, String) {
    let host = Arg::text("host", &failed.target.destination);
    let title = tr.t_args("gui-remote-failed", std::slice::from_ref(&host));
    (
        title,
        hint(tr, failed.reason, &failed.target, &failed.lines),
    )
}

/// What helps, for a reason; ssh's last lines name the command for a changed host key.
pub fn hint(tr: &Tr, reason: Reason, target: &RemoteTarget, lines: &[String]) -> String {
    let key = match reason {
        Reason::NoSsh => "gui-remote-hint-no-ssh",
        Reason::HostKeyChanged => {
            return tr.t_args(
                "gui-remote-hint-host-key-changed",
                &[Arg::text("command", target.keygen_command(lines))],
            );
        }
        Reason::HostKeyRefused => "gui-remote-hint-host-key-refused",
        Reason::Denied => "gui-remote-hint-denied",
        Reason::Unresolved => "gui-remote-hint-unresolved",
        Reason::Unreachable => "gui-remote-hint-unreachable",
        Reason::NoLeia => "gui-remote-hint-no-leia",
        Reason::Cancelled | Reason::Other => "gui-remote-hint-other",
    };
    tr.t(key)
}

/// The Remote place: the connection while the GUI talks to a remote leia, else the form. Answers a
/// place to go to.
pub fn page(ui: &mut Ui, remote: &mut Remote, recents: &[RecentRemote]) -> Option<Nav> {
    let tr = &crate::words::tr(ui.ctx());
    theme::page_header(ui, &Nav::Remote.title(tr), &tr.t("gui-remote-description"));
    let mut nav = None;
    if let Some(current) = remote.current.clone() {
        theme::card(ui, |ui| {
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 6.0;
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    theme::icon(ui, icons::SERVER, 16.0, c().blue);
                    theme::label(
                        ui,
                        tr.t_args(
                            "gui-remote-connected",
                            &[Arg::text("host", &current.target.destination)],
                        ),
                        15.0,
                        c().fg,
                        true,
                    );
                });
                theme::paragraph(
                    ui,
                    tr.t_args(
                        "gui-remote-runs",
                        &[
                            Arg::text("version", &current.version.version),
                            Arg::text("java", &current.version.java.version),
                            Arg::text("command", &current.target.command),
                        ],
                    ),
                    13.0,
                    c().muted_fg,
                );
                let since = current
                    .since
                    .duration_since(UNIX_EPOCH)
                    .map_or(0, |d| i64::try_from(d.as_millis()).unwrap_or(i64::MAX));
                theme::paragraph(
                    ui,
                    tr.t_args("gui-remote-since", &[Arg::date("since", since)]),
                    13.0,
                    c().muted_fg,
                );
            });
            if version_warning(&current.version.version).is_some() {
                alert(
                    ui,
                    alert::Kind::Neutral,
                    &tr.t("gui-remote-version-differs-title"),
                    &tr.t_args(
                        "gui-remote-version-differs",
                        &[
                            Arg::text("version", &current.version.version),
                            Arg::text("own", env!("CARGO_PKG_VERSION")),
                        ],
                    ),
                    &[],
                );
            }
            let connecting = remote.connector.connecting().is_some();
            theme::row(ui, 36.0, |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                ui.add_enabled_ui(!connecting, |ui| {
                    if theme::button(ui, &tr.t("gui-remote-disconnect"), Variant::Primary).clicked()
                    {
                        remote.ask(Ask::Leave);
                    }
                    if theme::button(ui, &tr.t("gui-remote-reconnect"), Variant::Outline).clicked()
                    {
                        remote.connect(ui.ctx(), current.target.clone());
                    }
                });
                if theme::button(ui, &tr.t("gui-remote-open-log"), Variant::Ghost).clicked() {
                    nav = Some(Nav::Log);
                }
            });
            // A reconnect shows how it goes.
            attempt(ui, remote);
        });
        return nav;
    }
    theme::card(ui, |ui| {
        if form(ui, remote, recents, true) {
            nav = Some(Nav::Log);
        }
    });
    nav
}

/// How an attempt that isn't the form's goes, such as Reconnect's: connecting, with Cancel, or
/// why it failed.
pub fn attempt(ui: &mut Ui, remote: &mut Remote) {
    let tr = &crate::words::tr(ui.ctx());
    let lines = ssh_lines(remote);
    match status(remote) {
        Status::Connecting {
            target,
            seconds,
            asking,
        } => {
            let mut log = false;
            if connecting_view(ui, tr, target, (seconds, asking), &lines, false, &mut log) {
                remote.connector.cancel();
            }
        }
        Status::Failed(failed) if failed.reason != Reason::Cancelled => {
            let (title, body) = failure_words(tr, failed);
            alert(ui, alert::Kind::Error, &title, &body, &[]);
            if !failed.lines.is_empty() {
                lines_box(ui, &failed.lines, ssh_status(tr, failed.status.as_deref()));
            }
        }
        _ => {}
    }
}

/// What the badge's menu asks for.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum BadgeOut {
    Disconnect,
    Connection,
}

/// The title bar's badge while the GUI talks to a remote leia: `Remote · host`, and a menu with
/// what runs there, Disconnect and Connection…. Brief beside a place's own actions: the icon.
pub fn badge(ui: &mut Ui, remote: &Remote, brief: bool) -> Option<BadgeOut> {
    let current = remote.current.as_ref()?;
    let tr = &crate::words::tr(ui.ctx());
    let host = Arg::text("host", &current.target.destination);
    let label = tr.t_args("gui-remote-badge", std::slice::from_ref(&host));
    let button = Button::new(if brief { "" } else { &label })
        .size(Size::Compact)
        .lead(icons::SERVER)
        .dot(Tone::Info.color())
        .chevron(Side::Trail);
    let response = button
        .show(ui)
        .on_hover_text(tr.t_args("gui-remote-badge-tip", &[host]));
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
                    theme::truncated(ui, &current.target.destination, 13.0, c().fg, true);
                    theme::paragraph(
                        ui,
                        tr.t_args(
                            "gui-remote-runs",
                            &[
                                Arg::text("version", &current.version.version),
                                Arg::text("java", &current.version.java.version),
                                Arg::text("command", &current.target.command),
                            ],
                        ),
                        12.0,
                        c().muted_fg,
                    );
                });
            theme::rule(ui);
            ui.add_space(4.0);
            if MenuItem::new(&tr.t("gui-remote-disconnect"))
                .icon(icons::UNPLUG)
                .show(ui)
                .clicked()
            {
                chosen = Some(BadgeOut::Disconnect);
            }
            if MenuItem::new(&tr.t("gui-remote-menu-connection"))
                .icon(icons::SERVER)
                .key(&tr.keys("Ctrl+9"))
                .show(ui)
                .clicked()
            {
                chosen = Some(BadgeOut::Connection);
            }
        });
    chosen
}

/// What is typed into a question's field, and whether it is shown, for the question it belongs to.
#[derive(Default)]
pub struct Input {
    id: u64,
    text: String,
    shown: bool,
}

impl Input {
    /// Overwrites the text before it goes, so that the answer leaves no copy behind here.
    fn wipe(&mut self) {
        // Zeros are UTF-8 as they are.
        let zeros = "\0".repeat(self.text.len());
        self.text.replace_range(.., &zeros);
        self.text.clear();
        self.shown = false;
    }
}

/// ssh's questions, the first of them as a dialog over everything, its answer sent as it is given.
pub fn prompts(ctx: &egui::Context, remote: &mut Remote, input: &mut Input) {
    let Some(prompt) = remote.connector.prompts.first().cloned() else {
        if !input.text.is_empty() {
            input.wipe();
        }
        return;
    };
    let host = remote
        .connector
        .connecting()
        .map(|t| t.destination.clone())
        .unwrap_or_default();
    if input.id != prompt.id {
        input.wipe();
        input.id = prompt.id;
    }
    if let Some(answer) = prompt_dialog(ctx, &host, &prompt, input) {
        remote.connector.answer(prompt.id, answer.as_deref());
        input.wipe();
    }
}

/// A question of ssh's as a dialog: answers the answer, `Some(None)` for Cancel, once given. A
/// notice needs none: it shows until ssh withdraws it.
pub fn prompt_dialog(
    ctx: &egui::Context,
    host: &str,
    prompt: &Prompt,
    input: &mut Input,
) -> Option<Option<String>> {
    let tr = &crate::words::tr(ctx);
    let host_arg = [Arg::text("host", host)];
    match prompt.kind {
        Kind::HostKey => {
            let (cancel, trust) = (tr.t("gui-action-cancel"), tr.t("gui-askpass-trust"));
            let actions = [
                (cancel.as_str(), Variant::Outline),
                (&trust, Variant::Primary),
            ];
            let answer = Dialog::new(
                (ASKPASS_ID, prompt.id),
                &tr.t("gui-askpass-host-title"),
                &tr.t_args("gui-askpass-host-body", &host_arg),
            )
            .width(560.0)
            .actions(&actions, 0, 0)
            .show(ctx, |ui| ssh_text(ui, &prompt.text));
            match (answer.action, answer.escaped) {
                (Some(1), _) => Some(Some(askpass::YES.into())),
                (Some(_), _) | (None, true) => Some(Some(askpass::NO.into())),
                _ => None,
            }
        }
        Kind::Confirm => {
            let (no, yes) = (tr.t("gui-askpass-no"), tr.t("gui-askpass-yes"));
            let actions = [(no.as_str(), Variant::Outline), (&yes, Variant::Primary)];
            let answer = Dialog::new(
                (ASKPASS_ID, prompt.id),
                &tr.t("gui-askpass-confirm-title"),
                &tr.t_args("gui-askpass-for-host", &host_arg),
            )
            .actions(&actions, 0, 0)
            .show(ctx, |ui| ssh_text(ui, &prompt.text));
            match (answer.action, answer.escaped) {
                (Some(1), _) => Some(Some(askpass::YES.into())),
                (Some(_), _) | (None, true) => Some(None),
                _ => None,
            }
        }
        Kind::Notice => {
            notice(ctx, &prompt.text);
            None
        }
        Kind::Secret | Kind::Other => {
            let secret = prompt.kind == Kind::Secret;
            let title = tr.t(if secret {
                match askpass::secret(&prompt.text) {
                    askpass::Secret::Password => "gui-askpass-password-title",
                    askpass::Secret::Passphrase => "gui-askpass-passphrase-title",
                    askpass::Secret::Pin => "gui-askpass-pin-title",
                }
            } else {
                "gui-askpass-question-title"
            });
            let (cancel, connect) = (tr.t("gui-action-cancel"), tr.t("gui-askpass-answer"));
            let actions = [
                (cancel.as_str(), Variant::Outline),
                (&connect, Variant::Primary),
            ];
            let mut submitted = false;
            let answer = Dialog::new(
                (ASKPASS_ID, prompt.id),
                &title,
                &tr.t_args("gui-askpass-secret-body", &host_arg),
            )
            // No action takes the focus: the field does.
            .actions(&actions, 0, usize::MAX)
            .show(ctx, |ui| {
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 8.0;
                    ssh_text(ui, &prompt.text);
                    ui.horizontal(|ui| {
                        ui.spacing_mut().item_spacing.x = 8.0;
                        let toggle = if secret { 0.0 } else { 44.0 };
                        let field = TextField::new(("askpass-field", prompt.id), &mut input.text)
                            .lead(icons::KEY_ROUND)
                            .password(!input.shown)
                            .width(ui.available_width() - toggle);
                        let id = field.id();
                        let response = field.show(ui);
                        let focused = egui::Id::unique(("askpass-focused", prompt.id));
                        if !ui
                            .ctx()
                            .data(|d| d.get_temp::<bool>(focused).unwrap_or(false))
                        {
                            ui.ctx().data_mut(|d| d.insert_temp(focused, true));
                            ui.memory_mut(|m| m.request_focus(id));
                        }
                        submitted =
                            response.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter));
                        if !secret {
                            let glyph = if input.shown {
                                icons::EYE_OFF
                            } else {
                                icons::EYE
                            };
                            let label = tr.t(if input.shown {
                                "gui-askpass-hide"
                            } else {
                                "gui-askpass-show"
                            });
                            if crate::shell::icon_button(ui, glyph)
                                .on_hover_text(label)
                                .clicked()
                            {
                                input.shown = !input.shown;
                            }
                        }
                    });
                });
            });
            if answer.action == Some(1) || submitted {
                Some(Some(input.text.clone()))
            } else if answer.action.is_some() || answer.escaped {
                Some(None)
            } else {
                None
            }
        }
    }
}

/// ssh's own text, as it asked it: English, as ssh's messages are.
fn ssh_text(ui: &mut Ui, text: &str) {
    Frame::new()
        .fill(c().muted)
        .corner_radius(theme::RADIUS)
        .inner_margin(Margin::same(12))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            ui.add(egui::Label::new(egui::RichText::new(text).monospace().color(c().fg)).wrap());
        });
}

/// What ssh waits for without a question, such as a touch of a security key: a card at the top,
/// until ssh withdraws it.
fn notice(ctx: &egui::Context, text: &str) {
    let tr = crate::words::tr(ctx);
    egui::Area::new(egui::Id::unique("askpass-notice"))
        .order(egui::Order::Foreground)
        .anchor(egui::Align2::CENTER_TOP, egui::vec2(0.0, 56.0))
        .show(ctx, |ui| {
            Frame::new()
                .fill(c().card)
                .stroke(Stroke::new(1.0, c().border))
                .corner_radius(10)
                .inner_margin(Margin::same(16))
                .shadow(ctx.global_style().visuals.window_shadow)
                .show(ui, |ui| {
                    ui.set_max_width(420.0);
                    ui.horizontal_top(|ui| {
                        ui.spacing_mut().item_spacing.x = 10.0;
                        theme::spinner(ui, 14.0);
                        ui.vertical(|ui| {
                            ui.spacing_mut().item_spacing.y = 4.0;
                            theme::label(ui, tr.t("gui-askpass-notice-title"), 13.0, c().fg, true);
                            theme::paragraph(ui, text, 12.0, c().muted_fg);
                        });
                    });
                });
        });
}

/// The viewport's title: `leia — host` while the GUI talks to a remote leia.
pub fn window_title(remote: &Remote) -> String {
    match remote.host() {
        Some(host) => format!("leia — {host}"), // not words: the product's name and a host
        None => "leia".to_owned(),              // not words: the product's name
    }
}

#[cfg(test)]
mod tests;
