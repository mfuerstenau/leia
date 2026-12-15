//! The window shown when leia can't start, or ends: why, in leia's own words (its script's or ssh's
//! stderr), and what helps. The GUI can't go on without a leia: a local one's failure offers to
//! connect to a remote leia instead, a remote one's to reconnect or go back to the local leia
//! (ADR 0157), and both to quit. Without a failure, it is the window of `--remote`, which connects
//! before any leia runs.

use egui::{Frame, Margin, Panel, Ui};

use crate::{
    i18n::{Arg, Tr},
    remote::{
        Ask, Remote,
        connector::reason,
        endpoint::{Endpoint, RemoteTarget},
    },
    rpc::Ended,
    screens::remote as remote_screen,
    settings::RecentRemote,
    shell, window,
};
use leia_widgets::{
    theme,
    theme::{Tone, Variant},
};

/// What went wrong.
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum Kind {
    /// The script, or ssh, couldn't be run at all.
    NotStarted,
    /// leia ran and ended, or the connection to it did, with this status.
    Ended(String),
}

#[derive(Clone, Debug)]
pub struct Failure {
    pub kind: Kind,
    /// leia's own words (its script's stderr, or ssh's), or the error that kept it from starting;
    /// English, as leia's stderr and the OS's messages are.
    pub lines: Vec<String>,
    pub endpoint: Endpoint,
}

impl Failure {
    /// The script couldn't be run at all, such as when it isn't there.
    pub fn not_started(endpoint: &Endpoint, error: &anyhow::Error) -> Self {
        Failure {
            kind: Kind::NotStarted,
            lines: vec![format!("{error:#}")],
            endpoint: endpoint.clone(),
        }
    }

    /// leia ran and ended, such as when its script found no Java 25, or the connection dropped.
    pub fn ended(endpoint: &Endpoint, ended: &Ended) -> Self {
        Failure {
            kind: Kind::Ended(ended.status.clone()),
            lines: ended
                .stderr
                .iter()
                .filter(|l| !crate::remote::log::is_debug(l))
                .cloned()
                .collect(),
            endpoint: endpoint.clone(),
        }
    }

    fn status(&self) -> Option<&str> {
        match &self.kind {
            Kind::Ended(status) => Some(status),
            Kind::NotStarted => None,
        }
    }

    /// The title and the line under it.
    pub fn header(&self, tr: &Tr) -> (String, String) {
        match (&self.endpoint, &self.kind) {
            (Endpoint::Local { .. }, Kind::NotStarted) => {
                (tr.t("gui-failure-not-started"), tr.t("gui-failure-intro"))
            }
            (Endpoint::Local { .. }, Kind::Ended(_)) => {
                (tr.t("gui-failure-ended"), tr.t("gui-failure-intro"))
            }
            (Endpoint::Remote(target), kind) => {
                let host = [Arg::text("host", &target.destination)];
                let title = match kind {
                    Kind::NotStarted => tr.t("gui-failure-remote-not-started"),
                    Kind::Ended(_) => tr.t_args("gui-failure-remote-ended", &host),
                };
                (title, tr.t_args("gui-failure-remote-intro", &host))
            }
        }
    }

    /// What helps: about Java and the script for a local leia, what ssh's lines point to for a
    /// remote one.
    pub fn hints(&self, tr: &Tr) -> Vec<String> {
        match &self.endpoint {
            Endpoint::Local { .. } => vec![
                tr.t("gui-failure-help-java"),
                tr.t("gui-failure-help-script"),
                tr.t("gui-failure-help-log"),
            ],
            Endpoint::Remote(target) => vec![
                remote_screen::hint(tr, reason(&self.lines, self.status()), target, &self.lines),
                tr.t("gui-failure-help-remote"),
            ],
        }
    }

    fn remote(&self) -> Option<&RemoteTarget> {
        self.endpoint.remote()
    }
}

/// Draws the whole window: a title bar to move and close it, and the failure, or, without one, the
/// form of `--remote`.
pub fn ui(
    ui: &mut Ui,
    frameless: bool,
    failure: Option<&Failure>,
    remote: &mut Remote,
    recents: &[RecentRemote],
) {
    let tr = &crate::words::tr(ui.ctx());
    Panel::top("failure-titlebar")
        .exact_size(window::BAR)
        .resizable(false)
        .frame(Frame::new().fill(theme::c().bg))
        .show(ui, |ui| {
            if frameless {
                window::drag_area(ui, ui.max_rect(), "failure-drag");
            }
            ui.horizontal_centered(|ui| {
                ui.add_space(16.0);
                theme::label(ui, "leia", 13.0, theme::c().fg, true); // not words: the product's name
                if frameless {
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        ui.spacing_mut().item_spacing.x = 0.0;
                        // Right to left here: close is the one that matters.
                        if shell::icon_button(ui, leia_widgets::icons::X).clicked() {
                            ui.ctx().send_viewport_cmd(egui::ViewportCommand::Close);
                        }
                    });
                }
            });
        });
    egui::CentralPanel::default()
        .frame(
            Frame::new()
                .fill(theme::c().bg)
                .inner_margin(Margin::same(40)),
        )
        .show(ui, |ui| {
            egui::ScrollArea::vertical().show(ui, |ui| {
                ui.set_max_width(640.0);
                ui.spacing_mut().item_spacing.y = 20.0;
                match failure {
                    Some(failure) => failed(ui, tr, failure, remote, recents),
                    None => connect_first(ui, tr, remote, recents),
                }
            });
        });
}

/// A leia that couldn't start or ended.
fn failed(ui: &mut Ui, tr: &Tr, failure: &Failure, remote: &mut Remote, recents: &[RecentRemote]) {
    let (title, intro) = failure.header(tr);
    theme::page_header(ui, &title, &intro);
    theme::card(ui, |ui| {
        ui.horizontal(|ui| {
            let (label, value) = match &failure.endpoint {
                Endpoint::Local { script } => {
                    (tr.t("gui-failure-script"), script.display().to_string())
                }
                Endpoint::Remote(target) => (
                    tr.t("gui-failure-host"),
                    format!("{} · {}", target.destination, target.command),
                ),
            };
            theme::badge(ui, &label, Tone::Neutral);
            ui.add(egui::Label::new(theme::text(value, 13.0, theme::c().fg, false)).truncate());
        });
        let status = match (&failure.endpoint, failure.status()) {
            (Endpoint::Remote(_), status) => remote_screen::ssh_status(tr, status),
            (Endpoint::Local { .. }, Some(status)) => {
                Some(tr.t_args("gui-failure-ended-status", &[Arg::text("status", status)]))
            }
            (Endpoint::Local { .. }, None) => None,
        };
        remote_screen::lines_box(ui, &failure.lines, status);
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 6.0;
            theme::label(ui, tr.t("gui-failure-helps"), 13.0, theme::c().fg, true);
            for hint in failure.hints(tr) {
                theme::paragraph(ui, format!("· {hint}"), 13.0, theme::c().muted_fg);
            }
        });
        let connecting = remote.connector.connecting().is_some();
        theme::row(ui, 36.0, |ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            match failure.remote() {
                Some(_) => {
                    ui.add_enabled_ui(!connecting, |ui| {
                        if theme::button(ui, &tr.t("gui-failure-back-to-local"), Variant::Outline)
                            .clicked()
                        {
                            remote.ask(Ask::Leave);
                        }
                    });
                }
                None => {
                    if theme::button(ui, &tr.t("gui-failure-connect-remote"), Variant::Outline)
                        .clicked()
                    {
                        remote.form_shown = !remote.form_shown;
                    }
                }
            }
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                let quit_variant = if failure.remote().is_some() {
                    Variant::Ghost
                } else {
                    Variant::Primary
                };
                if theme::button(ui, &tr.t("gui-failure-quit"), quit_variant).clicked() {
                    ui.ctx().send_viewport_cmd(egui::ViewportCommand::Close);
                }
                if failure.remote().is_some() {
                    ui.add_enabled_ui(!connecting, |ui| {
                        if theme::button(ui, &tr.t("gui-remote-reconnect"), Variant::Primary)
                            .clicked()
                        {
                            remote.ask(Ask::Reconnect);
                        }
                    });
                }
            });
        });
        if failure.remote().is_some() {
            remote_screen::attempt(ui, remote);
        }
    });
    if failure.remote().is_none() && (remote.form_shown || remote.connector.connecting().is_some())
    {
        theme::card(ui, |ui| {
            theme::label(
                ui,
                tr.t("gui-failure-remote-title"),
                15.0,
                theme::c().fg,
                true,
            );
            remote_screen::form(ui, remote, recents, false);
        });
    }
}

/// `--remote`: the form, connecting already, and the local leia to use instead.
fn connect_first(ui: &mut Ui, tr: &Tr, remote: &mut Remote, recents: &[RecentRemote]) {
    theme::page_header(
        ui,
        &tr.t("gui-failure-remote-title"),
        &tr.t("gui-failure-remote-start-intro"),
    );
    theme::card(ui, |ui| {
        remote_screen::form(ui, remote, recents, false);
    });
    theme::row(ui, 36.0, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        let connecting = remote.connector.connecting().is_some();
        ui.add_enabled_ui(!connecting, |ui| {
            if theme::button(ui, &tr.t("gui-failure-use-local"), Variant::Outline).clicked() {
                remote.ask(Ask::Leave);
            }
        });
        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
            if theme::button(ui, &tr.t("gui-failure-quit"), Variant::Ghost).clicked() {
                ui.ctx().send_viewport_cmd(egui::ViewportCommand::Close);
            }
        });
    });
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::words::english;

    fn ended(lines: &[&str], status: &str) -> Ended {
        Ended {
            status: status.into(),
            stderr: lines.iter().map(|&l| l.to_owned()).collect(),
        }
    }

    #[test]
    fn a_local_failure_names_the_script_and_java() {
        let tr = &english();
        let local = Endpoint::Local {
            script: "/opt/leia/leia".into(),
        };
        let failure = Failure::ended(&local, &ended(&["leia needs Java 25"], "exit status: 1"));
        assert_eq!(failure.header(tr).0, "leia ended");
        assert!(failure.hints(tr)[0].contains("Java 25"));
        let failure = Failure::not_started(&local, &anyhow::anyhow!("no such file"));
        assert_eq!(failure.header(tr).0, "leia didn't start");
        assert_eq!(failure.lines, ["no such file"]);
    }

    #[test]
    fn a_remote_failure_names_the_host_and_what_ssh_s_lines_point_to() {
        let tr = &english();
        let remote = Endpoint::Remote(RemoteTarget::new("ana@index-host", "leia", true));
        let failure = Failure::ended(
            &remote,
            &ended(
                &[
                    "debug1: client_input_channel_req: channel 0 rtype keepalive",
                    "Timeout, server index-host not responding.",
                ],
                "exit status: 255",
            ),
        );
        // ssh's debug lines are the log's.
        assert_eq!(
            failure.lines,
            ["Timeout, server index-host not responding."]
        );
        let (title, intro) = failure.header(tr);
        assert_eq!(title, "The connection to ana@index-host ended");
        assert!(intro.contains("ana@index-host"));
        let changed = Failure::ended(
            &remote,
            &ended(
                &["@    WARNING: REMOTE HOST IDENTIFICATION HAS CHANGED!     @"],
                "exit status: 255",
            ),
        );
        assert!(changed.hints(tr)[0].contains("ssh-keygen -R index-host"));
        let told = Failure::ended(
            &remote,
            &ended(
                &[
                    "  remove with:",
                    "  ssh-keygen -f '/home/ana/.ssh/known_hosts' -R index-host.example",
                    "Host key for index-host.example has changed and you have requested strict checking.",
                ],
                "exit status: 255",
            ),
        );
        assert!(
            told.hints(tr)[0]
                .contains("ssh-keygen -f '/home/ana/.ssh/known_hosts' -R index-host.example")
        );
    }
}
