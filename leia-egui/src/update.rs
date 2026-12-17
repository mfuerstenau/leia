//! The check for a newer leia at start (leia's ADR 0171): leia asks GitHub once per run, if the
//! user chose so, and the GUI only shows it. On the first start, while nothing is chosen, a dialog
//! asks once (`getUpdateCheck`); either answer is saved (`setUpdateCheck`), Esc or the close button
//! saves nothing, so that the next start asks again. Appearance switches it later. A newer release
//! shows as a small badge in the title bar, which opens its page, and in About. No failure shows:
//! leia logs it.

use egui::{OpenUrl, Ui};
use leia_widgets::{
    button::{Button, Size},
    dialog::Dialog,
    icons,
    theme::{Tone, Variant},
};

use crate::{
    i18n::{Arg, Tr},
    methods::{GetUpdateCheck, SetUpdateCheck},
    protocol::{
        GetUpdateCheckParams, SetUpdateCheckParams, UpdateCheckChoice, UpdateCheckResult,
        UpdateInfo,
    },
    rpc::{Call, Pending},
};

#[derive(Default)]
pub struct Updates {
    call: Option<Pending<UpdateCheckResult>>,
    save: Option<Pending<UpdateCheckResult>>,
    /// The choice as leia last said, or as the user just made it.
    choice: Option<UpdateCheckChoice>,
    /// The question shows.
    asking: bool,
    /// The newer release this run's check found.
    newer: Option<UpdateInfo>,
}

impl Updates {
    /// Asks leia for the choice and what its check found; a leia that starts anew is asked again.
    pub fn start(&mut self, client: &impl Call) {
        *self = Self {
            call: Some(client.call::<GetUpdateCheck>(GetUpdateCheckParams {})),
            ..Self::default()
        };
    }

    /// Takes the answers, and the releases that `updateFound` brought.
    pub fn poll(&mut self, found: Vec<UpdateInfo>) {
        if let Some(answer) = self.call.as_ref().and_then(Pending::poll) {
            self.call = None;
            // A leia without the method, or one that failed, asks nothing: the check is a convenience.
            if let Ok(result) = answer {
                self.asking = result.choice == UpdateCheckChoice::Unset && result.can_save;
                self.took(result);
            }
        }
        if let Some(answer) = self.save.as_ref().and_then(Pending::poll) {
            self.save = None;
            if let Ok(result) = answer {
                self.took(result);
            }
        }
        if let Some(release) = found.into_iter().last() {
            self.newer = Some(release);
        }
    }

    fn took(&mut self, result: UpdateCheckResult) {
        self.choice = Some(result.choice);
        if result.newer.is_some() {
            self.newer = result.newer;
        }
    }

    /// Whether leia checks at start; `None` while unknown.
    pub fn enabled(&self) -> Option<bool> {
        match self.choice? {
            UpdateCheckChoice::On => Some(true),
            UpdateCheckChoice::Off | UpdateCheckChoice::Unset => Some(false),
        }
    }

    /// Saves whether leia checks at start; turned on, it checks now.
    pub fn set(&mut self, client: &impl Call, enabled: bool) {
        self.asking = false;
        self.choice = Some(if enabled {
            UpdateCheckChoice::On
        } else {
            UpdateCheckChoice::Off
        });
        self.save = Some(client.call::<SetUpdateCheck>(SetUpdateCheckParams { enabled }));
    }

    /// The newer release found, if any.
    pub fn newer(&self) -> Option<&UpdateInfo> {
        self.newer.as_ref()
    }

    /// Whether the question shows.
    #[cfg(test)]
    pub fn asking(&self) -> bool {
        self.asking
    }

    /// The question, while it shows.
    pub fn dialog(&mut self, ctx: &egui::Context, client: &impl Call) {
        if !self.asking {
            return;
        }
        let tr = &crate::words::tr(ctx);
        let title = tr.t("gui-update-title");
        let body = tr.t("gui-update-question");
        let no = tr.t("gui-update-no");
        let yes = tr.t("gui-update-yes");
        let actions = [
            (no.as_str(), Variant::Outline),
            (yes.as_str(), Variant::Primary),
        ];
        // The focus on Don't check: Enter alone doesn't opt in to a request.
        let answer = Dialog::new("update-check", &title, &body) // not words: an id
            .actions(&actions, 0, 0)
            .show(ctx, |_| {});
        match answer.action {
            Some(i) => self.set(client, i == 1),
            None if answer.escaped => self.asking = false,
            None => {}
        }
    }

    /// The title bar's badge of a newer release, which opens its page; brief without its label.
    pub fn badge(&self, ui: &mut Ui, brief: bool) {
        let Some(release) = &self.newer else {
            return;
        };
        let tr = &crate::words::tr(ui.ctx());
        let label = badge_label(tr, release);
        let response = Button::new(if brief { "" } else { &label })
            .size(Size::Compact)
            .lead(icons::ARROW_UP)
            .dot(Tone::Info.color())
            .show(ui)
            .on_hover_text(tr.t_args(
                "gui-update-badge-tip",
                &[
                    Arg::text("version", &release.version),
                    Arg::text("url", &release.url),
                ],
            ));
        if response.clicked() {
            ui.ctx().open_url(OpenUrl::new_tab(&release.url));
        }
    }
}

/// The badge's label: `leia 1.3.0`.
pub fn badge_label(tr: &Tr, release: &UpdateInfo) -> String {
    tr.t_args(
        "gui-update-badge",
        &[Arg::text("version", &release.version)],
    )
}

#[cfg(test)]
mod tests {
    use serde_json::json;

    use super::*;
    use crate::rpc::testing::Recorder;

    fn answered(recorder: &Recorder, choice: &str, newer: serde_json::Value) -> Updates {
        let mut updates = Updates::default();
        updates.start(recorder);
        recorder.answer(
            0,
            json!({ "choice": choice, "canSave": true, "newer": newer }),
        );
        updates.poll(Vec::new());
        updates
    }

    #[test]
    fn asks_once_while_nothing_is_chosen() {
        let recorder = Recorder::default();
        let mut updates = answered(&recorder, "UNSET", serde_json::Value::Null);

        assert!(updates.asking());
        assert_eq!(updates.enabled(), Some(false));
        updates.set(&recorder, true);
        assert!(!updates.asking());
        assert_eq!(updates.enabled(), Some(true));
        assert_eq!(recorder.names(), ["getUpdateCheck", "setUpdateCheck"]);
        assert_eq!(recorder.params(1), json!({ "enabled": true }));
    }

    #[test]
    fn a_choice_asks_nothing() {
        let recorder = Recorder::default();
        let updates = answered(&recorder, "OFF", serde_json::Value::Null);

        assert!(!updates.asking());
        assert_eq!(updates.enabled(), Some(false));
    }

    #[test]
    fn nothing_to_save_in_asks_nothing() {
        let recorder = Recorder::default();
        let mut updates = Updates::default();
        updates.start(&recorder);
        recorder.answer(0, json!({ "choice": "UNSET", "canSave": false }));
        updates.poll(Vec::new());

        assert!(!updates.asking());
    }

    #[test]
    fn a_failure_shows_nothing() {
        let recorder = Recorder::default();
        let mut updates = Updates::default();
        updates.start(&recorder);
        recorder.fail(0, "no such method");
        updates.poll(Vec::new());

        assert!(!updates.asking());
        assert_eq!(updates.enabled(), None);
        assert!(updates.newer().is_none());
    }

    #[test]
    fn a_release_found_shows_whether_answered_or_notified() {
        let recorder = Recorder::default();
        let updates = answered(
            &recorder,
            "ON",
            json!({ "version": "1.3.0", "url": "https://example.org/1.3.0" }),
        );
        assert_eq!(updates.newer().map(|r| r.version.as_str()), Some("1.3.0"));

        let mut notified = answered(&Recorder::default(), "ON", serde_json::Value::Null);
        assert!(notified.newer().is_none());
        notified.poll(vec![UpdateInfo {
            version: "1.4.0".into(),
            url: "https://example.org/1.4.0".into(),
        }]);
        assert_eq!(notified.newer().map(|r| r.version.as_str()), Some("1.4.0"));
    }
}
