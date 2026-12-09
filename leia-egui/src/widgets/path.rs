//! A path typed on the client's machine, completed with Tab (feature SH-8 of leia's
//! `docs/ui/features.md`): the line, Tab asking leia's `completePath`, and the entries it found to
//! choose from. The open window's path, the export's file, the convert window's folder and the
//! jars to add, with the jars among the folders.
//!
//! Tab completes only a line that changed since its last completion, and otherwise moves the focus
//! on, so that the line is no trap. A field that says what it picks has a button at its right that
//! opens leia's own path browser (`widgets::browser`, ADR 0156) from the path typed, which lists
//! the machine leia runs on; the path chosen replaces the line, without submitting it.

use egui::{Align, Id, Key, Layout, Modifiers, Response, TextEdit, Ui};

use crate::i18n::Arg;
use crate::{
    icons,
    methods::CompletePath,
    protocol::{CompletePathParams, CompletePathResult, PathCandidate, PathFileKind},
    rpc::{Call, Pending},
    theme::{self, Variant, c},
};

use super::{
    browser::{Browse, Browser},
    button::{IconButton, Size},
    field,
};

/// The room between the line and its browser's button.
const PICK_GAP: f32 = 8.0;

/// How many of the entries found show; more are found by typing on.
const SHOWN: usize = 24;

pub struct PathField {
    id: Id,
    salt: String,
    /// The files offered besides the folders; folders alone without.
    files: Option<PathFileKind>,
    /// The line as typed.
    pub text: String,
    completion: Option<Pending<CompletePathResult>>,
    candidates: Vec<PathCandidate>,
    base: String,
    /// The line as the last completion left it.
    completed: Option<String>,
    /// The line takes the focus when it is next drawn.
    focus: bool,
    /// The cursor goes to the line's end when it is next drawn: the line was completed or chosen.
    to_end: bool,
    /// The browser of the button, once it was opened.
    browser: Option<Box<Browser>>,
}

/// What the line was asked in a frame.
#[derive(Default, Debug)]
pub struct PathAsked {
    /// The line was edited.
    pub changed: bool,
    /// Enter on the line.
    pub submitted: bool,
    /// ↑ or ↓ on the line, where `arrows` takes them.
    pub up: bool,
    pub down: bool,
    /// The line has the focus.
    pub focused: bool,
    /// The browser chose the path that is now the line.
    pub picked: bool,
}

/// How the line looks and which keys it takes.
#[derive(Clone, Copy, Default)]
pub struct PathLook<'a> {
    pub hint: &'a str,
    /// An icon before the text.
    pub lead: Option<&'a str>,
    /// Outlined red: its value was refused.
    pub error: bool,
    /// ↑ and ↓ are the caller's, such as the open window's history.
    pub arrows: bool,
    /// What the button at the right picks in the browser, and the browser's title; no button
    /// without.
    pub pick: Option<(Browse, &'a str)>,
}

impl PathField {
    pub fn new(id_salt: &str) -> Self {
        Self {
            id: Id::unique(("leia-path", id_salt)),
            salt: id_salt.to_owned(),
            files: None,
            text: String::new(),
            completion: None,
            candidates: Vec::new(),
            base: String::new(),
            completed: None,
            focus: false,
            to_end: false,
            browser: None,
        }
    }

    /// Offers these files besides the folders, as the jars to add are.
    pub fn with_files(mut self, files: PathFileKind) -> Self {
        self.files = Some(files);
        self
    }

    /// Gives the line the focus when it is next drawn, as a dialog opens.
    pub fn focus(&mut self) {
        self.focus = true;
    }

    /// Replaces the line, as a view's path does; the entries found for the old one go.
    pub fn set(&mut self, text: impl Into<String>) {
        self.text = text.into();
        self.candidates.clear();
    }

    /// Takes the completion's answer, once it is in.
    pub fn poll(&mut self) {
        if let Some(completion) = &self.completion
            && let Some(answer) = completion.poll()
        {
            self.completion = None;
            if let Ok(result) = answer {
                self.take(result);
            }
        }
    }

    fn take(&mut self, result: CompletePathResult) {
        self.completed = Some(result.input.clone());
        self.text = result.input;
        self.to_end = true;
        self.base = result.base;
        self.candidates = result.candidates;
    }

    /// Whether Tab completes the line now: it isn't blank, changed since its last completion, and
    /// none is in flight.
    pub fn completes(&self) -> bool {
        !self.text.trim().is_empty()
            && self.completed.as_deref() != Some(self.text.as_str())
            && self.completion.is_none()
    }

    /// Asks leia to complete the line.
    pub fn complete(&mut self, c: &impl Call) {
        if self.completes() {
            self.completion = Some(c.call::<CompletePath>(CompletePathParams {
                files: self.files,
                input: self.text.clone(),
            }));
        }
    }

    /// The entries the last completion found.
    pub fn candidates(&self) -> &[PathCandidate] {
        &self.candidates
    }

    /// Takes the entry at `index` into the line.
    pub fn choose(&mut self, index: usize) {
        if let Some(candidate) = self.candidates.get(index) {
            self.text = format!("{}{}", self.base, candidate.text);
            self.candidates.clear();
            self.to_end = true;
        }
    }

    /// Draws the line; Tab completes it while it [completes](Self::completes).
    pub fn show(&mut self, ui: &mut Ui, client: &impl Call, look: PathLook<'_>) -> PathAsked {
        let mut asked = PathAsked {
            focused: ui.memory(|m| m.has_focus(self.id)),
            ..PathAsked::default()
        };
        let chosen = match (self.browser.as_mut(), look.pick) {
            (Some(browser), Some((_, title))) if browser.is_open() => {
                browser.show(ui.ctx(), client, title)
            }
            _ => None,
        };
        if let Some(path) = chosen {
            self.set(path);
            self.focus = true;
            self.to_end = true;
            asked.picked = true;
            asked.changed = true;
        }
        let completes = self.completes();
        if asked.focused {
            let (tab, up, down) = ui.input_mut(|i| {
                (
                    completes && i.consume_key(Modifiers::NONE, Key::Tab),
                    look.arrows && i.consume_key(Modifiers::NONE, Key::ArrowUp),
                    look.arrows && i.consume_key(Modifiers::NONE, Key::ArrowDown),
                )
            });
            if tab {
                self.complete(client);
            }
            asked.up = up;
            asked.down = down;
        }
        let stroke = match (look.error, asked.focused) {
            (true, _) => c().red,
            (false, true) => c().muted_fg,
            (false, false) => c().input,
        };
        let button = if look.pick.is_some() {
            Size::Regular.height() + PICK_GAP
        } else {
            0.0
        };
        let width = ui.available_width() - button;
        let row = ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = PICK_GAP;
            let shown = field::frame(ui, width, field::HEIGHT, stroke, |ui| {
                if let Some(glyph) = look.lead {
                    theme::icon(ui, glyph, 14.0, c().muted_fg);
                }
                let cap = asked.focused && completes;
                let width = ui.available_width() - if cap { 44.0 } else { 0.0 };
                // Holding the focus on Tab, for the next frame, only while Tab completes.
                let edit = TextEdit::singleline(&mut self.text)
                    .id(self.id)
                    .lock_focus(completes)
                    .frame(egui::Frame::NONE)
                    .margin(egui::Margin::ZERO)
                    .font(egui::FontId::proportional(13.0))
                    .hint_text(theme::text(look.hint, 13.0, c().faint_fg, false))
                    .desired_width(width);
                let response = ui.add(edit);
                if cap {
                    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                        theme::kbd(ui, "Tab");
                    });
                }
                response
            });
            if let Some((browse, title)) = look.pick {
                self.browse_button(ui, client, browse, title);
            }
            shown
        });
        let shown = row.inner;
        let response: Response = shown.inner;
        if std::mem::take(&mut self.focus) {
            response.request_focus();
        }
        if std::mem::take(&mut self.to_end)
            && let Some(mut state) = TextEdit::load_state(ui.ctx(), self.id)
        {
            let end = egui::text::CCursor::new(self.text.chars().count());
            state
                .cursor
                .set_char_range(Some(egui::text::CCursorRange::one(end)));
            state.store(ui.ctx(), self.id);
        }
        if response.changed() {
            self.candidates.clear();
            asked.changed = true;
        }
        asked.submitted = response.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter));
        theme::focus_ring_at(ui, &response, shown.response.rect, theme::RADIUS);
        asked
    }

    /// Opens the browser for `browse` from the line's path, as the button at its right does; it
    /// shows while the line is drawn with a `pick`, whose title it takes.
    pub fn browse(&mut self, client: &impl Call, browse: Browse) {
        let salt = format!("{}-browser", self.salt); // not words: an id
        self.browser
            .get_or_insert_with(|| Box::new(Browser::new(&salt)))
            .open(client, browse, &self.text);
    }

    /// The button that opens the browser, from the line's path.
    fn browse_button(&mut self, ui: &mut Ui, client: &impl Call, browse: Browse, title: &str) {
        let tr = &crate::words::tr(ui.ctx());
        let button = IconButton::new(icons::FOLDER_OPEN)
            .variant(Variant::Outline)
            .size(Size::Regular)
            .show(ui)
            .on_hover_text(tr.t_args("gui-path-browse", &[Arg::text("title", title)]));
        if button.clicked() {
            self.browse(client, browse);
        }
    }

    /// The entries found, as small buttons; a click takes one into the line and gives it the
    /// focus back. Answers whether one was taken.
    pub fn candidate_list(&mut self, ui: &mut Ui) -> bool {
        if self.candidates.is_empty() {
            return false;
        }
        let tr = &crate::words::tr(ui.ctx());
        let mut chosen = None;
        ui.horizontal_wrapped(|ui| {
            ui.spacing_mut().item_spacing = egui::vec2(6.0, 6.0);
            for (i, candidate) in self.candidates.iter().take(SHOWN).enumerate() {
                let hover = tr.t(if candidate.directory {
                    "gui-path-folder"
                } else {
                    "gui-path-file"
                });
                if theme::small_button(ui, &candidate.text, Variant::Outline)
                    .on_hover_text(hover)
                    .clicked()
                {
                    chosen = Some(i);
                }
            }
        });
        let Some(i) = chosen else {
            return false;
        };
        self.choose(i);
        ui.memory_mut(|m| m.request_focus(self.id));
        true
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::rpc::testing::Recorder;

    fn candidate(text: &str, directory: bool) -> PathCandidate {
        PathCandidate {
            name: text.trim_end_matches('/').to_owned(),
            directory,
            text: text.to_owned(),
        }
    }

    /// The rect the field takes in a column 400 wide, with its browser's button or without.
    fn drawn(pick: Option<(Browse, &str)>) -> egui::Rect {
        use egui::{Pos2, RawInput, Rect, vec2};
        let ctx = egui::Context::default();
        theme::apply(&ctx, crate::theme::Theme::ZincDark, true);
        let calls = Recorder::default();
        let mut field = PathField::new("drawn");
        let mut rect = Rect::NOTHING;
        let input = RawInput {
            screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(800.0, 600.0))),
            ..RawInput::default()
        };
        let mut output = ctx.run_ui(input, |ui| {
            rect = ui
                .allocate_ui_with_layout(vec2(400.0, 100.0), Layout::top_down(Align::Min), |ui| {
                    let look = PathLook {
                        hint: "~/indexes/…",
                        pick,
                        ..PathLook::default()
                    };
                    field.show(ui, &calls, look);
                    ui.min_rect()
                })
                .inner;
        });
        output.textures_delta.clear();
        rect
    }

    #[test]
    fn a_field_with_its_browsers_button_is_as_wide_as_its_column_and_as_high() {
        for pick in [
            None,
            Some((Browse::Folder { create: false }, "Open an index")),
        ] {
            let rect = drawn(pick);
            assert_eq!(rect.width(), 400.0, "{pick:?}");
            assert_eq!(rect.height(), field::HEIGHT, "{pick:?}");
        }
    }

    #[test]
    fn tab_completes_a_line_that_changed_and_takes_leias_answer() {
        let calls = Recorder::default();
        let mut field = PathField::new("test");
        assert!(!field.completes(), "a blank line has nothing to complete");
        field.set("expo");
        assert!(field.completes());

        field.complete(&calls);
        assert!(!field.completes(), "one completion at a time");
        assert_eq!(calls.names(), ["completePath"]);
        assert_eq!(calls.params(0)["input"], "expo");

        calls.answer(
            0,
            serde_json::json!({"input": "export", "base": "", "candidates": [
                {"name": "exports", "directory": true, "text": "exports/"},
                {"name": "export.sh", "directory": false, "text": "export.sh"}]}),
        );
        field.poll();
        assert_eq!(field.text, "export");
        assert_eq!(field.candidates().len(), 2);
        assert!(
            !field.completes(),
            "the line as completed moves the focus on with Tab"
        );
    }

    #[test]
    fn a_chosen_entry_is_the_base_and_its_text_and_typing_drops_the_entries() {
        let mut field = PathField::new("test");
        field.take(CompletePathResult {
            input: "/data/".into(),
            base: "/data/".into(),
            candidates: vec![candidate("indexes/", true), candidate("notes.txt", false)],
        });
        field.choose(0);
        assert_eq!(field.text, "/data/indexes/");
        assert!(field.candidates().is_empty());
        assert!(field.completes(), "the chosen entry completes on");

        field.take(CompletePathResult {
            input: "/data/".into(),
            base: "/data/".into(),
            candidates: vec![candidate("indexes/", true)],
        });
        field.set("/srv/");
        assert!(field.candidates().is_empty(), "another line, other entries");
    }

    #[test]
    fn a_failed_completion_leaves_the_line_and_completes_again() {
        let calls = Recorder::default();
        let mut field = PathField::new("test");
        field.set("~/nowhere");
        field.complete(&calls);
        calls.fail(0, "no");
        field.poll();
        assert_eq!(field.text, "~/nowhere");
        assert!(field.completes());
    }
}
